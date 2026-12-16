package net.sakurain.mc.easyeconomy.database.dao;

import net.sakurain.mc.easyeconomy.database.DatabaseManager;
import net.sakurain.mc.easyeconomy.model.MailboxEntry;
import net.sakurain.mc.easyeconomy.model.MailboxType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class MailboxDAO {

    private final DatabaseManager databaseManager;

    public MailboxDAO(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public void insert(MailboxEntry entry) throws SQLException {
        String sql = "INSERT INTO mailbox (player_uuid, entry_type, item_type, item_amount, item_data, currency_amount, received, create_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, entry.getPlayerUuid().toString());
            ps.setString(2, entry.getType().name());
            ps.setString(3, entry.getItemType());
            ps.setInt(4, entry.getItemAmount());
            ps.setString(5, entry.getItemData());
            ps.setDouble(6, entry.getCurrencyAmount());
            ps.setBoolean(7, entry.isReceived());
            ps.setTimestamp(8, Timestamp.valueOf(entry.getCreateTime()));
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    entry.setId(rs.getInt(1));
                }
            }
        }
    }

    /**
     * 向玩家信箱存入货币。如果已有未领取的货币条目，则自动合并金额。
     */
    public void depositCurrency(UUID playerUuid, double amount) throws SQLException {
        if (!Double.isFinite(amount) || amount <= 0) {
            throw new SQLException("Invalid mailbox currency amount: " + amount);
        }
        // 单条原子 UPDATE 累加：不会把金额写到已被并发领取的条目上，也不会丢失并发入账
        String updateSql = "UPDATE mailbox SET currency_amount = currency_amount + ? "
                + "WHERE player_uuid = ? AND entry_type = ? AND received = FALSE";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(updateSql)) {
            ps.setDouble(1, amount);
            ps.setString(2, playerUuid.toString());
            ps.setString(3, MailboxType.CURRENCY.name());
            if (ps.executeUpdate() > 0) {
                return;
            }
        }

        // 没有未领取的货币条目，新建
        MailboxEntry entry = new MailboxEntry(
                playerUuid,
                MailboxType.CURRENCY,
                null,
                0,
                amount,
                false,
                LocalDateTime.now()
        );
        insert(entry);
    }

    /**
     * 原子领取条目：仅当尚未领取时把它标记为已领取。
     *
     * @return 是否由本次调用成功抢占到领取权
     */
    public boolean claim(int id) throws SQLException {
        String sql = "UPDATE mailbox SET received = TRUE WHERE id = ? AND received = FALSE";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * 部分领取货币后写回剩余金额，并把条目恢复为未领取（仅能恢复由本次调用占用的条目）。
     */
    public boolean restoreClaimedCurrency(int id, double remaining) throws SQLException {
        if (!Double.isFinite(remaining) || remaining < 0) {
            throw new SQLException("Invalid mailbox currency amount: " + remaining);
        }
        String sql = "UPDATE mailbox SET currency_amount = ?, received = FALSE WHERE id = ? AND received = TRUE";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, remaining);
            ps.setInt(2, id);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * 领取失败时撤销抢占标记，保留原有条目内容。
     */
    public boolean releaseClaim(int id) throws SQLException {
        String sql = "UPDATE mailbox SET received = FALSE WHERE id = ? AND received = TRUE";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * 更新信箱条目的货币金额（部分领取后）。
     */
    public void updateCurrencyAmount(int id, double amount) throws SQLException {
        if (!Double.isFinite(amount) || amount < 0) {
            throw new SQLException("Invalid mailbox currency amount: " + amount);
        }
        String sql = "UPDATE mailbox SET currency_amount = ? WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, amount);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    public List<MailboxEntry> findByPlayer(UUID player) throws SQLException {
        List<MailboxEntry> entries = new ArrayList<>();
        String sql = "SELECT * FROM mailbox WHERE player_uuid = ? AND received = FALSE ORDER BY create_time ASC";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    entries.add(mapResultSet(rs));
                }
            }
        }
        return entries;
    }

    public int countByPlayer(UUID player) throws SQLException {
        String sql = "SELECT COUNT(*) FROM mailbox WHERE player_uuid = ? AND received = FALSE";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, player.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    public void markReceived(int id) throws SQLException {
        // 保留旧方法供兼容调用；新逻辑应使用条件更新 claim()
        String sql = "UPDATE mailbox SET received = TRUE WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM mailbox WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private MailboxEntry mapResultSet(ResultSet rs) throws SQLException {
        MailboxEntry entry = new MailboxEntry();
        entry.setId(rs.getInt("id"));
        entry.setPlayerUuid(UUID.fromString(rs.getString("player_uuid")));
        entry.setType(MailboxType.valueOf(rs.getString("entry_type")));
        entry.setItemType(rs.getString("item_type"));
        entry.setItemAmount(rs.getInt("item_amount"));
        entry.setItemData(readItemData(rs));
        entry.setCurrencyAmount(rs.getDouble("currency_amount"));
        entry.setReceived(rs.getBoolean("received"));
        Timestamp ts = rs.getTimestamp("create_time");
        entry.setCreateTime(ts != null ? ts.toLocalDateTime() : LocalDateTime.now());
        return entry;
    }

    /**
     * 兼容旧库：item_data 列可能尚未添加。
     */
    private String readItemData(ResultSet rs) {
        try {
            return rs.getString("item_data");
        } catch (SQLException e) {
            return null;
        }
    }
}
