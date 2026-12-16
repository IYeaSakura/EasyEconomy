package net.sakurain.mc.easyeconomy.economy;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.currency.BalanceManager;

import java.sql.SQLException;
import java.util.UUID;

/**
 * 内置货币系统实现：包装 {@link BalanceManager}。
 * 余额保存在插件自己的数据库里，不依赖任何外部插件。
 */
public class InternalEconomyProvider implements EconomyProvider {

    private final BalanceManager balanceManager;

    public InternalEconomyProvider(BalanceManager balanceManager) {
        this.balanceManager = balanceManager;
    }

    public BalanceManager getBalanceManager() {
        return balanceManager;
    }

    @Override
    public String name() {
        return "INTERNAL";
    }

    @Override
    public boolean isEnabled() {
        return balanceManager != null;
    }

    @Override
    public double getBalance(UUID uuid) {
        return balanceManager.getBalance(uuid);
    }

    @Override
    public boolean has(UUID uuid, double amount) {
        return balanceManager.has(uuid, amount);
    }

    @Override
    public boolean withdraw(UUID uuid, double amount, String reason) {
        return balanceManager.withdraw(uuid, amount, reason);
    }

    @Override
    public double deposit(UUID uuid, double amount, String reason) {
        return balanceManager.deposit(uuid, amount, reason);
    }

    @Override
    public boolean setBalance(UUID uuid, double amount, String reason) {
        return balanceManager.setBalance(uuid, amount, reason);
    }

    @Override
    public boolean transfer(UUID from, UUID to, double amount, String reason) {
        return balanceManager.transfer(from, to, amount, reason);
    }

    @Override
    public boolean canReceive(UUID uuid, double amount) {
        // 余额未加载完成时不误判可接收额度；同时触发异步加载供后续调用使用
        if (!balanceManager.isLoaded(uuid)) {
            return false;
        }
        return getBalance(uuid) + amount <= maxBalance() + 1.0E-6;
    }

    /**
     * 入账并把因余额上限未入账的部分转入信箱，保证金额不会蒸发。
     *
     * @return 已入账或已进入信箱的总金额（正常情况下等于 amount）
     */
    public double depositWithMailbox(UUID uuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount <= 0) {
            return 0;
        }
        double paid = balanceManager.deposit(uuid, amount, reason);
        double remainder = amount - paid;
        if (remainder > 1.0E-6) {
            EasyEconomy plugin = EasyEconomy.getInstance();
            if (plugin != null && plugin.isEnabled()) {
                plugin.getServer().getAsyncScheduler().runNow(plugin,
                        task -> deliverMailboxRemainder(plugin, uuid, remainder, 1));
                return amount;
            }
        }
        return paid;
    }

    private static final int MAILBOX_MAX_ATTEMPTS = 5;

    /**
     * 把余额上限溢出的金额写入信箱；数据库暂时失败时重试，最终失败时记录完整信息，避免静默丢钱。
     */
    private void deliverMailboxRemainder(EasyEconomy plugin, UUID uuid, double remainder, int attempt) {
        try {
            plugin.getDatabaseManager().getMailboxDAO().depositCurrency(uuid, remainder);
        } catch (SQLException e) {
            if (attempt < MAILBOX_MAX_ATTEMPTS && plugin.isEnabled()) {
                long delaySeconds = 5L * attempt;
                plugin.getLogger().warning("Failed to deliver remainder to mailbox for " + uuid
                        + " (attempt " + attempt + "/" + MAILBOX_MAX_ATTEMPTS + "), retrying in "
                        + delaySeconds + "s: " + e.getMessage());
                plugin.getServer().getAsyncScheduler().runDelayed(plugin,
                        task -> deliverMailboxRemainder(plugin, uuid, remainder, attempt + 1),
                        delaySeconds, java.util.concurrent.TimeUnit.SECONDS);
            } else {
                plugin.getLogger().severe("Failed to deliver remainder to mailbox after "
                        + MAILBOX_MAX_ATTEMPTS + " attempts; player=" + uuid
                        + ", amount=" + remainder + ": " + e.getMessage());
            }
        }
    }

    @Override
    public double maxBalance() {
        return balanceManager.getCurrency().getMaxBalance();
    }

    @Override
    public String format(double amount) {
        return balanceManager.getCurrency().format(amount);
    }

    @Override
    public String formatWithName(double amount) {
        return balanceManager.getCurrency().formatWithName(amount);
    }

    @Override
    public String currencyName() {
        return balanceManager.getCurrency().getDisplayName();
    }

    @Override
    public String currencySymbol() {
        return balanceManager.getCurrency().getSymbol();
    }

    @Override
    public void loadPlayer(UUID uuid) {
        balanceManager.loadPlayer(uuid);
    }

    @Override
    public void unloadPlayer(UUID uuid) {
        balanceManager.unloadPlayer(uuid);
    }

    @Override
    public void shutdown() {
        balanceManager.shutdown();
    }
}
