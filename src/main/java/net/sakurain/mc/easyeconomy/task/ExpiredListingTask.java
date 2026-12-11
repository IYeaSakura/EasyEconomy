package net.sakurain.mc.easyeconomy.task;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.model.ListingStatus;
import net.sakurain.mc.easyeconomy.model.MailboxEntry;
import net.sakurain.mc.easyeconomy.model.MailboxType;
import net.sakurain.mc.easyeconomy.model.PlayerListing;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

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

        try {
            List<PlayerListing> expired = plugin.getDatabaseManager().getPlayerListingDAO()
                    .findExpired(expireBefore);
            for (PlayerListing listing : expired) {
                MailboxEntry entry = new MailboxEntry(
                        listing.getSeller(),
                        MailboxType.ITEM,
                        listing.getItemType(),
                        listing.getItemAmount(),
                        listing.getItemData(),
                        0,
                        false,
                        LocalDateTime.now()
                );
                plugin.getDatabaseManager().getMailboxDAO().insert(entry);
                plugin.getDatabaseManager().getPlayerListingDAO()
                        .updateStatus(listing.getId(), ListingStatus.EXPIRED);

                org.bukkit.entity.Player seller = plugin.getServer().getPlayer(listing.getSeller());
                if (seller != null && seller.isOnline()) {
                    plugin.getServer().getGlobalRegionScheduler().run(plugin, t ->
                            plugin.getMessageManager().send(seller, "listing-expired"));
                }
            }
            if (!expired.isEmpty()) {
                plugin.getLogger().info("Expired " + expired.size() + " listings.");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to process expired listings: " + e.getMessage());
        }
    }
}
