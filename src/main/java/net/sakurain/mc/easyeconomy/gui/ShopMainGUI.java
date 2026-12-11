package net.sakurain.mc.easyeconomy.gui;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * 商店主菜单。使用可配置布局，被关闭的模块对应条目不会显示。
 */
public class ShopMainGUI extends ConfigurableGUI {

    public ShopMainGUI(Player player) {
        super(player, "main-menu");
        loadLayout();
        updateBalanceDisplay();
    }

    private void updateBalanceDisplay() {
        ItemStack item = inventory.getItem(13);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }

        double balance = plugin.getEconomy().getBalance(player.getUniqueId());
        List<Component> lore = plugin.getMessageManager().guiList("gui.main-menu.items.balance-display.lore",
                "balance", plugin.getEconomy().format(balance));
        if (!lore.isEmpty()) {
            meta.lore(lore);
            item.setItemMeta(meta);
        }
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getSlot();
        String action = getAction(slot);
        if (action == null) return;

        switch (action) {
            case "open:buy" -> new ShopBuyGUI(player).open();
            case "open:sell" -> new ShopSellGUI(player).open();
            case "open:market" -> new ShopPlayerGUI(player, 0).open();
            case "open:mailbox" -> new ShopMailboxGUI(player, 0).open();
            case "open:my-listings" -> new ShopMyListingsGUI(player).open();
            case "open:history" -> new ShopHistoryGUI(player).open();
            case "close" -> player.closeInventory();
            default -> {
                // 装饰槽位
            }
        }
    }
}
