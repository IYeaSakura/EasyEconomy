package net.sakurain.mc.easyeconomy.economy;

import net.sakurain.mc.easyeconomy.EasyEconomy;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 经济服务门面。
 * 业务代码统一通过本类访问货币，具体实现由 config.yml 的 economy.provider 决定：
 *
 * <ul>
 *   <li>{@code AUTO}（默认）——优先使用 Vault；Vault 未安装或没有可用经济插件时，
 *       自动退化为内置货币系统，并输出控制台提示。</li>
 *   <li>{@code VAULT}——强制使用 Vault；不可用时拒绝启用插件（宁可开不起来，
 *       也不能把玩家余额悄悄切到另一个来源）。</li>
 *   <li>{@code INTERNAL}——强制使用内置货币系统，即使装了 Vault 也完全不使用。</li>
 * </ul>
 */
public class EconomyService {

    /** 自动选择：有 Vault 用 Vault，没有则退化内置 */
    public static final String MODE_AUTO = "AUTO";
    /** 强制 Vault */
    public static final String MODE_VAULT = "VAULT";
    /** 强制内置 */
    public static final String MODE_INTERNAL = "INTERNAL";

    private final EasyEconomy plugin;
    private final InternalEconomyProvider internal;
    private volatile EconomyProvider provider;

    /** 玩家名缓存：外部经济插件模式下用于余额排行榜快照 */
    private final java.util.Map<java.util.UUID, String> names = new java.util.concurrent.ConcurrentHashMap<>();
    /** 快照节流：同一玩家短时间内的多次经济操作合并写入，只保留最后一次余额 */
    private final java.util.Map<UUID, Long> lastSnapshotAt = new ConcurrentHashMap<>();
    /** 已安排延迟补拍的玩家，避免节流窗口内重复排队 */
    private final Set<UUID> snapshotPending = ConcurrentHashMap.newKeySet();
    private static final long SNAPSHOT_MIN_INTERVAL_MS = 1000L;

    public EconomyService(EasyEconomy plugin, InternalEconomyProvider internal) {
        this.plugin = plugin;
        this.internal = internal;
        this.provider = internal;
    }

    /**
     * 按配置选择经济实现。
     *
     * <p>模式为 {@link #MODE_VAULT} 且 Vault 不可用时抛出异常，阻止插件启用；
     * 此时 provider 保持原值不变，重载失败不会影响正在使用的经济来源。</p>
     */
    public void initialize() {
        String configured = plugin.getConfigManager().getString("economy.provider", MODE_AUTO);
        String mode = configured == null ? MODE_AUTO : configured.trim().toUpperCase(Locale.ROOT);

        if (!MODE_AUTO.equals(mode) && !MODE_VAULT.equals(mode) && !MODE_INTERNAL.equals(mode)) {
            plugin.getLogger().warning("economy.provider 取值无效：" + configured
                    + "，已按 " + MODE_AUTO + " 处理。");
            mode = MODE_AUTO;
        }

        // 强制内置：即使服务器装了 Vault 也完全不挂钩
        if (MODE_INTERNAL.equals(mode)) {
            this.provider = internal;
            plugin.getLogger().info("Economy provider: INTERNAL (" + internal.currencyName()
                    + ")，已按配置忽略 Vault。如需改用 Vault，把 economy.provider 改为 AUTO 或 VAULT。");
            return;
        }

        // AUTO / VAULT：尝试挂钩 Vault
        boolean vaultInstalled = plugin.getServer().getPluginManager().getPlugin("Vault") != null;
        VaultEconomyProvider vault = vaultInstalled ? VaultEconomyProvider.tryHook() : null;

        if (vault != null) {
            this.provider = vault;
            plugin.getLogger().info("Economy provider: " + vault.name());
            return;
        }

        // Vault 不可用
        String reason = !vaultInstalled
                ? "服务器未安装 Vault"
                : "没有找到已注册且已启用的经济实现（请确认 EssentialsX、CMI 等经济插件已启用）";

        if (MODE_VAULT.equals(mode)) {
            throw new IllegalStateException("economy.provider 配置为 VAULT，但" + reason
                    + "。已拒绝启用以避免把玩家余额切换到别的来源。"
                    + "请安装并启用 Vault 与经济插件，或把配置改为 AUTO / INTERNAL。");
        }

        // AUTO：退化到内置货币
        this.provider = internal;
        plugin.getLogger().warning("未检测到可用的 Vault 经济（" + reason
                + "），已退化为内置货币系统。如需强制使用 Vault，请把 economy.provider 改为 VAULT。");
        plugin.getLogger().info("Economy provider: INTERNAL (" + internal.currencyName() + ")");
    }

    /**
     * 在 Vault 经济服务晚注册时重新挂钩。
     *
     * <p>只有当配置为 AUTO / VAULT 且当前并非 Vault 实现时才尝试；内置模式下为无操作。
     * 由于 {@link #initialize()} 会把非法配置规范化，这里重新读取配置判断用户意图。</p>
     *
     * @return 是否成功切换到 Vault 实现
     */
    public boolean rehookVaultIfNeeded() {
        String configured = plugin.getConfigManager().getString("economy.provider", MODE_AUTO);
        String mode = configured == null ? MODE_AUTO : configured.trim().toUpperCase(Locale.ROOT);
        if (MODE_INTERNAL.equals(mode)) {
            return false;
        }
        VaultEconomyProvider vault = VaultEconomyProvider.tryHook();
        if (vault == null) {
            return false;
        }
        if (provider instanceof VaultEconomyProvider current && current.economy() == vault.economy()) {
            return false;
        }
        boolean wasVault = provider instanceof VaultEconomyProvider;
        this.provider = vault;
        plugin.getLogger().info((wasVault ? "已重新绑定 Vault 经济服务：" : "已重新挂钩 Vault 经济服务：")
                + vault.name());
        return true;
    }

    /** 当前经济来源是否为 Vault 外部实现。 */
    public boolean isVault() {
        return provider instanceof VaultEconomyProvider;
    }

    public EconomyProvider provider() {
        return provider;
    }

    public InternalEconomyProvider internal() {
        return internal;
    }

    public boolean isInternal() {
        return provider == internal;
    }

    // ==================== 转发方法 ====================

    /**
     * 记录玩家名，外部经济插件模式下用于余额排行榜的快照。
     */
    public void rememberName(UUID uuid, String name) {
        if (uuid != null && name != null && !name.isBlank()) {
            names.put(uuid, name);
        }
    }

    /**
     * 取得玩家名（优先用缓存，其次向 Bukkit 查询）。
     */
    public String playerName(UUID uuid) {
        String cached = names.get(uuid);
        if (cached != null) {
            return cached;
        }
        try {
            org.bukkit.OfflinePlayer player = org.bukkit.Bukkit.getOfflinePlayer(uuid);
            String name = player.getName();
            if (name != null) {
                names.put(uuid, name);
                return name;
            }
        } catch (Exception ignored) {
            // 查询失败时退回 UUID 前缀
        }
        return uuid.toString().substring(0, 8);
    }

    /**
     * 同步一份余额快照。
     *
     * <p>内置货币模式下余额本来就在本地表里，无需快照；
     * 使用 Vault 等外部经济插件时，把外部余额记下来，余额排行榜才能列出前十名。</p>
     */
    public void syncSnapshot(UUID uuid) {
        if (isInternal() || uuid == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = lastSnapshotAt.get(uuid);
        if (last != null) {
            long elapsed = now - last;
            if (elapsed < SNAPSHOT_MIN_INTERVAL_MS) {
                // 节流窗口内的操作合并成一次延迟补拍：用最新余额补写，避免最后一次变动被永久丢弃
                if (snapshotPending.add(uuid)) {
                    long delay = Math.max(1L, SNAPSHOT_MIN_INTERVAL_MS - elapsed);
                    plugin.getServer().getAsyncScheduler().runDelayed(plugin, task -> {
                        snapshotPending.remove(uuid);
                        lastSnapshotAt.remove(uuid);
                        if (plugin.getServer().getPlayer(uuid) != null) {
                            syncSnapshot(uuid);
                        }
                    }, delay, TimeUnit.MILLISECONDS);
                }
                return;
            }
        }
        lastSnapshotAt.put(uuid, now);
        double balance = provider.getBalance(uuid);
        plugin.getBalanceManager().recordSnapshot(uuid, playerName(uuid), balance);
    }

    /**
     * 把当前所有在线玩家的余额写入排行榜快照（外部经济模式下）。
     *
     * <p>切换到 Vault 经济后，{@code player_balances} 里可能还留着旧内置货币余额，
     * 或者根本没有在线玩家的快照行；主动刷新一次，避免排行榜显示 0 或漏掉整名玩家。</p>
     */
    public void syncSnapshotsForOnlinePlayers() {
        if (isInternal()) {
            return;
        }
        for (org.bukkit.entity.Player player : plugin.getServer().getOnlinePlayers()) {
            syncSnapshot(player.getUniqueId());
        }
    }

    /**
     * 玩家退出时清理快照节流状态，避免 map 随在线过的玩家无限增长。
     */
    public void forgetSnapshotState(UUID uuid) {
        if (uuid == null) {
            return;
        }
        lastSnapshotAt.remove(uuid);
        snapshotPending.remove(uuid);
    }

    public double getBalance(UUID uuid) {
        return provider.getBalance(uuid);
    }

    public boolean has(UUID uuid, double amount) {
        return provider.has(uuid, amount);
    }

    public boolean withdraw(UUID uuid, double amount, String reason) {
        boolean success = provider.withdraw(uuid, amount, reason);
        if (success) {
            syncSnapshot(uuid);
        }
        return success;
    }

    public double deposit(UUID uuid, double amount, String reason) {
        double result = provider.deposit(uuid, amount, reason);
        if (result > 0) {
            syncSnapshot(uuid);
        }
        return result;
    }

    public boolean setBalance(UUID uuid, double amount, String reason) {
        boolean success = provider.setBalance(uuid, amount, reason);
        if (success) {
            syncSnapshot(uuid);
        }
        return success;
    }

    public boolean transfer(UUID from, UUID to, double amount, String reason) {
        boolean success = provider.transfer(from, to, amount, reason);
        if (success) {
            syncSnapshot(from);
            syncSnapshot(to);
        }
        return success;
    }

    public boolean canReceive(UUID uuid, double amount) {
        return provider.canReceive(uuid, amount);
    }

    public String format(double amount) {
        return provider.format(amount);
    }

    public String formatWithName(double amount) {
        return provider.formatWithName(amount);
    }

    public String currencyName() {
        return provider.currencyName();
    }

    public String currencySymbol() {
        return provider.currencySymbol();
    }

    public void loadPlayer(UUID uuid) {
        provider.loadPlayer(uuid);
    }

    public void unloadPlayer(UUID uuid) {
        forgetSnapshotState(uuid);
        provider.unloadPlayer(uuid);
    }

    public void shutdown() {
        provider.shutdown();
    }
}
