package net.sakurain.mc.easyeconomy.listener;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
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
        // 记录玩家名：外部经济插件（Vault）模式下用于余额排行榜的余额快照
        plugin.getEconomy().rememberName(event.getPlayer().getUniqueId(), event.getPlayer().getName());

        // 内置货币需要加载余额缓存；Vault 模式下为空操作
        plugin.getEconomy().loadPlayer(event.getPlayer().getUniqueId());

        // 外部经济插件模式下同步一次余额快照，让排行榜能列出该玩家
        if (!plugin.getEconomy().isInternal()) {
            plugin.getEconomy().syncSnapshot(event.getPlayer().getUniqueId());
        }

        if (!plugin.getFeatures().isEnabled(Feature.MAILBOX)) {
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
        // 清理交易请求与会话，避免对方卡在"交易中"
        plugin.getTradeManager().handleQuit(event.getPlayer().getUniqueId());

        plugin.getEconomy().unloadPlayer(event.getPlayer().getUniqueId());
    }
}
