package net.sakurain.mc.easyeconomy.database.dao;

import net.sakurain.mc.easyeconomy.database.DatabaseManager;
import net.sakurain.mc.easyeconomy.model.ShopType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 系统商店成交流水。
 *
 * <p>用于统计「全服限购」的已用数量：限购周期内所有玩家在某物品上的成交数量之和。
 * 重启后据此恢复计数，避免重启就把限购额度刷新满。</p>
 */
public class ShopTradeLogDAO {

    private final DatabaseManager databaseManager;

    public ShopTradeLogDAO(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * 记录一笔系统商店成交。
     */
    public void insert(UUID player, ShopType shopType, String itemType, int amount, LocalDateTime time)
            throws SQLException {
        String sql = "INSERT INTO shop_trade_logs (player_uuid, shop_type, item_type, amount, trade_time) "
                + "VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, player.toString());
            ps.setString(2, shopType.getKey());
            ps.setString(3, itemType);
            ps.setInt(4, amount);
            ps.setTimestamp(5, Timestamp.valueOf(time));
            ps.executeUpdate();
        }
    }

    /**
     * 统计某个物品在指定时间之后的成交数量。
     */
    public int sumAmount(ShopType shopType, String itemType, LocalDateTime since) throws SQLException {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM shop_trade_logs "
                + "WHERE shop_type = ? AND item_type = ? AND trade_time >= ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, shopType.getKey());
            ps.setString(2, itemType);
            ps.setTimestamp(3, Timestamp.valueOf(since));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    /**
     * 查询某个物品在指定时间之后最早的一笔成交时间；没有成交返回 {@code null}。
     * 用于重启恢复限购窗口时尽量贴近原周期边界，而不是从重启时刻重新开始计时。
     */
    public LocalDateTime earliestSince(ShopType shopType, String itemType, LocalDateTime since)
            throws SQLException {
        String sql = "SELECT MIN(trade_time) FROM shop_trade_logs "
                + "WHERE shop_type = ? AND item_type = ? AND trade_time >= ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, shopType.getKey());
            ps.setString(2, itemType);
            ps.setTimestamp(3, Timestamp.valueOf(since));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Timestamp ts = rs.getTimestamp(1);
                    return ts == null ? null : ts.toLocalDateTime();
                }
            }
        }
        return null;
    }

    /**
     * 统计指定时间之后所有物品的成交数量，键为 {@code 方向:材质}。
     */
    public Map<String, Integer> sumAllSince(LocalDateTime since) throws SQLException {
        Map<String, Integer> result = new HashMap<>();
        String sql = "SELECT shop_type, item_type, COALESCE(SUM(amount), 0) AS total FROM shop_trade_logs "
                + "WHERE trade_time >= ? GROUP BY shop_type, item_type";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(since));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("shop_type") + ":" + rs.getString("item_type"), rs.getInt("total"));
                }
            }
        }
        return result;
    }

    /**
     * 清理过期流水，防止表无限膨胀。
     */
    public int deleteBefore(LocalDateTime before) throws SQLException {
        String sql = "DELETE FROM shop_trade_logs WHERE trade_time < ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(before));
            return ps.executeUpdate();
        }
    }
}
