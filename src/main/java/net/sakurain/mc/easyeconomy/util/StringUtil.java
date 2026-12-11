package net.sakurain.mc.easyeconomy.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

public class StringUtil {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    public static Component toComponent(String text) {
        if (text == null) {
            return Component.empty();
        }
        return MINI_MESSAGE.deserialize(text);
    }

    public static String formatNumber(long number) {
        return String.format("%,d", number);
    }

    /**
     * 金额格式化：整数不带小数位，非整数保留两位小数并加千位分隔。
     *
     * <p>用于价格与金额的显示，保证 0.1 不会被显示成 0。</p>
     */
    public static String formatAmount(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount)) {
            return "0";
        }
        if (amount == Math.rint(amount) && Math.abs(amount) < 9.0E15) {
            return String.format("%,d", (long) amount);
        }
        return new java.text.DecimalFormat("#,##0.00").format(amount);
    }

    /**
     * 金额是否带小数部分（用于判断某个格式串会不会把小数抹成 0）。
     */
    public static boolean hasFraction(double amount) {
        return !Double.isNaN(amount) && !Double.isInfinite(amount)
                && Math.abs(amount - Math.rint(amount)) > 1.0E-9;
    }

    /**
     * 取金额的小数部分（形如 ".10"），用于给已经格式化的字符串补回丢失的小数位。
     */
    public static String fractionPart(double amount) {
        String text = new java.text.DecimalFormat("0.00").format(Math.abs(amount));
        int index = text.indexOf('.');
        return index < 0 ? "" : text.substring(index);
    }

    public static String capitalize(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return text.substring(0, 1).toUpperCase() + text.substring(1);
    }
}
