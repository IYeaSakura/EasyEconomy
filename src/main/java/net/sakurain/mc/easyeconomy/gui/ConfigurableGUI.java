package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.util.ItemUtil;
import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 可配置 GUI 基类。
 * gui.yml 只负责布局（槽位、材质、动作），界面文案来自语言文件：
 * gui.&lt;菜单&gt;.items.&lt;条目&gt;.name / .lore。
 */
public abstract class ConfigurableGUI implements GuiHandler {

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

    /** 边框物品，条目被移除时用它回填，避免留下空洞 */
    protected ItemStack borderItem;

    public ConfigurableGUI(Player player, String guiId) {
        this.plugin = EasyEconomy.getInstance();
        this.player = player;
        this.guiId = guiId;

        var guiConfig = plugin.getConfigManager().getGui();
        this.rows = guiConfig.getInt(guiId + ".rows", 6);
        this.title = resolveTitle(guiId);
        this.inventory = Bukkit.createInventory(this, rows * 9, title);
    }

    private Component resolveTitle(String id) {
        String fromLang = plugin.getMessageManager().guiRaw(id + ".title");
        if (fromLang != null) {
            return StringUtil.toComponent(fromLang);
        }
        String fromGuiYml = plugin.getConfigManager().getGui().getString(id + ".title");
        return StringUtil.toComponent(fromGuiYml != null ? fromGuiYml : id);
    }

    /**
     * 加载 GUI 布局。被关闭的功能模块对应的条目会被跳过，避免玩家点进去才发现不可用。
     */
    protected void loadLayout() {
        slotActions.clear();
        slotData.clear();

        var guiConfig = plugin.getConfigManager().getGui();
        ConfigurationSection items = guiConfig.getConfigurationSection(guiId + ".items");
        if (items != null) {
            for (String key : items.getKeys(false)) {
                ConfigurationSection itemSection = items.getConfigurationSection(key);
                if (itemSection == null) continue;

                int slot = itemSection.getInt("slot", -1);
                if (slot < 0 || slot >= rows * 9) continue;

                String action = itemSection.getString("action", "none");
                if (!plugin.getFeatures().isActionAllowed(action)) {
                    continue;
                }
                slotActions.put(slot, action);

                ItemStack item = buildItem(itemSection, guiId + ".items." + key, key);
                inventory.setItem(slot, item);
            }
        }

        ConfigurationSection border = guiConfig.getConfigurationSection(guiId + ".border");
        if (border != null) {
            fillBorder(buildItem(border, guiId + ".border", null));
        }
    }

    /**
     * 根据配置节构建物品，文案优先取语言文件。
     */
    protected ItemStack buildItem(ConfigurationSection section, String langPath, String fallbackName) {
        String materialName = section.getString("material", "STONE");
        Material material = ItemUtil.matchMaterial(materialName);
        if (material == null) material = Material.STONE;

        int amount = Math.max(1, Math.min(section.getInt("amount", 1), material.getMaxStackSize()));
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            String name = plugin.getMessageManager().guiRaw(langPath + ".name");
            if (name == null) {
                name = section.getString("name", fallbackName);
            }
            if (name != null && !name.isEmpty()) {
                meta.displayName(StringUtil.toComponent(name));
            }

            List<Component> lore = plugin.getMessageManager().guiList(langPath + ".lore");
            if (lore.isEmpty()) {
                lore = section.getStringList("lore").stream().map(StringUtil::toComponent).toList();
            }
            if (!lore.isEmpty()) {
                meta.lore(lore);
            }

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
        this.borderItem = borderItem;
        for (int i = 0; i < rows * 9; i++) {
            if (i < 9 || i >= (rows - 1) * 9 || i % 9 == 0 || i % 9 == 8) {
                if (inventory.getItem(i) == null) {
                    inventory.setItem(i, borderItem);
                }
            }
        }
    }

    /**
     * 移除某个槽位的条目，若该槽位属于边框则回填边框物品。
     */
    protected void clearSlot(int slot) {
        inventory.setItem(slot, null);
        slotActions.remove(slot);
        slotData.remove(slot);
        if (borderItem != null && isBorderSlot(slot)) {
            inventory.setItem(slot, borderItem);
        }
    }

    private boolean isBorderSlot(int slot) {
        if (slot < 0 || slot >= rows * 9) return false;
        return slot < 9 || slot >= (rows - 1) * 9 || slot % 9 == 0 || slot % 9 == 8;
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
     * 默认取消点击，子类按需处理动作。
     */
    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
    }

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
