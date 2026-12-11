package net.sakurain.mc.easyeconomy.model;

import org.bukkit.Material;

/**
 * 系统商店中一条物品价格配置。
 *
 * <p>价格表不再保存在 YAML 里，而是存在数据库中（表 {@code shop_prices}），
 * 管理员通过 {@code /shop price} 指令增删改，重启后依然生效。</p>
 *
 * <p>限购为「全服」维度：{@link #limitAmount} 是整个周期内全服可交易的数量上限，
 * 0 表示不限制；{@link #limitSeconds} 是周期长度（秒），支持按小时、天、周配置。</p>
 */
public class ShopPrice {

    private int id;
    private ShopType shopType = ShopType.BUY;
    /** 小写材质键，例如 diamond */
    private String itemType = "";
    private Material material = Material.STONE;
    /** 单价：单个物品的价格 */
    private double unitPrice;
    /** 周期内全服交易数量上限，0 表示不限制 */
    private int limitAmount;
    /** 限购周期（秒），0 表示沿用默认周期 */
    private int limitSeconds;
    /** 单个物品的访问权限，null 表示所有人可用 */
    private String permission;
    /** 自定义显示名，null 表示使用材质原名 */
    private String displayName;

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public ShopType getShopType() {
        return shopType;
    }

    public void setShopType(ShopType shopType) {
        this.shopType = shopType;
    }

    public String getItemType() {
        return itemType;
    }

    public void setItemType(String itemType) {
        this.itemType = itemType;
    }

    public Material getMaterial() {
        return material;
    }

    public void setMaterial(Material material) {
        this.material = material;
    }

    public double getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(double unitPrice) {
        this.unitPrice = unitPrice;
    }

    public int getLimitAmount() {
        return limitAmount;
    }

    public void setLimitAmount(int limitAmount) {
        this.limitAmount = limitAmount;
    }

    public int getLimitSeconds() {
        return limitSeconds;
    }

    public void setLimitSeconds(int limitSeconds) {
        this.limitSeconds = limitSeconds;
    }

    public boolean hasLimit() {
        return limitAmount > 0;
    }

    public String getPermission() {
        return permission;
    }

    public void setPermission(String permission) {
        this.permission = permission;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    /**
     * 缓存中使用的唯一键：方向 + 材质。
     */
    public String cacheKey() {
        return shopType.getKey() + ":" + itemType;
    }
}
