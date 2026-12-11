package net.sakurain.mc.easyeconomy.listener;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * 聊天输入监听器。
 *
 * <p>玩家正在等待输入时（见 {@link net.sakurain.mc.easyeconomy.util.ChatPromptManager}），
 * 聊天内容会被吃掉并转交给界面处理，不会被发到公屏。</p>
 *
 * <p>玩家离线时自动清理未完成的输入请求，避免残留。</p>
 */
public class ChatInputListener implements Listener {

    private final EasyEconomy plugin;

    public ChatInputListener(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (!plugin.getChatPromptManager().hasPending(player)) {
            return;
        }

        String message = event.getMessage();
        event.setCancelled(true);
        plugin.getChatPromptManager().handleAsync(player, message);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getChatPromptManager().cancel(event.getPlayer());
    }
}
