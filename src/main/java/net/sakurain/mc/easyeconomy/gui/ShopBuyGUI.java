package net.sakurain.mc.easyeconomy.gui;

import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.model.ShopPrice;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.shop.PriceManager;
import net.sakurain.mc.easyeconomy.transaction.TransactionResult;
import net.sakurain.mc.easyeconomy.util.InventoryUtil;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import net.sakurain.mc.easyeconomy.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 系统收购 GUI：玩家把物品卖给系统。
 *
 * <p>物品不再分分类，全部平铺展示；数量多时按每页 28 个分页。</p>
 *
 * <p>图标永远只显示 1 个物品，价格按「单价」计算：</p>
 * <ul>
 *   <li>左键：出售 1 个</li>
 *   <li>右键：出售 1 组（按物品最大堆叠数，64 / 16 / 1）</li>
 *   <li>中键：出售背包内该物品的全部</li>
 * </ul>
 */
public class ShopBuyGUI extends ConfigurableGUI {

    /** 每页展示的物品数量 */
    private static final int ITEMS_PER_PAGE = 28;

    private final PriceManager priceManager;
    private int page;

    public ShopBuyGUI(Player player) {
        this(player, 0);
    }

    public ShopBuyGUI(Player player, int page) {
        super(player, "buy-menu");
        this.priceManager = EasyEconomy.getInstance().getPriceManager();
        this.page = Math.max(0, page);
        loadLayout();
        showItems();
    }

    private void showItems() {
        List<ShopPrice> items = priceManager.getBuyItems(player);

        int start = page * ITEMS_PER_PAGE;
        if (start >= items.size() && page > 0) {
            // 物品被删除或权限变化导致当前页越界时，回到第一页
            this.page = 0;
            start = 0;
        }
        int end = Math.min(start + ITEMS_PER_PAGE, items.size());

        int slot = 10;
        for (int i = start; i < end; i++) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            ShopPrice price = items.get(i);
            double unitPrice = priceManager.getBuyPrice(player, price);
            int stack = Math.max(1, price.getMaterial().getMaxStackSize());

            // 图标始终只显示 1 个物品
            ItemStack item = new ItemStack(price.getMaterial());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                if (price.getDisplayName() != null && !price.getDisplayName().isEmpty()) {
                    meta.displayName(StringUtil.toComponent(price.getDisplayName()));
                }
                List<Component> lore = new ArrayList<>(plugin.getMessageManager().guiList("gui.shop.buy-hint",
                        "price", plugin.getEconomy().format(unitPrice),
                        "reward", plugin.getEconomy().format(unitPrice),
                        "stack", String.valueOf(stack)));
                appendLimitInfo(lore, ShopType.BUY, price);
                if (!lore.isEmpty()) {
                    meta.lore(lore);
                }
                item.setItemMeta(meta);
            }

            setItem(slot, item, "buy", price);
            slot++;
        }

        // 翻页按钮：没有对应页面时清空，避免出现点了没反应的按钮
        if (page > 0) {
            setItem(45, navItem("gui.buy-menu.items.previous-page.name", "<yellow>上一页"), "prev-page", null);
        } else {
            clearSlot(45);
        }
        if (end < items.size()) {
            setItem(53, navItem("gui.buy-menu.items.next-page.name", "<yellow>下一页"), "next-page", null);
        } else {
            clearSlot(53);
        }
    }

    /**
     * 追加全服限购信息。
     *
     * <p>没有限购时什么都不显示——「不限量」这种默认值属于废话，
     * 玩家看不到这行反而更清爽。</p>
     */
    private void appendLimitInfo(List<Component> lore, ShopType type, ShopPrice price) {
        if (!price.hasLimit()) {
            return;
        }
        int remaining = priceManager.getRemaining(type, price);
        int limit = price.getLimitAmount();
        lore.addAll(plugin.getMessageManager().guiList("gui.shop.limit-remaining",
                "used", String.valueOf(Math.max(0, limit - remaining)),
                "limit", String.valueOf(limit),
                "remaining", String.valueOf(remaining),
                "period", TimeUtil.formatDuration(priceManager.effectivePeriod(price))));
    }

    private ItemStack navItem(String langPath, String fallback) {
        String name = plugin.getMessageManager().guiRaw(langPath);
        ItemStack item = new ItemStack(Material.ARROW);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(StringUtil.toComponent(name != null ? name : fallback));
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        String action = getAction(slot);
        if (action == null) return;

        if (action.equals("open:main")) {
            new ShopMainGUI(player).open();
            return;
        }

        if (action.equals("prev-page")) {
            if (page > 0) {
                new ShopBuyGUI(player, page - 1).open();
            }
            return;
        }

        if (action.equals("next-page")) {
            new ShopBuyGUI(player, page + 1).open();
            return;
        }

        if (action.equals("buy")) {
            if (!plugin.getFeatures().isEnabled(Feature.SYSTEM_BUY)) {
                plugin.getMessageManager().send(player, "feature-disabled",
                        "feature", Feature.SYSTEM_BUY.getDisplayName());
                return;
            }

            Object data = getData(slot);
            if (!(data instanceof ShopPrice price)) {
                return;
            }

            double unitPrice = priceManager.getBuyPrice(player, price);
            TransactionResult result;

            if (event.getClick() == ClickType.MIDDLE) {
                // 中键：背包里的全部都卖给系统
                result = plugin.getTransactionManager().systemBuyAll(player, price.getItemType(), unitPrice);
            } else if (event.getClick().isRightClick()) {
                // 右键：一组
                int stack = Math.max(1, price.getMaterial().getMaxStackSize());
                int amount = Math.min(stack, InventoryUtil.countItems(player, price.getMaterial()));
                result = plugin.getTransactionManager().systemBuy(player, price.getItemType(), amount, unitPrice);
            } else {
                // 左键：1 个
                result = plugin.getTransactionManager().systemBuy(player, price.getItemType(), 1, unitPrice);
            }

            plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
            if (result.isSuccess()) {
                new ShopBuyGUI(player, page).open();
            }
        }
    }

    public int getPage() {
        return page;
    }
}
