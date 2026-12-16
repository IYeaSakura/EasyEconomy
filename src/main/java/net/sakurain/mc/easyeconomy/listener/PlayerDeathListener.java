package net.sakurain.mc.easyeconomy.listener;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 死亡惩罚：玩家死亡时随机扣除一定数量的货币，余额不足时扣到 0 为止。
 *
 * <p>金额范围与开关在 config.yml 的 death-penalty 节点配置，默认每次 300-500。
 * 扣款走当前经济来源（内置 / Vault），因此外部经济插件模式下同样生效。</p>
 */
public class PlayerDeathListener implements Listener {

    private final EasyEconomy plugin;

    public PlayerDeathListener(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!plugin.getConfigManager().getBoolean("death-penalty.enabled", true)) {
            return;
        }

        Player player = event.getEntity();

        if (plugin.getConfigManager().getBoolean("death-penalty.ignore-creative", true)) {
            GameMode mode = player.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
                return;
            }
        }

        String exempt = plugin.getConfigManager().getString("death-penalty.exempt-permission", "");
        if (exempt != null && !exempt.isBlank() && player.hasPermission(exempt.trim())) {
            return;
        }

        applyPenalty(player, 0);
    }

    /**
     * 扣一次死亡惩罚。内置货币余额尚未从数据库加载完成时，主线程读取会得到 0，
     * 这里延迟重试几次等加载完成，避免因为加载竞态跳过惩罚。
     */
    private void applyPenalty(Player player, int attempt) {
        if (!plugin.isEnabled() || !player.isOnline()) {
            return;
        }
        if (plugin.getEconomy().isInternal()
                && !plugin.getBalanceManager().isLoaded(player.getUniqueId())) {
            if (attempt < 5) {
                plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin,
                        task -> applyPenalty(player, attempt + 1), 20L);
            }
            return;
        }

        double balance = plugin.getEconomy().getBalance(player.getUniqueId());
        if (!Double.isFinite(balance) || balance <= 0) {
            return;
        }

        double min = Math.max(0.0, plugin.getConfigManager().getDouble("death-penalty.min", 300.0));
        double max = plugin.getConfigManager().getDouble("death-penalty.max", 500.0);
        if (!Double.isFinite(min) || !Double.isFinite(max) || max <= 0) {
            return;
        }
        if (max < min) {
            double swap = min;
            min = max;
            max = swap;
        }

        double deduction = Math.min(randomAmount(min, max), balance);
        if (!Double.isFinite(deduction) || deduction <= 0) {
            return;
        }

        if (!plugin.getEconomy().withdraw(player.getUniqueId(), deduction, "death-penalty")) {
            return;
        }

        double remaining = Math.max(0.0, plugin.getEconomy().getBalance(player.getUniqueId()));
        plugin.getMessageManager().send(player, "death-penalty-deducted",
                "amount", plugin.getEconomy().format(deduction),
                "balance", plugin.getEconomy().format(remaining));
    }

    /**
     * 在 [min, max] 之间取一个扣除金额。
     * 两端都是整数时按整数闭区间随机（默认 300-500 都能取到）；
     * 配置了小数时随机后保留两位，避免出现一长串浮点尾数。
     */
    private double randomAmount(double min, double max) {
        boolean wholeNumbers = min == Math.rint(min) && max == Math.rint(max);
        if (wholeNumbers) {
            long low = (long) Math.ceil(min);
            long high = (long) Math.floor(max);
            if (low >= high) {
                return low;
            }
            return ThreadLocalRandom.current().nextLong(low, high + 1);
        }
        double rolled = ThreadLocalRandom.current().nextDouble(min, max);
        return Math.round(rolled * 100.0) / 100.0;
    }
}
