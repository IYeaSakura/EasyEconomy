package net.sakurain.mc.easyeconomy.task;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.model.PlayerListing;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 过期上架物品处理任务。
 * 纯 Runnable 实现，由 Paper AsyncScheduler 驱动（不依赖 BukkitRunnable，前向兼容 Folia）。
 */
public class ExpiredListingTask {

    private final EasyEconomy plugin;

    public ExpiredListingTask(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    /**
     * 执行过期处理（由 AsyncScheduler 周期调用）。
     */
    public void run() {
        if (!plugin.getFeatures().isEnabled(Feature.PLAYER_MARKET)) {
            return;
        }
        // 信箱关闭时不做转移，否则退回的物品会无处存放
        if (!plugin.getFeatures().isEnabled(Feature.MAILBOX)) {
            return;
        }

        int durationHours = plugin.getConfigManager().getInt("trade.market.listing-duration-hours", 24);
        LocalDateTime expireBefore = LocalDateTime.now().minusHours(durationHours);

        List<PlayerListing> expired;
        try {
            expired = plugin.getDatabaseManager().getPlayerListingDAO().findExpired(expireBefore);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to query expired listings: " + e.getMessage());
            return;
        }

        int handled = 0;
        for (PlayerListing listing : expired) {
            // 逐条独立处理：单条失败不影响其余挂单的过期回信
            boolean ok;
            try {
                ok = plugin.getTransactionManager().expireListing(listing);
            } catch (RuntimeException e) {
                plugin.getLogger().severe("Failed to expire listing #" + listing.getId() + ": " + e.getMessage());
                continue;
            }
            if (!ok) {
                continue;
            }
            handled++;

            UUID sellerId = listing.getSeller();
            // 通知在主线程/玩家自身区域线程完成，避免异步线程访问 Bukkit 玩家 API
            plugin.getServer().getGlobalRegionScheduler().run(plugin, t -> {
                org.bukkit.entity.Player seller = plugin.getServer().getPlayer(sellerId);
                if (seller != null && seller.isOnline()) {
                    seller.getScheduler().run(plugin,
                            task -> plugin.getMessageManager().send(seller, "listing-expired"), null);
                }
            });
        }
        if (handled > 0) {
            plugin.getLogger().info("Expired " + handled + " listings.");
        }
    }
}
