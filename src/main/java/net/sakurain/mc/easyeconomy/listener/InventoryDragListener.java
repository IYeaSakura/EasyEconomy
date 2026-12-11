package net.sakurain.mc.easyeconomy.listener;

import net.sakurain.mc.easyeconomy.gui.GuiHandler;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

/**
 * 阻止在本插件界面内拖拽物品。
 * 交易界面也一并禁止拖拽，改用逐格点选，避免物品落到边框槽位里。
 */
public class InventoryDragListener implements Listener {

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof GuiHandler) {
            event.setCancelled(true);
        }
    }
}
