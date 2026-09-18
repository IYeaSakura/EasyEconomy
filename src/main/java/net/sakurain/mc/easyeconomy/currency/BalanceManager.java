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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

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
    private final Currency currency;
    private final BalanceDAO balanceDAO;

    /** 内存缓存：UUID → 余额 */
    private final Map<UUID, Double> cache = new ConcurrentHashMap<>();

    /** 脏数据队列：等待持久化的 UUID */
    private final BlockingQueue<UUID> dirtyQueue = new LinkedBlockingQueue<>();

    /** 脏数据集合：防止重复入队 */
    private final Set<UUID> dirtySet = ConcurrentHashMap.newKeySet();

    /** 异步写入线程 */
    private Thread flushThread;
    private volatile boolean running = true;

    public BalanceManager(EasyEconomy plugin, Currency currency, BalanceDAO balanceDAO) {
        this.plugin = plugin;
        this.currency = currency;
        this.balanceDAO = balanceDAO;
    }

    /**
     * 启动异步刷新线程。
     */
    public void start() {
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
     */
    public void shutdown() {
        running = false;
        if (flushThread != null) {
            flushThread.interrupt();
        }
        flush();
        plugin.getLogger().info("BalanceManager shutdown, final flush completed.");
    }

    // ==================== 查询操作 ====================

    /**
     * 获取玩家余额（O(1) 内存查询）。
     */
    public double getBalance(UUID uuid) {
        return cache.getOrDefault(uuid, 0.0);
    }

    /**
     * 检查玩家是否有足够余额。
     */
    public boolean has(UUID uuid, double amount) {
        return getBalance(uuid) >= amount;
    }

    // ==================== 修改操作 ====================

    /**
     * 存款（增加余额）。
     *
     * @return 实际存入金额（受 maxBalance 限制）
     */
    public double deposit(UUID uuid, double amount, String reason) {
        if (amount <= 0) return 0;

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
        if (amount <= 0) return true;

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
        if (amount < 0) return false;
        if (amount > currency.getMaxBalance()) return false;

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
        if (amount <= 0) return false;
        if (from.equals(to)) return false;

        UUID first = from.compareTo(to) < 0 ? from : to;
        UUID second = from.compareTo(to) < 0 ? to : from;

        double fromOld, fromNew, toOld, toNew;

        synchronized (getLock(first)) {
            synchronized (getLock(second)) {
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
     * 玩家加入时：加载余额到缓存。
     */
    public void loadPlayer(UUID uuid) {
        if (cache.containsKey(uuid)) return;

        try {
            Double balance = balanceDAO.findByUuid(uuid);
            if (balance != null) {
                cache.put(uuid, balance);
            } else {
                // 新玩家，发放初始余额
                cache.put(uuid, currency.getStartingBalance());
                markDirty(uuid);
                plugin.getLogger().info("New player " + uuid + " initialized with " + currency.getStartingBalance() + " " + currency.getDisplayName());
            }
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load balance for " + uuid + ": " + e.getMessage());
            cache.put(uuid, currency.getStartingBalance());
        }
    }

    /**
     * 玩家退出时：标记脏数据（等待批量写入），可选择立即移除缓存。
     */
    public void unloadPlayer(UUID uuid, boolean removeFromCache) {
        markDirty(uuid);
        if (removeFromCache) {
            cache.remove(uuid);
        }
    }

    // ==================== 批量持久化 ====================

    /**
     * 将所有脏数据写入数据库。
     */
    public void flush() {
        if (dirtySet.isEmpty()) return;

        java.util.List<UUID> batch = new java.util.ArrayList<>(200);
        dirtyQueue.drainTo(batch, 200);

        if (batch.isEmpty()) return;

        // 从 dirtySet 中移除已取出的 UUID
        batch.forEach(dirtySet::remove);

        // 收集当前余额
        Map<UUID, Double> toWrite = new ConcurrentHashMap<>();
        for (UUID uuid : batch) {
            Double balance = cache.get(uuid);
            if (balance != null) {
                toWrite.put(uuid, balance);
            }
        }

        if (toWrite.isEmpty()) return;

        // 异步写入（Paper AsyncScheduler，数据库操作不占用主线程）
        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                balanceDAO.batchUpsert(toWrite);
                plugin.getLogger().fine("Flushed " + toWrite.size() + " balances to database.");
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to flush balances: " + e.getMessage());
                // 重新标记为脏数据，下次重试
                toWrite.keySet().forEach(this::markDirty);
            }
        });
    }

    /**
     * 强制立即写入指定玩家的余额（用于重要操作）。
     */
    public void flushPlayer(UUID uuid) {
        Double balance = cache.get(uuid);
        if (balance == null) return;

        plugin.getServer().getAsyncScheduler().runNow(plugin, t -> {
            try {
                balanceDAO.upsert(uuid, balance);
                dirtySet.remove(uuid);
                dirtyQueue.remove(uuid);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to flush player " + uuid + ": " + e.getMessage());
                markDirty(uuid);
            }
        });
    }

    // ==================== 内部方法 ====================

    private void markDirty(UUID uuid) {
        if (dirtySet.add(uuid)) {
            dirtyQueue.offer(uuid);
        }
    }

    private Object getLock(UUID uuid) {
        // 使用 UUID 的 hashCode 作为锁，减少锁对象数量
        return LOCKS[Math.abs(uuid.hashCode() % LOCKS.length)];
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
        Bukkit.getPluginManager().callEvent(event);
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

    public void unloadPlayer(Player player, boolean removeFromCache) {
        unloadPlayer(player.getUniqueId(), removeFromCache);
    }

    public Currency getCurrency() {
        return currency;
    }
}
