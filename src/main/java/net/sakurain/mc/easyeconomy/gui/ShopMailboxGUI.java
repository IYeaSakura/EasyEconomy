package net.sakurain.mc.easyeconomy.gui;

import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 信箱界面：领取离线交易收益与被退回的物品。
 */
public class ShopMailboxGUI extends AbstractGUI {

    private final int page;
    private final List<MailboxEntry> entries;
    private final Map<Integer, MailboxEntry> slotToEntry = new HashMap<>();

    /** 每个玩家最新一次异步打开请求的序号：晚到的旧查询结果直接丢弃，避免旧页覆盖新页 */
    private static final Map<UUID, AtomicInteger> OPEN_GENERATION = new ConcurrentHashMap<>();

    /**
     * 异步加载信箱数据后在玩家所在线程打开界面。
     */
    public static void openAsync(Player player, int page) {
        EasyEconomy plugin = EasyEconomy.getInstance();
        UUID uuid = player.getUniqueId();
        int generation = OPEN_GENERATION.computeIfAbsent(uuid, k -> new AtomicInteger())
                .incrementAndGet();
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            List<MailboxEntry> entries;
            try {
                entries = plugin.getDatabaseManager().getMailboxDAO()
                        .findByPlayer(uuid);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to load mailbox: " + e.getMessage());
                return;
            }
            plugin.getServer().getGlobalRegionScheduler().run(plugin, t -> {
                AtomicInteger latest = OPEN_GENERATION.get(uuid);
                if (latest == null || latest.get() != generation) {
                    return;
                }
                if (!player.isOnline()) return;
                new ShopMailboxGUI(player, page, entries).open();
            });
        });
    }

    private ShopMailboxGUI(Player player, int page, List<MailboxEntry> entries) {
        super(player, "mailbox-menu", 6);
        this.page = Math.max(0, page);
        this.entries = entries;
        initialize();
    }

    @Override
    public void initialize() {
        slotToEntry.clear();
        fillBorder(plugin.getGuiManager().getBorderMaterial());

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
            slotToEntry.put(slot, entry);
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
            openAsync(player, page - 1);
            return;
        }
        if (slot == 53) {
            openAsync(player, page + 1);
            return;
        }
        if (slot > 44) return;

        MailboxEntry entry = slotToEntry.get(slot);
        if (entry == null) return;
        int entryId = entry.getId();

        // 领取的数据库操作用异步线程，发放（经济/物品）回到玩家所在线程执行。
        // 先原子抢占条目，防止连点或旧界面重复领取。
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            boolean claimed;
            try {
                claimed = plugin.getDatabaseManager().getMailboxDAO().claim(entryId);
            } catch (SQLException e) {
                plugin.getLogger().severe("Failed to claim mailbox entry: " + e.getMessage());
                runOnPlayer(player, () -> plugin.getMessageManager().send(player, "mailbox-claim-failed"));
                return;
            }
            if (!claimed) {
                // 已被其他点击领取：刷新界面即可
                runOnPlayer(player, () -> openAsync(player, page));
                return;
            }
            plugin.getServer().getGlobalRegionScheduler().run(plugin, t -> {
                if (!player.isOnline()) {
                    releaseClaimAsync(null, entryId, null);
                    return;
                }
                deliverClaimed(player, entry, entryId);
            });
        });
    }

    /**
     * 回到玩家所在线程执行（玩家已离线时丢弃）。
     */
    private void runOnPlayer(Player player, Runnable action) {
        plugin.getServer().getGlobalRegionScheduler().run(plugin, task -> {
            if (player.isOnline()) {
                action.run();
            }
        });
    }

    private void deliverClaimed(Player player, MailboxEntry entry, int entryId) {
        if (entry.getType() == MailboxType.CURRENCY) {
            double amount = entry.getCurrencyAmount();
            double deposited = plugin.getEconomy().deposit(player.getUniqueId(), amount, "Mailbox currency claim");
            if (deposited < amount - 1.0E-9) {
                // 余额上限导致部分未入账：把剩余金额留在信箱并恢复为可领取
                double remaining = Math.max(0.0, amount - deposited);
                restoreCurrencyAsync(player, entryId, remaining, () -> {
                    if (deposited <= 0) {
                        plugin.getMessageManager().send(player, "mailbox-claim-failed");
                        return;
                    }
                    plugin.getMessageManager().send(player, "mailbox-partial");
                    openAsync(player, page);
                });
                return;
            }
        } else {
            ItemStack item = ItemCodec.restore(entry.getItemData(), entry.getItemType(), entry.getItemAmount());
            if (item == null) {
                releaseClaimAsync(player, entryId, () -> plugin.getMessageManager().send(player, "mailbox-item-broken"));
                return;
            }
            if (InventoryUtil.getFreeSpace(player, item.getType()) < item.getAmount()) {
                releaseClaimAsync(player, entryId, () -> plugin.getMessageManager().send(player, "inventory-full"));
                return;
            }
            InventoryUtil.giveItems(player, item);
        }

        plugin.getMessageManager().send(player, "mailbox-receive");
        openAsync(player, page);
    }

    private void releaseClaimAsync(@org.jetbrains.annotations.Nullable Player player, int entryId,
                                   @org.jetbrains.annotations.Nullable Runnable afterMain) {
        EasyEconomy current = plugin;
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            try {
                current.getDatabaseManager().getMailboxDAO().releaseClaim(entryId);
            } catch (SQLException e) {
                current.getLogger().severe("Failed to release mailbox claim for entry " + entryId
                        + ": " + e.getMessage());
            }
            if (afterMain != null && player != null) {
                current.getServer().getGlobalRegionScheduler().run(current, t -> {
                    if (player.isOnline()) {
                        afterMain.run();
                    }
                });
            }
        });
    }

    private void restoreCurrencyAsync(@org.jetbrains.annotations.Nullable Player player, int entryId,
                                      double remaining, @org.jetbrains.annotations.Nullable Runnable afterRestore) {
        EasyEconomy current = plugin;
        plugin.getServer().getAsyncScheduler().runNow(plugin, task -> {
            boolean restored = false;
            SQLException last = null;
            for (int attempt = 0; attempt < 3 && !restored; attempt++) {
                try {
                    restored = current.getDatabaseManager().getMailboxDAO()
                            .restoreClaimedCurrency(entryId, remaining);
                    if (!restored) {
                        break;
                    }
                } catch (SQLException e) {
                    last = e;
                }
            }
            if (!restored) {
                current.getLogger().severe("Failed to restore mailbox currency entry " + entryId
                        + " (remaining " + remaining + ")"
                        + (last != null ? ": " + last.getMessage() : ""));
            }
            if (afterRestore != null && player != null) {
                current.getServer().getGlobalRegionScheduler().run(current, t -> {
                    if (player.isOnline()) {
                        afterRestore.run();
                    }
                });
            }
        });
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
