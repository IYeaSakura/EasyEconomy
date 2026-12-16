package net.sakurain.mc.easyeconomy.currency;

import org.bukkit.configuration.file.YamlConfiguration;

/**
 * 虚拟货币配置类。
 * 从 config.yml 的 currency 节加载，支持自定义名称、符号、格式、小数位等。
 */
public final class Currency {

    private final String id;
    private final String displayName;
    private final String symbol;
    private final String format;
    private final int decimalPlaces;
    private final double startingBalance;
    private final double maxBalance;

    public Currency(String id, String displayName, String symbol, String format,
                    int decimalPlaces, double startingBalance, double maxBalance) {
        this.id = id;
        this.displayName = displayName;
        this.symbol = symbol;
        this.format = format;
        this.decimalPlaces = decimalPlaces;
        this.startingBalance = startingBalance;
        this.maxBalance = maxBalance;
    }

    /**
     * 从 YamlConfiguration 加载货币配置。
     */
    public static Currency fromConfig(YamlConfiguration config) {
        String id = config.getString("currency.id", "coin");
        String displayName = config.getString("currency.display-name", "金币");
        String symbol = config.getString("currency.symbol", "<gold>⛁");
        String format = config.getString("currency.format", "%symbol%%amount%");
        int decimalPlaces = Math.max(0, config.getInt("currency.decimal-places", 0));
        double startingBalance = sanitizeStartingBalance(config.getDouble("currency.starting-balance", 100.0));
        double maxBalance = sanitizeMaxBalance(config.getDouble("currency.max-balance", 999999999.0));
        return new Currency(id, displayName, symbol, format, decimalPlaces, startingBalance, maxBalance);
    }

    private static double sanitizeStartingBalance(double value) {
        return Double.isFinite(value) ? Math.max(0.0, value) : 100.0;
    }

    private static double sanitizeMaxBalance(double value) {
        return Double.isFinite(value) && value > 0 ? value : 999999999.0;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getSymbol() {
        return symbol;
    }

    public String getFormat() {
        return format;
    }

    public int getDecimalPlaces() {
        return decimalPlaces;
    }

    public double getStartingBalance() {
        return startingBalance;
    }

    public double getMaxBalance() {
        return maxBalance;
    }

    /**
     * 格式化金额显示。
     * 例如: format = "%symbol%%amount%" → "⛁1,234"
     */
    public String format(double amount) {
        String formatted = formatDecimal(amount);
        return format
                .replace("%symbol%", symbol)
                .replace("%amount%", formatted)
                .replace("%name%", displayName);
    }

    /**
     * 格式化金额并附带货币名称。
     * 例如: "1,234 金币"
     */
    public String formatWithName(double amount) {
        return formatDecimal(amount) + " " + displayName;
    }

    /**
     * 按小数位格式化数字，添加千位分隔符。
     *
     * <p>配置的小数位为 0 时，只有金额确实没有小数部分才显示成整数；
     * 0.1 这类小额会强制保留两位小数，避免「0.1 被显示成 0」。</p>
     */
    private String formatDecimal(double amount) {
        if (decimalPlaces <= 0) {
            if (net.sakurain.mc.easyeconomy.util.StringUtil.hasFraction(amount)) {
                return new java.text.DecimalFormat("#,##0.00").format(amount);
            }
            long value = Math.round(amount);
            return String.format("%,d", value);
        } else {
            StringBuilder pattern = new StringBuilder("#,##0");
            if (decimalPlaces > 0) {
                pattern.append(".");
                for (int i = 0; i < decimalPlaces; i++) {
                    pattern.append("0");
                }
            }
            return new java.text.DecimalFormat(pattern.toString()).format(amount);
        }
    }
}
