package net.sakurain.mc.easyeconomy.database.dao;

import net.sakurain.mc.easyeconomy.database.DatabaseManager;
import net.sakurain.mc.easyeconomy.model.ShopPrice;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.util.ItemUtil;
import org.bukkit.Material;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 系统商店价格表的数据访问对象。
 *
 * <p>表结构：{@code shop_prices}，主键自增，(shop_type, item_type) 唯一。</p>
 */
public class ShopPriceDAO {

    private final DatabaseManager databaseManager;

    public ShopPriceDAO(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    /**
     * 读取全部价格。
     */
    public List<ShopPrice> findAll() throws SQLException {
        List<ShopPrice> prices = new ArrayList<>();
        String sql = "SELECT * FROM shop_prices ORDER BY id ASC";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                prices.add(mapResultSet(rs));
            }
        }
        return prices;
    }

    /**
     * 读取某个方向下的单个物品价格。
     */
    public Optional<ShopPrice> find(ShopType shopType, String itemType) throws SQLException {
        String sql = "SELECT * FROM shop_prices WHERE shop_type = ? AND item_type = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, shopType.getKey());
            ps.setString(2, itemType);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapResultSet(rs));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * 新增或更新一条价格。
     *
     * <p>先尝试 UPDATE，没有命中再 INSERT，这样 SQLite 与 MySQL 都能正常工作，
     * 不需要各自的 UPSERT 语法。</p>
     */
    public synchronized void upsert(ShopPrice price) throws SQLException {
        String updateSql = "UPDATE shop_prices SET unit_price = ?, limit_amount = ?, limit_seconds = ?, "
                + "permission = ?, display_name = ?, updated_at = ? WHERE shop_type = ? AND item_type = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(updateSql)) {
            bindUpdate(ps, price);
            int rows = ps.executeUpdate();
            if (rows > 0) {
                return;
            }
        }

        String insertSql = "INSERT INTO shop_prices (shop_type, item_type, unit_price, limit_amount, "
                + "limit_seconds, permission, display_name, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(insertSql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, price.getShopType().getKey());
            ps.setString(2, price.getItemType());
            ps.setDouble(3, price.getUnitPrice());
            ps.setInt(4, price.getLimitAmount());
            ps.setInt(5, price.getLimitSeconds());
            ps.setString(6, price.getPermission());
            ps.setString(7, price.getDisplayName());
            ps.setTimestamp(8, Timestamp.valueOf(LocalDateTime.now()));
            ps.executeUpdate();

            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    price.setId(rs.getInt(1));
                }
            }
        }
    }

    private void bindUpdate(PreparedStatement ps, ShopPrice price) throws SQLException {
        ps.setDouble(1, price.getUnitPrice());
        ps.setInt(2, price.getLimitAmount());
        ps.setInt(3, price.getLimitSeconds());
        ps.setString(4, price.getPermission());
        ps.setString(5, price.getDisplayName());
        ps.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now()));
        ps.setString(7, price.getShopType().getKey());
        ps.setString(8, price.getItemType());
    }

    /**
     * 删除某个方向下的单个物品价格。
     *
     * @return 是否真的删掉了一条
     */
    public boolean delete(ShopType shopType, String itemType) throws SQLException {
        String sql = "DELETE FROM shop_prices WHERE shop_type = ? AND item_type = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, shopType.getKey());
            ps.setString(2, itemType);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * 清空某个方向下的全部价格（导入时使用）。
     */
    public int deleteAll(ShopType shopType) throws SQLException {
        String sql = "DELETE FROM shop_prices WHERE shop_type = ?";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, shopType.getKey());
            return ps.executeUpdate();
        }
    }

    /**
     * 当前价格条目总数。
     */
    public int count() throws SQLException {
        String sql = "SELECT COUNT(*) FROM shop_prices";
        try (Connection conn = databaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        }
        return 0;
    }

    private ShopPrice mapResultSet(ResultSet rs) throws SQLException {
        ShopPrice price = new ShopPrice();
        price.setId(rs.getInt("id"));
        ShopType type = ShopType.fromKey(rs.getString("shop_type"));
        price.setShopType(type != null ? type : ShopType.BUY);
        price.setItemType(rs.getString("item_type"));
        Material material = ItemUtil.matchMaterial(price.getItemType());
        price.setMaterial(material != null ? material : Material.STONE);
        price.setUnitPrice(rs.getDouble("unit_price"));
        price.setLimitAmount(rs.getInt("limit_amount"));
        price.setLimitSeconds(rs.getInt("limit_seconds"));
        price.setPermission(rs.getString("permission"));
        price.setDisplayName(rs.getString("display_name"));
        return price;
    }
}
