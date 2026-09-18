package net.sakurain.mc.easyeconomy.listener;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.sql.SQLException;

public class PlayerJoinListener implements Listener {

    private final EasyEconomy plugin;

    public PlayerJoinListener(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        // 加载玩家余额到缓存
        plugin.getBalanceManager().loadPlayer(event.getPlayer().getUniqueId());

        // 检查信箱
        if (!plugin.getConfigManager().getBoolean("features.mailbox", true)) {
            return;
        }

        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                int count = plugin.getDatabaseManager().getMailboxDAO()
                        .countByPlayer(event.getPlayer().getUniqueId());
                if (count > 0) {
                    plugin.getServer().getGlobalRegionScheduler().run(plugin, gt ->
                            plugin.getMessageManager().send(event.getPlayer(), "mailbox-notify"));
                }
            } catch (SQLException e) {
                plugin.getLogger().warning("Failed to check mailbox on join: " + e.getMessage());
            }
        });
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        // 标记玩家余额为脏数据，等待批量写入
        // 保留在缓存中（不移除），以便快速重新加入
        plugin.getBalanceManager().unloadPlayer(event.getPlayer().getUniqueId(), false);
    }
}
