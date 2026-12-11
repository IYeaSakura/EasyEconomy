package net.sakurain.mc.easyeconomy.feature;

import net.sakurain.mc.easyeconomy.EasyEconomy;

/**
 * 功能开关读取器。
 * 指令、GUI 入口与交易逻辑都从这里判断模块是否启用，避免只关了一半。
 */
public class FeatureService {

    private final EasyEconomy plugin;

    public FeatureService(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled(Feature feature) {
        // 未配置时默认开启，避免升级后功能突然消失
        return plugin.getConfigManager().getBoolean(feature.getConfigPath(), true);
    }

    /**
     * GUI 动作是否允许执行。用于隐藏被关闭模块的菜单项。
     */
    public boolean isActionAllowed(String action) {
        if (action == null || action.isEmpty()) {
            return true;
        }
        return switch (action) {
            case "open:buy" -> isEnabled(Feature.SYSTEM_BUY);
            case "open:sell" -> isEnabled(Feature.SYSTEM_SELL);
            case "open:market", "open:my-listings" -> isEnabled(Feature.PLAYER_MARKET);
            case "open:mailbox" -> isEnabled(Feature.MAILBOX);
            case "open:history" -> isEnabled(Feature.TRADE_HISTORY);
            default -> true;
        };
    }
}
