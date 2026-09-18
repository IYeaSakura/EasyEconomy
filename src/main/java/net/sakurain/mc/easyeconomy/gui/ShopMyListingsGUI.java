package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.model.ListingStatus;
import net.sakurain.mc.easyeconomy.model.PlayerListing;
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
 * 我的挂单 GUI。
 * 显示当前玩家的所有挂单，点击可下架。
 */
public class ShopMyListingsGUI extends ConfigurableGUI {

    public ShopMyListingsGUI(Player player) {
        super(player, "my-listings-menu");
        loadLayout();
        showListings();
    }

    private void showListings() {
        List<PlayerListing> listings;
        try {
            listings = plugin.getDatabaseManager().getPlayerListingDAO()
                    .findBySeller(player.getUniqueId());
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load listings: " + e.getMessage());
            return;
        }

        // 只显示活跃挂单
        listings = listings.stream()
                .filter(l -> l.getStatus() == ListingStatus.ACTIVE)
                .toList();

        if (listings.isEmpty()) {
            setItem(22, createGuiItem(Material.PAPER,
                    "<gray>暂无挂单",
                    List.of("<gray>使用 /shop add <价格> 上架物品")), "none", null);
            return;
        }

        int slot = 10;
        for (PlayerListing listing : listings) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            Material material = Material.matchMaterial(listing.getItemType());
            if (material == null) material = Material.BARRIER;

            int durationHours = plugin.getConfigManager().getInt("trade.market.listing-duration-hours", 24);
            java.time.LocalDateTime expireTime = listing.getPostTime().plusHours(durationHours);

            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>数量: <yellow>" + listing.getItemAmount()));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>价格: <yellow>" + plugin.getBalanceManager().getCurrency().format(listing.getPrice())));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>剩余时间: <yellow>" + TimeUtil.formatRemaining(expireTime)));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent(""));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<red>点击下架"));

            ItemStack item = new ItemStack(material, listing.getItemAmount());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.lore(lore);
                item.setItemMeta(meta);
            }

            setItem(slot, item, "cancel-listing", listing);
            slot++;
        }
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
            PlayerListing listing = (PlayerListing) getData(slot);
            if (listing == null) return;

            var result = plugin.getTransactionManager().cancelListing(player, listing.getId());
            plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
            if (result.isSuccess()) {
                new ShopMyListingsGUI(player).open();
            }
        }
    }

    private ItemStack createGuiItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent(name));
            if (!lore.isEmpty()) {
                meta.lore(lore.stream().map(net.sakurain.mc.easyeconomy.util.StringUtil::toComponent).toList());
            }
            item.setItemMeta(meta);
        }
        return item;
    }
}
