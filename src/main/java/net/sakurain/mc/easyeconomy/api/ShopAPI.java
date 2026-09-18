package net.sakurain.mc.easyeconomy.api;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.api.events.TradeListener;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 旧版 API 兼容层。
 * @deprecated 请使用 {@link EasyEconomyAPI} 替代。
 */
@Deprecated
public class ShopAPI {

    private static final List<TradeListener> tradeListeners = new ArrayList<>();

    public static double getBalance(Player player) {
        return EasyEconomy.getInstance().getBalanceManager().getBalance(player.getUniqueId());
    }

    public static boolean withdraw(Player player, double amount) {
        return EasyEconomy.getInstance().getBalanceManager().withdraw(player.getUniqueId(), amount, "API withdraw");
    }

    public static double deposit(Player player, double amount) {
        return EasyEconomy.getInstance().getBalanceManager().deposit(player.getUniqueId(), amount, "API deposit");
    }

    public static void registerTradeListener(TradeListener listener) {
        tradeListeners.add(listener);
        EasyEconomyAPI.getInstance().registerTradeListener(listener);
    }

    public static void unregisterTradeListener(TradeListener listener) {
        tradeListeners.remove(listener);
        EasyEconomyAPI.getInstance().unregisterTradeListener(listener);
    }

    public static List<TradeListener> getTradeListeners() {
        return new ArrayList<>(tradeListeners);
    }
}
