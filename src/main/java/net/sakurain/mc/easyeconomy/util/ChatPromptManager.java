package net.sakurain.mc.easyeconomy.util;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 聊天输入管理器。
 *
 * <p>管理员在 GUI 里需要填写精确数字（例如 0.35 这样的单价）或文本（例如权限节点）时，
 * 界面里点按钮输入很别扭，这里提供一个「关掉界面 → 在聊天栏输入 → 自动回到界面」的通道。</p>
 *
 * <p>每个玩家同时只保留一个待处理的输入请求。</p>
 */
public class ChatPromptManager {

    /** 聊天输入请求超过该时间未输入即作废，避免离开界面后吞掉下一条公屏聊天 */
    private static final long PROMPT_TTL_MS = 60_000L;

    private record PendingPrompt(Consumer<String> handler, long expiresAt) {
        boolean isExpired() {
            return System.currentTimeMillis() > expiresAt;
        }
    }

    private final EasyEconomy plugin;
    private final Map<UUID, PendingPrompt> pending = new ConcurrentHashMap<>();

    public ChatPromptManager(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    /**
     * 该玩家是否有待处理的聊天输入（已过期的请求会顺带清理）。
     */
    public boolean hasPending(Player player) {
        PendingPrompt prompt = pending.get(player.getUniqueId());
        if (prompt == null) {
            return false;
        }
        if (prompt.isExpired()) {
            pending.remove(player.getUniqueId(), prompt);
            return false;
        }
        return true;
    }

    /**
     * 请求一次聊天输入。
     *
     * @param handler 收到输入内容后的处理逻辑，会在主线程执行
     */
    public void prompt(Player player, Consumer<String> handler) {
        pending.put(player.getUniqueId(),
                new PendingPrompt(handler, System.currentTimeMillis() + PROMPT_TTL_MS));
    }

    /**
     * 取消该玩家的待处理输入（例如插件关闭、玩家掉线）。
     */
    public void cancel(Player player) {
        pending.remove(player.getUniqueId());
    }

    /**
     * 取出并移除待处理的输入请求；过期请求视为不存在。
     *
     * @return 处理逻辑；没有待处理请求时返回 null
     */
    public Consumer<String> take(Player player) {
        PendingPrompt prompt = pending.remove(player.getUniqueId());
        if (prompt == null || prompt.isExpired()) {
            return null;
        }
        return prompt.handler();
    }

    /**
     * 在主线程执行一次聊天输入处理。
     */
    public void handleAsync(Player player, String message) {
        Consumer<String> handler = take(player);
        if (handler == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                handler.accept(message);
            } catch (Exception e) {
                plugin.getLogger().warning("Chat prompt handler error: " + e.getMessage());
            }
        });
    }
}
