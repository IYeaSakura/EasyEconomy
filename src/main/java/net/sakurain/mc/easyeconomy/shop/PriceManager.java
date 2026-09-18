package net.sakurain.mc.easyeconomy.shop;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 价格管理器。
 * 负责加载 prices.yml，计算折扣后的实际价格。
 */
public class PriceManager {

    private final EasyEconomy plugin;

    // 收购价格表: categoryId → CategoryConfig
    private final Map<String, CategoryConfig> buyCategories = new LinkedHashMap<>();
    // 出售价格表: categoryId → CategoryConfig
    private final Map<String, CategoryConfig> sellCategories = new LinkedHashMap<>();

    // 折扣配置
    private final List<DiscountConfig> discounts = new ArrayList<>();

    public PriceManager(EasyEconomy plugin) {
        this.plugin = plugin;
        loadPrices();
    }

    /**
     * 重新加载价格配置。
     */
    public void reload() {
        buyCategories.clear();
        sellCategories.clear();
        discounts.clear();
        loadPrices();
    }

    private void loadPrices() {
        var pricesConfig = plugin.getConfigManager().getPrices();

        // 加载收购分类
        ConfigurationSection buySection = pricesConfig.getConfigurationSection("shops.buy.categories");
        if (buySection != null) {
            for (String catKey : buySection.getKeys(false)) {
                CategoryConfig cat = loadCategory(buySection.getConfigurationSection(catKey));
                if (cat != null) {
                    buyCategories.put(catKey, cat);
                }
            }
        }

        // 加载出售分类
        ConfigurationSection sellSection = pricesConfig.getConfigurationSection("shops.sell.categories");
        if (sellSection != null) {
            for (String catKey : sellSection.getKeys(false)) {
                CategoryConfig cat = loadCategory(sellSection.getConfigurationSection(catKey));
                if (cat != null) {
                    sellCategories.put(catKey, cat);
                }
            }
        }

        // 加载折扣配置
        ConfigurationSection discountsSection = pricesConfig.getConfigurationSection("discounts");
        if (discountsSection != null) {
            for (String key : discountsSection.getKeys(false)) {
                ConfigurationSection section = discountsSection.getConfigurationSection(key);
                if (section == null) continue;

                DiscountConfig discount = new DiscountConfig();
                discount.permission = section.getString("permission", "");
                discount.buyMultiplier = section.getDouble("buy-multiplier", 1.0);
                discount.sellMultiplier = section.getDouble("sell-multiplier", 1.0);
                discounts.add(discount);
            }
        }

        plugin.getLogger().info("Loaded prices: " + buyCategories.size() + " buy categories, "
                + sellCategories.size() + " sell categories, " + discounts.size() + " discount groups");
    }

    private CategoryConfig loadCategory(ConfigurationSection section) {
        if (section == null) return null;

        CategoryConfig cat = new CategoryConfig();
        cat.displayName = section.getString("display-name", "未命名分类");
        String iconName = section.getString("icon", "CHEST");
        cat.icon = Material.matchMaterial(iconName);
        if (cat.icon == null) cat.icon = Material.CHEST;
        cat.permission = section.getString("permission", null);

        // 加载物品
        ConfigurationSection items = section.getConfigurationSection("items");
        if (items != null) {
            for (String itemKey : items.getKeys(false)) {
                ConfigurationSection itemSection = items.getConfigurationSection(itemKey);
                if (itemSection == null) continue;

                ItemPrice item = new ItemPrice();
                item.id = itemKey;
                String matName = itemSection.getString("material", itemKey.toUpperCase());
                item.material = Material.matchMaterial(matName);
                if (item.material == null) {
                    plugin.getLogger().warning("Unknown material: " + matName + " for item " + itemKey);
                    continue;
                }
                item.amount = itemSection.getInt("amount", 1);
                item.reward = itemSection.getDouble("reward", 0);
                item.cost = itemSection.getDouble("cost", 0);

                cat.items.add(item);
            }
        }

        return cat;
    }

    // ==================== 查询方法 ====================

    /**
     * 获取所有收购分类（考虑权限）。
     */
    public List<CategoryConfig> getBuyCategories(Player player) {
        List<CategoryConfig> result = new ArrayList<>();
        for (CategoryConfig cat : buyCategories.values()) {
            if (cat.permission == null || player.hasPermission(cat.permission)) {
                result.add(cat);
            }
        }
        return result;
    }

    /**
     * 获取所有出售分类（考虑权限）。
     */
    public List<CategoryConfig> getSellCategories(Player player) {
        List<CategoryConfig> result = new ArrayList<>();
        for (CategoryConfig cat : sellCategories.values()) {
            if (cat.permission == null || player.hasPermission(cat.permission)) {
                result.add(cat);
            }
        }
        return result;
    }

    /**
     * 获取指定分类下的所有收购物品。
     */
    public List<ItemPrice> getBuyItems(Player player, String categoryId) {
        CategoryConfig cat = buyCategories.get(categoryId);
        if (cat == null) return new ArrayList<>();
        if (cat.permission != null && !player.hasPermission(cat.permission)) {
            return new ArrayList<>();
        }
        return cat.items;
    }

    /**
     * 获取指定分类下的所有出售物品。
     */
    public List<ItemPrice> getSellItems(Player player, String categoryId) {
        CategoryConfig cat = sellCategories.get(categoryId);
        if (cat == null) return new ArrayList<>();
        if (cat.permission != null && !player.hasPermission(cat.permission)) {
            return new ArrayList<>();
        }
        return cat.items;
    }

    /**
     * 计算玩家收购价格的实际值（应用折扣）。
     */
    public double getBuyPrice(Player player, ItemPrice item) {
        double multiplier = getBestBuyMultiplier(player);
        return item.reward * multiplier;
    }

    /**
     * 计算玩家出售价格的实际值（应用折扣）。
     */
    public double getSellPrice(Player player, ItemPrice item) {
        double multiplier = getBestSellMultiplier(player);
        return item.cost * multiplier;
    }

    /**
     * 获取玩家最佳的收购价格倍率。
     */
    private double getBestBuyMultiplier(Player player) {
        double best = 1.0;
        for (DiscountConfig discount : discounts) {
            if (!discount.permission.isEmpty() && player.hasPermission(discount.permission)) {
                best = Math.max(best, discount.buyMultiplier);
            }
        }
        return best;
    }

    /**
     * 获取玩家最佳的出售价格倍率。
     */
    private double getBestSellMultiplier(Player player) {
        double best = 1.0;
        for (DiscountConfig discount : discounts) {
            if (!discount.permission.isEmpty() && player.hasPermission(discount.permission)) {
                best = Math.min(best, discount.sellMultiplier);
            }
        }
        return best;
    }

    /**
     * 获取所有收购分类 ID。
     */
    public java.util.Set<String> getBuyCategoryIds() {
        return buyCategories.keySet();
    }

    /**
     * 获取所有出售分类 ID。
     */
    public java.util.Set<String> getSellCategoryIds() {
        return sellCategories.keySet();
    }

    /**
     * 根据 ID 获取收购分类。
     */
    public CategoryConfig getBuyCategory(String id) {
        return buyCategories.get(id);
    }

    /**
     * 根据 ID 获取出售分类。
     */
    public CategoryConfig getSellCategory(String id) {
        return sellCategories.get(id);
    }

    // ==================== 数据类 ====================

    /**
     * 分类配置。
     */
    public static class CategoryConfig {
        public String displayName = "";
        public Material icon = Material.CHEST;
        public String permission = null;
        public List<ItemPrice> items = new ArrayList<>();
    }

    /**
     * 物品价格配置。
     */
    public static class ItemPrice {
        public String id = "";
        public Material material = Material.STONE;
        public int amount = 1;
        public double reward = 0;  // 收购价（玩家卖给系统）
        public double cost = 0;    // 出售价（玩家从系统买）
    }

    /**
     * 折扣配置。
     */
    public static class DiscountConfig {
        public String permission = "";
        public double buyMultiplier = 1.0;
        public double sellMultiplier = 1.0;
    }
}
