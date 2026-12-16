package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.util.ItemUtil;
import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.model.TradeRecord;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import net.sakurain.mc.easyeconomy.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 交易记录界面。
 */
public class ShopHistoryGUI extends AbstractGUI {

    private final List<TradeRecord> records;

    /**
     * 异步加载交易记录后在玩家所在线程打开界面。
     */
    public static void openAsync(Player player) {
        EasyEconomy plugin = EasyEconomy.getInstance();
        int limit = plugin.getConfigManager().getInt("trade.history.max-records", 20);
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            List<TradeRecord> records;
            try {
                records = plugin.getDatabaseManager().getTradeRecordDAO()
                        .findRecentByPlayer(player.getUniqueId(), limit);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load trade history: " + e.getMessage());
                return;
            }
            plugin.getServer().getGlobalRegionScheduler().run(plugin, t -> {
                if (!player.isOnline()) return;
                new ShopHistoryGUI(player, records).open();
            });
        });
    }

    private ShopHistoryGUI(Player player, List<TradeRecord> records) {
        super(player, "history-menu", 6);
        this.records = records;
        initialize();
    }

    @Override
    public void initialize() {
        fillBorder(plugin.getGuiManager().getBorderMaterial());

        if (records.isEmpty()) {
            setItem(22, createGuiItem(Material.PAPER,
                    text("gui.history-menu.empty", "<gray>暂无交易记录"), new ArrayList<>()));
        } else {
            int slot = 10;
            for (TradeRecord record : records) {
                if (slot >= 44) break;
                if (slot % 9 == 8) slot += 2;

                Material material = ItemUtil.matchMaterial(record.getItemType());
                if (material == null) material = Material.BARRIER;

                String typeName = switch (record.getTradeType()) {
                    case SYSTEM_BUY -> text("gui.history-menu.type.system-buy", "卖给系统");
                    case SYSTEM_SELL -> text("gui.history-menu.type.system-sell", "从系统购买");
                    case PLAYER_TRADE -> text("gui.history-menu.type.player-trade", "玩家交易");
                };

                List<Component> lore = new ArrayList<>(plugin.getMessageManager().guiList(
                        "gui.history-menu.record-lore",
                        "type", typeName,
                        "item", record.getItemType(),
                        "amount", String.valueOf(record.getItemAmount()),
                        "price", plugin.getEconomy().format(record.getPrice())));

                if (lore.isEmpty()) {
                    lore.add(StringUtil.toComponent("<gray>类型: <yellow>" + typeName));
                    lore.add(StringUtil.toComponent("<gray>物品: <yellow>" + record.getItemType()));
                }
                if (record.getBuyerName() != null) {
                    lore.add(StringUtil.toComponent(text("gui.history-menu.buyer",
                            "<gray>买家: <yellow>%player%", "player", record.getBuyerName())));
                }
                if (record.getSellerName() != null) {
                    lore.add(StringUtil.toComponent(text("gui.history-menu.seller",
                            "<gray>卖家: <yellow>%player%", "player", record.getSellerName())));
                }
                lore.add(StringUtil.toComponent(text("gui.history-menu.time",
                        "<gray>时间: <yellow>%time%", "time", TimeUtil.format(record.getTradeTime()))));

                setItem(slot, createRecordItem(material, record.getItemAmount(), lore));
                slot++;
            }
        }

        setItem(49, plugin.getGuiManager().getGuiItem("history-menu.items.back"));
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        if (event.getSlot() == 49) {
            new ShopMainGUI(player).open();
        }
    }

    private String text(String path, String fallback, String... placeholders) {
        String value = plugin.getMessageManager().guiRaw(path, placeholders);
        return value == null ? fallback : value;
    }

    private ItemStack createRecordItem(Material material, int amount, List<Component> lore) {
        ItemStack item = new ItemStack(material, Math.max(1, Math.min(amount, material.getMaxStackSize())));
        var meta = item.getItemMeta();
        if (meta != null) {
            if (lore != null && !lore.isEmpty()) {
                meta.lore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }
}
