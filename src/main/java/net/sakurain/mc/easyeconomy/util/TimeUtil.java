package net.sakurain.mc.easyeconomy.util;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class TimeUtil {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static final long MINUTE = 60L;
    public static final long HOUR = 60L * MINUTE;
    public static final long DAY = 24L * HOUR;
    public static final long WEEK = 7L * DAY;

    public static String format(LocalDateTime time) {
        if (time == null) return "";
        return time.format(FORMATTER);
    }

    public static String formatRemaining(LocalDateTime expireTime) {
        if (expireTime == null) return "未知";
        long seconds = Duration.between(LocalDateTime.now(), expireTime).getSeconds();
        if (seconds <= 0) return "已过期";

        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;

        if (hours > 0) {
            return String.format("%d小时 %d分钟", hours, minutes);
        } else if (minutes > 0) {
            return String.format("%d分钟 %d秒", minutes, secs);
        } else {
            return String.format("%d秒", secs);
        }
    }

    /**
     * 解析限购周期文本，返回秒数；无法解析时返回 -1。
     *
     * <p>支持 {@code 30m}（分钟）、{@code 6h}（小时）、{@code 2d}（天）、{@code 1w}（周），
     * 纯数字按小时处理。</p>
     */
    public static long parsePeriod(String input) {
        if (input == null) {
            return -1;
        }
        String value = input.trim().toLowerCase(java.util.Locale.ROOT);
        if (value.isEmpty()) {
            return -1;
        }

        char unit = value.charAt(value.length() - 1);
        long multiplier;
        String numberPart;

        switch (unit) {
            case 'm' -> {
                multiplier = MINUTE;
                numberPart = value.substring(0, value.length() - 1);
            }
            case 'h' -> {
                multiplier = HOUR;
                numberPart = value.substring(0, value.length() - 1);
            }
            case 'd' -> {
                multiplier = DAY;
                numberPart = value.substring(0, value.length() - 1);
            }
            case 'w' -> {
                multiplier = WEEK;
                numberPart = value.substring(0, value.length() - 1);
            }
            default -> {
                // 纯数字：按小时处理
                try {
                    long hours = Long.parseLong(value);
                    return hours <= 0 ? -1 : hours * HOUR;
                } catch (NumberFormatException e) {
                    return -1;
                }
            }
        }

        try {
            long amount = Long.parseLong(numberPart);
            return amount <= 0 ? -1 : amount * multiplier;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /**
     * 把秒数格式化成紧凑文本，例如 604800 → {@code 1w}，3600 → {@code 1h}。
     */
    public static String formatDuration(long seconds) {
        if (seconds <= 0) {
            return "-";
        }
        if (seconds % WEEK == 0) {
            return (seconds / WEEK) + "w";
        }
        if (seconds % DAY == 0) {
            return (seconds / DAY) + "d";
        }
        if (seconds % HOUR == 0) {
            return (seconds / HOUR) + "h";
        }
        if (seconds % MINUTE == 0) {
            return (seconds / MINUTE) + "m";
        }
        return seconds + "s";
    }
}
