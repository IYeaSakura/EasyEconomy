package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.util.ItemUtil;
import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class GUIManager {

    private final EasyEconomy plugin;

    private final Map<UUID, GuiHandler> openGuis = new ConcurrentHashMap<>();

    public GUIManager(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    public void track(Player player, GuiHandler gui) {
        openGuis.put(player.getUniqueId(), gui);
    }

    public void removeOpenGui(Player player) {
        openGuis.remove(player.getUniqueId());
    }

    public GuiHandler getOpenGui(Player player) {
        return openGuis.get(player.getUniqueId());
    }

    public int getGuiRows() {
        return plugin.getConfigManager().getInt("gui.default-rows", 6);
    }

    public Material getBorderMaterial() {
        String matName = plugin.getConfigManager().getString("gui.border-item", "GRAY_STAINED_GLASS_PANE");
        Material material = ItemUtil.matchMaterial(matName);
        return material != null ? material : Material.GRAY_STAINED_GLASS_PANE;
    }

    /**
     * 按 gui.yml 的路径构建按钮，文案优先取语言文件 gui.&lt;path&gt;。
     *
     * @param path 例如 "mailbox-menu.items.back"
     */
    public ItemStack getGuiItem(String path, String... placeholders) {
        var gui = plugin.getConfigManager().getGui();
        String materialName = gui.getString(path + ".material", "STONE");
        Material material = ItemUtil.matchMaterial(materialName);
        if (material == null) material = Material.STONE;

        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String name = plugin.getMessageManager().guiRaw(path + ".name", placeholders);
            if (name == null) {
                name = gui.getString(path + ".name", "");
            }
            meta.displayName(StringUtil.toComponent(name));

            List<Component> lore = plugin.getMessageManager().guiList(path + ".lore", placeholders);
            if (lore.isEmpty()) {
                List<String> rawLore = gui.getStringList(path + ".lore");
                if (!rawLore.isEmpty()) {
                    lore = new ArrayList<>(rawLore.size());
                    for (String line : rawLore) {
                        lore.add(StringUtil.toComponent(line));
                    }
                }
            }
            if (!lore.isEmpty()) {
                meta.lore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public int getGuiSlot(String path) {
        return plugin.getConfigManager().getGui().getInt(path + ".slot", -1);
    }
}
