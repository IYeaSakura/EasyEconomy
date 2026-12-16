package net.sakurain.mc.easyeconomy.database.dao;

import net.sakurain.mc.easyeconomy.database.DatabaseManager;
import net.sakurain.mc.easyeconomy.model.ListingStatus;
import net.sakurain.mc.easyeconomy.model.PlayerListing;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class PlayerListingDAO {

    private final DatabaseManager databaseManager;

    public PlayerListingDAO(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public void insert(PlayerListing listing) throws SQLException {
        String sql = "INSERT INTO player_listings (seller, seller_name, item_type, item_amount, item_data, price, post_time, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, listing.getSeller().toString());
            ps.setString(2, listing.getSellerName());
            ps.setString(3, listing.getItemType());
            ps.setInt(4, listing.getItemAmount());
            ps.setString(5, listing.getItemData());
            ps.setDouble(6, listing.getPrice());
            ps.setTimestamp(7, Timestamp.valueOf(listing.getPostTime()));
            ps.setString(8, listing.getStatus().name());
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    listing.setId(rs.getInt(1));
                }
            }
        }
    }

    public void delete(int id) throws SQLException {
        String sql = "DELETE FROM player_listings WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public void updateStatus(int id, ListingStatus status) throws SQLException {
        String sql = "UPDATE player_listings SET status = ? WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /**
     * 仅当挂单当前状态为 ACTIVE 时更新状态。
     *
     * <p>条件更新在 SQL 层原子完成，用于购买、取消与过期之间的抢占：同一挂单只允许一个
     * 操作成功拿到处理权，从而杜绝双成交、物品复制等资金漏洞。</p>
     *
     * @return {@code true} 表示本次更新命中了 ACTIVE 行
     */
    public boolean updateStatusIfActive(int id, ListingStatus status) throws SQLException {
        return updateStatusIf(id, ListingStatus.ACTIVE, status);
    }

    /**
     * 仅当挂单当前状态为 expected 时更新为 status（用于失败回滚）。
     */
    public boolean updateStatusIf(int id, ListingStatus expected, ListingStatus status) throws SQLException {
        String sql = "UPDATE player_listings SET status = ? WHERE id = ? AND status = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setInt(2, id);
            ps.setString(3, expected.name());
            return ps.executeUpdate() > 0;
        }
    }

    public List<PlayerListing> findAllActive() throws SQLException {
        List<PlayerListing> listings = new ArrayList<>();
        String sql = "SELECT * FROM player_listings WHERE status = 'ACTIVE' ORDER BY post_time DESC";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                listings.add(mapResultSet(rs));
            }
        }
        return listings;
    }

    public List<PlayerListing> findBySeller(UUID seller) throws SQLException {
        List<PlayerListing> listings = new ArrayList<>();
        String sql = "SELECT * FROM player_listings WHERE seller = ? ORDER BY post_time DESC";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, seller.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    listings.add(mapResultSet(rs));
                }
            }
        }
        return listings;
    }

    public int countActiveBySeller(UUID seller) throws SQLException {
        String sql = "SELECT COUNT(*) FROM player_listings WHERE seller = ? AND status = 'ACTIVE'";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, seller.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        return 0;
    }

    public Optional<PlayerListing> findById(int id) throws SQLException {
        String sql = "SELECT * FROM player_listings WHERE id = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    public List<PlayerListing> findExpired(LocalDateTime now) throws SQLException {
        List<PlayerListing> listings = new ArrayList<>();
        String sql = "SELECT * FROM player_listings WHERE status = 'ACTIVE' AND post_time <= ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.valueOf(now));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    listings.add(mapResultSet(rs));
                }
            }
        }
        return listings;
    }

    private PlayerListing mapResultSet(ResultSet rs) throws SQLException {
        PlayerListing listing = new PlayerListing();
        listing.setId(rs.getInt("id"));
        listing.setSeller(UUID.fromString(rs.getString("seller")));
        listing.setSellerName(rs.getString("seller_name"));
        listing.setItemType(rs.getString("item_type"));
        listing.setItemAmount(rs.getInt("item_amount"));
        listing.setItemData(readItemData(rs));
        listing.setPrice(rs.getDouble("price"));
        Timestamp ts = rs.getTimestamp("post_time");
        listing.setPostTime(ts != null ? ts.toLocalDateTime() : LocalDateTime.now());
        listing.setStatus(ListingStatus.valueOf(rs.getString("status")));
        return listing;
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
