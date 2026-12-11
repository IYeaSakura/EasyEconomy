package net.sakurain.mc.easyeconomy.economy;

import net.sakurain.mc.easyeconomy.currency.BalanceManager;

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
        return getBalance(uuid) + amount <= maxBalance() + 1.0E-6;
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
