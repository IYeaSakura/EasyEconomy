package net.sakurain.mc.easyeconomy.model;

import java.time.LocalDateTime;
import java.util.UUID;

public class PlayerListing {

    private int id;
    private UUID seller;
    private String sellerName;
    private String itemType;
    private int itemAmount;
    /** 完整物品数据（Base64），null 表示旧数据，只能按材质还原 */
    private String itemData;
    private double price;
    private LocalDateTime postTime;
    private ListingStatus status;

    public PlayerListing() {
    }

    public PlayerListing(UUID seller, String sellerName, String itemType, int itemAmount, double price,
                         LocalDateTime postTime, ListingStatus status) {
        this(seller, sellerName, itemType, itemAmount, null, price, postTime, status);
    }

    public PlayerListing(UUID seller, String sellerName, String itemType, int itemAmount, String itemData,
                         double price, LocalDateTime postTime, ListingStatus status) {
        this.seller = seller;
        this.sellerName = sellerName;
        this.itemType = itemType;
        this.itemAmount = itemAmount;
        this.itemData = itemData;
        this.price = price;
        this.postTime = postTime;
        this.status = status;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public UUID getSeller() {
        return seller;
    }

    public void setSeller(UUID seller) {
        this.seller = seller;
    }

    public String getSellerName() {
        return sellerName;
    }

    public void setSellerName(String sellerName) {
        this.sellerName = sellerName;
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

    public double getPrice() {
        return price;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public LocalDateTime getPostTime() {
        return postTime;
    }

    public void setPostTime(LocalDateTime postTime) {
        this.postTime = postTime;
    }

    public ListingStatus getStatus() {
        return status;
    }

    public void setStatus(ListingStatus status) {
        this.status = status;
    }
}
