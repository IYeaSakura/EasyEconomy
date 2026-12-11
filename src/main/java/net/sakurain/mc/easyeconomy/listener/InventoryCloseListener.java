package net.sakurain.mc.easyeconomy.listener;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.gui.GuiHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.InventoryHolder;

/**
 * 把界面关闭事件派发给具体界面（交易界面需要靠它取消会话并归还物品）。
 */
public class InventoryCloseListener implements Listener {

    private final EasyEconomy plugin;

    public InventoryCloseListener(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof GuiHandler gui)) {
            return;
        }

        if (event.getPlayer() instanceof Player player) {
            plugin.getGuiManager().removeOpenGui(player);
        }

        try {
            gui.onClose(event);
        } catch (Exception e) {
            plugin.getLogger().warning("GUI close handler error in " + gui.getClass().getSimpleName()
                    + ": " + e.getMessage());
        }
    }
}
