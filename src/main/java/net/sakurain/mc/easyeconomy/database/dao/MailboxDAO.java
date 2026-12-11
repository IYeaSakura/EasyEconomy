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
        String selectSql = "SELECT id, currency_amount FROM mailbox WHERE player_uuid = ? AND entry_type = ? AND received = FALSE LIMIT 1";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(selectSql)) {
            ps.setString(1, playerUuid.toString());
            ps.setString(2, MailboxType.CURRENCY.name());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int id = rs.getInt("id");
                    double newAmount = rs.getDouble("currency_amount") + amount;
                    String updateSql = "UPDATE mailbox SET currency_amount = ? WHERE id = ?";
                    try (PreparedStatement updatePs = conn.prepareStatement(updateSql)) {
                        updatePs.setDouble(1, newAmount);
                        updatePs.setInt(2, id);
                        updatePs.executeUpdate();
                    }
                    return;
                }
            }
        }

        // 没有现有货币条目，新建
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
     * 更新信箱条目的货币金额（部分领取后）。
     */
    public void updateCurrencyAmount(int id, double amount) throws SQLException {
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
