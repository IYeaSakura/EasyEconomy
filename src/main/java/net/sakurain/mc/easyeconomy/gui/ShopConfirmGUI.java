package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.util.ItemUtil;
import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.model.PlayerListing;
import net.sakurain.mc.easyeconomy.util.ItemCodec;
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
 * 购买确认界面。
 */
public class ShopConfirmGUI extends AbstractGUI {

    private final int listingId;
    private final int returnPage;
    private final PlayerListing listing;

    public static void openAsync(Player player, int listingId, int returnPage) {
        EasyEconomy plugin = EasyEconomy.getInstance();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            PlayerListing listing = null;
            try {
                listing = plugin.getDatabaseManager().getPlayerListingDAO()
                        .findById(listingId).orElse(null);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load listing: " + e.getMessage());
            }
            final PlayerListing loaded = listing;
            plugin.getServer().getGlobalRegionScheduler().run(plugin, t -> {
                if (!player.isOnline()) return;
                new ShopConfirmGUI(player, listingId, returnPage, loaded).open();
            });
        });
    }

    private ShopConfirmGUI(Player player, int listingId, int returnPage, PlayerListing listing) {
        super(player, "confirm-menu", 6);
        this.listingId = listingId;
        this.returnPage = returnPage;
        this.listing = listing;
        initialize();
    }

    @Override
    public void initialize() {
        fillBorder(plugin.getGuiManager().getBorderMaterial());

        if (listing == null) {
            setItem(22, createGuiItem(Material.BARRIER,
                    text("gui.confirm-menu.missing", "<red>挂单已失效"), new ArrayList<>()));
            return;
        }

        Material fallback = ItemUtil.matchMaterial(listing.getItemType());
        if (fallback == null) fallback = Material.BARRIER;

        ItemStack goods = ItemCodec.restore(listing.getItemData(), listing.getItemType(), listing.getItemAmount());
        if (goods == null) {
            goods = new ItemStack(fallback);
        }
        goods.setAmount(Math.max(1, Math.min(listing.getItemAmount(), goods.getMaxStackSize())));

        int durationHours = plugin.getConfigManager().getInt("trade.market.listing-duration-hours", 24);
        java.time.LocalDateTime expireTime = listing.getPostTime().plusHours(durationHours);

        List<Component> lore = plugin.getMessageManager().guiList("gui.confirm-menu.listing-lore",
                "amount", String.valueOf(listing.getItemAmount()),
                "total", plugin.getEconomy().format(listing.getPrice()),
                "seller", listing.getSellerName(),
                "time", TimeUtil.formatRemaining(expireTime));

        ItemMeta meta = goods.getItemMeta();
        if (meta != null && !lore.isEmpty()) {
            meta.lore(lore);
            goods.setItemMeta(meta);
        }
        setItem(13, goods);

        setItem(29, plugin.getGuiManager().getGuiItem("confirm-menu.items.confirm"));
        setItem(33, plugin.getGuiManager().getGuiItem("confirm-menu.items.cancel"));
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getSlot();

        if (slot == 29) {
            if (!plugin.getFeatures().isEnabled(Feature.PLAYER_MARKET)) {
                plugin.getMessageManager().send(player, "feature-disabled",
                        "feature", Feature.PLAYER_MARKET.getDisplayName());
                return;
            }
            var result = plugin.getTransactionManager().playerTrade(player, listingId);
            plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
            if (result.isSuccess()) {
                ShopPlayerGUI.openAsync(player, returnPage, ShopPlayerGUI.SortType.TIME_NEWEST, null);
            }
        } else if (slot == 33 || slot == 49) {
            ShopPlayerGUI.openAsync(player, returnPage, ShopPlayerGUI.SortType.TIME_NEWEST, null);
        }
    }

    private String text(String path, String fallback, String... placeholders) {
        String value = plugin.getMessageManager().guiRaw(path, placeholders);
        return value == null ? fallback : value;
    }
}
