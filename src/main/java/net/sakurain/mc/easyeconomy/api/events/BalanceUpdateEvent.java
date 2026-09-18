package net.sakurain.mc.easyeconomy.api.events;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

/**
 * 余额变更事件。
 * 当任何玩家的余额发生变化时触发，其他插件可监听此事件。
 */
public class BalanceUpdateEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID playerUuid;
    private final double oldBalance;
    private final double newBalance;
    private final Type type;
    private final String reason;

    public BalanceUpdateEvent(UUID playerUuid, double oldBalance, double newBalance, Type type, String reason) {
        this.playerUuid = playerUuid;
        this.oldBalance = oldBalance;
        this.newBalance = newBalance;
        this.type = type;
        this.reason = reason;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public double getOldBalance() {
        return oldBalance;
    }

    public double getNewBalance() {
        return newBalance;
    }

    public Type getType() {
        return type;
    }

    public String getReason() {
        return reason;
    }

    public double getDifference() {
        return newBalance - oldBalance;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    public enum Type {
        DEPOSIT,        // 存款
        WITHDRAW,       // 取款
        SET,            // 管理员设置
        TRANSFER_IN,    // 转入
        TRANSFER_OUT    // 转出
    }
}
