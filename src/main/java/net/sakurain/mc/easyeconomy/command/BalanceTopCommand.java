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
import java.util.LinkedHashMap;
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
        // 在主线程先取一份在线玩家内存缓存快照（ConcurrentHashMap，只读）
        Map<UUID, Double> onlineBalances = new LinkedHashMap<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            Double balance = plugin.getBalanceManager().getCachedBalance(online.getUniqueId());
            if (balance != null && Double.isFinite(balance)) {
                onlineBalances.put(online.getUniqueId(), balance);
            }
        }

        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            List<Map.Entry<UUID, Double>> dbTop;
            try {
                dbTop = plugin.getDatabaseManager().getBalanceDAO().findTopBalances(limit);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load balance top: " + e.getMessage());
                plugin.getServer().getGlobalRegionScheduler().run(plugin,
                        gt -> plugin.getMessageManager().send(sender, "balance-top-empty"));
                return;
            }

            // 内置模式下余额先写内存缓存、每 5 分钟才批量落库，只查数据库会滞后。
            // 合并在线玩家的缓存余额（覆盖同名数据库记录，并补上尚未落库的新玩家）。
            Map<UUID, Double> merged = new LinkedHashMap<>();
            for (Map.Entry<UUID, Double> entry : dbTop) {
                if (entry.getValue() != null && Double.isFinite(entry.getValue())) {
                    merged.put(entry.getKey(), entry.getValue());
                }
            }
            merged.putAll(onlineBalances);

            List<Map.Entry<UUID, Double>> topBalances = new ArrayList<>(merged.entrySet());
            topBalances.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            if (topBalances.size() > limit) {
                topBalances = new ArrayList<>(topBalances.subList(0, limit));
            }
            List<Map.Entry<UUID, Double>> finalTop = topBalances;

            plugin.getServer().getGlobalRegionScheduler().run(plugin, gt -> {
                if (finalTop.isEmpty()) {
                    plugin.getMessageManager().send(sender, "balance-top-empty");
                    return;
                }

                plugin.getMessageManager().send(sender, "balance-top-header");

                int rank = 1;
                for (Map.Entry<UUID, Double> entry : finalTop) {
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
        // 快照表与内置货币余额共用同一张 player_balances：从内置货币切到 Vault 后，
        // 旧记录可能仍是 0 或旧余额，从未在 Vault 模式进过服的玩家则根本没有记录。
        // 这里把在线玩家合并进来，并在允许时用外部插件的实时余额刷新每一条结果。
        Map<UUID, SnapshotRow> merged = new LinkedHashMap<>();
        for (BalanceDAO.BalanceEntry snapshot : snapshots) {
            String name = snapshot.name() != null ? snapshot.name()
                    : plugin.getEconomy().playerName(snapshot.uuid());
            merged.put(snapshot.uuid(), new SnapshotRow(snapshot.uuid(), name, snapshot.balance(), true));
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            merged.computeIfAbsent(online.getUniqueId(),
                    uuid -> new SnapshotRow(uuid, online.getName(), 0.0, false));
        }

        if (merged.isEmpty()) {
            plugin.getMessageManager().send(sender, "balance-top-empty");
            plugin.getMessageManager().send(sender, "balance-top-vault-note",
                    "provider", plugin.getEconomy().provider().name());
            return;
        }

        // 在线玩家实时向外部经济插件查询；离线玩家在允许范围内也实时查询，其余使用快照
        boolean refreshAll = plugin.getConfigManager().getBoolean("balance-top.vault-refresh-all", false);
        int maxRefresh = plugin.getConfigManager().getInt("balance-top.vault-max-refresh", 500);

        List<RankEntry> entries = new ArrayList<>(merged.size());
        for (SnapshotRow row : merged.values()) {
            double balance = row.balance();
            boolean refreshed = false;
            Player online = Bukkit.getPlayer(row.uuid());
            if (online != null || refreshAll || merged.size() <= maxRefresh) {
                try {
                    balance = plugin.getEconomy().getBalance(row.uuid());
                    refreshed = true;
                } catch (Exception ignored) {
                    // 查询失败时退回快照值
                }
            }
            String name = online != null ? online.getName() : row.name();
            entries.add(new RankEntry(row.uuid(), name, balance));
            // 刷新后的余额写回快照：离线玩家与下次查询才能看到较新的数值
            if (refreshed && (!row.persisted()
                    || Math.abs(balance - row.balance()) > 0.0001
                    || !name.equals(row.name()))) {
                plugin.getBalanceManager().recordSnapshot(row.uuid(), name, balance);
            }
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

    /**
     * 合并阶段的快照行；{@code persisted} 表示数据库中已有该玩家的记录。
     */
    private record SnapshotRow(UUID uuid, String name, double balance, boolean persisted) {
    }
}
