package net.sakurain.mc.easyeconomy.api;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.api.events.TradeCompleteEvent;
import net.sakurain.mc.easyeconomy.api.events.TradeListener;
import net.sakurain.mc.easyeconomy.currency.Currency;
import net.sakurain.mc.easyeconomy.economy.EconomyProvider;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * EasyEconomy 对外 API。
 * 货币操作统一走当前生效的经济实现（内置货币或 Vault），因此调用方无需关心后端。
 */
public final class EasyEconomyAPI {

    private static EasyEconomyAPI instance;
    private final EasyEconomy plugin;
    private final List<TradeListener> tradeListeners = new ArrayList<>();

    private EasyEconomyAPI(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    public static EasyEconomyAPI getInstance() {
        if (instance == null) {
            instance = new EasyEconomyAPI(EasyEconomy.getInstance());
        }
        return instance;
    }

    /**
     * 当前经济实现名称，例如 INTERNAL 或 VAULT:Essentials。
     */
    public String getProviderName() {
        return provider().name();
    }

    private EconomyProvider provider() {
        return plugin.getEconomy().provider();
    }

    // ==================== 货币操作 ====================

    public double getBalance(UUID playerUuid) {
        return plugin.getEconomy().getBalance(playerUuid);
    }

    public double getBalance(Player player) {
        return plugin.getEconomy().getBalance(player.getUniqueId());
    }

    public boolean has(UUID playerUuid, double amount) {
        return plugin.getEconomy().has(playerUuid, amount);
    }

    public boolean withdraw(UUID playerUuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount <= 0) {
            return false;
        }
        return plugin.getEconomy().withdraw(playerUuid, amount, reason);
    }

    public double deposit(UUID playerUuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount <= 0) {
            return 0;
        }
        return plugin.getEconomy().deposit(playerUuid, amount, reason);
    }

    public boolean setBalance(UUID playerUuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount < 0) {
            return false;
        }
        return plugin.getEconomy().setBalance(playerUuid, amount, reason);
    }

    public boolean transfer(UUID from, UUID to, double amount, String reason) {
        if (!Double.isFinite(amount) || amount <= 0) {
            return false;
        }
        return plugin.getEconomy().transfer(from, to, amount, reason);
    }

    // ==================== 格式化 ====================

    /**
     * 格式化金额显示，如 "⛁1,234"。
     */
    public String format(double amount) {
        return provider().format(amount);
    }

    /**
     * 格式化金额并附带货币名称，如 "1,234 金币"。
     */
    public String formatWithName(double amount) {
        return provider().formatWithName(amount);
    }

    /**
     * 内置货币定义。使用 Vault 时返回的仍是配置里的货币定义，仅用于展示。
     */
    public Currency getCurrency() {
        return plugin.getBalanceManager().getCurrency();
    }

    // ==================== 事件监听 ====================

    public void registerTradeListener(TradeListener listener) {
        if (!tradeListeners.contains(listener)) {
            tradeListeners.add(listener);
        }
    }

    public void unregisterTradeListener(TradeListener listener) {
        tradeListeners.remove(listener);
    }

    public List<TradeListener> getTradeListeners() {
        return new ArrayList<>(tradeListeners);
    }

    /**
     * 触发交易完成事件（内部使用）。
     */
    public void fireTradeCompleteEvent(TradeCompleteEvent event) {
        for (TradeListener listener : new ArrayList<>(tradeListeners)) {
            try {
                switch (event.getTradeType()) {
                    case SYSTEM_BUY -> listener.onSystemBuy(
                            plugin.getServer().getPlayer(event.getSeller()),
                            event.getItemType(), event.getItemAmount(), (long) event.getPrice());
                    case SYSTEM_SELL -> listener.onSystemSell(
                            plugin.getServer().getPlayer(event.getBuyer()),
                            event.getItemType(), event.getItemAmount(), (long) event.getPrice());
                    case PLAYER_TRADE -> listener.onPlayerTrade(
                            plugin.getServer().getPlayer(event.getBuyer()),
                            plugin.getServer().getPlayer(event.getSeller()),
                            event.getItemType(), event.getItemAmount(), (long) event.getPrice());
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Trade listener error: " + e.getMessage());
            }
        }
    }
}
