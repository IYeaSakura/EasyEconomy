package net.sakurain.mc.easyeconomy.currency;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.api.events.BalanceUpdateEvent;
import net.sakurain.mc.easyeconomy.database.dao.BalanceDAO;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 余额管理器。
 * 核心设计：内存缓存 + 脏数据标记 + 异步批量持久化。
 *
 * 性能特征：
 * - 查询/修改余额：O(1)，纯内存操作
 * - 数据库写入：批量、异步，每 5 分钟 flush 一次
 * - 线程安全：ConcurrentHashMap + synchronized 写锁
 */
public class BalanceManager {

    private final EasyEconomy plugin;
    private volatile Currency currency;
    private final BalanceDAO balanceDAO;

    /** 内存缓存：UUID → 余额 */
    private final Map<UUID, Double> cache = new ConcurrentHashMap<>();

    /** 脏数据队列：等待持久化的 UUID */
    private final BlockingQueue<UUID> dirtyQueue = new LinkedBlockingQueue<>();

    /** 脏数据集合：防止重复入队 */
    private final Set<UUID> dirtySet = ConcurrentHashMap.newKeySet();

    /** 正在异步加载余额的玩家（避免同一玩家重复排队） */
    private final Map<UUID, CompletableFuture<Void>> pendingLoads = new ConcurrentHashMap<>();

    /** 加载过程中玩家已退出：加载完成后直接落库并移出缓存 */
    private final Set<UUID> unloadedWhileLoading = ConcurrentHashMap.newKeySet();

    /** 余额加载失败（数据库异常）的玩家；失败期间拒绝经济写入并稍后重试，避免用 0/初始值覆盖真实余额 */
    private final Set<UUID> failedLoads = ConcurrentHashMap.newKeySet();

    /** 已安排加载重试的 UUID，避免失败被多个调用方重复排队 */
    private final Set<UUID> retryScheduled = ConcurrentHashMap.newKeySet();
    /** 连续加载重试次数；超过上限后清除 failedLoads，允许下次外部请求重新尝试 */
    private final Map<UUID, Integer> retryAttempts = new ConcurrentHashMap<>();
    private static final int MAX_LOAD_RETRIES = 6;

    /** 异步写入线程 */
    private Thread flushThread;
    private volatile boolean running = true;
    private volatile boolean started = false;

    /** 单批写入条数 */
    private static final int BATCH_SIZE = 200;

    public BalanceManager(EasyEconomy plugin, Currency currency, BalanceDAO balanceDAO) {
        this.plugin = plugin;
        this.currency = currency;
        this.balanceDAO = balanceDAO;
    }

    /**
     * 启动异步刷新线程。
     */
    public void start() {
        if (started) {
            return;
        }
        started = true;
        running = true;
        long intervalMs = plugin.getConfigManager().getInt("cache.flush-interval-minutes", 5) * 60L * 1000L;
        flushThread = new Thread(() -> {
            while (running) {
                try {
                    Thread.sleep(intervalMs);
                    flush();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "EasyEconomy-BalanceFlush");
        flushThread.setDaemon(true);
        flushThread.start();
        plugin.getLogger().info("BalanceManager started (flush interval: " + intervalMs / 60000 + " min)");
    }

    /**
     * 停止刷新线程并执行最终 flush。
     * 最后一次写入是同步的：此时插件已进入停用流程，调度器不会再执行新任务。
     */
    public void shutdown() {
        if (!started) {
            return;
        }
        running = false;
        started = false;
        if (flushThread != null) {
            flushThread.interrupt();
            flushThread = null;
        }
        // 放行仍在等待加载结果的调用，避免关服时长时间阻塞
        pendingLoads.values().forEach(future -> future.complete(null));
        pendingLoads.clear();
        flushSync();
        plugin.getLogger().info("BalanceManager shutdown, final flush completed.");
    }

    public boolean isRunning() {
        return started;
    }

    // ==================== 查询操作 ====================

    /**
     * 获取玩家余额（O(1) 内存查询）。
     */
    public double getBalance(UUID uuid) {
        if (failedLoads.contains(uuid)) {
            triggerLoad(uuid);
            return 0.0;
        }
        if (cache.containsKey(uuid)) {
            return cache.get(uuid);
        }
        // 主线程不阻塞等待数据库：触发异步加载后本次返回 0，后续调用拿到真实余额。
        // 写入类操作会通过 ensureLoaded 拒绝在未加载时写入，不会把 0 写回数据库。
        if (Bukkit.isPrimaryThread()) {
            triggerLoad(uuid);
            return 0.0;
        }
        if (ensureLoaded(uuid)) {
            return cache.getOrDefault(uuid, 0.0);
        }
        return 0.0;
    }

    /**
     * 检查玩家是否有足够余额。
     */
    public boolean has(UUID uuid, double amount) {
        if (!Double.isFinite(amount)) return false;
        if (amount <= 0) return true;
        return ensureLoaded(uuid) && cache.getOrDefault(uuid, 0.0) >= amount;
    }

    /**
     * 读取内存缓存中的余额（不触发加载），供排行榜合并在线玩家的最新余额。
     */
    public Double getCachedBalance(UUID uuid) {
        return cache.get(uuid);
    }

    /**
     * 供只读逻辑（如 canReceive）判断余额是否已就绪；未就绪时触发异步加载并返回 false。
     */
    public boolean isLoaded(UUID uuid) {
        if (failedLoads.contains(uuid)) {
            triggerLoad(uuid);
            return false;
        }
        if (cache.containsKey(uuid)) {
            return true;
        }
        triggerLoad(uuid);
        return false;
    }

    // ==================== 修改操作 ====================

    /**
     * 存款（增加余额）。
     *
     * @return 实际存入金额（受 maxBalance 限制）
     */
    public double deposit(UUID uuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount <= 0) return 0;
        // 必须先确认该 UUID 的余额已从数据库加载完成；未加载（例如离线卖家）时
        // 同步加载后再累加，绝不能以 0 为基准写入并覆盖数据库中的真实余额。
        if (!ensureLoaded(uuid)) return 0;

        double oldBalance;
        double newBalance;
        double actualDeposit;

        synchronized (getLock(uuid)) {
            oldBalance = cache.getOrDefault(uuid, 0.0);
            double maxAllowed = currency.getMaxBalance() - oldBalance;
            actualDeposit = Math.min(amount, maxAllowed);
            if (actualDeposit <= 0) return 0;
            newBalance = oldBalance + actualDeposit;
            cache.put(uuid, newBalance);
        }

        markDirty(uuid);
        fireBalanceEvent(uuid, oldBalance, newBalance, BalanceUpdateEvent.Type.DEPOSIT, reason);
        return actualDeposit;
    }

    /**
     * 取款（减少余额）。
     *
     * @return 是否成功（余额不足时返回 false）
     */
    public boolean withdraw(UUID uuid, double amount, String reason) {
        if (!Double.isFinite(amount)) return false;
        if (amount <= 0) return true;
        if (!ensureLoaded(uuid)) return false;

        double oldBalance;
        double newBalance;

        synchronized (getLock(uuid)) {
            oldBalance = cache.getOrDefault(uuid, 0.0);
            if (oldBalance < amount) {
                return false;
            }
            newBalance = oldBalance - amount;
            cache.put(uuid, newBalance);
        }

        markDirty(uuid);
        fireBalanceEvent(uuid, oldBalance, newBalance, BalanceUpdateEvent.Type.WITHDRAW, reason);
        return true;
    }

    /**
     * 设置余额（管理员操作）。
     */
    public boolean setBalance(UUID uuid, double amount, String reason) {
        if (!Double.isFinite(amount) || amount < 0) return false;
        if (amount > currency.getMaxBalance()) return false;
        if (!ensureLoaded(uuid)) return false;

        double oldBalance;
        double newBalance;

        synchronized (getLock(uuid)) {
            oldBalance = cache.getOrDefault(uuid, 0.0);
            newBalance = amount;
            cache.put(uuid, newBalance);
        }

        markDirty(uuid);
        fireBalanceEvent(uuid, oldBalance, newBalance, BalanceUpdateEvent.Type.SET, reason);
        return true;
    }

    /**
     * 转账：从一个玩家转到另一个玩家。
     *
     * @return 是否成功
     */
    public boolean transfer(UUID from, UUID to, double amount, String reason) {
        if (!Double.isFinite(amount) || amount <= 0) return false;
        if (from.equals(to)) return false;
        if (!ensureLoaded(from) || !ensureLoaded(to)) return false;

        // 条纹锁按数组下标从小到大获取，避免两个方向相反的转账互相等待造成死锁
        int firstLock = lockIndex(from);
        int secondLock = lockIndex(to);
        if (firstLock > secondLock) {
            int swap = firstLock;
            firstLock = secondLock;
            secondLock = swap;
        }

        double fromOld, fromNew, toOld, toNew;

        synchronized (LOCKS[firstLock]) {
            synchronized (LOCKS[secondLock]) {
                fromOld = cache.getOrDefault(from, 0.0);
                if (fromOld < amount) {
                    return false;
                }
                toOld = cache.getOrDefault(to, 0.0);
                double maxAllowed = currency.getMaxBalance() - toOld;
                double actualTransfer = Math.min(amount, maxAllowed);
                if (actualTransfer <= 0) return false;

                fromNew = fromOld - actualTransfer;
                toNew = toOld + actualTransfer;
                cache.put(from, fromNew);
                cache.put(to, toNew);
            }
        }

        markDirty(from);
        markDirty(to);
        fireBalanceEvent(from, fromOld, fromNew, BalanceUpdateEvent.Type.TRANSFER_OUT, reason);
        fireBalanceEvent(to, toOld, toNew, BalanceUpdateEvent.Type.TRANSFER_IN, reason);
        return true;
    }

    // ==================== 玩家生命周期 ====================

    /**
     * 玩家加入时：异步加载余额到缓存，避免在加入事件的主线程里做数据库 IO。
     * 加载期间若有经济操作会等待加载完成（见 {@link #awaitLoad(UUID)}），保证不会读到 0 或被覆盖。
     */
    public void loadPlayer(UUID uuid) {
        synchronized (getLock(uuid)) {
            // 玩家重新登录：清掉上一次退出留下的离线标记，避免旧加载任务收尾时误删在线玩家的缓存。
            // 离线重试/后台加载则必须保留离线标记，加载完成后才能落库并移出缓存，防止离线缓存无限增长。
            if (plugin.getServer().getPlayer(uuid) != null) {
                unloadedWhileLoading.remove(uuid);
            } else {
                unloadedWhileLoading.add(uuid);
            }
            if (cache.containsKey(uuid) || pendingLoads.containsKey(uuid)) return;

            CompletableFuture<Void> future = new CompletableFuture<>();
            pendingLoads.put(uuid, future);
            plugin.getServer().getAsyncScheduler().runNow(plugin, task -> runAsyncLoad(uuid, future));
        }
    }

    private void runAsyncLoad(UUID uuid, CompletableFuture<Void> future) {
        Throwable error = null;
        try {
            loadPlayerNow(uuid);
        } catch (Throwable t) {
            error = t;
            failedLoads.add(uuid);
            plugin.getLogger().severe("Failed to load balance for " + uuid + ": " + t.getMessage());
        }
        // 先完成退出收尾/缓存清理，再唤醒等待者，避免等待方修改余额后标记被收尾误清
        finishLoad(uuid, future);
        if (error == null) {
            clearLoadFailureState(uuid);
            future.complete(null);
        } else {
            future.completeExceptionally(error);
            scheduleLoadRetry(uuid);
        }
    }

    private void clearLoadFailureState(UUID uuid) {
        failedLoads.remove(uuid);
        retryAttempts.remove(uuid);
    }

    private void triggerLoad(UUID uuid) {
        // 只为在线玩家排队异步加载；离线 UUID 的只读查询不保留缓存，避免离线缓存无限增长
        if (plugin.getServer().getPlayer(uuid) == null) {
            return;
        }
        loadPlayer(uuid);
    }

    private void finishLoad(UUID uuid, CompletableFuture<Void> future) {
        pendingLoads.remove(uuid, future);
        boolean offlineCleanup;
        Double balance;
        synchronized (getLock(uuid)) {
            // 仅当加载期间玩家确实退出（且没有重新登录）时才落库并移出缓存
            offlineCleanup = unloadedWhileLoading.remove(uuid) && plugin.getServer().getPlayer(uuid) == null;
            balance = offlineCleanup ? cache.get(uuid) : null;
        }
        if (!offlineCleanup || balance == null) {
            return;
        }
        try {
            balanceDAO.upsert(uuid, balance);
        } catch (SQLException e) {
            synchronized (getLock(uuid)) {
                markDirty(uuid);
            }
            plugin.getLogger().warning("Failed to persist balance for " + uuid
                    + ": " + e.getMessage());
            return;
        }
        synchronized (getLock(uuid)) {
            if (plugin.getServer().getPlayer(uuid) != null) {
                // 清理期间玩家重新登录：保留缓存，避免在线玩家读到 0
                return;
            }
            if (cache.remove(uuid, balance)) {
                dirtySet.remove(uuid);
                dirtyQueue.remove(uuid);
            } else if (cache.containsKey(uuid)) {
                // 清理期间离线入账修改了余额：保留缓存并确保新值会被 flush
                markDirty(uuid);
            }
        }
    }

    /**
     * 确保指定 UUID 的余额已从数据库加载到缓存。
     *
     * <p>写入类操作（存款/取款/设余额/转账）必须在余额真实值已知的前提下进行：
     * 主线程不等待/不做数据库 IO（未加载时触发异步加载并拒绝本次写入，由调用方退款或稍后重试）；
     * 非主线程（数据库线程/区域线程）在没有进行中的加载时同步读取一次数据库。</p>
     */
    private boolean ensureLoaded(UUID uuid) {
        if (failedLoads.contains(uuid)) {
            if (Bukkit.isPrimaryThread()) {
                triggerLoad(uuid);
                return false;
            }
            return false;
        }
        if (cache.containsKey(uuid)) return true;

        CompletableFuture<Void> existing = pendingLoads.get(uuid);
        if (existing != null) {
            if (Bukkit.isPrimaryThread()) {
                // 主线程绝不阻塞等待数据库；加载完成后的下一次操作即可正常进行
                return false;
            }
            awaitLoad(uuid);
            return cache.containsKey(uuid) && !failedLoads.contains(uuid);
        }

        if (Bukkit.isPrimaryThread()) {
            triggerLoad(uuid);
            return false;
        }

        CompletableFuture<Void> future = new CompletableFuture<>();
        existing = pendingLoads.putIfAbsent(uuid, future);
        if (existing != null) {
            awaitLoad(uuid);
            return cache.containsKey(uuid) && !failedLoads.contains(uuid);
        }
        boolean loaded = false;
        try {
            loadPlayerNow(uuid);
            loaded = cache.containsKey(uuid);
        } catch (Exception e) {
            failedLoads.add(uuid);
            plugin.getLogger().severe("Failed to load balance for " + uuid + ": " + e.getMessage());
        }
        finishLoad(uuid, future);
        if (loaded) {
            clearLoadFailureState(uuid);
            future.complete(null);
            return true;
        }
        future.completeExceptionally(new SQLException("Failed to load balance for " + uuid));
        scheduleLoadRetry(uuid);
        return false;
    }

    /**
     * 数据库读取失败后延迟重试（在线与离线 UUID 都重试），带次数上限；
     * 超过上限后清除 failedLoads，让后续请求可以重新尝试加载。
     */
    private void scheduleLoadRetry(UUID uuid) {
        if (!retryScheduled.add(uuid)) {
            return;
        }
        plugin.getServer().getAsyncScheduler().runDelayed(plugin, task -> {
            retryScheduled.remove(uuid);
            if (!plugin.isEnabled() || cache.containsKey(uuid) || pendingLoads.containsKey(uuid)) {
                return;
            }
            int attempts = retryAttempts.merge(uuid, 1, Integer::sum);
            if (attempts > MAX_LOAD_RETRIES) {
                retryAttempts.remove(uuid);
                failedLoads.remove(uuid);
                return;
            }
            loadPlayer(uuid);
        }, 5L, TimeUnit.SECONDS);
    }

    /**
     * 执行余额加载。调用方通过 pendingLoads 保证同一 UUID 只有一个加载任务，
     * 因此这里读取数据库时不持有共享条纹锁，避免慢库阻塞同锁条的其他玩家操作。
     */
    private void loadPlayerNow(UUID uuid) throws SQLException {
        if (cache.containsKey(uuid)) return;
        Double balance = balanceDAO.findByUuid(uuid);
        if (balance != null) {
            if (Double.isFinite(balance)) {
                cache.put(uuid, balance);
            } else {
                plugin.getLogger().warning("Stored balance for " + uuid + " is invalid (" + balance
                        + "), resetting to 0.");
                cache.put(uuid, 0.0);
                markDirty(uuid);
            }
        } else {
            // 新玩家，发放初始余额
            cache.put(uuid, currency.getStartingBalance());
            markDirty(uuid);
            plugin.getLogger().info("New player " + uuid + " initialized with " + currency.getStartingBalance() + " " + currency.getDisplayName());
        }
    }

    /**
     * 如果该玩家正在异步加载余额，最多等待 2 秒直到加载完成。
     * 正常情况下加入事件后的第一个 tick 内加载已完成，不会真正阻塞。
     */
    private void awaitLoad(UUID uuid) {
        CompletableFuture<Void> future = pendingLoads.get(uuid);
        if (future == null) return;
        try {
            future.get(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.util.concurrent.TimeoutException e) {
            plugin.getLogger().warning("Timed out waiting for balance load of " + uuid
                    + " on " + Thread.currentThread().getName());
        } catch (Exception ignored) {
            // 加载失败时由 failedLoads 拒绝写入，调用方回退到当前缓存值
        }
    }

    /**
     * 玩家退出时：同步落库并移出内存缓存，避免余额缓存随在线历史无限增长。
     * 落库失败时保留缓存（脏标记仍在），下次 flush 会重试，不会丢失余额变动。
     */
    public void unloadPlayer(UUID uuid) {
        if (failedLoads.remove(uuid)) {
            // 加载失败过：数据库中的余额未知，不能拿缓存/兜底值覆盖，直接放弃内存状态
            cache.remove(uuid);
            dirtySet.remove(uuid);
            dirtyQueue.remove(uuid);
            if (pendingLoads.containsKey(uuid)) {
                unloadedWhileLoading.add(uuid);
            }
            return;
        }
        if (pendingLoads.containsKey(uuid)) {
            // 余额尚未加载完成：交给异步加载任务收尾（落库并清理），避免加载完成后重新写回缓存
            unloadedWhileLoading.add(uuid);
            return;
        }
        if (!cache.containsKey(uuid)) {
            return;
        }
        markDirty(uuid);
        flushPlayerSync(uuid);
        if (!dirtySet.contains(uuid)) {
            cache.remove(uuid);
        }
    }

    /**
     * 兼容旧调用：removeFromCache 为 true 时强制移出缓存（会先落库）。
     */
    public void unloadPlayer(UUID uuid, boolean removeFromCache) {
        if (removeFromCache) {
            if (failedLoads.remove(uuid)) {
                cache.remove(uuid);
                dirtySet.remove(uuid);
                dirtyQueue.remove(uuid);
                if (pendingLoads.containsKey(uuid)) {
                    unloadedWhileLoading.add(uuid);
                }
                return;
            }
            if (pendingLoads.containsKey(uuid)) {
                unloadedWhileLoading.add(uuid);
                return;
            }
            if (!cache.containsKey(uuid)) {
                return;
            }
            markDirty(uuid);
            flushPlayerSync(uuid);
            cache.remove(uuid);
            return;
        }
        unloadPlayer(uuid);
    }

    // ==================== 批量持久化 ====================

    /**
     * 异步批量写入（周期性调用，不阻塞主线程）。
     * 真正的写入在异步任务里同步完成，避免主线程做 IO。
     */
    public void flush() {
        if (dirtySet.isEmpty() || !running) {
            return;
        }
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> flushSync());
    }

    /**
     * 同步写入当前所有脏数据，调用线程即写入线程。
     * 关服时必须走这里：插件停用后调度器不会再执行排队的任务。
     */
    public void flushSync() {
        while (true) {
            java.util.List<UUID> batch = new java.util.ArrayList<>(BATCH_SIZE);
            dirtyQueue.drainTo(batch, BATCH_SIZE);
            if (batch.isEmpty()) {
                return;
            }

            batch.forEach(dirtySet::remove);

            Map<UUID, Double> toWrite = new java.util.HashMap<>(batch.size());
            for (UUID uuid : batch) {
                Double balance = cache.get(uuid);
                if (balance != null) {
                    toWrite.put(uuid, balance);
                }
            }
            if (toWrite.isEmpty()) {
                continue;
            }

            try {
                balanceDAO.batchUpsert(toWrite);
                // 离线玩家的入账已落库，移出缓存避免离线 UUID 无限累积。
                // 使用带旧值的 remove，防止清理时覆盖并发的余额修改。
                for (Map.Entry<UUID, Double> entry : toWrite.entrySet()) {
                    UUID uuid = entry.getKey();
                    if (plugin.getServer().getPlayer(uuid) == null && !dirtySet.contains(uuid)) {
                        cache.remove(uuid, entry.getValue());
                    }
                }
                plugin.getLogger().fine("Flushed " + toWrite.size() + " balances to database.");
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to flush balances: " + e.getMessage());
                // 重新标记为脏数据，下次重试；直接返回避免在异常状态下死循环
                toWrite.keySet().forEach(this::markDirty);
                return;
            }
        }
    }

    /**
     * 强制立即写入指定玩家的余额（用于重要操作）。
     */
    public void flushPlayer(UUID uuid) {
        Double balance = cache.get(uuid);
        if (balance == null) {
            return;
        }

        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> flushPlayerSync(uuid));
    }

    /**
     * 同步写入单个玩家的余额。
     */
    public void flushPlayerSync(UUID uuid) {
        Double balance = cache.get(uuid);
        if (balance == null) {
            return;
        }
        try {
            balanceDAO.upsert(uuid, balance);
            dirtySet.remove(uuid);
            dirtyQueue.remove(uuid);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to flush player " + uuid + ": " + e.getMessage());
            markDirty(uuid);
        }
    }

    // ==================== 内部方法 ====================

    /**
     * 记录一份余额快照。
     *
     * <p>使用外部经济插件（Vault）时，本插件没有真实余额表，
     * 但余额排行榜仍需要玩家名与余额，因此把外部余额同步到本地表里。</p>
     */
    public void recordSnapshot(UUID uuid, String name, double balance) {
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                balanceDAO.upsertSnapshot(uuid, name, balance);
            } catch (SQLException e) {
                plugin.getLogger().warning("Failed to record balance snapshot for " + uuid
                        + ": " + e.getMessage());
            }
        });
    }

    private void markDirty(UUID uuid) {
        if (dirtySet.add(uuid)) {
            dirtyQueue.offer(uuid);
        }
    }

    private Object getLock(UUID uuid) {
        // 使用 UUID 的 hashCode 作为锁，减少锁对象数量
        return LOCKS[lockIndex(uuid)];
    }

    private static int lockIndex(UUID uuid) {
        return Math.floorMod(uuid.hashCode(), LOCKS.length);
    }

    private static final Object[] LOCKS = new Object[64];
    static {
        for (int i = 0; i < LOCKS.length; i++) {
            LOCKS[i] = new Object();
        }
    }

    private void fireBalanceEvent(UUID uuid, double oldBalance, double newBalance,
                                   BalanceUpdateEvent.Type type, String reason) {
        BalanceUpdateEvent event = new BalanceUpdateEvent(uuid, oldBalance, newBalance, type, reason);
        // Bukkit events must be dispatched on the main thread. Economy calls from async workers
        // (e.g. async batch tasks) are handed to the global region scheduler instead of firing
        // from an illegal thread.
        if (Bukkit.isPrimaryThread()) {
            Bukkit.getPluginManager().callEvent(event);
        } else {
            plugin.getServer().getGlobalRegionScheduler().run(plugin,
                    task -> Bukkit.getPluginManager().callEvent(event));
        }
    }

    // ==================== 便捷方法（Player 重载） ====================

    public double getBalance(Player player) {
        return getBalance(player.getUniqueId());
    }

    public boolean has(Player player, double amount) {
        return has(player.getUniqueId(), amount);
    }

    public double deposit(Player player, double amount, String reason) {
        return deposit(player.getUniqueId(), amount, reason);
    }

    public boolean withdraw(Player player, double amount, String reason) {
        return withdraw(player.getUniqueId(), amount, reason);
    }

    public boolean setBalance(Player player, double amount, String reason) {
        return setBalance(player.getUniqueId(), amount, reason);
    }

    public boolean transfer(Player from, Player to, double amount, String reason) {
        return transfer(from.getUniqueId(), to.getUniqueId(), amount, reason);
    }

    public void loadPlayer(Player player) {
        loadPlayer(player.getUniqueId());
    }

    public void unloadPlayer(Player player) {
        unloadPlayer(player.getUniqueId());
    }

    public Currency getCurrency() {
        return currency;
    }

    /**
     * 重载配置后更新货币定义（不影响已缓存的余额）。
     */
    public void updateCurrency(Currency currency) {
        if (currency != null) {
            this.currency = currency;
        }
    }
}
