package net.sakurain.mc.easyeconomy.api;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.api.events.TradeCompleteEvent;
import net.sakurain.mc.easyeconomy.api.events.TradeListener;
import net.sakurain.mc.easyeconomy.currency.BalanceManager;
import net.sakurain.mc.easyeconomy.currency.Currency;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * EasyEconomy 对外 API。
 * 供其他插件调用，提供货币操作、格式化、事件监听等功能。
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

    // ==================== 货币操作 ====================

    /**
     * 获取玩家余额。
     */
    public double getBalance(UUID playerUuid) {
        return getBalanceManager().getBalance(playerUuid);
    }

    /**
     * 获取玩家余额。
     */
    public double getBalance(Player player) {
        return getBalanceManager().getBalance(player.getUniqueId());
    }

    /**
     * 检查玩家是否有足够余额。
     */
    public boolean has(UUID playerUuid, double amount) {
        return getBalanceManager().has(playerUuid, amount);
    }

    /**
     * 从玩家账户扣款。
     *
     * @return 是否成功（余额不足时返回 false）
     */
    public boolean withdraw(UUID playerUuid, double amount, String reason) {
        return getBalanceManager().withdraw(playerUuid, amount, reason);
    }

    /**
     * 给玩家存款。
     *
     * @return 实际存入金额
     */
    public double deposit(UUID playerUuid, double amount, String reason) {
        return getBalanceManager().deposit(playerUuid, amount, reason);
    }

    /**
     * 设置玩家余额（管理员操作）。
     */
    public boolean setBalance(UUID playerUuid, double amount, String reason) {
        return getBalanceManager().setBalance(playerUuid, amount, reason);
    }

    /**
     * 转账。
     */
    public boolean transfer(UUID from, UUID to, double amount, String reason) {
        return getBalanceManager().transfer(from, to, amount, reason);
    }

    // ==================== 格式化 ====================

    /**
     * 格式化金额显示，如 "⛁1,234"
     */
    public String format(double amount) {
        return getCurrency().format(amount);
    }

    /**
     * 格式化金额并附带货币名称，如 "1,234 金币"
     */
    public String formatWithName(double amount) {
        return getCurrency().formatWithName(amount);
    }

    /**
     * 获取货币配置。
     */
    public Currency getCurrency() {
        return getBalanceManager().getCurrency();
    }

    // ==================== 事件监听 ====================

    /**
     * 注册交易监听器。
     */
    public void registerTradeListener(TradeListener listener) {
        if (!tradeListeners.contains(listener)) {
            tradeListeners.add(listener);
        }
    }

    /**
     * 取消注册交易监听器。
     */
    public void unregisterTradeListener(TradeListener listener) {
        tradeListeners.remove(listener);
    }

    /**
     * 获取所有已注册的交易监听器。
     */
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

    // ==================== 内部方法 ====================

    private BalanceManager getBalanceManager() {
        return plugin.getBalanceManager();
    }
}
