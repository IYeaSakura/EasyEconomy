package net.sakurain.mc.easyeconomy.transaction;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;
import net.sakurain.mc.easyeconomy.api.events.TradeCompleteEvent;
import net.sakurain.mc.easyeconomy.database.DatabaseManager;
import net.sakurain.mc.easyeconomy.database.dao.MailboxDAO;
import net.sakurain.mc.easyeconomy.database.dao.PlayerListingDAO;
import net.sakurain.mc.easyeconomy.database.dao.TradeRecordDAO;
import net.sakurain.mc.easyeconomy.economy.EconomyService;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.model.ListingStatus;
import net.sakurain.mc.easyeconomy.model.MailboxEntry;
import net.sakurain.mc.easyeconomy.model.MailboxType;
import net.sakurain.mc.easyeconomy.model.PlayerListing;
import net.sakurain.mc.easyeconomy.model.ShopPrice;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.model.TradeRecord;
import net.sakurain.mc.easyeconomy.model.TradeType;
import net.sakurain.mc.easyeconomy.util.InventoryUtil;
import net.sakurain.mc.easyeconomy.util.ItemCodec;
import net.sakurain.mc.easyeconomy.util.ItemUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 交易管理器。
 * 所有金额都通过 {@link EconomyService} 结算，因此内置货币与 Vault 都可以工作。
 * 物品一律保存完整 ItemStack 数据，附魔、改名、NBT 不会丢失。
 */
public class TransactionManager {

    private final EasyEconomy plugin;
    private final EconomyService economy;
    private final PlayerListingDAO listingDAO;
    private final TradeRecordDAO tradeRecordDAO;
    private final MailboxDAO mailboxDAO;

    public TransactionManager(EasyEconomy plugin) {
        this.plugin = plugin;
        this.economy = plugin.getEconomy();
        DatabaseManager databaseManager = plugin.getDatabaseManager();
        this.listingDAO = databaseManager.getPlayerListingDAO();
        this.tradeRecordDAO = databaseManager.getTradeRecordDAO();
        this.mailboxDAO = databaseManager.getMailboxDAO();
    }

    // ==================== 系统收购（玩家卖给系统） ====================

    public TransactionResult systemBuy(Player player, String itemType, int amount, double unitPrice) {
        if (!plugin.getFeatures().isEnabled(Feature.SYSTEM_BUY)) {
            return TransactionResult.fail("feature-disabled", "feature", Feature.SYSTEM_BUY.getDisplayName());
        }

        Material material = ItemUtil.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }
        if (amount <= 0 || !Double.isFinite(unitPrice) || unitPrice < 0) {
            return TransactionResult.fail("invalid-amount");
        }

        int available = InventoryUtil.countItems(player, material);
        if (available <= 0) {
            return TransactionResult.fail("not-enough-items", "amount", String.valueOf(amount));
        }

        // 全服限购：周期内全服累计数量达到上限后不再收购
        int requested = amount;
        int allowed = Math.min(requested, available);
        ShopPrice price = findPrice(ShopType.BUY, material);
        if (price != null && price.hasLimit()) {
            int remaining = plugin.getPriceManager().getRemaining(ShopType.BUY, price);
            if (remaining <= 0) {
                return TransactionResult.fail("shop-limit-reached",
                        "item", material.name().toLowerCase(),
                        "limit", String.valueOf(price.getLimitAmount()),
                        "period", (plugin.getPriceManager().effectivePeriod(price) / 3600) + "h");
            }
            allowed = Math.min(allowed, remaining);
        }

        InventoryUtil.removeItems(player, material, allowed);

        double reward = unitPrice * allowed;
        double tax = taxOf(reward, "trade.system-shop.tax-percent");
        double net = Math.max(0, reward - tax);
        double actualDeposit = economy.deposit(player.getUniqueId(), net, "System buy: " + material.name());
        deliverRemainder(player.getUniqueId(), net - actualDeposit, "System buy remainder: " + material.name());

        recordTrade(TradeType.SYSTEM_BUY, null, null, player.getUniqueId(), player.getName(),
                material.name(), allowed, reward, tax);
        plugin.getPriceManager().recordTrade(ShopType.BUY, player.getUniqueId(), itemTypeKey(material), allowed);

        if (allowed < requested) {
            notifyLimited(player, material, allowed, requested);
        }

        return TransactionResult.success("buy-success",
                "amount", String.valueOf(allowed),
                "item", material.name().toLowerCase(),
                "reward", economy.format(actualDeposit));
    }

    /**
     * 玩家把背包里该物品全部卖给系统（界面中键点击）。
     */
    public TransactionResult systemBuyAll(Player player, String itemType, double unitPrice) {
        Material material = ItemUtil.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }
        int available = InventoryUtil.countItems(player, material);
        if (available <= 0) {
            return TransactionResult.fail("not-enough-items", "amount", "1");
        }
        return systemBuy(player, itemType, available, unitPrice);
    }

    // ==================== 系统出售（玩家从系统购买） ====================

    public TransactionResult systemSell(Player player, String itemType, int amount, double unitPrice) {
        if (!plugin.getFeatures().isEnabled(Feature.SYSTEM_SELL)) {
            return TransactionResult.fail("feature-disabled", "feature", Feature.SYSTEM_SELL.getDisplayName());
        }

        Material material = ItemUtil.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }
        if (amount <= 0 || !Double.isFinite(unitPrice) || unitPrice <= 0) {
            return TransactionResult.fail("invalid-price");
        }

        int requested = amount;

        // 全服限购
        int allowed = requested;
        ShopPrice price = findPrice(ShopType.SELL, material);
        if (price != null && price.hasLimit()) {
            int remaining = plugin.getPriceManager().getRemaining(ShopType.SELL, price);
            if (remaining <= 0) {
                return TransactionResult.fail("shop-limit-reached",
                        "item", material.name().toLowerCase(),
                        "limit", String.valueOf(price.getLimitAmount()),
                        "period", (plugin.getPriceManager().effectivePeriod(price) / 3600) + "h");
            }
            allowed = Math.min(allowed, remaining);
        }

        // 余额收敛
        double balance = economy.getBalance(player.getUniqueId());
        int affordable = (int) Math.floor((balance + 1e-9) / unitPrice);
        if (affordable < allowed) {
            allowed = affordable;
        }
        if (allowed <= 0) {
            return TransactionResult.fail("not-enough-currency", "amount", economy.format(unitPrice));
        }

        // 背包空间收敛
        int space = InventoryUtil.getFreeSpace(player, material);
        if (space < allowed) {
            allowed = space;
        }
        if (allowed <= 0) {
            return TransactionResult.fail("inventory-full");
        }

        double cost = unitPrice * allowed;
        if (!economy.withdraw(player.getUniqueId(), cost, "System sell: " + material.name())) {
            return TransactionResult.fail("not-enough-currency", "amount", economy.format(cost));
        }

        InventoryUtil.giveItems(player, new ItemStack(material, allowed));
        recordTrade(TradeType.SYSTEM_SELL, player.getUniqueId(), player.getName(), null, null,
                material.name(), allowed, cost, 0);
        plugin.getPriceManager().recordTrade(ShopType.SELL, player.getUniqueId(), itemTypeKey(material), allowed);

        if (allowed < requested) {
            notifyLimited(player, material, allowed, requested);
        }

        return TransactionResult.success("sell-success",
                "amount", String.valueOf(allowed),
                "item", material.name().toLowerCase(),
                "cost", economy.format(cost));
    }

    /**
     * 玩家尽可能多地购买该物品（界面中键点击）：受余额、背包空间与全服限购共同限制。
     */
    public TransactionResult systemSellMax(Player player, String itemType, double unitPrice) {
        if (!plugin.getFeatures().isEnabled(Feature.SYSTEM_SELL)) {
            return TransactionResult.fail("feature-disabled", "feature", Feature.SYSTEM_SELL.getDisplayName());
        }

        Material material = ItemUtil.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }
        if (!Double.isFinite(unitPrice) || unitPrice <= 0) {
            return TransactionResult.fail("invalid-price");
        }

        double balance = economy.getBalance(player.getUniqueId());
        int byBalance = (int) Math.floor((balance + 1e-9) / unitPrice);
        int bySpace = InventoryUtil.getFreeSpace(player, material);

        int limitRemaining = Integer.MAX_VALUE;
        ShopPrice price = findPrice(ShopType.SELL, material);
        if (price != null && price.hasLimit()) {
            limitRemaining = plugin.getPriceManager().getRemaining(ShopType.SELL, price);
            if (limitRemaining <= 0) {
                return TransactionResult.fail("shop-limit-reached",
                        "item", material.name().toLowerCase(),
                        "limit", String.valueOf(price.getLimitAmount()),
                        "period", (plugin.getPriceManager().effectivePeriod(price) / 3600) + "h");
            }
        }

        int amount = Math.min(byBalance, bySpace);
        amount = Math.min(amount, limitRemaining);

        if (amount <= 0) {
            if (byBalance <= 0) {
                return TransactionResult.fail("not-enough-currency", "amount", economy.format(unitPrice));
            }
            return TransactionResult.fail("inventory-full");
        }

        return systemSell(player, itemType, amount, unitPrice);
    }

    // ==================== 玩家市场交易 ====================

    public TransactionResult playerTrade(Player buyer, int listingId) {
        if (!plugin.getFeatures().isEnabled(Feature.PLAYER_MARKET)) {
            return TransactionResult.fail("feature-disabled", "feature", Feature.PLAYER_MARKET.getDisplayName());
        }

        Optional<PlayerListing> optional;
        try {
            optional = listingDAO.findById(listingId);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load listing: " + e.getMessage());
            return TransactionResult.fail("listing-not-found");
        }

        if (optional.isEmpty()) {
            return TransactionResult.fail("listing-not-found");
        }

        PlayerListing listing = optional.get();

        if (listing.getSeller().equals(buyer.getUniqueId())) {
            return TransactionResult.fail("cannot-buy-self");
        }

        if (listing.getStatus() != ListingStatus.ACTIVE) {
            return TransactionResult.fail("listing-not-found");
        }

        Material material = ItemUtil.matchMaterial(listing.getItemType());
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }

        ItemStack goods = ItemCodec.restore(listing.getItemData(), listing.getItemType(), listing.getItemAmount());
        if (goods == null) {
            return TransactionResult.fail("listing-not-found");
        }

        double price = listing.getPrice();
        if (!Double.isFinite(price) || price <= 0) {
            return TransactionResult.fail("invalid-price");
        }
        if (!economy.has(buyer.getUniqueId(), price)) {
            return TransactionResult.fail("not-enough-currency", "amount", economy.format(price));
        }

        if (!InventoryUtil.canHold(buyer, material, goods.getAmount())) {
            return TransactionResult.fail("inventory-full");
        }

        // 先在 SQL 层抢占挂单：只有仍为 ACTIVE 时才能改为 SOLD。
        // 两个买家同时点击时只有一个能成功，另一个直接收到 listing-not-found，
        // 不会出现两边各扣款、各拿一份货的复制问题。
        try {
            if (!listingDAO.updateStatusIfActive(listing.getId(), ListingStatus.SOLD)) {
                return TransactionResult.fail("listing-not-found");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to claim listing #" + listingId + ": " + e.getMessage());
            return TransactionResult.fail("listing-not-found");
        }

        if (!economy.withdraw(buyer.getUniqueId(), price, "Player trade purchase: listing #" + listingId)) {
            releaseListing(listing.getId(), ListingStatus.SOLD);
            return TransactionResult.fail("not-enough-currency", "amount", economy.format(price));
        }

        InventoryUtil.giveItems(buyer, goods);

        // 卖家收入扣除成交税，余额上限剩余部分转入信箱
        double tax = taxOf(price, "trade.market.sale-tax-percent");
        double net = Math.max(0, price - tax);
        double paid = economy.deposit(listing.getSeller(), net, "Player trade sale: listing #" + listingId);
        deliverRemainder(listing.getSeller(), net - paid, "Player trade sale remainder: listing #" + listingId);

        recordTrade(TradeType.PLAYER_TRADE, buyer.getUniqueId(), buyer.getName(),
                listing.getSeller(), listing.getSellerName(), listing.getItemType(),
                listing.getItemAmount(), price, tax);

        return TransactionResult.success("listing-purchased",
                "seller", listing.getSellerName(),
                "item", listing.getItemType());
    }

    public TransactionResult cancelListing(Player seller, int listingId) {
        if (!plugin.getFeatures().isEnabled(Feature.PLAYER_MARKET)) {
            return TransactionResult.fail("feature-disabled", "feature", Feature.PLAYER_MARKET.getDisplayName());
        }

        Optional<PlayerListing> optional;
        try {
            optional = listingDAO.findById(listingId);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load listing: " + e.getMessage());
            return TransactionResult.fail("listing-not-found");
        }

        if (optional.isEmpty()) {
            return TransactionResult.fail("listing-not-found");
        }

        PlayerListing listing = optional.get();
        if (!listing.getSeller().equals(seller.getUniqueId())) {
            return TransactionResult.fail("not-your-listing");
        }

        if (listing.getStatus() != ListingStatus.ACTIVE) {
            return TransactionResult.fail("listing-not-found");
        }

        Material material = ItemUtil.matchMaterial(listing.getItemType());
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }

        MailboxEntry entry = new MailboxEntry(
                seller.getUniqueId(),
                MailboxType.ITEM,
                listing.getItemType(),
                listing.getItemAmount(),
                listing.getItemData(),
                0,
                false,
                LocalDateTime.now()
        );
        // 先原子取消挂单，再放入信箱。顺序反过来会在并发成交后多出复制物品。
        try {
            if (!listingDAO.updateStatusIfActive(listing.getId(), ListingStatus.CANCELLED)) {
                return TransactionResult.fail("listing-not-found");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to cancel listing #" + listingId + ": " + e.getMessage());
            return TransactionResult.fail("listing-not-found");
        }
        try {
            mailboxDAO.insert(entry);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to cancel listing: " + e.getMessage());
            // 回滚为 ACTIVE，避免挂单取消成功但物品未进信箱
            releaseListing(listing.getId(), ListingStatus.CANCELLED);
            return TransactionResult.fail("listing-not-found");
        }

        return TransactionResult.success("listing-cancelled");
    }

    /**
     * 处理一条过期挂单：原子抢占为 EXPIRED 后退回信箱。
     *
     * <p>抢占失败（已被购买或取消）直接跳过；写信箱失败时把状态回滚为 ACTIVE，
     * 供下一轮巡检重试，避免物品丢失或重复发放。</p>
     *
     * @return {@code true} 表示已过期并成功退还信箱
     */
    public boolean expireListing(PlayerListing listing) {
        try {
            if (!listingDAO.updateStatusIfActive(listing.getId(), ListingStatus.EXPIRED)) {
                return false;
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to expire listing #" + listing.getId() + ": " + e.getMessage());
            return false;
        }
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
        try {
            mailboxDAO.insert(entry);
            return true;
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to return expired listing #" + listing.getId() + ": " + e.getMessage());
            releaseListing(listing.getId(), ListingStatus.EXPIRED);
            return false;
        }
    }

    /**
     * 失败回滚：把挂单从 fromStatus 改回 ACTIVE。
     */
    private void releaseListing(int listingId, ListingStatus fromStatus) {
        try {
            if (!listingDAO.updateStatusIf(listingId, fromStatus, ListingStatus.ACTIVE)) {
                plugin.getLogger().warning("Failed to release listing #" + listingId + " back to ACTIVE");
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to release listing #" + listingId + ": " + e.getMessage());
        }
    }

    public TransactionResult createListing(Player seller, ItemStack item, double price) {
        if (!plugin.getFeatures().isEnabled(Feature.PLAYER_MARKET)) {
            return TransactionResult.fail("feature-disabled", "feature", Feature.PLAYER_MARKET.getDisplayName());
        }
        if (!Double.isFinite(price) || price <= 0) {
            return TransactionResult.fail("invalid-price");
        }

        // 以当前主手快照为准，确保写入数据库的物品与最终清空的主手是同一份数据，
        // 避免调用方传入旧引用或中途换手导致删错物品。
        ItemStack hand = seller.getInventory().getItemInMainHand();
        if (hand == null || hand.getType().isAir()) {
            return TransactionResult.fail("hand-empty");
        }
        item = hand;

        if (!plugin.getConfigManager().getBoolean("trade.market.allow-unstackable", false)
                && item.getMaxStackSize() == 1) {
            return TransactionResult.fail("listing-limit-unstackable");
        }

        int maxListings = plugin.getConfigManager().getInt("trade.market.max-listings-per-player", 8);
        try {
            if (listingDAO.countActiveBySeller(seller.getUniqueId()) >= maxListings) {
                return TransactionResult.fail("max-listings", "max", String.valueOf(maxListings));
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to count listings: " + e.getMessage());
        }

        // 上架不收手续费：只保留成交税（trade.market.sale-tax-percent），
        // 否则余额为 0 的玩家连挂单都做不到
        String itemType = ItemUtil.getTypeId(item);
        int amount = item.getAmount();
        String itemData = ItemCodec.encode(item.clone());

        PlayerListing listing = new PlayerListing(
                seller.getUniqueId(),
                seller.getName(),
                itemType,
                amount,
                itemData,
                price,
                LocalDateTime.now(),
                ListingStatus.ACTIVE
        );

        try {
            listingDAO.insert(listing);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to create listing: " + e.getMessage());
            return TransactionResult.fail("listing-not-found");
        }

        // 挂单代表"整组卖出"：入库成功后才从主手扣除，失败时物品原样留在玩家手上
        seller.getInventory().setItemInMainHand(null);

        return TransactionResult.success("listing-created",
                "amount", String.valueOf(amount),
                "item", itemType,
                "price", economy.format(price));
    }


    /**
     * 查找某个物品在指定商店方向上的价格配置。
     */
    private ShopPrice findPrice(ShopType shopType, Material material) {
        return plugin.getPriceManager().find(shopType, itemTypeKey(material)).orElse(null);
    }

    /**
     * 物品的小写材质键，用于价格表与限购统计。
     */
    private String itemTypeKey(Material material) {
        return material.getKey().getKey();
    }

    /**
     * 因全服限购导致实际交易数量少于请求数量时，给玩家补一条提示。
     */
    private void notifyLimited(Player player, Material material, int actual, int requested) {
        plugin.getMessageManager().send(player, "shop-limit-partial",
                "item", material.name().toLowerCase(),
                "amount", String.valueOf(actual),
                "requested", String.valueOf(requested));
    }

    // ==================== 内部方法 ====================


    /**
     * 计算税额（百分比）。
     */
    private double taxOf(double amount, String path) {
        double percent = plugin.getConfigManager().getDouble(path, 0);
        if (!Double.isFinite(percent) || percent <= 0 || !Double.isFinite(amount) || amount <= 0) {
            return 0;
        }
        return amount * Math.min(100, percent) / 100.0;
    }

    private static final int MAILBOX_MAX_ATTEMPTS = 5;

    /**
     * 余额上限导致无法入账的部分转入信箱，避免金额蒸发。
     * 数据库写入放到异步线程执行，失败时重试，最终失败记录完整信息便于人工补救。
     */
    private void deliverRemainder(UUID playerUuid, double remainder, String reason) {
        if (!Double.isFinite(remainder) || remainder <= 0.000001) {
            return;
        }
        if (!plugin.isEnabled()) {
            plugin.getLogger().severe("Failed to deliver remainder to mailbox (plugin disabled); player="
                    + playerUuid + ", amount=" + remainder + ", reason=" + reason);
            return;
        }
        plugin.getServer().getAsyncScheduler().runNow(plugin,
                task -> deliverRemainderAttempt(playerUuid, remainder, reason, 1));
    }

    private void deliverRemainderAttempt(UUID playerUuid, double remainder, String reason, int attempt) {
        try {
            mailboxDAO.depositCurrency(playerUuid, remainder);
        } catch (SQLException e) {
            if (attempt < MAILBOX_MAX_ATTEMPTS && plugin.isEnabled()) {
                long delaySeconds = 5L * attempt;
                plugin.getLogger().warning("Failed to deliver remainder to mailbox (attempt " + attempt
                        + "/" + MAILBOX_MAX_ATTEMPTS + "), retrying in " + delaySeconds + "s: " + e.getMessage());
                plugin.getServer().getAsyncScheduler().runDelayed(plugin,
                        task -> deliverRemainderAttempt(playerUuid, remainder, reason, attempt + 1),
                        delaySeconds, java.util.concurrent.TimeUnit.SECONDS);
            } else {
                plugin.getLogger().severe("Failed to deliver remainder to mailbox after "
                        + MAILBOX_MAX_ATTEMPTS + " attempts; player=" + playerUuid
                        + ", amount=" + remainder + ", reason=" + reason + ": " + e.getMessage());
            }
        }
    }

    /**
     * 记录一次玩家之间的直接交易（/trade 界面成交），用于交易历史与第三方插件监听。
     *
     * <p>与市场成交不同，直接交易可能同时涉及多种物品，因此记录里用第一件物品的材质
     * 作为图标，数量与金额则是两侧的合计值。</p>
     */
    public void recordDirectTrade(UUID buyerId, String buyerName,
                                  UUID sellerId, String sellerName,
                                  List<ItemStack> buyerItems, List<ItemStack> sellerItems,
                                  double coins, double tax) {
        int totalItems = 0;
        String itemType = null;

        for (List<ItemStack> group : List.of(buyerItems, sellerItems)) {
            for (ItemStack item : group) {
                if (item == null || item.getType().isAir()) {
                    continue;
                }
                totalItems += item.getAmount();
                if (itemType == null) {
                    itemType = ItemUtil.getTypeId(item);
                }
            }
        }

        // 只交换货币时没有物品可展示，用一个通用材质占位，保证历史界面图标正常
        if (itemType == null) {
            itemType = "chest";
        }

        recordTrade(TradeType.PLAYER_TRADE, buyerId, buyerName, sellerId, sellerName,
                itemType, totalItems, coins, tax);
    }

    private void recordTrade(TradeType type, UUID buyer, String buyerName, UUID seller, String sellerName,
                             String itemType, int amount, double price, double tax) {
        TradeRecord record = new TradeRecord(
                type, buyer, buyerName, seller, sellerName,
                itemType, amount, price, LocalDateTime.now()
        );

        // 异步写入数据库（Paper AsyncScheduler）
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                tradeRecordDAO.insert(record);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to record trade: " + e.getMessage());
            }
        });

        TradeCompleteEvent event = new TradeCompleteEvent(
                type, buyer, buyerName, seller, sellerName,
                itemType, amount, price, tax
        );
        Bukkit.getPluginManager().callEvent(event);

        // 通知 API 监听器
        EasyEconomyAPI.getInstance().fireTradeCompleteEvent(event);
    }
}
