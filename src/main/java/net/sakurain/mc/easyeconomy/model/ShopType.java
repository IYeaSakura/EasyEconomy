package net.sakurain.mc.easyeconomy.model;

import java.util.Locale;

/**
 * 系统商店的交易方向。
 *
 * <ul>
 *   <li>{@link #BUY} 系统收购：玩家把物品卖给系统，拿到货币。</li>
 *   <li>{@link #SELL} 系统出售：玩家用货币从系统购买物品。</li>
 * </ul>
 */
public enum ShopType {

    BUY("buy"),
    SELL("sell");

    private final String key;

    ShopType(String key) {
        this.key = key;
    }

    /**
     * 配置文件与指令里使用的标识（buy / sell）。
     */
    public String getKey() {
        return key;
    }

    /**
     * 解析 buy / sell，解析失败返回 null。
     */
    public static ShopType fromKey(String key) {
        if (key == null) {
            return null;
        }
        String value = key.trim().toLowerCase(Locale.ROOT);
        for (ShopType type : values()) {
            if (type.key.equals(value)) {
                return type;
            }
        }
        return null;
    }
}
