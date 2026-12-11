package net.sakurain.mc.easyeconomy.database.dao;

import net.sakurain.mc.easyeconomy.database.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;

/**
 * 玩家余额数据访问对象。
 * 支持单条查询、批量 upsert。
 */
public class BalanceDAO {

    private final DatabaseManager databaseManager;

    public BalanceDAO(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * 查询玩家余额。
     *
     * @return 余额，如果不存在返回 null
     */
    public Double findByUuid(UUID uuid) throws SQLException {
        String sql = "SELECT balance FROM player_balances WHERE player_uuid = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getDouble("balance");
                }
            }
        }
        return null;
    }

    /**
     * 插入或更新玩家余额。
     */
    public void upsert(UUID uuid, double balance) throws SQLException {
        String sql;
        if (databaseManager.getType() == net.sakurain.mc.easyeconomy.database.DatabaseType.MYSQL) {
            sql = "INSERT INTO player_balances (player_uuid, balance, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) " +
                  "ON DUPLICATE KEY UPDATE balance = VALUES(balance), updated_at = CURRENT_TIMESTAMP";
        } else {
            sql = "INSERT INTO player_balances (player_uuid, balance, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) " +
                  "ON CONFLICT(player_uuid) DO UPDATE SET balance = excluded.balance, updated_at = CURRENT_TIMESTAMP";
        }

        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setDouble(2, balance);
            ps.executeUpdate();
        }
    }

    /**
     * 批量插入或更新玩家余额。
     * 使用事务确保原子性。
     */
    public void batchUpsert(Map<UUID, Double> balances) throws SQLException {
        if (balances.isEmpty()) return;

        String sql;
        if (databaseManager.getType() == net.sakurain.mc.easyeconomy.database.DatabaseType.MYSQL) {
            sql = "INSERT INTO player_balances (player_uuid, balance, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) " +
                  "ON DUPLICATE KEY UPDATE balance = VALUES(balance), updated_at = CURRENT_TIMESTAMP";
        } else {
            sql = "INSERT INTO player_balances (player_uuid, balance, updated_at) VALUES (?, ?, CURRENT_TIMESTAMP) " +
                  "ON CONFLICT(player_uuid) DO UPDATE SET balance = excluded.balance, updated_at = CURRENT_TIMESTAMP";
        }

        Connection conn = null;
        try {
            conn = databaseManager.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (Map.Entry<UUID, Double> entry : balances.entrySet()) {
                    ps.setString(1, entry.getKey().toString());
                    ps.setDouble(2, entry.getValue());
                    ps.addBatch();
                }
                ps.executeBatch();
            }

            conn.commit();
        } catch (SQLException e) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    // ignore
                }
            }
            throw e;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException e) {
                    // ignore
                }
            }
        }
    }

    /**
     * 获取余额排行榜（前 N 名）。
     */
    public java.util.List<Map.Entry<UUID, Double>> findTopBalances(int limit) throws SQLException {
        String sql = "SELECT player_uuid, balance FROM player_balances ORDER BY balance DESC LIMIT ?";
        java.util.List<Map.Entry<UUID, Double>> result = new java.util.ArrayList<>();
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID uuid = UUID.fromString(rs.getString("player_uuid"));
                    double balance = rs.getDouble("balance");
                    result.add(Map.entry(uuid, balance));
                }
            }
        }
        return result;
    }

    /**
     * 写入余额快照。
     *
     * <p>使用外部经济插件（Vault）时，本插件不保存真实余额，这里记录一份快照，
     * 让余额排行榜依然能列出玩家名与余额。</p>
     *
     * @param name 玩家名，可为 null（保留原有名字）
     */
    public void upsertSnapshot(UUID uuid, String name, double balance) throws SQLException {
        String sql;
        if (databaseManager.getType() == net.sakurain.mc.easyeconomy.database.DatabaseType.MYSQL) {
            sql = "INSERT INTO player_balances (player_uuid, name, balance, updated_at) VALUES (?, ?, ?, CURRENT_TIMESTAMP) " +
                  "ON DUPLICATE KEY UPDATE balance = VALUES(balance), " +
                  "name = COALESCE(VALUES(name), name), updated_at = CURRENT_TIMESTAMP";
        } else {
            sql = "INSERT INTO player_balances (player_uuid, name, balance, updated_at) VALUES (?, ?, ?, CURRENT_TIMESTAMP) " +
                  "ON CONFLICT(player_uuid) DO UPDATE SET balance = excluded.balance, " +
                  "name = COALESCE(excluded.name, player_balances.name), updated_at = CURRENT_TIMESTAMP";
        }

        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, name);
            ps.setDouble(3, balance);
            ps.executeUpdate();
        }
    }

    /**
     * 读取全部余额快照（外部经济插件模式下的排行榜数据源）。
     */
    public java.util.List<BalanceEntry> findAllSnapshots() throws SQLException {
        java.util.List<BalanceEntry> result = new java.util.ArrayList<>();
        String sql = "SELECT player_uuid, name, balance FROM player_balances";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(rs.getString("player_uuid"));
                } catch (IllegalArgumentException e) {
                    continue;
                }
                result.add(new BalanceEntry(uuid, rs.getString("name"), rs.getDouble("balance")));
            }
        }
        return result;
    }

    /**
     * 一条余额记录（UUID + 名字 + 余额）。
     */
    public record BalanceEntry(UUID uuid, String name, double balance) {
    }
}
