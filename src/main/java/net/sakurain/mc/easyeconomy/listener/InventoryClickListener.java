package net.sakurain.mc.easyeconomy.listener;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.gui.GuiHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * 统一处理本插件所有界面的点击。
 * 只要顶层背包的 holder 是 {@link GuiHandler}，就默认取消点击并派发，
 * 避免出现“继承了别的基类就完全不受控”的物品提取漏洞。
 */
public class InventoryClickListener implements Listener {

    private final EasyEconomy plugin;

    public InventoryClickListener(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (!(holder instanceof GuiHandler gui)) {
            return;
        }

        // 先锁死，再由具体界面显式放开需要交互的槽位
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        Inventory clicked = event.getClickedInventory();
        if (clicked == null) {
            return;
        }

        if (clicked.equals(event.getInventory())) {
            plugin.getGuiManager().track(player, gui);
            try {
                gui.onClick(event);
            } catch (Exception e) {
                plugin.getLogger().warning("GUI click handler error in " + gui.getClass().getSimpleName()
                        + " at slot " + event.getSlot() + ": " + e.getMessage());
                e.printStackTrace();
            }
            return;
        }

        // 点击玩家自己的背包：交易界面允许普通操作，其余界面一律锁死，并禁用 shift 直接塞进界面
        if (gui.allowsPlayerInventoryInteraction() && !event.getClick().isShiftClick()
                && !event.getClick().isKeyboardClick()) {
            event.setCancelled(false);
        }
    }
}
