package net.sakurain.mc.easyeconomy.gui;

import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.InventoryHolder;

/**
 * 所有本插件界面的统一事件入口。
 * 监听器只认这个接口，避免出现“某个界面继承了别的基类就不处理点击”的漏洞。
 */
public interface GuiHandler extends InventoryHolder {

    /**
     * 处理界面点击。默认点击已被取消，需要允许交互的槽位自行调用 event.setCancelled(false)。
     */
    void onClick(InventoryClickEvent event);

    /**
     * 界面关闭时的收尾（例如交易取消、物品归还）。
     */
    default void onClose(InventoryCloseEvent event) {
    }

    /**
     * 是否允许玩家操作自己的背包区域。商店类界面返回 false（全部锁死），交易界面返回 true。
     */
    default boolean allowsPlayerInventoryInteraction() {
        return false;
    }
}
