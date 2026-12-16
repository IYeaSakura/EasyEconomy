package net.sakurain.mc.easyeconomy.shop;

import net.sakurain.mc.easyeconomy.model.ShopType;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 全服限购用量统计。
 *
 * <p>限购是「全服」维度的：某个物品在限购周期内，全服累计交易数量达到上限后，
 * 系统就不再收购/出售该物品。用量保存在内存中（交易都在主线程结算，不会出现竞态），
 * 同时写入数据库流水，重启后可以恢复。</p>
 */
public class ShopLimitTracker {

    /** 一个物品在当前周期内的用量 */
    private static class Window {
        int used;
        LocalDateTime start;
        int periodSeconds;
    }

    private final Map<String, Window> windows = new HashMap<>();

    /**
     * 查询某个物品在当前周期内还可以交易的数量。
     *
     * @param limitAmount   周期内全服上限，0 表示不限制
     * @param periodSeconds 周期长度（秒）
     * @return 剩余可交易数量；不限制时返回 {@link Integer#MAX_VALUE}
     */
    public int getRemaining(ShopType shopType, String itemType, int limitAmount, int periodSeconds) {
        if (limitAmount <= 0) {
            return Integer.MAX_VALUE;
        }
        Window window = window(shopType, itemType, periodSeconds);
        return Math.max(0, limitAmount - window.used);
    }

    /**
     * 记录一笔成交，占用限购额度。
     */
    public void record(ShopType shopType, String itemType, int amount, int periodSeconds) {
        if (amount <= 0) {
            return;
        }
        Window window = window(shopType, itemType, periodSeconds);
        window.used += amount;
    }

    /**
     * 重启后从数据库流水恢复用量。
     *
     * @param usage 键为 {@code 方向:材质}，值为周期内已交易数量
     */
    public void restore(Map<String, Integer> usage) {
        for (Map.Entry<String, Integer> entry : usage.entrySet()) {
            String key = entry.getKey();
            int separator = key.indexOf(':');
            if (separator <= 0) {
                continue;
            }
            ShopType type = ShopType.fromKey(key.substring(0, separator));
            if (type == null) {
                continue;
            }
            Window window = new Window();
            window.used = entry.getValue();
            window.start = LocalDateTime.now();
            // 周期长度未知，等第一次访问时按当前配置补上（此时不清空已统计的用量）
            window.periodSeconds = 0;
            windows.put(key, window);
        }
    }

    /**
     * 按物品恢复用量，直接带上该物品自己的限购周期。
     */
    public void restore(ShopType shopType, String itemType, int used, int periodSeconds) {
        restore(shopType, itemType, used, periodSeconds, LocalDateTime.now());
    }

    /**
     * 按物品恢复用量，并尽量沿用原周期起点（最早一笔成交时间），避免重启后把周期整体顺延。
     */
    public void restore(ShopType shopType, String itemType, int used, int periodSeconds,
                        LocalDateTime start) {
        if (shopType == null || itemType == null || used <= 0 || periodSeconds <= 0) {
            return;
        }
        Window window = new Window();
        window.used = used;
        window.start = start == null ? LocalDateTime.now() : start;
        window.periodSeconds = periodSeconds;
        windows.put(shopType.getKey() + ":" + itemType, window);
    }

    /**
     * 清空统计（导入价格表或重载配置时使用）。
     */
    public void clear() {
        windows.clear();
    }

    private Window window(ShopType shopType, String itemType, int periodSeconds) {
        String key = shopType.getKey() + ":" + itemType;
        Window window = windows.get(key);
        LocalDateTime now = LocalDateTime.now();

        if (window == null) {
            window = new Window();
            window.start = now;
            window.periodSeconds = periodSeconds;
            windows.put(key, window);
            return window;
        }

        // 周期长度被管理员改动过：旧窗口作废，重新开始计时
        if (window.periodSeconds != periodSeconds) {
            if (window.periodSeconds == 0) {
                // 刚从数据库流水恢复的窗口：保留已统计的用量，只补上周期长度
                window.periodSeconds = periodSeconds;
            } else {
                window.used = 0;
                window.start = now;
                window.periodSeconds = periodSeconds;
            }
            return window;
        }

        // 周期到期：自动开启新周期
        if (periodSeconds > 0
                && Duration.between(window.start, now).getSeconds() >= periodSeconds) {
            window.used = 0;
            window.start = now;
        }
        return window;
    }
}
