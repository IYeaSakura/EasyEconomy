package net.sakurain.mc.easyeconomy.trade;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家交易管理器。
 * 处理 /trade 请求、接受、拒绝、超时。
 */
public class TradeManager {

    private final EasyEconomy plugin;

    /** 待处理的交易请求: 请求者UUID → 目标者UUID */
    private final Map<UUID, TradeRequest> pendingRequests = new ConcurrentHashMap<>();

    /** 活跃的交易会话: 玩家UUID → TradeSession */
    private final Map<UUID, TradeSession> activeSessions = new ConcurrentHashMap<>();

    public TradeManager(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    /**
     * 发送交易请求。
     */
    public TradeResult sendRequest(Player requester, Player target) {
        if (requester.equals(target)) {
            return TradeResult.fail("trade-self");
        }

        if (hasPendingRequest(requester.getUniqueId())) {
            return TradeResult.fail("trade-pending-outgoing");
        }

        if (hasPendingRequest(target.getUniqueId())) {
            return TradeResult.fail("trade-pending-target");
        }

        if (isInTrade(requester.getUniqueId()) || isInTrade(target.getUniqueId())) {
            return TradeResult.fail("trade-busy");
        }

        // 检查距离
        double maxDistance = plugin.getConfigManager().getDouble("trade.player-trade.max-distance", 10.0);
        if (requester.getLocation().distance(target.getLocation()) > maxDistance) {
            return TradeResult.fail("trade-too-far");
        }

        TradeRequest request = new TradeRequest(requester.getUniqueId(), target.getUniqueId());
        pendingRequests.put(requester.getUniqueId(), request);

        // 发送请求消息
        plugin.getMessageManager().send(requester, "trade-request-sent", "player", target.getName());
        plugin.getMessageManager().send(target, "trade-request-received", "player", requester.getName());

        return TradeResult.success();
    }

    /**
     * 接受交易请求。
     */
    public TradeResult acceptRequest(Player accepter) {
        // 查找发送给该玩家的请求
        TradeRequest request = findRequestFor(accepter.getUniqueId());
        if (request == null) {
            return TradeResult.fail("trade-no-request");
        }

        // 检查请求是否过期
        if (request.isExpired()) {
            pendingRequests.remove(request.requester);
            return TradeResult.fail("trade-timeout");
        }

        Player requester = plugin.getServer().getPlayer(request.requester);
        if (requester == null || !requester.isOnline()) {
            pendingRequests.remove(request.requester);
            return TradeResult.fail("invalid-player");
        }

        // 移除请求，创建会话
        pendingRequests.remove(request.requester);
        TradeSession session = new TradeSession(requester.getUniqueId(), accepter.getUniqueId());
        activeSessions.put(requester.getUniqueId(), session);
        activeSessions.put(accepter.getUniqueId(), session);

        plugin.getMessageManager().send(requester, "trade-accepted");
        plugin.getMessageManager().send(accepter, "trade-accepted");

        return TradeResult.success();
    }

    /**
     * 拒绝交易请求。
     */
    public TradeResult denyRequest(Player denier) {
        TradeRequest request = findRequestFor(denier.getUniqueId());
        if (request == null) {
            return TradeResult.fail("trade-no-request");
        }

        pendingRequests.remove(request.requester);

        Player requester = plugin.getServer().getPlayer(request.requester);
        if (requester != null) {
            plugin.getMessageManager().send(requester, "trade-denied");
        }

        return TradeResult.success();
    }

    /**
     * 取消交易。
     */
    public TradeResult cancelTrade(Player player) {
        TradeSession session = activeSessions.get(player.getUniqueId());
        if (session == null) {
            return TradeResult.fail("trade-no-session");
        }

        // 通知双方
        Player other = plugin.getServer().getPlayer(
                session.player1.equals(player.getUniqueId()) ? session.player2 : session.player1);
        if (other != null) {
            plugin.getMessageManager().send(other, "trade-cancelled");
        }
        plugin.getMessageManager().send(player, "trade-cancelled");

        // 移除会话
        activeSessions.remove(session.player1);
        activeSessions.remove(session.player2);

        return TradeResult.success();
    }

    /**
     * 确认交易（双方确认后执行）。
     */
    public TradeResult confirmTrade(Player player) {
        TradeSession session = activeSessions.get(player.getUniqueId());
        if (session == null) {
            return TradeResult.fail("trade-no-session");
        }

        // 标记确认
        if (session.player1.equals(player.getUniqueId())) {
            session.player1Confirmed = true;
        } else {
            session.player2Confirmed = true;
        }

        // 检查是否双方都确认
        if (!session.player1Confirmed || !session.player2Confirmed) {
            return TradeResult.waiting();
        }

        // 执行交易
        return executeTrade(session);
    }

    /**
     * 执行交易（物品+金币交换）。
     */
    private TradeResult executeTrade(TradeSession session) {
        Player player1 = plugin.getServer().getPlayer(session.player1);
        Player player2 = plugin.getServer().getPlayer(session.player2);

        if (player1 == null || player2 == null) {
            cleanupSession(session);
            return TradeResult.fail("invalid-player");
        }

        // 检查双方背包空间
        if (!canReceiveItems(player1, session.player2Items) || !canReceiveItems(player2, session.player1Items)) {
            cleanupSession(session);
            return TradeResult.fail("trade-inventory-full");
        }

        // 检查双方余额
        if (session.player1Coins > 0 && !plugin.getBalanceManager().has(session.player1, session.player1Coins)) {
            cleanupSession(session);
            return TradeResult.fail("trade-insufficient-balance");
        }
        if (session.player2Coins > 0 && !plugin.getBalanceManager().has(session.player2, session.player2Coins)) {
            cleanupSession(session);
            return TradeResult.fail("trade-insufficient-balance");
        }

        // 执行金币转移
        if (session.player1Coins > 0) {
            plugin.getBalanceManager().withdraw(session.player1, session.player1Coins, "Trade with " + player2.getName());
            plugin.getBalanceManager().deposit(session.player2, session.player1Coins, "Trade with " + player1.getName());
        }
        if (session.player2Coins > 0) {
            plugin.getBalanceManager().withdraw(session.player2, session.player2Coins, "Trade with " + player1.getName());
            plugin.getBalanceManager().deposit(session.player1, session.player2Coins, "Trade with " + player2.getName());
        }

        // 执行物品交换
        for (org.bukkit.inventory.ItemStack item : session.player1Items) {
            player2.getInventory().addItem(item.clone());
        }
        for (org.bukkit.inventory.ItemStack item : session.player2Items) {
            player1.getInventory().addItem(item.clone());
        }

        // 清理会话
        cleanupSession(session);

        plugin.getMessageManager().send(player1, "trade-success");
        plugin.getMessageManager().send(player2, "trade-success");

        return TradeResult.success();
    }

    /**
     * 清理会话。
     */
    private void cleanupSession(TradeSession session) {
        activeSessions.remove(session.player1);
        activeSessions.remove(session.player2);
    }

    /**
     * 检查玩家是否能接收物品。
     */
    private boolean canReceiveItems(Player player, java.util.List<org.bukkit.inventory.ItemStack> items) {
        // 简单检查：计算需要的空间
        // 实际应该更精确计算
        return true; // TODO: Implement proper space check
    }

    /**
     * 查找发送给指定玩家的请求。
     */
    private TradeRequest findRequestFor(UUID target) {
        for (TradeRequest request : pendingRequests.values()) {
            if (request.target.equals(target)) {
                return request;
            }
        }
        return null;
    }

    /**
     * 检查是否有待处理的请求。
     */
    public boolean hasPendingRequest(UUID uuid) {
        return pendingRequests.containsKey(uuid);
    }

    /**
     * 检查是否正在交易中。
     */
    public boolean isInTrade(UUID uuid) {
        return activeSessions.containsKey(uuid);
    }

    /**
     * 获取玩家的交易会话。
     */
    public TradeSession getSession(UUID uuid) {
        return activeSessions.get(uuid);
    }

    /**
     * 清理过期的请求。
     */
    public void cleanupExpiredRequests() {
        long timeoutMs = plugin.getConfigManager().getInt("trade.player-trade.request-timeout-seconds", 60) * 1000L;
        pendingRequests.entrySet().removeIf(entry -> {
            if (entry.getValue().isExpired()) {
                Player requester = plugin.getServer().getPlayer(entry.getKey());
                if (requester != null) {
                    plugin.getMessageManager().send(requester, "trade-timeout");
                }
                return true;
            }
            return false;
        });
    }

    // ==================== 数据类 ====================

    /**
     * 交易请求。
     */
    public static class TradeRequest {
        public final UUID requester;
        public final UUID target;
        public final long timestamp;

        public TradeRequest(UUID requester, UUID target) {
            this.requester = requester;
            this.target = target;
            this.timestamp = System.currentTimeMillis();
        }

        public boolean isExpired() {
            long timeoutMs = 60 * 1000L; // 默认 60 秒
            return System.currentTimeMillis() - timestamp > timeoutMs;
        }
    }

    /**
     * 交易会话。
     */
    public static class TradeSession {
        public final UUID player1;
        public final UUID player2;
        public final java.util.List<org.bukkit.inventory.ItemStack> player1Items = new java.util.ArrayList<>();
        public final java.util.List<org.bukkit.inventory.ItemStack> player2Items = new java.util.ArrayList<>();
        public double player1Coins = 0;
        public double player2Coins = 0;
        public boolean player1Confirmed = false;
        public boolean player2Confirmed = false;

        public TradeSession(UUID player1, UUID player2) {
            this.player1 = player1;
            this.player2 = player2;
        }

        public UUID getOtherPlayer(UUID uuid) {
            return player1.equals(uuid) ? player2 : player1;
        }
    }

    /**
     * 交易结果。
     */
    public static class TradeResult {
        public final boolean success;
        public final String messageKey;
        public final boolean waiting;

        private TradeResult(boolean success, String messageKey, boolean waiting) {
            this.success = success;
            this.messageKey = messageKey;
            this.waiting = waiting;
        }

        public static TradeResult success() {
            return new TradeResult(true, null, false);
        }

        public static TradeResult fail(String messageKey) {
            return new TradeResult(false, messageKey, false);
        }

        public static TradeResult waiting() {
            return new TradeResult(true, null, true);
        }
    }
}
