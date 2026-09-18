package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /balancetop 指令 - 查看余额排行榜
 */
public class BalanceTopCommand implements CommandExecutor {

    private final EasyEconomy plugin;

    public BalanceTopCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!plugin.getConfigManager().getBoolean("features.balance-top", true)) {
            plugin.getMessageManager().send(sender, "no-permission");
            return true;
        }

        int limit = plugin.getConfigManager().getInt("balance-top.display-count", 10);
        if (args.length > 0) {
            try {
                limit = Integer.parseInt(args[0]);
                limit = Math.min(limit, 100); // 最大100
            } catch (NumberFormatException e) {
                // use default
            }
        }

        int finalLimit = limit;
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> showTopBalances(sender, finalLimit));
        return true;
    }

    private void showTopBalances(CommandSender sender, int limit) {
        List<Map.Entry<UUID, Double>> topBalances;
        try {
            topBalances = plugin.getDatabaseManager().getBalanceDAO().findTopBalances(limit);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load balance top: " + e.getMessage());
            plugin.getMessageManager().send(sender, "no-history"); // TODO: Add error message
            return;
        }

        if (topBalances.isEmpty()) {
            plugin.getMessageManager().send(sender, "no-history");
            return;
        }

        // 发送标题
        plugin.getMessageManager().send(sender, "balance-top-header");

        // 发送每个条目
        int rank = 1;
        for (Map.Entry<UUID, Double> entry : topBalances) {
            String playerName = getPlayerName(entry.getKey());
            String formattedBalance = plugin.getBalanceManager().getCurrency().format(entry.getValue());

            plugin.getMessageManager().send(sender, "balance-top-entry",
                    "rank", String.valueOf(rank),
                    "player", playerName,
                    "balance", formattedBalance);

            rank++;
        }
    }

    private String getPlayerName(UUID uuid) {
        // 先尝试从缓存获取
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            return player.getName();
        }

        // 尝试从离线玩家获取
        org.bukkit.OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(uuid);
        String name = offlinePlayer.getName();
        return name != null ? name : uuid.toString().substring(0, 8);
    }
}
