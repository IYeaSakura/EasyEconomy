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
 * 系统出售 GUI。
 * 显示所有出售分类，点击分类进入查看该分类下的物品。
 */
public class ShopSellGUI extends ConfigurableGUI {

    private final PriceManager priceManager;
    private String currentCategory = null;

    public ShopSellGUI(Player player) {
        this(player, null);
    }

    public ShopSellGUI(Player player, String category) {
        super(player, "sell-menu");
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
        List<PriceManager.CategoryConfig> categories = priceManager.getSellCategories(player);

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
        List<PriceManager.ItemPrice> items = priceManager.getSellItems(player, categoryId);

        int slot = 10;
        for (PriceManager.ItemPrice itemPrice : items) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            double actualPrice = priceManager.getSellPrice(player, itemPrice);

            ItemStack item = new ItemStack(itemPrice.material, itemPrice.amount);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(StringUtil.toComponent("<gray>购买数量: <yellow>" + itemPrice.amount));
                lore.add(StringUtil.toComponent("<gray>花费: <yellow>" + plugin.getBalanceManager().getCurrency().format(actualPrice)));
                lore.add(StringUtil.toComponent(""));
                lore.add(StringUtil.toComponent("<green>左键购买 1 组"));
                lore.add(StringUtil.toComponent("<green>右键购买全部"));
                meta.lore(lore);
                item.setItemMeta(meta);
            }

            setItem(slot, item, "sell", itemPrice);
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
            new ShopSellGUI(player).open();
            return;
        }

        if (action.equals("category")) {
            PriceManager.CategoryConfig cat = (PriceManager.CategoryConfig) getData(slot);
            if (cat != null) {
                String categoryId = findCategoryId(cat);
                if (categoryId != null) {
                    new ShopSellGUI(player, categoryId).open();
                }
            }
            return;
        }

        if (action.equals("sell")) {
            PriceManager.ItemPrice itemPrice = (PriceManager.ItemPrice) getData(slot);
            if (itemPrice == null) return;

            double price = priceManager.getSellPrice(player, itemPrice);

            var result = event.getClick().isRightClick()
                    ? plugin.getTransactionManager().systemSellMax(player, itemPrice.material.name(), itemPrice.amount, price)
                    : plugin.getTransactionManager().systemSell(player, itemPrice.material.name(), itemPrice.amount, price);

            plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
            if (result.isSuccess()) {
                if (currentCategory != null) {
                    new ShopSellGUI(player, currentCategory).open();
                } else {
                    new ShopSellGUI(player).open();
                }
            }
        }
    }

    private String findCategoryId(PriceManager.CategoryConfig cat) {
        for (String key : priceManager.getSellCategoryIds()) {
            if (priceManager.getSellCategory(key) == cat) {
                return key;
            }
        }
        return null;
    }
}
