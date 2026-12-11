package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.model.ShopType;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;

/**
 * 价格管理主界面。
 *
 * <p>只有三个入口：查看并维护「系统收购 / 系统出售」的价格表，
 * 或者直接拿主手物品进去改价并一键上架。所有改动即时写入数据库，重启不丢失。</p>
 */
public class ShopPriceMainGUI extends ShopPriceGUI {

    private static final int SLOT_HELD = 0;
    private static final int SLOT_STATS = 4;
    private static final int SLOT_HELP = 8;
    private static final int SLOT_BUY = 20;
    private static final int SLOT_SELL = 24;
    private static final int SLOT_IMPORT = 38;
    private static final int SLOT_CLOSE = 40;

    /** 导入需要二次确认：第一次点击只是「上膛」 */
    private boolean importArmed;

    public ShopPriceMainGUI(Player player) {
        super(player, "price-admin.title", null);
        build();
    }

    private void build() {
        fillAll(Material.GRAY_STAINED_GLASS_PANE);

        set(SLOT_HELD, heldIcon());
        set(SLOT_STATS, icon(Material.EMERALD,
                lang("price-admin.main.stats"),
                langList("price-admin.main.stats-lore",
                        "buy", String.valueOf(priceManager.getPrices(ShopType.BUY).size()),
                        "sell", String.valueOf(priceManager.getPrices(ShopType.SELL).size()))));
        set(SLOT_HELP, icon(Material.PAPER,
                lang("price-admin.main.help"),
                langList("price-admin.main.help-lore")));

        set(SLOT_BUY, icon(Material.EMERALD_BLOCK,
                lang("price-admin.main.buy"),
                langList("price-admin.main.buy-lore",
                        "count", String.valueOf(priceManager.getPrices(ShopType.BUY).size()))));
        set(SLOT_SELL, icon(Material.DIAMOND_BLOCK,
                lang("price-admin.main.sell"),
                langList("price-admin.main.sell-lore",
                        "count", String.valueOf(priceManager.getPrices(ShopType.SELL).size()))));

        set(SLOT_IMPORT, icon(importArmed ? Material.REDSTONE_TORCH : Material.HOPPER,
                lang(importArmed ? "price-admin.main.import-confirm" : "price-admin.main.import"),
                langList(importArmed ? "price-admin.main.import-confirm-lore" : "price-admin.main.import-lore")));
        set(SLOT_CLOSE, icon(Material.BARRIER,
                lang("price-admin.main.close"),
                langList("price-admin.main.close-lore")));
    }

    /**
     * 手持物品卡：图标直接用主手物品，空手时显示提示。
     */
    private ItemStack heldIcon() {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || held.getType().isAir()) {
            return icon(Material.GRAY_DYE,
                    lang("price-admin.main.held-empty"),
                    langList("price-admin.main.held-empty-lore"));
        }
        String itemType = held.getType().getKey().getKey().toLowerCase(Locale.ROOT);
        return icon(held.getType(),
                lang("price-admin.main.held", "item", itemType),
                langList("price-admin.main.held-lore", "item", itemType));
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getSlot();

        switch (slot) {
            case SLOT_BUY -> new ShopPriceListGUI(player, ShopType.BUY).open();
            case SLOT_SELL -> new ShopPriceListGUI(player, ShopType.SELL).open();
            case SLOT_HELD -> handleHeld();
            case SLOT_HELP -> {
                // 帮助卡已在 lore 中写明，无需额外动作
            }
            case SLOT_IMPORT -> handleImport();
            case SLOT_CLOSE -> player.closeInventory();
            default -> {
            }
        }
    }

    /**
     * 从 prices.yml 重新导入（需要二次确认，避免误操作覆盖整张价格表）。
     */
    private void handleImport() {
        if (!importArmed) {
            importArmed = true;
            build();
            plugin.getMessageManager().send(player, "price-import-confirm");
            return;
        }
        importArmed = false;
        int imported = priceManager.importFromYaml(true);
        build();
        plugin.getMessageManager().send(player, "price-import-success", "count", String.valueOf(imported));
    }

    /**
     * 直接编辑主手物品（改完在面板里点保存按钮即可上架）。
     */
    private void handleHeld() {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || held.getType().isAir()) {
            plugin.getMessageManager().send(player, "hand-empty");
            return;
        }
        new ShopPriceEditGUI(player, null, held.getType()).open();
    }
}
