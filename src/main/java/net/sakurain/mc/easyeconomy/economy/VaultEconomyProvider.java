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

    /** 底层 Vault Economy 服务实例（供 /easyeconomy info 展示详细信息）。 */
    public Economy economy() {
        return economy;
    }

    /** 底层经济实现的完整类名，例如 EssentialsX 的 Economy 实现类。 */
    public String economyImplementationClass() {
        return economy.getClass().getName();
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
            // 直接查询而不先用 hasAccount 短路：部分 Vault 2.x 包装实现/离线玩家账户判定
            // 会误报「没有账户」，从而把真实余额显示成 0。没有账户时 getBalance 本身返回 0 或抛异常。
            double balance = economy.getBalance(player(uuid));
            return Double.isFinite(balance) ? balance : 0.0;
        } catch (Exception e) {
            return 0.0;
        }
    }

    @Override
    public boolean has(UUID uuid, double amount) {
        if (!Double.isFinite(amount)) return false;
        if (amount <= 0) return true;
        try {
            return economy.has(player(uuid), amount);
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean withdraw(UUID uuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount < 0) {
            return false;
        }
        if (amount == 0) {
            return true;
        }
        try {
            return economy.withdrawPlayer(player(uuid), amount).transactionSuccess();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public double deposit(UUID uuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount <= 0) {
            return 0;
        }
        try {
            OfflinePlayer player = player(uuid);
            if (!economy.hasAccount(player)) {
                economy.createPlayerAccount(player);
            }
            EconomyResponse response = economy.depositPlayer(player, amount);
            if (!response.transactionSuccess()) {
                return 0.0;
            }
            return Double.isFinite(response.amount) ? response.amount : 0.0;
        } catch (Exception e) {
            return 0.0;
        }
    }

    @Override
    public boolean setBalance(UUID uuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount < 0) {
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
        if (!Double.isFinite(amount) || amount <= 0 || from.equals(to)) {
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

    /** 匹配结果里已经带小数位（1~2 位，且后面不再跟数字）的情况，兼容 . 与 , 两种小数点。 */
    private static final java.util.regex.Pattern DECIMAL_PART =
            java.util.regex.Pattern.compile("[.,]\\d{1,2}(?!\\d)");

    @Override
    public String format(double amount) {
        try {
            String formatted = economy.format(amount);
            if (formatted == null || formatted.isEmpty()) {
                return StringUtil.formatAmount(amount);
            }
            // 部分经济插件的格式化会把小数直接抹掉（0.02 → "0 金币"、1.5 → "2 金币"），
            // 检测到小数丢失时把结果里的数字片段整体换成按实际金额格式化的数字，
            // 保留外部插件的前后缀（货币名 / 符号），避免拼成 "0 金币.02" 这种错误位置。
            if (StringUtil.hasFraction(amount) && !DECIMAL_PART.matcher(formatted).find()) {
                return StringUtil.replaceNumberToken(formatted, StringUtil.formatAmount(amount));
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
