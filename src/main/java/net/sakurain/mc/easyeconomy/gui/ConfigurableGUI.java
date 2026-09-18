package net.sakurain.mc.easyeconomy.gui;

import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 可配置 GUI 基类。
 * 从 gui.yml 加载布局，支持 slot 绑定、动作触发、动态内容区域。
 */
public abstract class ConfigurableGUI implements InventoryHolder {

    protected final EasyEconomy plugin;
    protected final Player player;
    protected Inventory inventory;
    protected final String guiId;
    protected final int rows;
    protected final Component title;

    /** slot → action ID */
    protected final Map<Integer, String> slotActions = new HashMap<>();

    /** slot → 附加数据（如物品ID、页码等） */
    protected final Map<Integer, Object> slotData = new HashMap<>();

    public ConfigurableGUI(Player player, String guiId) {
        this.plugin = EasyEconomy.getInstance();
        this.player = player;
        this.guiId = guiId;

        // 从 gui.yml 读取行数和标题
        var guiConfig = plugin.getConfigManager().getGui();
        this.rows = guiConfig.getInt(guiId + ".rows", 6);
        String titleRaw = guiConfig.getString(guiId + ".title", guiId);
        this.title = StringUtil.toComponent(titleRaw);

        this.inventory = Bukkit.createInventory(this, rows * 9, title);
    }

    /**
     * 加载 GUI 布局。
     * 读取 gui.yml 中该 GUI 的所有 slot 配置。
     */
    protected void loadLayout() {
        slotActions.clear();
        slotData.clear();

        var guiConfig = plugin.getConfigManager().getGui();
        ConfigurationSection items = guiConfig.getConfigurationSection(guiId + ".items");
        if (items == null) return;

        for (String key : items.getKeys(false)) {
            ConfigurationSection itemSection = items.getConfigurationSection(key);
            if (itemSection == null) continue;

            int slot = itemSection.getInt("slot", -1);
            if (slot < 0 || slot >= rows * 9) continue;

            String action = itemSection.getString("action", "none");
            slotActions.put(slot, action);

            // 构建物品
            ItemStack item = buildItem(itemSection);
            inventory.setItem(slot, item);
        }

        // 填充边框
        ConfigurationSection border = guiConfig.getConfigurationSection(guiId + ".border");
        if (border != null) {
            fillBorder(buildItem(border));
        }
    }

    /**
     * 根据配置节构建物品。
     */
    protected ItemStack buildItem(ConfigurationSection section) {
        String materialName = section.getString("material", "STONE");
        Material material = Material.matchMaterial(materialName);
        if (material == null) material = Material.STONE;

        int amount = section.getInt("amount", 1);
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            // 名称
            String name = section.getString("name");
            if (name != null && !name.isEmpty()) {
                meta.displayName(StringUtil.toComponent(name));
            }

            // Lore
            List<String> lore = section.getStringList("lore");
            if (!lore.isEmpty()) {
                meta.lore(lore.stream().map(StringUtil::toComponent).toList());
            }

            // Custom Model Data
            int cmd = section.getInt("custom-model-data", 0);
            if (cmd > 0) {
                meta.setCustomModelData(cmd);
            }

            item.setItemMeta(meta);
        }

        return item;
    }

    /**
     * 填充边框。
     */
    protected void fillBorder(ItemStack borderItem) {
        for (int i = 0; i < rows * 9; i++) {
            if (i < 9 || i >= (rows - 1) * 9 || i % 9 == 0 || i % 9 == 8) {
                if (inventory.getItem(i) == null) {
                    inventory.setItem(i, borderItem);
                }
            }
        }
    }

    /**
     * 设置物品到指定 slot，并绑定动作。
     */
    protected void setItem(int slot, ItemStack item, String action, Object data) {
        inventory.setItem(slot, item);
        slotActions.put(slot, action);
        if (data != null) {
            slotData.put(slot, data);
        }
    }

    /**
     * 打开 GUI。
     */
    public void open() {
        player.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public Player getPlayer() {
        return player;
    }

    /**
     * 处理点击事件。
     */
    public abstract void onClick(InventoryClickEvent event);

    /**
     * 获取指定 slot 的动作。
     */
    protected String getAction(int slot) {
        return slotActions.get(slot);
    }

    /**
     * 获取指定 slot 的附加数据。
     */
    protected Object getData(int slot) {
        return slotData.get(slot);
    }
}
