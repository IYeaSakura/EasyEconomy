package net.sakurain.mc.easyeconomy.trade;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.economy.EconomyService;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.util.InventoryUtil;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家交易管理器。
 * 处理 /trade 请求、接受、拒绝、超时与双方确认。
 * 交易会话中的物品始终是“界面里的那一份”，失败或关闭时由界面负责归还，避免复制与丢失。
 */
public class TradeManager {

    private final EasyEconomy plugin;
    private final EconomyService economy;

    /** 待处理的交易请求: 请求者UUID → TradeRequest */
    private final Map<UUID, TradeRequest> pendingRequests = new ConcurrentHashMap<>();

    /** 活跃的交易会话: 玩家UUID → TradeSession */
    private final Map<UUID, TradeSession> activeSessions = new ConcurrentHashMap<>();

    /** 音效名写错只警告一次，避免每次倒计时都刷屏 */
    private boolean warnedBadSound = false;

    public TradeManager(EasyEconomy plugin) {
        this.plugin = plugin;
        this.economy = plugin.getEconomy();
    }

    /**
     * 发送交易请求。
     */
    public TradeResult sendRequest(Player requester, Player target) {
        if (!plugin.getFeatures().isEnabled(Feature.PLAYER_TRADE)) {
            return TradeResult.fail("feature-disabled");
        }

        if (requester.equals(target)) {
            // 与自己交易：仅供管理员测试交易流程，走独立分支
            return startSelfTrade(requester);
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

        double maxDistance = plugin.getConfigManager().getDouble("trade.player-trade.max-distance", 10.0);
        if (!requester.getWorld().equals(target.getWorld())
                || requester.getLocation().distance(target.getLocation()) > maxDistance) {
            return TradeResult.fail("trade-too-far");
        }

        long timeoutMs = plugin.getConfigManager().getInt("trade.player-trade.request-timeout-seconds", 60) * 1000L;
        TradeRequest request = new TradeRequest(requester.getUniqueId(), target.getUniqueId(), timeoutMs);
        pendingRequests.put(requester.getUniqueId(), request);

        plugin.getMessageManager().send(requester, "trade-request-sent", "player", target.getName());
        plugin.getMessageManager().send(target, "trade-request-received", "player", requester.getName());

        return TradeResult.success();
    }

    /**
     * 自助交易：同一玩家同时扮演交易双方。
     *
     * <p>仅供管理员在没有第二个玩家在场时测试交易流程使用。受配置开关
     * {@code trade.player-trade.allow-self-trade} 与权限 {@code easyeconomy.trade.self}
     * 双重限制，关闭开关后即使有权限也无法使用。</p>
     *
     * <p>与普通交易不同，自助交易不经过"请求 / 接受"流程，而是直接建立会话，
     * 由指令层立即打开界面。</p>
     */
    public TradeResult startSelfTrade(Player player) {
        if (!plugin.getConfigManager().getBoolean("trade.player-trade.allow-self-trade", true)) {
            return TradeResult.fail("trade-self");
        }
        if (!player.hasPermission("easyeconomy.trade.self")) {
            return TradeResult.fail("trade-self-no-permission");
        }
        if (isInTrade(player.getUniqueId())) {
            return TradeResult.fail("trade-busy");
        }

        TradeSession session = new TradeSession(player.getUniqueId(), player.getUniqueId());
        session.selfTrade = true;
        activeSessions.put(player.getUniqueId(), session);

        plugin.getMessageManager().send(player, "trade-self-started");
        return TradeResult.success();
    }

    /**
     * 判断某个玩家当前是否处于自助交易中。
     */
    public boolean isSelfTrade(UUID uuid) {
        TradeSession session = activeSessions.get(uuid);
        return session != null && session.isSelfTrade();
    }

    /**
     * 接受交易请求。
     */
    public TradeResult acceptRequest(Player accepter) {
        TradeRequest request = findRequestFor(accepter.getUniqueId());
        if (request == null) {
            return TradeResult.fail("trade-no-request");
        }

        if (request.isExpired()) {
            pendingRequests.remove(request.requester);
            return TradeResult.fail("trade-timeout");
        }

        Player requester = plugin.getServer().getPlayer(request.requester);
        if (requester == null || !requester.isOnline()) {
            pendingRequests.remove(request.requester);
            return TradeResult.fail("invalid-player");
        }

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

        Player other = plugin.getServer().getPlayer(session.getOtherPlayer(player.getUniqueId()));
        if (other != null && !other.equals(player)) {
            plugin.getMessageManager().send(other, "trade-cancelled");
        }
        plugin.getMessageManager().send(player, "trade-cancelled");

        activeSessions.remove(session.player1);
        activeSessions.remove(session.player2);

        return TradeResult.success();
    }

    /**
     * 确认交易（双方确认后执行）。
     *
     * @deprecated 新的交互是「准备完成 → 双方就绪 → 5 秒倒计时 → 自动成交」，
     *             请改用 {@link #markReady(Player)}。
     */
    @Deprecated
    public TradeResult confirmTrade(Player player) {
        return markReady(player);
    }

    /**
     * 玩家点击「准备完成」。
     *
     * <p>自己准备好货币和（或）物品后点击，双方都准备好后进入 5 秒倒计时，
     * 倒计时结束自动成交；期间任何一方都可以中止（关闭界面或点击取消准备）。</p>
     */
    public TradeResult markReady(Player player) {
        TradeSession session = activeSessions.get(player.getUniqueId());
        if (session == null) {
            return TradeResult.fail("trade-no-session");
        }
        if (session.countdownActive) {
            return TradeResult.fail("trade-countdown-running");
        }

        if (session.isSelfTrade()) {
            // 自助交易只有一个玩家，点击一次即代表双方准备完成
            session.player1Ready = true;
            session.player2Ready = true;
        } else if (session.player1.equals(player.getUniqueId())) {
            session.player1Ready = true;
        } else {
            session.player2Ready = true;
        }

        if (session.player1Ready && session.player2Ready) {
            if (!hasAnythingToTrade(session)) {
                // 两边都没有放东西，没什么可交易的
                resetReadiness(session);
                TradeGUI.refreshSession(session);
                return TradeResult.fail("trade-empty");
            }
            startCountdown(session);
        } else {
            TradeGUI.refreshSession(session);
        }

        return TradeResult.success();
    }

    /**
     * 玩家点击「取消准备」。
     *
     * <p>倒计时进行中时视为中止交易；否则只撤销自己的准备状态。</p>
     */
    public TradeResult cancelReady(Player player) {
        TradeSession session = activeSessions.get(player.getUniqueId());
        if (session == null) {
            return TradeResult.fail("trade-no-session");
        }

        if (session.countdownActive) {
            abortSession(player, "trade-aborted");
            return TradeResult.success();
        }

        if (session.player1.equals(player.getUniqueId())) {
            session.player1Ready = false;
        } else {
            session.player2Ready = false;
        }
        TradeGUI.refreshSession(session);
        return TradeResult.success();
    }

    /**
     * 被交易方点击「拒绝交易」：直接中止整笔交易。
     *
     * <p>与「取消准备」不同，这个动作会立刻关闭双方界面并归还物品，
     * 语义上就是「我不接受这笔交易」。</p>
     */
    public TradeResult rejectTrade(Player player) {
        TradeSession session = activeSessions.get(player.getUniqueId());
        if (session == null) {
            return TradeResult.fail("trade-no-session");
        }
        abortSession(player, "trade-rejected");
        return TradeResult.success();
    }

    /**
     * 点击界面右下角的「取消交易」：无论是否在倒计时，立刻中止整笔交易。
     *
     * <p>与 {@link #rejectTrade(Player)} 的区别只在提示文案——「拒绝」强调我不接受，
     * 「取消」是双方都可能按下的中性说法。</p>
     */
    public TradeResult abortTrade(Player player) {
        TradeSession session = activeSessions.get(player.getUniqueId());
        if (session == null) {
            return TradeResult.fail("trade-no-session");
        }
        abortSession(player, "trade-aborted");
        return TradeResult.success();
    }

    /**
     * 中止交易：双方界面关闭，物品原样归还。
     */
    private void abortSession(Player player, String messageKey) {
        TradeSession session = activeSessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        activeSessions.remove(session.player1);
        activeSessions.remove(session.player2);
        session.countdownActive = false;

        plugin.getMessageManager().send(player, messageKey);

        Player other = plugin.getServer().getPlayer(session.getOtherPlayer(player.getUniqueId()));
        if (other != null && !other.equals(player)) {
            plugin.getMessageManager().send(other, messageKey);
        }

        TradeGUI.closeSession(session);
    }

    /**
     * 双方都准备好了：开始倒计时。
     */
    private void startCountdown(TradeSession session) {
        session.countdownActive = true;
        session.countdownRemaining = 5;
        playCountdownSound(session);
        TradeGUI.refreshSession(session);
        scheduleCountdownTick(session, 5);
    }

    /**
     * 倒计时音效：每秒给双方播放一次「叮」，让玩家不用盯着界面也知道还剩几秒。
     *
     * <p>声音名、音量、音调都来自 {@code trade.player-trade.countdown-sound.*}。
     * 枚举名写错时退回音符盒的清脆声，并且只警告一次，避免一个笔误让倒计时静音。</p>
     */
    private void playCountdownSound(TradeSession session) {
        if (!plugin.getConfigManager().getBoolean("trade.player-trade.countdown-sound.enabled", true)) {
            return;
        }
        String raw = plugin.getConfigManager()
                .getString("trade.player-trade.countdown-sound.name", "BLOCK_NOTE_BLOCK_PLING");
        float volume = (float) plugin.getConfigManager()
                .getDouble("trade.player-trade.countdown-sound.volume", 1.0D);
        float pitch = (float) plugin.getConfigManager()
                .getDouble("trade.player-trade.countdown-sound.pitch", 1.2D);

        Sound sound;
        try {
            sound = Sound.valueOf(raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            if (!warnedBadSound) {
                warnedBadSound = true;
                plugin.getLogger().warning("Unknown trade countdown sound '" + raw
                        + "', falling back to BLOCK_NOTE_BLOCK_PLING");
            }
            sound = Sound.BLOCK_NOTE_BLOCK_PLING;
        }

        // 自助交易时两侧是同一个玩家，用集合去重，避免一次响两下
        Set<UUID> targets = new LinkedHashSet<>();
        targets.add(session.player1);
        targets.add(session.player2);
        for (UUID id : targets) {
            Player target = plugin.getServer().getPlayer(id);
            if (target != null && target.isOnline()) {
                target.playSound(target.getLocation(), sound, volume, pitch);
            }
        }
    }

    /**
     * 倒计时：每秒刷新一次玻璃板，归零后自动成交。
     *
     * <p>交易被中止（会话被移除）时不再续期，倒计时自然停止。</p>
     */
    private void scheduleCountdownTick(TradeSession session, int remaining) {
        plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, task -> {
            if (!isSessionActive(session)) {
                return;
            }

            session.countdownRemaining = remaining - 1;
            if (session.countdownRemaining <= 0) {
                session.countdownRemaining = 0;
                session.countdownActive = false;
                executeTrade(session);
                return;
            }

            playCountdownSound(session);
            TradeGUI.refreshSession(session);
            scheduleCountdownTick(session, session.countdownRemaining);
        }, 20L);
    }

    /**
     * 会话是否仍然有效（未被取消或完成）。
     */
    private boolean isSessionActive(TradeSession session) {
        return !session.completed && activeSessions.get(session.player1) == session;
    }

    /**
     * 交易中是否有货币或物品。
     */
    private boolean hasAnythingToTrade(TradeSession session) {
        return session.player1Coins > 0 || session.player2Coins > 0
                || !session.player1Items.isEmpty() || !session.player2Items.isEmpty();
    }

    /**
     * 执行交易。
     * 物品由界面持有的那一份转移给对面，会话标记完成后再关闭界面，界面不会重复归还。
     */
    private TradeResult executeTrade(TradeSession session) {
        Player player1 = plugin.getServer().getPlayer(session.player1);
        Player player2 = plugin.getServer().getPlayer(session.player2);

        if (player1 == null || player2 == null) {
            cleanupSession(session);
            return TradeResult.fail("invalid-player");
        }

        if (session.isSelfTrade()) {
            // 自助交易：两侧物品进同一个背包、两侧金币出自同一个钱包，
            // 必须合并检查，否则会出现"各自都够、合计不够"的死局
            List<ItemStack> allItems = new ArrayList<>(session.player1Items);
            allItems.addAll(session.player2Items);
            if (!canReceiveItems(player1, allItems)) {
                resetReadiness(session);
                return TradeResult.fail("trade-inventory-full");
            }

            double need = session.player1Coins + session.player2Coins;
            if (need > 0 && !economy.has(session.player1, need)) {
                resetReadiness(session);
                return TradeResult.fail("trade-insufficient-balance");
            }
        } else {
            if (!canReceiveItems(player1, session.player2Items) || !canReceiveItems(player2, session.player1Items)) {
                resetReadiness(session);
                return TradeResult.fail("trade-inventory-full");
            }

            if (session.player1Coins > 0 && !economy.has(session.player1, session.player1Coins)) {
                resetReadiness(session);
                return TradeResult.fail("trade-insufficient-balance");
            }
            if (session.player2Coins > 0 && !economy.has(session.player2, session.player2Coins)) {
                resetReadiness(session);
                return TradeResult.fail("trade-insufficient-balance");
            }
        }

        // 玩家之间的交易默认不扣税，税率可配置（0-100）
        double taxPercent = Math.max(0, Math.min(100, plugin.getConfigManager()
                .getDouble("trade.player-trade.tax-percent", 0)));

        if (session.player1Coins > 0) {
            if (!payTrade(session.player1, session.player2, session.player1Coins, taxPercent, player2.getName())) {
                resetReadiness(session);
                return TradeResult.fail("trade-insufficient-balance");
            }
        }
        if (session.player2Coins > 0) {
            if (!payTrade(session.player2, session.player1, session.player2Coins, taxPercent, player1.getName())) {
                resetReadiness(session);
                return TradeResult.fail("trade-insufficient-balance");
            }
        }

        for (ItemStack item : session.player1Items) {
            InventoryUtil.giveItems(player2, item.clone());
        }
        for (ItemStack item : session.player2Items) {
            InventoryUtil.giveItems(player1, item.clone());
        }

        // 写入交易记录，管理员可以在 /shop history 中核对这次交易
        double totalCoins = session.player1Coins + session.player2Coins;
        plugin.getTransactionManager().recordDirectTrade(
                session.player1, player1.getName(),
                session.player2, player2.getName(),
                session.player1Items, session.player2Items,
                totalCoins, totalCoins * taxPercent / 100.0);

        session.completed = true;
        cleanupSession(session);

        double taxAmount = totalCoins * taxPercent / 100.0;
        // 没有设置税率时（默认 0.00）不提示税费，避免出现「税费 0」这种无用信息
        String successKey = taxAmount > 0 ? "trade-success" : "trade-success-free";

        if (session.isSelfTrade()) {
            plugin.getMessageManager().send(player1,
                    taxAmount > 0 ? "trade-self-success" : "trade-self-success-free",
                    "amount", economy.format(taxAmount));
            TradeGUI.closeSession(session);
            return TradeResult.success();
        }

        plugin.getMessageManager().send(player1, successKey, "amount", economy.format(taxAmount));
        plugin.getMessageManager().send(player2, successKey, "amount", economy.format(taxAmount));

        // 成交后关闭双方界面（界面里的物品已经转移，不会被重复归还）
        TradeGUI.closeSession(session);

        return TradeResult.success();
    }

    /**
     * 交易内的货币转移，扣除配置的税费。
     */
    private boolean payTrade(UUID from, UUID to, double amount, double taxPercent, String otherName) {
        if (!economy.withdraw(from, amount, "Trade with " + otherName)) {
            return false;
        }
        double tax = amount * taxPercent / 100.0;
        double net = amount - tax;
        double paid = economy.deposit(to, net, "Trade with " + otherName);
        if (paid < net) {
            // 对方余额上限导致少入账时退回付款方，避免金额蒸发
            economy.deposit(from, net - paid, "Trade refund");
        }
        return true;
    }

    /**
     * 检查玩家能否接收这些物品（按材质汇总后比较剩余空间）。
     */
    private boolean canReceiveItems(Player player, List<ItemStack> items) {
        if (items.isEmpty()) {
            return true;
        }
        Map<Material, Integer> required = new HashMap<>();
        for (ItemStack item : items) {
            required.merge(item.getType(), item.getAmount(), Integer::sum);
        }
        for (Map.Entry<Material, Integer> entry : required.entrySet()) {
            if (InventoryUtil.getFreeSpace(player, entry.getKey()) < entry.getValue()) {
                return false;
            }
        }
        return true;
    }

    private void resetReadiness(TradeSession session) {
        session.player1Ready = false;
        session.player2Ready = false;
    }

    private void cleanupSession(TradeSession session) {
        activeSessions.remove(session.player1);
        activeSessions.remove(session.player2);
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

    public boolean hasPendingRequest(UUID uuid) {
        return pendingRequests.containsKey(uuid);
    }

    public boolean isInTrade(UUID uuid) {
        return activeSessions.containsKey(uuid);
    }

    public TradeSession getSession(UUID uuid) {
        return activeSessions.get(uuid);
    }

    /**
     * 玩家退出时清理其相关状态。
     *
     * <p>若不处理，中途退出会留下悬挂的会话：对方会一直卡在"交易中"，
     * 退出者重新上线后也会因为 activeSessions 里还残留记录而无法再次交易。</p>
     *
     * <p>退出时 Bukkit 会为该玩家的打开界面触发 InventoryCloseEvent，
     * TradeGUI.onClose 负责把已放入的物品退还，因此这里只需清理会话状态。</p>
     */
    public void handleQuit(UUID uuid) {
        // 该玩家发出的请求，以及发给他的请求，一并移除
        pendingRequests.entrySet().removeIf(entry ->
                entry.getKey().equals(uuid) || entry.getValue().target.equals(uuid));

        TradeSession session = activeSessions.remove(uuid);
        if (session == null) {
            return;
        }

        UUID otherId = session.getOtherPlayer(uuid);
        activeSessions.remove(otherId);

        // 自助交易时对方就是自己，不必再发通知
        if (otherId.equals(uuid)) {
            return;
        }

        Player other = plugin.getServer().getPlayer(otherId);
        if (other != null && other.isOnline()) {
            plugin.getMessageManager().send(other, "trade-cancelled");
        }
    }

    /**
     * 清理过期的请求。
     */
    public void cleanupExpiredRequests() {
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
        public final long timeoutMs;

        public TradeRequest(UUID requester, UUID target, long timeoutMs) {
            this.requester = requester;
            this.target = target;
            this.timestamp = System.currentTimeMillis();
            this.timeoutMs = timeoutMs;
        }

        public boolean isExpired() {
            return System.currentTimeMillis() - timestamp > timeoutMs;
        }
    }

    /**
     * 交易会话。
     */
    public static class TradeSession {
        public final UUID player1;
        public final UUID player2;
        public final List<ItemStack> player1Items = new ArrayList<>();
        public final List<ItemStack> player2Items = new ArrayList<>();
        public double player1Coins = 0;
        public double player2Coins = 0;
        public boolean player1Ready = false;
        public boolean player2Ready = false;
        /** 交易是否已完成。完成后关闭界面不再归还物品 */
        public boolean completed = false;
        /** 是否为自助交易（同一玩家扮演双方，仅用于测试） */
        public boolean selfTrade = false;
        /** 倒计时是否进行中（双方都已准备完成） */
        public boolean countdownActive = false;
        /** 倒计时剩余秒数 */
        public int countdownRemaining = 0;

        public TradeSession(UUID player1, UUID player2) {
            this.player1 = player1;
            this.player2 = player2;
        }

        public boolean isSelfTrade() {
            return selfTrade;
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
