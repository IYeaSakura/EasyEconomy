package net.sakurain.mc.easyeconomy.economy;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;

/**
 * Vault 经济实现。
 * 通过 Vault 提供的 Economy 服务把余额、存取款交给服务端已有的经济插件
 * （EssentialsX、CMI、Craftconomy 等），插件自身不再保存余额。
 */
public class VaultEconomyProvider implements EconomyProvider {

    private final Economy economy;

    private VaultEconomyProvider(Economy economy) {
        this.economy = economy;
    }

    /**
     * 尝试挂接 Vault。未安装 Vault 或没有注册经济实现时返回 null。
     */
    public static VaultEconomyProvider tryHook() {
        if (Bukkit.getPluginManager().getPlugin("Vault") == null) {
            return null;
        }
        RegisteredServiceProvider<Economy> registration =
                Bukkit.getServicesManager().getRegistration(Economy.class);
        if (registration == null || registration.getProvider() == null) {
            return null;
        }
        Economy economy = registration.getProvider();
        if (!economy.isEnabled()) {
            return null;
        }
        return new VaultEconomyProvider(economy);
    }

    @Override
    public String name() {
        return "VAULT:" + economy.getName();
    }

    @Override
    public boolean isEnabled() {
        return economy.isEnabled();
    }

    private OfflinePlayer player(UUID uuid) {
        return Bukkit.getOfflinePlayer(uuid);
    }

    @Override
    public double getBalance(UUID uuid) {
        try {
            OfflinePlayer player = player(uuid);
            if (!economy.hasAccount(player)) {
                return 0.0;
            }
            return economy.getBalance(player);
        } catch (Exception e) {
            return 0.0;
        }
    }

    @Override
    public boolean has(UUID uuid, double amount) {
        try {
            return economy.has(player(uuid), amount);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean withdraw(UUID uuid, double amount, String reason) {
        try {
            return economy.withdrawPlayer(player(uuid), amount).transactionSuccess();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public double deposit(UUID uuid, double amount, String reason) {
        if (amount <= 0) {
            return 0;
        }
        try {
            OfflinePlayer player = player(uuid);
            if (!economy.hasAccount(player)) {
                economy.createPlayerAccount(player);
            }
            EconomyResponse response = economy.depositPlayer(player, amount);
            return response.transactionSuccess() ? response.amount : 0.0;
        } catch (Exception e) {
            return 0.0;
        }
    }

    @Override
    public boolean setBalance(UUID uuid, double amount, String reason) {
        if (amount < 0) {
            return false;
        }
        double current = getBalance(uuid);
        if (current == amount) {
            return true;
        }
        if (amount > current) {
            return deposit(uuid, amount - current, reason) > 0;
        }
        return withdraw(uuid, current - amount, reason);
    }

    @Override
    public boolean transfer(UUID from, UUID to, double amount, String reason) {
        if (amount <= 0 || from.equals(to)) {
            return false;
        }
        if (!withdraw(from, amount, reason)) {
            return false;
        }
        double deposited = deposit(to, amount, reason);
        if (deposited < amount) {
            // 对方入账失败时回滚，避免货币凭空消失
            deposit(from, amount - deposited, "rollback: " + reason);
            return false;
        }
        return true;
    }

    @Override
    public boolean canReceive(UUID uuid, double amount) {
        return true;
    }

    @Override
    public double maxBalance() {
        return Double.MAX_VALUE;
    }

    @Override
    public String format(double amount) {
        try {
            String formatted = economy.format(amount);
            // 部分经济插件的格式化会把小数直接抹成整数（0.1 → 0），
            // 这里检测到小数丢失时补回来，保证价格显示准确
            if (StringUtil.hasFraction(amount) && formatted != null && !formatted.contains(".")) {
                return formatted + StringUtil.fractionPart(amount);
            }
            return formatted;
        } catch (Exception e) {
            return StringUtil.formatAmount(amount);
        }
    }

    @Override
    public String formatWithName(double amount) {
        return format(amount);
    }

    @Override
    public String currencyName() {
        try {
            String name = economy.currencyNamePlural();
            return name == null || name.isEmpty() ? "Money" : name;
        } catch (Exception e) {
            return "Money";
        }
    }

    @Override
    public String currencySymbol() {
        try {
            String name = economy.currencyNameSingular();
            return name == null ? "" : name;
        } catch (Exception e) {
            return "";
        }
    }

    @Override
    public void loadPlayer(UUID uuid) {
        // 余额由外部经济插件管理，这里无需预热
    }

    @Override
    public void unloadPlayer(UUID uuid) {
        // 无缓存需要清理
    }

    @Override
    public void shutdown() {
        // 无本地余额需要写入
    }
}
