package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.database.dao.BalanceDAO;
import net.sakurain.mc.easyeconomy.feature.Feature;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * /balancetop 指令 - 查看余额排行榜。
 *
 * <p>内置货币模式下直接查询余额表；使用 Vault 等外部经济插件时，
 * 本插件会维护一份余额快照（玩家名 + 余额），同样可以列出前十名。</p>
 */
public class BalanceTopCommand implements CommandExecutor {

    private final EasyEconomy plugin;

    public BalanceTopCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!plugin.getFeatures().isEnabled(Feature.BALANCE_TOP)) {
            plugin.getMessageManager().send(sender, "feature-disabled", "feature", Feature.BALANCE_TOP.getDisplayName());
            return true;
        }

        int limit = plugin.getConfigManager().getInt("balance-top.display-count", 10);
        if (args.length > 0) {
            try {
                limit = Math.min(Integer.parseInt(args[0]), 100);
            } catch (NumberFormatException ignored) {
                // 使用默认值
            }
        }

        int finalLimit = Math.max(1, limit);

        if (plugin.getEconomy().isInternal()) {
            loadInternalTop(sender, finalLimit);
        } else {
            loadVaultTop(sender, finalLimit);
        }
        return true;
    }

    /**
     * 内置货币：直接查余额表。
     */
    private void loadInternalTop(CommandSender sender, int limit) {
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            List<Map.Entry<UUID, Double>> topBalances;
            try {
                topBalances = plugin.getDatabaseManager().getBalanceDAO().findTopBalances(limit);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load balance top: " + e.getMessage());
                plugin.getServer().getGlobalRegionScheduler().run(plugin,
                        gt -> plugin.getMessageManager().send(sender, "balance-top-empty"));
                return;
            }

            plugin.getServer().getGlobalRegionScheduler().run(plugin, gt -> {
                if (topBalances.isEmpty()) {
                    plugin.getMessageManager().send(sender, "balance-top-empty");
                    return;
                }

                plugin.getMessageManager().send(sender, "balance-top-header");

                int rank = 1;
                for (Map.Entry<UUID, Double> entry : topBalances) {
                    plugin.getMessageManager().send(sender, "balance-top-entry",
                            "rank", String.valueOf(rank),
                            "player", plugin.getEconomy().playerName(entry.getKey()),
                            "balance", plugin.getEconomy().format(entry.getValue()));
                    rank++;
                }
            });
        });
    }

    /**
     * 外部经济插件（Vault）：读取余额快照，并尽量向外部经济插件核实最新余额。
     */
    private void loadVaultTop(CommandSender sender, int limit) {
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            List<BalanceDAO.BalanceEntry> snapshots;
            try {
                snapshots = plugin.getDatabaseManager().getBalanceDAO().findAllSnapshots();
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load balance snapshots: " + e.getMessage());
                plugin.getServer().getGlobalRegionScheduler().run(plugin,
                        gt -> plugin.getMessageManager().send(sender, "balance-top-empty"));
                return;
            }

            plugin.getServer().getGlobalRegionScheduler().run(plugin, gt -> renderVaultTop(sender, snapshots, limit));
        });
    }

    private void renderVaultTop(CommandSender sender, List<BalanceDAO.BalanceEntry> snapshots, int limit) {
        if (snapshots.isEmpty()) {
            plugin.getMessageManager().send(sender, "balance-top-empty");
            plugin.getMessageManager().send(sender, "balance-top-vault-note",
                    "provider", plugin.getEconomy().provider().name());
            return;
        }

        // 在线玩家实时向外部经济插件查询；离线玩家使用快照，避免大量离线查询拖慢服务器
        boolean refreshAll = plugin.getConfigManager().getBoolean("balance-top.vault-refresh-all", false);
        int maxRefresh = plugin.getConfigManager().getInt("balance-top.vault-max-refresh", 500);

        List<RankEntry> entries = new ArrayList<>(snapshots.size());
        for (BalanceDAO.BalanceEntry snapshot : snapshots) {
            double balance = snapshot.balance();
            Player online = Bukkit.getPlayer(snapshot.uuid());
            if (online != null || refreshAll || snapshots.size() <= maxRefresh) {
                try {
                    balance = plugin.getEconomy().getBalance(snapshot.uuid());
                } catch (Exception ignored) {
                    // 查询失败时退回快照值
                }
            }
            entries.add(new RankEntry(snapshot.uuid(),
                    snapshot.name() != null ? snapshot.name() : plugin.getEconomy().playerName(snapshot.uuid()),
                    balance));
        }

        entries.sort(Comparator.comparingDouble(RankEntry::balance).reversed());

        int count = Math.min(limit, entries.size());
        plugin.getMessageManager().send(sender, "balance-top-header");

        int rank = 1;
        for (int i = 0; i < count; i++) {
            RankEntry entry = entries.get(i);
            plugin.getMessageManager().send(sender, "balance-top-entry",
                    "rank", String.valueOf(rank),
                    "player", entry.name(),
                    "balance", plugin.getEconomy().format(entry.balance()));
            rank++;
        }

        plugin.getMessageManager().send(sender, "balance-top-vault-note",
                "provider", plugin.getEconomy().provider().name());
    }

    /**
     * 排行榜条目。
     */
    private record RankEntry(UUID uuid, String name, double balance) {
    }
}
