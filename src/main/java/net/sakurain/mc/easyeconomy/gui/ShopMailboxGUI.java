package net.sakurain.mc.easyeconomy.gui;

import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.model.MailboxEntry;
import net.sakurain.mc.easyeconomy.model.MailboxType;
import net.sakurain.mc.easyeconomy.util.InventoryUtil;
import net.sakurain.mc.easyeconomy.util.ItemCodec;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 信箱界面：领取离线交易收益与被退回的物品。
 */
public class ShopMailboxGUI extends AbstractGUI {

    private final int page;
    private final Map<Integer, Integer> slotToEntryId = new HashMap<>();

    public ShopMailboxGUI(Player player, int page) {
        super(player, "mailbox-menu", 6);
        this.page = Math.max(0, page);
        initialize();
    }

    @Override
    public void initialize() {
        slotToEntryId.clear();
        fillBorder(plugin.getGuiManager().getBorderMaterial());

        List<MailboxEntry> entries;
        try {
            entries = plugin.getDatabaseManager().getMailboxDAO().findByPlayer(player.getUniqueId());
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load mailbox: " + e.getMessage());
            return;
        }

        if (entries.isEmpty()) {
            setItem(22, createGuiItem(Material.PAPER, text("gui.mailbox-menu.empty", "<gray>信箱为空")));
            setItem(49, plugin.getGuiManager().getGuiItem("mailbox-menu.items.back"));
            return;
        }

        int itemsPerPage = 28;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, entries.size());

        int slot = 10;
        for (int i = start; i < end; i++) {
            if (slot >= 44) break;
            if (slot % 9 == 8) slot += 2;

            MailboxEntry entry = entries.get(i);
            setItem(slot, buildEntryItem(entry));
            slotToEntryId.put(slot, entry.getId());
            slot++;
        }

        if (page > 0) {
            setItem(45, plugin.getGuiManager().getGuiItem("mailbox-menu.items.previous-page"));
        }
        setItem(49, plugin.getGuiManager().getGuiItem("mailbox-menu.items.back"));
        if (end < entries.size()) {
            setItem(53, plugin.getGuiManager().getGuiItem("mailbox-menu.items.next-page"));
        }
    }

    private ItemStack buildEntryItem(MailboxEntry entry) {
        if (entry.getType() == MailboxType.CURRENCY) {
            ItemStack item = createGuiItem(Material.GOLD_INGOT,
                    text("gui.mailbox-menu.currency-item", "<gold>货币"));
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                List<Component> lore = new ArrayList<>(plugin.getMessageManager().guiList(
                        "gui.mailbox-menu.currency-lore",
                        "amount", plugin.getEconomy().format(entry.getCurrencyAmount())));
                if (lore.isEmpty()) {
                    lore.add(StringUtil.toComponent("<gray>数量: <yellow>"
                            + plugin.getEconomy().format(entry.getCurrencyAmount())));
                }
                lore.add(StringUtil.toComponent(text("gui.mailbox-menu.click-claim", "<green>点击领取")));
                meta.lore(lore);
                item.setItemMeta(meta);
            }
            return item;
        }

        ItemStack item = ItemCodec.restore(entry.getItemData(), entry.getItemType(), entry.getItemAmount());
        if (item == null) {
            item = new ItemStack(Material.BARRIER);
        }
        item.setAmount(Math.max(1, Math.min(entry.getItemAmount(), item.getMaxStackSize())));

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            List<Component> lore = new ArrayList<>(plugin.getMessageManager().guiList(
                    "gui.mailbox-menu.item-lore",
                    "amount", String.valueOf(entry.getItemAmount())));
            if (lore.isEmpty()) {
                lore.add(StringUtil.toComponent("<gray>数量: <yellow>" + entry.getItemAmount()));
            }
            lore.add(StringUtil.toComponent(text("gui.mailbox-menu.click-claim", "<green>点击领取")));
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getSlot();

        if (slot == 49) {
            new ShopMainGUI(player).open();
            return;
        }
        if (slot == 45 && page > 0) {
            new ShopMailboxGUI(player, page - 1).open();
            return;
        }
        if (slot == 53) {
            new ShopMailboxGUI(player, page + 1).open();
            return;
        }
        if (slot > 44) return;

        Integer entryId = slotToEntryId.get(slot);
        if (entryId == null) return;

        MailboxEntry entry;
        try {
            List<MailboxEntry> entries = plugin.getDatabaseManager().getMailboxDAO()
                    .findByPlayer(player.getUniqueId());
            entry = entries.stream().filter(e -> e.getId() == entryId).findFirst().orElse(null);
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to load mailbox entry: " + e.getMessage());
            return;
        }

        if (entry == null) return;

        if (entry.getType() == MailboxType.CURRENCY) {
            double amount = entry.getCurrencyAmount();
            double deposited = plugin.getEconomy().deposit(player.getUniqueId(), amount, "Mailbox currency claim");
            if (deposited < amount) {
                // 余额上限导致部分未入账：把剩余金额留在信箱
                try {
                    plugin.getDatabaseManager().getMailboxDAO()
                            .updateCurrencyAmount(entryId, amount - deposited);
                } catch (SQLException ex) {
                    plugin.getLogger().severe("Failed to update mailbox currency: " + ex.getMessage());
                }
                if (deposited <= 0) {
                    plugin.getMessageManager().send(player, "mailbox-claim-failed");
                    return;
                }
                plugin.getMessageManager().send(player, "mailbox-partial");
                new ShopMailboxGUI(player, page).open();
                return;
            }
        } else {
            ItemStack item = ItemCodec.restore(entry.getItemData(), entry.getItemType(), entry.getItemAmount());
            if (item == null) {
                plugin.getMessageManager().send(player, "mailbox-item-broken");
                return;
            }
            if (InventoryUtil.getFreeSpace(player, item.getType()) < item.getAmount()) {
                plugin.getMessageManager().send(player, "inventory-full");
                return;
            }
            InventoryUtil.giveItems(player, item);
        }

        try {
            plugin.getDatabaseManager().getMailboxDAO().markReceived(entryId);
            plugin.getMessageManager().send(player, "mailbox-receive");
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to mark mailbox received: " + e.getMessage());
        }

        new ShopMailboxGUI(player, page).open();
    }

    private String text(String path, String fallback, String... placeholders) {
        String value = plugin.getMessageManager().guiRaw(path, placeholders);
        return value == null ? fallback : value;
    }

    private ItemStack createGuiItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(StringUtil.toComponent(name));
            item.setItemMeta(meta);
        }
        return item;
    }
}
