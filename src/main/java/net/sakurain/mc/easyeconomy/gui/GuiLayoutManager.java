package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GUI 布局管理器。
 * 负责加载和提供 gui.yml 中的布局配置。
 */
public class GuiLayoutManager {

    private final EasyEconomy plugin;

    public GuiLayoutManager(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    /**
     * 获取 GUI 的行数。
     */
    public int getRows(String guiId) {
        return plugin.getConfigManager().getGui().getInt(guiId + ".rows", 6);
    }

    /**
     * 获取 GUI 的标题。
     */
    public String getTitle(String guiId) {
        return plugin.getConfigManager().getGui().getString(guiId + ".title", guiId);
    }

    /**
     * 获取 GUI 的物品配置列表。
     */
    public List<GuiItemConfig> getItems(String guiId) {
        List<GuiItemConfig> items = new ArrayList<>();
        ConfigurationSection section = plugin.getConfigManager().getGui()
                .getConfigurationSection(guiId + ".items");
        if (section == null) return items;

        for (String key : section.getKeys(false)) {
            ConfigurationSection itemSection = section.getConfigurationSection(key);
            if (itemSection == null) continue;

            GuiItemConfig config = new GuiItemConfig();
            config.id = key;
            config.slot = itemSection.getInt("slot", -1);
            config.material = Material.matchMaterial(itemSection.getString("material", "STONE"));
            config.amount = itemSection.getInt("amount", 1);
            config.name = itemSection.getString("name", "");
            config.lore = itemSection.getStringList("lore");
            config.action = itemSection.getString("action", "none");
            config.customModelData = itemSection.getInt("custom-model-data", 0);

            items.add(config);
        }
        return items;
    }

    /**
     * 获取动态内容区域的配置。
     */
    public DynamicRegionConfig getDynamicRegion(String guiId) {
        ConfigurationSection section = plugin.getConfigManager().getGui()
                .getConfigurationSection(guiId + ".dynamic-region");
        if (section == null) return null;

        DynamicRegionConfig config = new DynamicRegionConfig();
        config.startSlot = section.getInt("start-slot", 10);
        config.endSlot = section.getInt("end-slot", 44);

        ConfigurationSection template = section.getConfigurationSection("item-template");
        if (template != null) {
            config.templateName = template.getString("name", "%item%");
            config.templateLore = template.getStringList("lore");
        }

        return config;
    }

    /**
     * 获取边框配置。
     */
    public GuiItemConfig getBorderConfig(String guiId) {
        ConfigurationSection section = plugin.getConfigManager().getGui()
                .getConfigurationSection(guiId + ".border");
        if (section == null) return null;

        GuiItemConfig config = new GuiItemConfig();
        config.material = Material.matchMaterial(section.getString("material", "GRAY_STAINED_GLASS_PANE"));
        config.name = section.getString("name", " ");
        return config;
    }

    /**
     * 计算动态区域内的所有 slot。
     */
    public List<Integer> getDynamicSlots(DynamicRegionConfig region) {
        List<Integer> slots = new ArrayList<>();
        if (region == null) return slots;

        int rows = 6; // 默认 6 行
        for (int i = region.startSlot; i <= region.endSlot && i < rows * 9; i++) {
            // 跳过边框位置
            if (i < 9 || i >= (rows - 1) * 9 || i % 9 == 0 || i % 9 == 8) {
                continue;
            }
            slots.add(i);
        }
        return slots;
    }

    /**
     * GUI 物品配置。
     */
    public static class GuiItemConfig {
        public String id;
        public int slot;
        public Material material;
        public int amount = 1;
        public String name = "";
        public List<String> lore = new ArrayList<>();
        public String action = "none";
        public int customModelData = 0;
    }

    /**
     * 动态区域配置。
     */
    public static class DynamicRegionConfig {
        public int startSlot = 10;
        public int endSlot = 44;
        public String templateName = "%item%";
        public List<String> templateLore = new ArrayList<>();
    }
}
