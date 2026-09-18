package net.sakurain.mc.easyeconomy.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/**
 * 商店主菜单 GUI。
 * 使用可配置布局。
 */
public class ShopMainGUI extends ConfigurableGUI {

    public ShopMainGUI(Player player) {
        super(player, "main-menu");
        loadLayout();
        updateBalanceDisplay();
    }

    /**
     * 更新余额显示。
     */
    private void updateBalanceDisplay() {
        // 找到余额显示 slot 并更新 lore
        String action = getAction(13); // balance-display slot
        if ("none".equals(action)) {
            double balance = plugin.getBalanceManager().getBalance(player.getUniqueId());
            var item = inventory.getItem(13);
            if (item != null) {
                var meta = item.getItemMeta();
                if (meta != null) {
                    java.util.List<net.kyori.adventure.text.Component> lore = new java.util.ArrayList<>();
                    lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent(
                            "<gray>当前余额: <yellow>" + plugin.getBalanceManager().getCurrency().format(balance)));
                    meta.lore(lore);
                    item.setItemMeta(meta);
                }
            }
        }
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        String action = getAction(slot);
        if (action == null) return;

        switch (action) {
            case "open:buy" -> new ShopBuyGUI(player).open();
            case "open:sell" -> new ShopSellGUI(player).open();
            case "open:market" -> new ShopPlayerGUI(player, 0).open();
            case "open:mailbox" -> new ShopMailboxGUI(player, 0).open();
            case "open:my-listings" -> new ShopMyListingsGUI(player).open();
            case "close" -> player.closeInventory();
        }
    }
}
