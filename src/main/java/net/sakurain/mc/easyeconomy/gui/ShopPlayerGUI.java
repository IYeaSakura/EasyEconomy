package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.util.ItemUtil;
import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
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
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 玩家市场 GUI：浏览、搜索、排序、分页购买其他玩家的挂单。
 */
public class ShopPlayerGUI extends ConfigurableGUI {

    public enum SortType {
        TIME_NEWEST("time-newest"),
        TIME_OLDEST("time-oldest"),
        PRICE_LOWEST("price-lowest"),
        PRICE_HIGHEST("price-highest"),
        AMOUNT_MOST("amount-most"),
        AMOUNT_LEAST("amount-least");

        private final String langKey;

        SortType(String langKey) {
            this.langKey = langKey;
        }

        public String label(EasyEconomy plugin) {
            String value = plugin.getMessageManager().guiRaw("gui.market-menu.sort." + langKey);
            return value == null ? langKey : value;
        }
    }

    private final int page;
    private SortType sortType = SortType.TIME_NEWEST;
    private String searchQuery = null;

    /** 每个玩家最新一次异步打开请求的序号：晚到的旧查询结果直接丢弃，避免旧页覆盖新页 */
    private static final Map<UUID, AtomicInteger> OPEN_GENERATION = new ConcurrentHashMap<>();

    /**
     * 异步加载挂单数据后在玩家所在线程打开界面，避免主线程同步查库。
     */
    public static void openAsync(Player player, int page, SortType sortType, String searchQuery) {
        EasyEconomy plugin = EasyEconomy.getInstance();
        UUID uuid = player.getUniqueId();
        int generation = OPEN_GENERATION.computeIfAbsent(uuid, k -> new AtomicInteger())
                .incrementAndGet();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            List<PlayerListing> listings;
            try {
                listings = plugin.getDatabaseManager().getPlayerListingDAO().findAllActive();
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load player listings: " + e.getMessage());
                return;
            }
            plugin.getServer().getGlobalRegionScheduler().run(plugin, t -> {
                AtomicInteger latest = OPEN_GENERATION.get(uuid);
                if (latest == null || latest.get() != generation) {
                    return;
                }
                if (!player.isOnline()) return;
                new ShopPlayerGUI(player, page, sortType, searchQuery, listings).open();
            });
        });
    }

    public static void openAsync(Player player, int page) {
        openAsync(player, page, SortType.TIME_NEWEST, null);
    }

    private ShopPlayerGUI(Player player, int page, SortType sortType, String searchQuery,
                          List<PlayerListing> listings) {
        super(player, "market-menu");
        this.page = Math.max(0, page);
        this.sortType = sortType == null ? SortType.TIME_NEWEST : sortType;
        this.searchQuery = searchQuery;
        loadLayout();
        showListings(listings);
    }

    private void showListings(List<PlayerListing> listings) {
        if (searchQuery != null && !searchQuery.isEmpty()) {
            String query = searchQuery.toLowerCase(Locale.ROOT);
            listings = listings.stream()
                    .filter(l -> l.getItemType().toLowerCase(Locale.ROOT).contains(query)
                            || l.getSellerName().toLowerCase(Locale.ROOT).contains(query))
                    .toList();
        }

        listings = sortListings(listings);

        int itemsPerPage = 28;
        int start = page * itemsPerPage;

        if (start >= listings.size() && page > 0) {
            return;
        }

        int end = Math.min(start + itemsPerPage, listings.size());

        int slot = 10;
        for (int i = start; i < end; i++) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            PlayerListing listing = listings.get(i);
            setItem(slot, buildListingItem(listing), "listing", listing);
            slot++;
        }

        if (page > 0) {
            setItem(45, createNavItem(Material.ARROW,
                    text("gui.market-menu.items.previous-page.name", "<yellow>上一页")), "prev-page", null);
        }
        if (end < listings.size()) {
            setItem(53, createNavItem(Material.ARROW,
                    text("gui.market-menu.items.next-page.name", "<yellow>下一页")), "next-page", null);
        }

        updateSortButton();
    }

    private ItemStack buildListingItem(PlayerListing listing) {
        Material fallback = ItemUtil.matchMaterial(listing.getItemType());
        if (fallback == null) fallback = Material.BARRIER;

        ItemStack item = ItemCodec.restore(listing.getItemData(), listing.getItemType(), listing.getItemAmount());
        if (item == null) {
            item = new ItemStack(fallback, Math.max(1, Math.min(listing.getItemAmount(), fallback.getMaxStackSize())));
        } else {
            item.setAmount(Math.max(1, Math.min(listing.getItemAmount(), item.getMaxStackSize())));
        }

        int durationHours = plugin.getConfigManager().getInt("trade.market.listing-duration-hours", 24);
        java.time.LocalDateTime expireTime = listing.getPostTime().plusHours(durationHours);

        boolean own = listing.getSeller().equals(player.getUniqueId());

        // 挂单是整组出售，只显示总价，不显示单价
        List<Component> lore = new ArrayList<>(plugin.getMessageManager().guiList("gui.market-menu.listing-lore",
                "amount", String.valueOf(listing.getItemAmount()),
                "total", plugin.getEconomy().format(listing.getPrice()),
                "seller", listing.getSellerName(),
                "time", TimeUtil.formatRemaining(expireTime)));
        lore.add(StringUtil.toComponent(""));
        lore.add(StringUtil.toComponent(own
                ? text("gui.market-menu.click-cancel", "<red>点击下架")
                : text("gui.market-menu.click-buy", "<green>点击购买")));

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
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
        ItemStack item = inventory.getItem(50);
        if (item == null) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        List<Component> lore = new ArrayList<>(plugin.getMessageManager().guiList("gui.market-menu.sort-lore",
                "sort", sortType.label(plugin)));
        if (lore.isEmpty()) {
            lore.add(StringUtil.toComponent(text("gui.market-menu.sort-hint", "<gray>点击切换排序方式")));
            lore.add(StringUtil.toComponent(text("gui.market-menu.sort-current",
                    "<gray>当前: <yellow>%sort%", "sort", sortType.label(plugin))));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
    }

    private ItemStack createNavItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(StringUtil.toComponent(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    private String text(String path, String fallback, String... placeholders) {
        String value = plugin.getMessageManager().guiRaw(path, placeholders);
        return value == null ? fallback : value;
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
                    openAsync(player, page - 1, sortType, searchQuery);
                }
            }
            case "next-page" -> openAsync(player, page + 1, sortType, searchQuery);
            case "sort" -> {
                SortType[] types = SortType.values();
                SortType next = types[(sortType.ordinal() + 1) % types.length];
                openAsync(player, page, next, searchQuery);
            }
            case "search" -> {
                plugin.getMessageManager().send(player, "market-search-usage");
                player.closeInventory();
            }
            case "listing" -> {
                if (!plugin.getFeatures().isEnabled(Feature.PLAYER_MARKET)) {
                    plugin.getMessageManager().send(player, "feature-disabled",
                            "feature", Feature.PLAYER_MARKET.getDisplayName());
                    return;
                }

                PlayerListing listing = (PlayerListing) getData(slot);
                if (listing == null) return;

                if (listing.getSeller().equals(player.getUniqueId())) {
                    var result = plugin.getTransactionManager().cancelListing(player, listing.getId());
                    plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
                    openAsync(player, page, sortType, searchQuery);
                } else {
                    ShopConfirmGUI.openAsync(player, listing.getId(), page);
                }
            }
            default -> {
                // 其他动作忽略
            }
        }
    }

    public int getPage() {
        return page;
    }
}
