package net.sakurain.mc.easyeconomy.api.events;

import net.sakurain.mc.easyeconomy.model.TradeType;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

/**
 * 交易完成事件。
 * 当任何交易（系统买卖、玩家交易、转账）完成时触发。
 */
public class TradeCompleteEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final TradeType tradeType;
    private final UUID buyer;
    private final String buyerName;
    private final UUID seller;
    private final String sellerName;
    private final String itemType;
    private final int itemAmount;
    private final double price;
    private final double tax;

    public TradeCompleteEvent(TradeType tradeType, UUID buyer, String buyerName,
                              UUID seller, String sellerName, String itemType,
                              int itemAmount, double price, double tax) {
        this.tradeType = tradeType;
        this.buyer = buyer;
        this.buyerName = buyerName;
        this.seller = seller;
        this.sellerName = sellerName;
        this.itemType = itemType;
        this.itemAmount = itemAmount;
        this.price = price;
        this.tax = tax;
    }

    public TradeType getTradeType() {
        return tradeType;
    }

    public UUID getBuyer() {
        return buyer;
    }

    public String getBuyerName() {
        return buyerName;
    }

    public UUID getSeller() {
        return seller;
    }

    public String getSellerName() {
        return sellerName;
    }

    public String getItemType() {
        return itemType;
    }

    public int getItemAmount() {
        return itemAmount;
    }

    public double getPrice() {
        return price;
    }

    public double getTax() {
        return tax;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
