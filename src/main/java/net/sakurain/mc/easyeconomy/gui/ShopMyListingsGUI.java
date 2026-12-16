package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.util.ItemUtil;
import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.model.ListingStatus;
import net.sakurain.mc.easyeconomy.model.PlayerListing;
import net.sakurain.mc.easyeconomy.util.ItemCodec;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import net.sakurain.mc.easyeconomy.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 我的挂单 GUI：显示当前玩家的活跃挂单，点击可下架。
 */
public class ShopMyListingsGUI extends ConfigurableGUI {

    public static void openAsync(Player player) {
        EasyEconomy plugin = EasyEconomy.getInstance();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            List<PlayerListing> listings;
            try {
                listings = plugin.getDatabaseManager().getPlayerListingDAO()
                        .findBySeller(player.getUniqueId());
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load listings: " + e.getMessage());
                return;
            }
            plugin.getServer().getGlobalRegionScheduler().run(plugin, t -> {
                if (!player.isOnline()) return;
                new ShopMyListingsGUI(player, listings).open();
            });
        });
    }

    private ShopMyListingsGUI(Player player, List<PlayerListing> listings) {
        super(player, "my-listings-menu");
        loadLayout();
        showListings(listings);
    }

    private void showListings(List<PlayerListing> listings) {
        listings = listings.stream()
                .filter(l -> l.getStatus() == ListingStatus.ACTIVE)
                .toList();

        if (listings.isEmpty()) {
            List<Component> lore = plugin.getMessageManager().guiList("gui.my-listings-menu.empty-lore");
            if (lore.isEmpty()) {
                lore = List.of(StringUtil.toComponent(text("gui.my-listings-menu.empty-hint",
                        "<gray>使用 /shop add <价格> 上架物品")));
            }
            ItemStack empty = createGuiItem(Material.PAPER, text("gui.my-listings-menu.empty", "<gray>暂无挂单"));
            ItemMeta meta = empty.getItemMeta();
            if (meta != null) {
                meta.lore(new ArrayList<>(lore));
                empty.setItemMeta(meta);
            }
            setItem(22, empty, "none", null);
            return;
        }

        int slot = 10;
        for (PlayerListing listing : listings) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            setItem(slot, buildListingItem(listing), "cancel-listing", listing);
            slot++;
        }
    }

    private ItemStack buildListingItem(PlayerListing listing) {
        Material fallback = ItemUtil.matchMaterial(listing.getItemType());
        if (fallback == null) fallback = Material.BARRIER;

        ItemStack item = ItemCodec.restore(listing.getItemData(), listing.getItemType(), listing.getItemAmount());
        if (item == null) {
            item = new ItemStack(fallback);
        }
        item.setAmount(Math.max(1, Math.min(listing.getItemAmount(), item.getMaxStackSize())));

        int durationHours = plugin.getConfigManager().getInt("trade.market.listing-duration-hours", 24);
        java.time.LocalDateTime expireTime = listing.getPostTime().plusHours(durationHours);

        List<Component> lore = new ArrayList<>(plugin.getMessageManager().guiList("gui.my-listings-menu.listing-lore",
                "amount", String.valueOf(listing.getItemAmount()),
                "price", plugin.getEconomy().format(listing.getPrice()),
                "time", TimeUtil.formatRemaining(expireTime)));
        lore.add(StringUtil.toComponent(""));
        lore.add(StringUtil.toComponent(text("gui.my-listings-menu.click-cancel", "<red>点击下架")));

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        String action = getAction(slot);
        if (action == null) return;

        if (action.equals("open:main")) {
            new ShopMainGUI(player).open();
            return;
        }

        if (action.equals("cancel-listing")) {
            if (!plugin.getFeatures().isEnabled(Feature.PLAYER_MARKET)) {
                plugin.getMessageManager().send(player, "feature-disabled",
                        "feature", Feature.PLAYER_MARKET.getDisplayName());
                return;
            }

            PlayerListing listing = (PlayerListing) getData(slot);
            if (listing == null) return;

            var result = plugin.getTransactionManager().cancelListing(player, listing.getId());
            plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
            if (result.isSuccess()) {
                openAsync(player);
            }
        }
    }

    private String text(String path, String fallback, String... placeholders) {
        String value = plugin.getMessageManager().guiRaw(path, placeholders);
        return value == null ? fallback : value;
    }

    private ItemStack createGuiItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(StringUtil.toComponent(name));
            item.setItemMeta(meta);
        }
        return item;
    }
}
