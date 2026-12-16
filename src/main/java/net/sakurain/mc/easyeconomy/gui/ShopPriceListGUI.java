package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.model.ShopPrice;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 价格表物品列表（管理员视图）。
 *
 * <p>按物品键名排序方便查找，点击任意条目进入编辑界面。
 * 这里显示的是完整价格表，不按玩家权限过滤。</p>
 */
public class ShopPriceListGUI extends ShopPriceGUI {

    /** 每页条目数：第 2~5 行，共 36 格 */
    private static final int ITEMS_PER_PAGE = 36;
    /** 第一个条目槽位 */
    private static final int FIRST_ITEM_SLOT = 9;

    private int page;
    /** 槽位 → 条目，避免点到空白填充物时误入编辑界面 */
    private final Map<Integer, ShopPrice> entrySlots = new HashMap<>();

    public ShopPriceListGUI(Player player, ShopType shopType) {
        this(player, shopType, 0);
    }

    public ShopPriceListGUI(Player player, ShopType shopType, int page) {
        super(player, "price-admin.list.title", shopType);
        this.page = Math.max(0, page);
        build();
    }

    private void build() {
        fillAll(Material.GRAY_STAINED_GLASS_PANE);
        entrySlots.clear();

        List<ShopPrice> all = new ArrayList<>(priceManager.getPrices(shopType));
        all.sort(Comparator.comparing(ShopPrice::getItemType));

        int totalPages = Math.max(1, (all.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        if (page >= totalPages) {
            page = totalPages - 1;
        }
        int start = page * ITEMS_PER_PAGE;
        int end = Math.min(start + ITEMS_PER_PAGE, all.size());

        // 顶部说明
        set(0, icon(Material.CHEST,
                lang("price-admin.list.header"),
                langList("price-admin.list.header-lore")));
        set(4, icon(Material.PAPER,
                lang("price-admin.list.stats", "count", String.valueOf(all.size())),
                langList("price-admin.list.stats-lore", "count", String.valueOf(all.size()))));
        set(8, icon(Material.GOLD_INGOT,
                lang("price-admin.list.add-held"),
                langList("price-admin.list.add-held-lore")));

        // 条目
        int slot = FIRST_ITEM_SLOT;
        for (int i = start; i < end; i++) {
            set(slot, entryIcon(all.get(i)));
            entrySlots.put(slot, all.get(i));
            slot++;
        }

        // 底部导航
        set(45, icon(Material.ARROW, lang("price-admin.list.back"), null));
        if (page > 0) {
            set(47, icon(Material.ARROW, lang("price-admin.list.prev-page"), null));
        }
        set(49, icon(Material.MAP,
                lang("price-admin.list.page-info",
                        "page", String.valueOf(page + 1),
                        "pages", String.valueOf(totalPages)),
                null));
        if (end < all.size()) {
            set(51, icon(Material.ARROW, lang("price-admin.list.next-page"), null));
        }
        set(53, icon(Material.BOOK,
                lang("price-admin.list.help"),
                langList("price-admin.list.help-lore")));
    }

    /**
     * 条目图标：物品本体 + 单价 / 限购 / 权限。
     */
    private ItemStack entryIcon(ShopPrice price) {
        List<String> lore = new ArrayList<>(langList("price-admin.list.entry-lore",
                "item", price.getItemType(),
                "price", formatPrice(price.getUnitPrice()),
                "currency", plugin.getEconomy().currencyName(),
                "limit", limitText(price),
                "permission", price.getPermission() == null
                        ? lang("price-admin.list.no-permission") : price.getPermission()));
        return icon(price.getMaterial(), null, lore);
    }

    /**
     * 限购的可读描述。
     */
    private String limitText(ShopPrice price) {
        if (!price.hasLimit()) {
            return lang("price-admin.list.unlimited");
        }
        String period = TimeUtil.formatDuration(priceManager.effectivePeriod(price));
        return lang("price-admin.list.limit-value",
                "limit", String.valueOf(price.getLimitAmount()),
                "period", period);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getSlot();

        ShopPrice entry = entrySlots.get(slot);
        if (entry != null) {
            if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) {
                removeEntry(entry);
            } else {
                new ShopPriceEditGUI(player, shopType, entry.getMaterial()).open();
            }
            return;
        }

        switch (slot) {
            case 45 -> new ShopPriceMainGUI(player).open();
            case 47 -> {
                if (page > 0) {
                    new ShopPriceListGUI(player, shopType, page - 1).open();
                }
            }
            case 51 -> new ShopPriceListGUI(player, shopType, page + 1).open();
            case 53 -> {
                // 帮助卡
            }
            case 8 -> {
                ItemStack held = player.getInventory().getItemInMainHand();
                if (held == null || held.getType().isAir()) {
                    plugin.getMessageManager().send(player, "hand-empty");
                    return;
                }
                new ShopPriceEditGUI(player, shopType, held.getType()).open();
            }
            default -> {
            }
        }
    }

    /**
     * 右键直接移除条目（移除后原地刷新列表）。
     */
    private void removeEntry(ShopPrice entry) {
        if (!priceManager.removePrice(shopType, entry.getItemType())) {
            plugin.getMessageManager().send(player, "price-save-failed");
            return;
        }
        plugin.getMessageManager().send(player, "price-removed",
                "item", entry.getItemType(),
                "type", typeName(shopType));
        build();
    }
}
