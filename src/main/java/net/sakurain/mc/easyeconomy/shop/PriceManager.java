package net.sakurain.mc.easyeconomy.shop;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.database.dao.ShopPriceDAO;
import net.sakurain.mc.easyeconomy.database.dao.ShopTradeLogDAO;
import net.sakurain.mc.easyeconomy.model.ShopPrice;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.util.ItemUtil;
import net.sakurain.mc.easyeconomy.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 价格管理器。
 *
 * <p>系统商店的价格表保存在数据库（表 {@code shop_prices}）里，不再依赖 YAML 配置：
 * 管理员用 {@code /shop price} 指令直接增删改，重启后依然生效。
 * {@code prices.yml} 只作为「初始价格表」，仅在数据库为空时导入一次，
 * 也可以用 {@code /shop price import} 手动重新导入。</p>
 *
 * <p>每条价格只包含：</p>
 * <ul>
 *   <li><b>单价</b>：单个物品的价格，界面里图标永远只显示 1 个。</li>
 *   <li><b>全服限购</b>：限购周期内全服可交易的数量上限（0 表示不限制），
 *       周期可按小时 / 天 / 周配置。</li>
 * </ul>
 */
public class PriceManager {

    private final EasyEconomy plugin;
    private final ShopPriceDAO priceDAO;
    private final ShopTradeLogDAO tradeLogDAO;
    private final ShopLimitTracker limitTracker = new ShopLimitTracker();

    /** 允许的最低单价，与指令 / 界面保持一致；0、负数、NaN、Infinity 都不能写入价格表 */
    private static final double MIN_UNIT_PRICE = 0.01;

    /** 系统收购：key 为小写材质键 */
    private final Map<String, ShopPrice> buyPrices = new LinkedHashMap<>();
    /** 系统出售：key 为小写材质键 */
    private final Map<String, ShopPrice> sellPrices = new LinkedHashMap<>();

    /** 折扣配置 */
    private final List<DiscountConfig> discounts = new ArrayList<>();

    /** 两个商店的整体访问权限，null 表示所有人可用 */
    private String buyPermission;
    private String sellPermission;

    public PriceManager(EasyEconomy plugin) {
        this.plugin = plugin;
        this.priceDAO = plugin.getDatabaseManager().getShopPriceDAO();
        this.tradeLogDAO = plugin.getDatabaseManager().getShopTradeLogDAO();

        // 首次启动：把初始价格表写进数据库，之后完全由指令管理
        seedIfEmpty();
        reload();
    }

    /**
     * 重新从数据库加载价格、折扣与限购用量。
     */
    public void reload() {
        loadShopPermissions();
        loadFromDatabase();
        loadDiscounts();
        restoreLimitUsage();
    }

    // ==================== 加载 ====================

    private void loadShopPermissions() {
        buyPermission = emptyToNull(plugin.getConfigManager().getString("trade.system-shop.buy-permission", null));
        sellPermission = emptyToNull(plugin.getConfigManager().getString("trade.system-shop.sell-permission", null));
    }

    private void loadFromDatabase() {
        buyPrices.clear();
        sellPrices.clear();

        try {
            for (ShopPrice price : priceDAO.findAll()) {
                double unitPrice = price.getUnitPrice();
                if (!Double.isFinite(unitPrice) || unitPrice < MIN_UNIT_PRICE) {
                    plugin.getLogger().warning("Invalid unit price " + unitPrice + " for "
                            + price.getShopType().getKey() + ":" + price.getItemType()
                            + ", clamped to " + MIN_UNIT_PRICE);
                    price.setUnitPrice(MIN_UNIT_PRICE);
                    try {
                        priceDAO.upsert(price);
                    } catch (SQLException e) {
                        plugin.getLogger().warning("Failed to persist corrected shop price: " + e.getMessage());
                    }
                }
                if (price.getShopType() == ShopType.SELL) {
                    sellPrices.put(price.getItemType(), price);
                } else {
                    buyPrices.put(price.getItemType(), price);
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load shop prices: " + e.getMessage());
        }

        plugin.getLogger().info("Loaded shop prices from database: " + buyPrices.size()
                + " buy items, " + sellPrices.size() + " sell items");
    }

    /**
     * 折扣配置优先读 config.yml 的 trade.system-shop.discounts，
     * 没有配置时兼容旧的 prices.yml discounts 节点。
     */
    private void loadDiscounts() {
        discounts.clear();

        ConfigurationSection section = plugin.getConfigManager().getConfig()
                .getConfigurationSection("trade.system-shop.discounts");
        if (section == null) {
            section = plugin.getConfigManager().getPrices().getConfigurationSection("discounts");
        }
        if (section == null) {
            return;
        }

        for (String key : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(key);
            if (item == null) continue;

            DiscountConfig discount = new DiscountConfig();
            discount.permission = emptyToNull(item.getString("permission", ""));
            discount.buyMultiplier = sanitizeMultiplier(item.getDouble("buy-multiplier", 1.0), 1.0);
            discount.sellMultiplier = sanitizeMultiplier(item.getDouble("sell-multiplier", 1.0), 1.0);
            if (discount.permission == null) {
                continue;
            }
            discounts.add(discount);
        }
    }

    /**
     * 从数据库流水恢复限购用量，避免重启后限购额度被刷新满。
     */
    private void restoreLimitUsage() {
        limitTracker.clear();
        LocalDateTime now = LocalDateTime.now();
        try {
            // 按每个物品自己的限购周期分别统计，不能用最长周期统一恢复，
            // 否则短周期物品会把过去更长时间的成交量错误算进当前周期。
            for (ShopPrice price : allPrices()) {
                if (!price.hasLimit()) {
                    continue;
                }
                int period = effectivePeriod(price);
                if (period <= 0) {
                    continue;
                }
                int used = tradeLogDAO.sumAmount(price.getShopType(), price.getItemType(),
                        now.minusSeconds(period));
                if (used > 0) {
                    LocalDateTime earliest = tradeLogDAO.earliestSince(price.getShopType(),
                            price.getItemType(), now.minusSeconds(period));
                    limitTracker.restore(price.getShopType(), price.getItemType(), used, period,
                            earliest == null ? now : earliest);
                }
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Failed to restore shop limit usage: " + e.getMessage());
        }
    }

    /**
     * 数据库为空时导入初始价格表（prices.yml）。
     */
    private void seedIfEmpty() {
        try {
            if (priceDAO.count() > 0) {
                return;
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to check shop price table: " + e.getMessage());
            return;
        }

        int imported = importFromYaml(false);
        if (imported > 0) {
            plugin.getLogger().info("Imported " + imported + " shop prices from prices.yml into the database.");
        }
    }

    // ==================== 导入 / 导出 ====================

    /**
     * 从 prices.yml 导入价格。
     *
     * <p>新格式只需要单价：</p>
     * <pre>
     * shops:
     *   buy:
     *     items:
     *       cobblestone:
     *         price: 0.02
     *         limit-amount: 0
     *         limit-period: 24h
     * </pre>
     *
     * <p>同时兼容旧格式（{@code amount} + {@code reward}/{@code cost}），
     * 会自动换算成单价，并兼容旧的「分类 → 物品」层级。</p>
     *
     * @param overwrite true 覆盖数据库中已有条目，false 只补充缺失条目
     * @return 导入的条目数
     */
    public int importFromYaml(boolean overwrite) {
        var pricesConfig = plugin.getConfigManager().getPrices();

        List<ShopPrice> buy = parseShop(pricesConfig.getConfigurationSection("shops.buy"), ShopType.BUY);
        List<ShopPrice> sell = parseShop(pricesConfig.getConfigurationSection("shops.sell"), ShopType.SELL);

        int imported = 0;
        for (ShopPrice price : buy) {
            if (storePrice(price, overwrite)) {
                imported++;
            }
        }
        for (ShopPrice price : sell) {
            if (storePrice(price, overwrite)) {
                imported++;
            }
        }

        loadFromDatabase();
        return imported;
    }

    private boolean storePrice(ShopPrice price, boolean overwrite) {
        try {
            if (overwrite) {
                priceDAO.upsert(price);
                return true;
            }
            if (priceDAO.find(price.getShopType(), price.getItemType()).isPresent()) {
                return false;
            }
            priceDAO.upsert(price);
            return true;
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to import shop price " + price.getItemType()
                    + ": " + e.getMessage());
            return false;
        }
    }

    private List<ShopPrice> parseShop(ConfigurationSection section, ShopType shopType) {
        List<ShopPrice> result = new ArrayList<>();
        if (section == null) {
            return result;
        }

        ConfigurationSection items = section.getConfigurationSection("items");
        if (items != null) {
            parseItems(items, shopType, result, null);
            return result;
        }

        // 兼容旧版「分类 → 物品」结构：自动拍平
        ConfigurationSection categories = section.getConfigurationSection("categories");
        if (categories != null) {
            plugin.getLogger().warning("prices.yml 的 shops." + shopType.getKey()
                    + " 仍使用旧的分类结构，已自动拍平为单层物品列表。");
            for (String catKey : categories.getKeys(false)) {
                ConfigurationSection cat = categories.getConfigurationSection(catKey);
                if (cat == null) continue;
                ConfigurationSection catItems = cat.getConfigurationSection("items");
                if (catItems == null) continue;
                parseItems(catItems, shopType, result, cat.getString("permission", null));
            }
        }
        return result;
    }

    private void parseItems(ConfigurationSection items, ShopType shopType, List<ShopPrice> result,
                             String fallbackPermission) {
        for (String itemKey : items.getKeys(false)) {
            ConfigurationSection section = items.getConfigurationSection(itemKey);
            if (section == null) continue;

            ShopPrice price = new ShopPrice();
            price.setShopType(shopType);
            price.setItemType(itemKey.toLowerCase(Locale.ROOT));

            Material material = ItemUtil.matchMaterial(section.getString("material", itemKey));
            if (material == null) {
                plugin.getLogger().warning("Unknown material for item " + itemKey + ", skipped.");
                continue;
            }
            price.setMaterial(material);

            Double unitPrice = readUnitPrice(section, shopType);
            if (unitPrice == null || !Double.isFinite(unitPrice) || unitPrice < MIN_UNIT_PRICE) {
                plugin.getLogger().warning("Item " + itemKey + " has no valid price, skipped.");
                continue;
            }
            price.setUnitPrice(unitPrice);

            price.setLimitAmount(Math.max(0, section.getInt("limit-amount", section.getInt("limit", 0))));
            price.setLimitSeconds(readPeriod(section));
            price.setPermission(emptyToNull(section.getString("permission", fallbackPermission)));
            price.setDisplayName(emptyToNull(section.getString("display-name", null)));

            result.add(price);
        }
    }

    /**
     * 读取单价：新格式用 price，旧格式用 reward / cost ÷ amount。
     */
    private Double readUnitPrice(ConfigurationSection section, ShopType shopType) {
        if (section.contains("price")) {
            double price = section.getDouble("price", Double.NaN);
            return Double.isFinite(price) ? price : null;
        }

        double total = shopType == ShopType.BUY
                ? section.getDouble("reward", Double.NaN)
                : section.getDouble("cost", Double.NaN);
        if (!Double.isFinite(total)) {
            return null;
        }

        int amount = Math.max(1, section.getInt("amount", 1));
        double unitPrice = total / amount;
        return Double.isFinite(unitPrice) ? unitPrice : null;
    }

    /**
     * 读取限购周期：支持 limit-period（30m/6h/2d/1w）或 limit-hours。
     */
    private int readPeriod(ConfigurationSection section) {
        String period = section.getString("limit-period", null);
        if (period != null && !period.isBlank()) {
            long seconds = TimeUtil.parsePeriod(period);
            if (seconds > 0) {
                return (int) Math.min(Integer.MAX_VALUE, seconds);
            }
        }
        int hours = section.getInt("limit-hours", 0);
        if (hours > 0) {
            return (int) Math.min(Integer.MAX_VALUE, hours * 3600L);
        }
        return 0;
    }

    // ==================== 查询 ====================

    /**
     * 获取玩家可见的收购物品（已按商店权限与物品权限过滤）。
     */
    public List<ShopPrice> getBuyItems(Player player) {
        return filter(buyPrices, buyPermission, player);
    }

    /**
     * 获取玩家可见的出售物品（已按商店权限与物品权限过滤）。
     */
    public List<ShopPrice> getSellItems(Player player) {
        return filter(sellPrices, sellPermission, player);
    }

    /**
     * 获取某个方向的完整价格列表（不按玩家过滤），供管理员查看。
     */
    public List<ShopPrice> getPrices(ShopType shopType) {
        return shopType == ShopType.SELL ? new ArrayList<>(sellPrices.values()) : new ArrayList<>(buyPrices.values());
    }

    /**
     * 按 key 查找价格。
     */
    public Optional<ShopPrice> find(ShopType shopType, String itemType) {
        Map<String, ShopPrice> map = shopType == ShopType.SELL ? sellPrices : buyPrices;
        return Optional.ofNullable(map.get(itemType.toLowerCase(Locale.ROOT)));
    }

    private List<ShopPrice> filter(Map<String, ShopPrice> source, String shopPermission, Player player) {
        List<ShopPrice> result = new ArrayList<>();
        if (shopPermission != null && !player.hasPermission(shopPermission)) {
            return result;
        }
        for (ShopPrice price : source.values()) {
            if (price.getPermission() == null || player.hasPermission(price.getPermission())) {
                result.add(price);
            }
        }
        return result;
    }

    /**
     * 计算玩家收购单价的实际值（应用折扣）。
     */
    public double getBuyPrice(Player player, ShopPrice price) {
        double result = price.getUnitPrice() * getBestBuyMultiplier(player);
        return Double.isFinite(result) && result >= 0 ? result : 0.0;
    }

    /**
     * 计算玩家出售单价的实际值（应用折扣）。
     */
    public double getSellPrice(Player player, ShopPrice price) {
        double result = price.getUnitPrice() * getBestSellMultiplier(player);
        return Double.isFinite(result) && result >= 0 ? result : 0.0;
    }

    /**
     * 获取玩家最佳的收购价倍率。
     */
    private double getBestBuyMultiplier(Player player) {
        double best = 1.0;
        for (DiscountConfig discount : discounts) {
            if (player.hasPermission(discount.permission)) {
                best = Math.max(best, discount.buyMultiplier);
            }
        }
        return best;
    }

    /**
     * 获取玩家最佳的出售价倍率。
     */
    private double getBestSellMultiplier(Player player) {
        double best = 1.0;
        for (DiscountConfig discount : discounts) {
            if (player.hasPermission(discount.permission)) {
                best = Math.min(best, discount.sellMultiplier);
            }
        }
        return best;
    }

    // ==================== 限购 ====================

    /**
     * 限购周期长度（秒）。未单独配置时使用 config.yml 的默认周期。
     */
    public int effectivePeriod(ShopPrice price) {
        if (price.getLimitSeconds() > 0) {
            return price.getLimitSeconds();
        }
        int hours = plugin.getConfigManager().getInt("trade.system-shop.default-limit-hours", 24);
        return (int) Math.min(Integer.MAX_VALUE, Math.max(1, hours) * 3600L);
    }

    /**
     * 某个物品在当前周期内还可以交易的数量（不限制时返回 {@link Integer#MAX_VALUE}）。
     */
    public int getRemaining(ShopType shopType, ShopPrice price) {
        if (!price.hasLimit()) {
            return Integer.MAX_VALUE;
        }
        return limitTracker.getRemaining(shopType, price.getItemType(),
                price.getLimitAmount(), effectivePeriod(price));
    }

    /**
     * 记录一笔成交，占用限购额度并写入流水。
     */
    public void recordTrade(ShopType shopType, java.util.UUID player, String itemType, int amount) {
        ShopPrice price = find(shopType, itemType).orElse(null);
        if (price == null || !price.hasLimit() || amount <= 0) {
            return;
        }
        int period = effectivePeriod(price);
        limitTracker.record(shopType, itemType, amount, period);
        // 流水写入异步执行，避免在主线程交易时同步做数据库 IO
        final UUID playerId = player;
        final ShopType finalShopType = shopType;
        final String finalItemType = itemType;
        final int finalAmount = amount;
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                tradeLogDAO.insert(playerId, finalShopType, finalItemType, finalAmount, LocalDateTime.now());
            } catch (SQLException e) {
                plugin.getLogger().warning("Failed to record shop trade log: " + e.getMessage());
            }
        });
    }

    /**
     * 清理过期的限购流水。
     */
    public void purgeOldLogs() {
        try {
            long longest = 0;
            for (ShopPrice price : allPrices()) {
                if (price.hasLimit()) {
                    longest = Math.max(longest, effectivePeriod(price));
                }
            }
            if (longest <= 0) {
                return;
            }
            tradeLogDAO.deleteBefore(LocalDateTime.now().minusSeconds(longest));
        } catch (SQLException e) {
            plugin.getLogger().warning("Failed to purge shop trade logs: " + e.getMessage());
        }
    }

    private List<ShopPrice> allPrices() {
        List<ShopPrice> all = new ArrayList<>(buyPrices.size() + sellPrices.size());
        all.addAll(buyPrices.values());
        all.addAll(sellPrices.values());
        return all;
    }

    // ==================== 管理操作 ====================

    /**
     * 新增或修改某个物品的价格与限购。
     *
     * @param limitAmount   周期内全服上限数量，0 表示不限制；{@code null} 表示保持原值
     * @param periodSeconds 限购周期（秒）；{@code null} 或 0 表示保持原值
     * @return 保存后的价格对象，失败返回 null
     */
    public ShopPrice savePrice(ShopType shopType, Material material, double unitPrice,
                               Integer limitAmount, Long periodSeconds) {
        if (material == null || !Double.isFinite(unitPrice) || unitPrice < MIN_UNIT_PRICE) {
            return null;
        }
        String itemType = material.getKey().getKey().toLowerCase(Locale.ROOT);

        ShopPrice price = find(shopType, itemType).orElseGet(() -> {
            ShopPrice created = new ShopPrice();
            created.setShopType(shopType);
            created.setItemType(itemType);
            created.setMaterial(material);
            return created;
        });

        price.setMaterial(material);
        price.setUnitPrice(unitPrice);
        if (limitAmount != null) {
            price.setLimitAmount(Math.max(0, limitAmount));
        }
        if (periodSeconds != null && periodSeconds > 0) {
            price.setLimitSeconds((int) Math.min(Integer.MAX_VALUE, periodSeconds));
        }

        try {
            priceDAO.upsert(price);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to save shop price: " + e.getMessage());
            return null;
        }

        if (shopType == ShopType.SELL) {
            sellPrices.put(itemType, price);
        } else {
            buyPrices.put(itemType, price);
        }
        return price;
    }

    /**
     * 修改某个物品的限购设置（单价不变）。
     *
     * @param limitAmount   周期内全服上限数量，0 表示不限制
     * @param periodSeconds 限购周期（秒），0 表示沿用默认周期
     */
    public ShopPrice saveLimit(ShopType shopType, String itemType, int limitAmount, long periodSeconds) {
        ShopPrice price = find(shopType, itemType).orElse(null);
        if (price == null) {
            return null;
        }

        price.setLimitAmount(Math.max(0, limitAmount));
        if (periodSeconds > 0) {
            price.setLimitSeconds((int) Math.min(Integer.MAX_VALUE, periodSeconds));
        }

        try {
            priceDAO.upsert(price);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to save shop limit: " + e.getMessage());
            return null;
        }
        return price;
    }

    /**
     * 修改某个物品的访问权限（null 或空表示所有人可用）。
     */
    public ShopPrice savePermission(ShopType shopType, String itemType, String permission) {
        ShopPrice price = find(shopType, itemType).orElse(null);
        if (price == null) {
            return null;
        }
        price.setPermission(emptyToNull(permission));

        try {
            priceDAO.upsert(price);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to save shop permission: " + e.getMessage());
            return null;
        }
        return price;
    }

    /**
     * 从商店中移除某个物品。
     */
    public boolean removePrice(ShopType shopType, String itemType) {
        try {
            boolean removed = priceDAO.delete(shopType, itemType);
            if (removed) {
                if (shopType == ShopType.SELL) {
                    sellPrices.remove(itemType);
                } else {
                    buyPrices.remove(itemType);
                }
            }
            return removed;
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to remove shop price: " + e.getMessage());
            return false;
        }
    }

    private static String emptyToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static double sanitizeMultiplier(double value, double defaultValue) {
        return Double.isFinite(value) && value > 0 ? value : defaultValue;
    }

    // ==================== 数据类 ====================

    /**
     * 折扣配置。
     */
    public static class DiscountConfig {
        public String permission = "";
        public double buyMultiplier = 1.0;
        public double sellMultiplier = 1.0;
    }
}
