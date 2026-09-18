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
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 玩家市场 GUI。
 * 支持搜索、排序、分页。
 */
public class ShopPlayerGUI extends ConfigurableGUI {

    public enum SortType {
        TIME_NEWEST("最新发布"),
        TIME_OLDEST("最旧发布"),
        PRICE_LOWEST("价格最低"),
        PRICE_HIGHEST("价格最高"),
        AMOUNT_MOST("数量最多"),
        AMOUNT_LEAST("数量最少");

        final String displayName;

        SortType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private final int page;
    private SortType sortType = SortType.TIME_NEWEST;
    private String searchQuery = null;

    public ShopPlayerGUI(Player player, int page) {
        this(player, page, SortType.TIME_NEWEST, null);
    }

    public ShopPlayerGUI(Player player, int page, SortType sortType, String searchQuery) {
        super(player, "market-menu");
        this.page = page;
        this.sortType = sortType;
        this.searchQuery = searchQuery;
        loadLayout();
        showListings();
    }

    private void showListings() {
        List<PlayerListing> listings;
        try {
            listings = plugin.getDatabaseManager().getPlayerListingDAO().findAllActive();
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load player listings: " + e.getMessage());
            return;
        }

        // 应用搜索过滤
        if (searchQuery != null && !searchQuery.isEmpty()) {
            String query = searchQuery.toLowerCase(Locale.ROOT);
            listings = listings.stream()
                    .filter(l -> l.getItemType().toLowerCase(Locale.ROOT).contains(query)
                            || l.getSellerName().toLowerCase(Locale.ROOT).contains(query))
                    .toList();
        }

        // 应用排序
        listings = sortListings(listings);

        // 显示物品
        int itemsPerPage = 28;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, listings.size());

        int slot = 10;
        for (int i = start; i < end; i++) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            PlayerListing listing = listings.get(i);
            Material material = Material.matchMaterial(listing.getItemType());
            if (material == null) material = Material.BARRIER;

            boolean own = listing.getSeller().equals(player.getUniqueId());
            int durationHours = plugin.getConfigManager().getInt("trade.market.listing-duration-hours", 24);
            java.time.LocalDateTime expireTime = listing.getPostTime().plusHours(durationHours);

            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>数量: <yellow>" + listing.getItemAmount()));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>总价: <yellow>" + plugin.getBalanceManager().getCurrency().format(listing.getPrice())));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>单价: <yellow>" + plugin.getBalanceManager().getCurrency().format(listing.getPrice() / listing.getItemAmount())));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>卖家: <yellow>" + listing.getSellerName()));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>剩余时间: <yellow>" + TimeUtil.formatRemaining(expireTime)));
            lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent(""));
            if (own) {
                lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<red>点击下架"));
            } else {
                lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<green>点击购买"));
            }

            ItemStack item = new ItemStack(material, listing.getItemAmount());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.lore(lore);
                item.setItemMeta(meta);
            }

            setItem(slot, item, "listing", listing);
            slot++;
        }

        // 更新分页按钮
        if (page > 0) {
            setItem(45, createNavItem(Material.ARROW, "<yellow>上一页"), "prev-page", null);
        }
        if (end < listings.size()) {
            setItem(53, createNavItem(Material.ARROW, "<yellow>下一页"), "next-page", null);
        }

        // 更新排序按钮
        updateSortButton();
    }

    private List<PlayerListing> sortListings(List<PlayerListing> listings) {
        return switch (sortType) {
            case TIME_NEWEST -> listings.stream()
                    .sorted(Comparator.comparing(PlayerListing::getPostTime).reversed())
                    .toList();
            case TIME_OLDEST -> listings.stream()
                    .sorted(Comparator.comparing(PlayerListing::getPostTime))
                    .toList();
            case PRICE_LOWEST -> listings.stream()
                    .sorted(Comparator.comparingDouble(PlayerListing::getPrice))
                    .toList();
            case PRICE_HIGHEST -> listings.stream()
                    .sorted(Comparator.comparingDouble(PlayerListing::getPrice).reversed())
                    .toList();
            case AMOUNT_MOST -> listings.stream()
                    .sorted(Comparator.comparingInt(PlayerListing::getItemAmount).reversed())
                    .toList();
            case AMOUNT_LEAST -> listings.stream()
                    .sorted(Comparator.comparingInt(PlayerListing::getItemAmount))
                    .toList();
        };
    }

    private void updateSortButton() {
        var item = inventory.getItem(50); // sort slot
        if (item != null) {
            var meta = item.getItemMeta();
            if (meta != null) {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>点击切换排序方式"));
                lore.add(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent("<gray>当前: <yellow>" + sortType.getDisplayName()));
                meta.lore(lore);
                item.setItemMeta(meta);
            }
        }
    }

    private ItemStack createNavItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(net.sakurain.mc.easyeconomy.util.StringUtil.toComponent(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        String action = getAction(slot);
        if (action == null) return;

        switch (action) {
            case "open:main" -> new ShopMainGUI(player).open();
            case "prev-page" -> {
                if (page > 0) {
                    new ShopPlayerGUI(player, page - 1, sortType, searchQuery).open();
                }
            }
            case "next-page" -> new ShopPlayerGUI(player, page + 1, sortType, searchQuery).open();
            case "sort" -> {
                // 循环切换排序方式
                SortType[] types = SortType.values();
                SortType next = types[(sortType.ordinal() + 1) % types.length];
                new ShopPlayerGUI(player, page, next, searchQuery).open();
            }
            case "search" -> {
                // 提示玩家输入搜索词
                plugin.getMessageManager().send(player, "no-history"); // TODO: Add search message
                player.closeInventory();
            }
            case "listing" -> {
                PlayerListing listing = (PlayerListing) getData(slot);
                if (listing == null) return;

                if (listing.getSeller().equals(player.getUniqueId())) {
                    var result = plugin.getTransactionManager().cancelListing(player, listing.getId());
                    plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
                    new ShopPlayerGUI(player, page, sortType, searchQuery).open();
                } else {
                    new ShopConfirmGUI(player, listing.getId(), page).open();
                }
            }
        }
    }

    public int getPage() {
        return page;
    }
}
