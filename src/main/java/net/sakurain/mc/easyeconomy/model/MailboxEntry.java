package net.sakurain.mc.easyeconomy.model;

import java.time.LocalDateTime;
import java.util.UUID;

public class MailboxEntry {

    private int id;
    private UUID playerUuid;
    private MailboxType type;
    private String itemType;
    private int itemAmount;
    /** 完整物品数据（Base64），null 表示旧数据，只能按材质还原 */
    private String itemData;
    private double currencyAmount;
    private boolean received;
    private LocalDateTime createTime;

    public MailboxEntry() {
    }

    public MailboxEntry(UUID playerUuid, MailboxType type, String itemType, int itemAmount,
                        double currencyAmount, boolean received, LocalDateTime createTime) {
        this(playerUuid, type, itemType, itemAmount, null, currencyAmount, received, createTime);
    }

    public MailboxEntry(UUID playerUuid, MailboxType type, String itemType, int itemAmount, String itemData,
                        double currencyAmount, boolean received, LocalDateTime createTime) {
        this.playerUuid = playerUuid;
        this.type = type;
        this.itemType = itemType;
        this.itemAmount = itemAmount;
        this.itemData = itemData;
        this.currencyAmount = currencyAmount;
        this.received = received;
        this.createTime = createTime;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public void setPlayerUuid(UUID playerUuid) {
        this.playerUuid = playerUuid;
    }

    public MailboxType getType() {
        return type;
    }

    public void setType(MailboxType type) {
        this.type = type;
    }

    public String getItemType() {
        return itemType;
    }

    public void setItemType(String itemType) {
        this.itemType = itemType;
    }

    public int getItemAmount() {
        return itemAmount;
    }

    public void setItemAmount(int itemAmount) {
        this.itemAmount = itemAmount;
    }

    public String getItemData() {
        return itemData;
    }

    public void setItemData(String itemData) {
        this.itemData = itemData;
    }

    public double getCurrencyAmount() {
        return currencyAmount;
    }

    public void setCurrencyAmount(double currencyAmount) {
        this.currencyAmount = currencyAmount;
    }

    public boolean isReceived() {
        return received;
    }

    public void setReceived(boolean received) {
        this.received = received;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }
}
