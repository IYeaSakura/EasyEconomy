package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.shop.PriceManager;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 系统收购 GUI。
 * 显示所有收购分类，点击分类进入查看该分类下的物品。
 */
public class ShopBuyGUI extends ConfigurableGUI {

    private final PriceManager priceManager;
    private String currentCategory = null;

    public ShopBuyGUI(Player player) {
        this(player, null);
    }

    public ShopBuyGUI(Player player, String category) {
        super(player, "buy-menu");
        this.priceManager = EasyEconomy.getInstance().getPriceManager();
        this.currentCategory = category;
        loadLayout();
        if (category == null) {
            showCategories();
        } else {
            showItems(category);
        }
    }

    /**
     * 显示分类列表。
     */
    private void showCategories() {
        List<PriceManager.CategoryConfig> categories = priceManager.getBuyCategories(player);

        int slot = 10;
        for (PriceManager.CategoryConfig cat : categories) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            ItemStack item = new ItemStack(cat.icon);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.displayName(StringUtil.toComponent(cat.displayName));
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(StringUtil.toComponent("<gray>点击浏览分类"));
                lore.add(StringUtil.toComponent("<gray>物品数量: <yellow>" + cat.items.size()));
                meta.lore(lore);
                item.setItemMeta(meta);
            }

            setItem(slot, item, "category", cat);
            slot++;
        }
    }

    /**
     * 显示指定分类下的物品。
     */
    private void showItems(String categoryId) {
        List<PriceManager.ItemPrice> items = priceManager.getBuyItems(player, categoryId);

        int slot = 10;
        for (PriceManager.ItemPrice itemPrice : items) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            double actualPrice = priceManager.getBuyPrice(player, itemPrice);

            ItemStack item = new ItemStack(itemPrice.material, itemPrice.amount);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(StringUtil.toComponent("<gray>出售数量: <yellow>" + itemPrice.amount));
                lore.add(StringUtil.toComponent("<gray>获得: <yellow>" + plugin.getBalanceManager().getCurrency().format(actualPrice)));
                lore.add(StringUtil.toComponent(""));
                lore.add(StringUtil.toComponent("<green>左键出售 1 组"));
                lore.add(StringUtil.toComponent("<green>右键出售全部"));
                meta.lore(lore);
                item.setItemMeta(meta);
            }

            setItem(slot, item, "buy", itemPrice);
            slot++;
        }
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

        if (action.equals("back:categories")) {
            new ShopBuyGUI(player).open();
            return;
        }

        if (action.equals("category")) {
            PriceManager.CategoryConfig cat = (PriceManager.CategoryConfig) getData(slot);
            if (cat != null) {
                String categoryId = findCategoryId(cat);
                if (categoryId != null) {
                    new ShopBuyGUI(player, categoryId).open();
                }
            }
            return;
        }

        if (action.equals("buy")) {
            PriceManager.ItemPrice itemPrice = (PriceManager.ItemPrice) getData(slot);
            if (itemPrice == null) return;

            double price = priceManager.getBuyPrice(player, itemPrice);

            var result = event.getClick().isRightClick()
                    ? plugin.getTransactionManager().systemBuyMax(player, itemPrice.material.name(), itemPrice.amount, price)
                    : plugin.getTransactionManager().systemBuy(player, itemPrice.material.name(), itemPrice.amount, price);

            plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
            if (result.isSuccess()) {
                if (currentCategory != null) {
                    new ShopBuyGUI(player, currentCategory).open();
                } else {
                    new ShopBuyGUI(player).open();
                }
            }
        }
    }

    private String findCategoryId(PriceManager.CategoryConfig cat) {
        // 通过遍历找到 category ID
        for (String key : priceManager.getBuyCategoryIds()) {
            if (priceManager.getBuyCategory(key) == cat) {
                return key;
            }
        }
        return null;
    }
}
