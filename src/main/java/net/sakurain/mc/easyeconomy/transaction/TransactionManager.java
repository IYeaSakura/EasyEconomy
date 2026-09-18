package net.sakurain.mc.easyeconomy.transaction;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.api.events.TradeCompleteEvent;
import net.sakurain.mc.easyeconomy.currency.BalanceManager;
import net.sakurain.mc.easyeconomy.database.DatabaseManager;
import net.sakurain.mc.easyeconomy.database.dao.MailboxDAO;
import net.sakurain.mc.easyeconomy.database.dao.PlayerListingDAO;
import net.sakurain.mc.easyeconomy.database.dao.TradeRecordDAO;
import net.sakurain.mc.easyeconomy.model.ListingStatus;
import net.sakurain.mc.easyeconomy.model.MailboxEntry;
import net.sakurain.mc.easyeconomy.model.MailboxType;
import net.sakurain.mc.easyeconomy.model.PlayerListing;
import net.sakurain.mc.easyeconomy.model.TradeRecord;
import net.sakurain.mc.easyeconomy.model.TradeType;
import net.sakurain.mc.easyeconomy.util.InventoryUtil;
import net.sakurain.mc.easyeconomy.util.ItemUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * 交易管理器。
 * 所有交易操作使用虚拟货币（BalanceManager），不再操作物品货币。
 */
public class TransactionManager {

    private final EasyEconomy plugin;
    private final BalanceManager balanceManager;
    private final DatabaseManager databaseManager;
    private final PlayerListingDAO listingDAO;
    private final TradeRecordDAO tradeRecordDAO;
    private final MailboxDAO mailboxDAO;

    public TransactionManager(EasyEconomy plugin) {
        this.plugin = plugin;
        this.balanceManager = plugin.getBalanceManager();
        this.databaseManager = plugin.getDatabaseManager();
        this.listingDAO = databaseManager.getPlayerListingDAO();
        this.tradeRecordDAO = databaseManager.getTradeRecordDAO();
        this.mailboxDAO = databaseManager.getMailboxDAO();
    }

    // ==================== 系统收购（玩家卖给系统） ====================

    public TransactionResult systemBuy(Player player, String itemType, int amount, double reward) {
        Material material = Material.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }

        int available = InventoryUtil.countItems(player, material);
        if (available < amount) {
            return TransactionResult.fail("not-enough-items", "amount", String.valueOf(amount));
        }

        InventoryUtil.removeItems(player, material, amount);

        // 使用虚拟货币存款
        double actualDeposit = balanceManager.deposit(player.getUniqueId(), reward, "System buy: " + itemType);

        recordTrade(TradeType.SYSTEM_BUY, null, null, player.getUniqueId(), player.getName(), itemType, amount, reward);

        return TransactionResult.success("buy-success",
                "amount", String.valueOf(amount),
                "item", material.name().toLowerCase(),
                "reward", balanceManager.getCurrency().format(actualDeposit));
    }

    public TransactionResult systemBuyMax(Player player, String itemType, int amountPerTrade, double rewardPerTrade) {
        Material material = Material.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }

        int available = InventoryUtil.countItems(player, material);
        if (available < amountPerTrade) {
            return TransactionResult.fail("not-enough-items", "amount", String.valueOf(amountPerTrade));
        }

        int maxSets = available / amountPerTrade;
        int totalAmount = maxSets * amountPerTrade;
        double totalReward = maxSets * rewardPerTrade;

        InventoryUtil.removeItems(player, material, totalAmount);
        double actualDeposit = balanceManager.deposit(player.getUniqueId(), totalReward, "System buy max: " + itemType);

        recordTrade(TradeType.SYSTEM_BUY, null, null, player.getUniqueId(), player.getName(), itemType, totalAmount, totalReward);

        return TransactionResult.success("buy-success",
                "amount", String.valueOf(totalAmount),
                "item", material.name().toLowerCase(),
                "reward", balanceManager.getCurrency().format(actualDeposit));
    }

    // ==================== 系统出售（玩家从系统购买） ====================

    public TransactionResult systemSell(Player player, String itemType, int amount, double cost) {
        Material material = Material.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }

        if (!balanceManager.has(player.getUniqueId(), cost)) {
            return TransactionResult.fail("not-enough-currency", "amount", balanceManager.getCurrency().format(cost));
        }

        if (!InventoryUtil.canHold(player, material, amount)) {
            return TransactionResult.fail("inventory-full");
        }

        if (!balanceManager.withdraw(player.getUniqueId(), cost, "System sell: " + itemType)) {
            return TransactionResult.fail("not-enough-currency", "amount", balanceManager.getCurrency().format(cost));
        }

        player.getInventory().addItem(new ItemStack(material, amount));
        recordTrade(TradeType.SYSTEM_SELL, player.getUniqueId(), player.getName(), null, null, itemType, amount, cost);

        return TransactionResult.success("sell-success",
                "amount", String.valueOf(amount),
                "item", itemType,
                "cost", balanceManager.getCurrency().format(cost));
    }

    public TransactionResult systemSellMax(Player player, String itemType, int amountPerTrade, double costPerTrade) {
        Material material = Material.matchMaterial(itemType);
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }

        double balance = balanceManager.getBalance(player.getUniqueId());
        if (balance < costPerTrade) {
            return TransactionResult.fail("not-enough-currency", "amount", balanceManager.getCurrency().format(costPerTrade));
        }

        int maxByBalance = (int) (balance / costPerTrade);
        int maxByInventory = InventoryUtil.getFreeSpace(player, material) / amountPerTrade;
        int maxSets = Math.min(maxByBalance, maxByInventory);

        if (maxSets <= 0) {
            return TransactionResult.fail(maxByBalance <= 0 ? "not-enough-currency" : "inventory-full");
        }

        int totalAmount = maxSets * amountPerTrade;
        double totalCost = maxSets * costPerTrade;

        if (!balanceManager.withdraw(player.getUniqueId(), totalCost, "System sell max: " + itemType)) {
            return TransactionResult.fail("not-enough-currency", "amount", balanceManager.getCurrency().format(totalCost));
        }

        player.getInventory().addItem(new ItemStack(material, totalAmount));
        recordTrade(TradeType.SYSTEM_SELL, player.getUniqueId(), player.getName(), null, null, itemType, totalAmount, totalCost);

        return TransactionResult.success("sell-success",
                "amount", String.valueOf(totalAmount),
                "item", itemType,
                "cost", balanceManager.getCurrency().format(totalCost));
    }

    // ==================== 玩家市场交易 ====================

    public TransactionResult playerTrade(Player buyer, int listingId) {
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

        double price = listing.getPrice();
        if (!balanceManager.has(buyer.getUniqueId(), price)) {
            return TransactionResult.fail("not-enough-currency", "amount", balanceManager.getCurrency().format(price));
        }

        Material material = Material.matchMaterial(listing.getItemType());
        if (material == null) {
            return TransactionResult.fail("listing-not-found");
        }

        if (!InventoryUtil.canHold(buyer, material, listing.getItemAmount())) {
            return TransactionResult.fail("inventory-full");
        }

        // 扣买家钱
        if (!balanceManager.withdraw(buyer.getUniqueId(), price, "Player trade purchase: listing #" + listingId)) {
            return TransactionResult.fail("not-enough-currency", "amount", balanceManager.getCurrency().format(price));
        }

        // 给买家物品
        buyer.getInventory().addItem(new ItemStack(material, listing.getItemAmount()));

        // 给卖家钱（在线直接到账，离线存信箱）
        Player seller = Bukkit.getPlayer(listing.getSeller());
        if (seller != null && seller.isOnline()) {
            balanceManager.deposit(seller.getUniqueId(), price, "Player trade sale: listing #" + listingId);
        } else {
            try {
                mailboxDAO.depositCurrency(listing.getSeller(), (long) price);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to deposit seller currency to mailbox: " + e.getMessage());
            }
        }

        try {
            listingDAO.updateStatus(listing.getId(), ListingStatus.SOLD);
            recordTrade(TradeType.PLAYER_TRADE, buyer.getUniqueId(), buyer.getName(),
                    listing.getSeller(), listing.getSellerName(), listing.getItemType(),
                    listing.getItemAmount(), price);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to update listing status: " + e.getMessage());
        }

        return TransactionResult.success("listing-purchased",
                "seller", listing.getSellerName(),
                "item", listing.getItemType());
    }

    public TransactionResult cancelListing(Player seller, int listingId) {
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

        Material material = Material.matchMaterial(listing.getItemType());
        if (material != null) {
            MailboxEntry entry = new MailboxEntry(
                    seller.getUniqueId(),
                    MailboxType.ITEM,
                    listing.getItemType(),
                    listing.getItemAmount(),
                    0,
                    false,
                    LocalDateTime.now()
            );
            try {
                mailboxDAO.insert(entry);
                listingDAO.updateStatus(listing.getId(), ListingStatus.CANCELLED);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to cancel listing: " + e.getMessage());
                return TransactionResult.fail("listing-not-found");
            }
        }

        return TransactionResult.success("listing-cancelled");
    }

    public TransactionResult createListing(Player seller, ItemStack item, double price) {
        if (item == null || item.getType().isAir()) {
            return TransactionResult.fail("hand-empty");
        }

        int maxListings = plugin.getConfigManager().getInt("trade.market.max-listings-per-player", 8);
        try {
            if (listingDAO.countActiveBySeller(seller.getUniqueId()) >= maxListings) {
                return TransactionResult.fail("max-listings", "max", String.valueOf(maxListings));
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to count listings: " + e.getMessage());
        }

        String itemType = ItemUtil.getTypeId(item);
        int amount = item.getAmount();

        PlayerListing listing = new PlayerListing(
                seller.getUniqueId(),
                seller.getName(),
                itemType,
                amount,
                price,
                LocalDateTime.now(),
                ListingStatus.ACTIVE
        );

        try {
            listingDAO.insert(listing);
            item.setAmount(0);
            seller.getInventory().setItemInMainHand(null);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to create listing: " + e.getMessage());
            return TransactionResult.fail("listing-not-found");
        }

        return TransactionResult.success("listing-created",
                "amount", String.valueOf(amount),
                "item", itemType,
                "price", balanceManager.getCurrency().format(price));
    }

    // ==================== 内部方法 ====================

    private void recordTrade(TradeType type, UUID buyer, String buyerName, UUID seller, String sellerName,
                             String itemType, int amount, double price) {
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

        // 触发事件
        TradeCompleteEvent event = new TradeCompleteEvent(
                type, buyer, buyerName, seller, sellerName,
                itemType, amount, price, 0 // tax = 0 for now
        );
        Bukkit.getPluginManager().callEvent(event);

        // 通知 API 监听器
        net.sakurain.mc.easyeconomy.api.EasyEconomyAPI.getInstance().fireTradeCompleteEvent(event);
    }
}
