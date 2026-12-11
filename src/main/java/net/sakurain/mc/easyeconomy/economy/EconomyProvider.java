package net.sakurain.mc.easyeconomy.economy;

import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * 经济实现抽象层。
 * 内置货币系统与 Vault 等外部经济插件都实现这一接口，
 * 业务代码只依赖本接口，从而可以在配置中自由切换经济来源。
 */
public interface EconomyProvider {

    /**
     * 实现名称，用于日志与 /shop show。
     */
    String name();

    /**
     * 该实现当前是否可用。
     */
    boolean isEnabled();

    /**
     * 查询余额。
     */
    double getBalance(UUID uuid);

    /**
     * 余额是否足够。
     */
    boolean has(UUID uuid, double amount);

    /**
     * 扣款。余额不足或失败返回 false。
     */
    boolean withdraw(UUID uuid, double amount, String reason);

    /**
     * 存款。
     *
     * @return 实际存入的金额（受余额上限限制时可能小于 amount）
     */
    double deposit(UUID uuid, double amount, String reason);

    /**
     * 直接设置余额（管理操作）。
     */
    boolean setBalance(UUID uuid, double amount, String reason);

    /**
     * 玩家间转账。失败返回 false。
     */
    boolean transfer(UUID from, UUID to, double amount, String reason);

    /**
     * 目标账户是否还能接收指定金额（用于提前拦截余额上限导致的少额转账）。
     */
    boolean canReceive(UUID uuid, double amount);

    /**
     * 单账户余额上限。
     */
    double maxBalance();

    /**
     * 格式化金额，例如 "⛁1,234"。
     */
    String format(double amount);

    /**
     * 格式化金额并附带货币名称，例如 "1,234 金币"。
     */
    String formatWithName(double amount);

    /**
     * 货币名称（单数），用于界面展示。
     */
    String currencyName();

    /**
     * 货币符号，用于界面图标与提示。
     */
    String currencySymbol();

    /**
     * 玩家进入服务器时的准备动作（内置实现需要加载余额缓存）。
     */
    void loadPlayer(UUID uuid);

    /**
     * 玩家离开服务器时的收尾动作。
     */
    void unloadPlayer(UUID uuid);

    /**
     * 关服前的最终持久化。
     */
    void shutdown();

    /**
     * 便捷方法。
     */
    default double getBalance(Player player) {
        return getBalance(player.getUniqueId());
    }

    default boolean has(Player player, double amount) {
        return has(player.getUniqueId(), amount);
    }

    default boolean withdraw(Player player, double amount, String reason) {
        return withdraw(player.getUniqueId(), amount, reason);
    }

    default double deposit(Player player, double amount, String reason) {
        return deposit(player.getUniqueId(), amount, reason);
    }
}
