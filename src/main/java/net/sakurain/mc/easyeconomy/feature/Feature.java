package net.sakurain.mc.easyeconomy.feature;

import net.sakurain.mc.easyeconomy.config.MessageManager;

/**
 * 可独立开关的功能模块。
 * 配置项位于 config.yml 的 features 节点。
 * 显示名称从语言文件读取（messages.feature-names.&lt;key&gt;），保证中英文一致。
 */
public enum Feature {

    SYSTEM_BUY("system-buy", "features.system-buy", "系统收购"),
    SYSTEM_SELL("system-sell", "features.system-sell", "系统出售"),
    PLAYER_MARKET("player-market", "features.player-market", "玩家市场"),
    PLAYER_TRADE("player-trade", "features.player-trade", "玩家交易"),
    MAILBOX("mailbox", "features.mailbox", "信箱"),
    TRADE_HISTORY("trade-history", "features.trade-history", "交易记录"),
    BALANCE_TOP("balance-top", "features.balance-top", "余额排行榜"),
    PAY("pay", "features.pay", "转账");

    private static MessageManager messages;

    private final String key;
    private final String configPath;
    private final String fallbackName;

    Feature(String key, String configPath, String fallbackName) {
        this.key = key;
        this.configPath = configPath;
        this.fallbackName = fallbackName;
    }

    /**
     * 由主类在初始化时注入，用于解析当前语言的显示名称。
     */
    public static void bind(MessageManager messageManager) {
        messages = messageManager;
    }

    public String getKey() {
        return key;
    }

    public String getConfigPath() {
        return configPath;
    }

    public String getDisplayName() {
        if (messages != null) {
            String translated = messages.featureName(key);
            if (translated != null) {
                return translated;
            }
        }
        return fallbackName;
    }
}
