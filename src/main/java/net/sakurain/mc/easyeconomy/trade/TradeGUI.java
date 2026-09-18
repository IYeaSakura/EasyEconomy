package net.sakurain.mc.easyeconomy.trade;

import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 玩家交易 GUI。
 * 双方各有一个界面，左侧放自己的物品，右侧显示对方的物品。
 */
public class TradeGUI implements InventoryHolder {

    private final EasyEconomy plugin;
    private final Player player;
    private final TradeManager.TradeSession session;
    private final Inventory inventory;
    private final boolean isPlayer1;

    // 布局常量
    private static final int[] MY_SLOTS = {10, 11, 12, 19, 20, 21, 28, 29, 30};
    private static final int[] THEIR_SLOTS = {14, 15, 16, 23, 24, 25, 32, 33, 34};
    private static final int MY_COINS_SLOT = 38;
    private static final int THEIR_COINS_SLOT = 42;
    private static final int CONFIRM_SLOT = 47;
    private static final int CANCEL_SLOT = 51;

    public TradeGUI(Player player, TradeManager.TradeSession session) {
        this.plugin = EasyEconomy.getInstance();
        this.player = player;
        this.session = session;
        this.isPlayer1 = session.player1.equals(player.getUniqueId());

        Component title = StringUtil.toComponent("<yellow>与 " + getOtherName() + " 交易");
        this.inventory = Bukkit.createInventory(this, 54, title);

        setupInventory();
    }

    private String getOtherName() {
        Player other = Bukkit.getPlayer(session.getOtherPlayer(player.getUniqueId()));
        return other != null ? other.getName() : "未知";
    }

    private void setupInventory() {
        // 填充边框
        ItemStack border = createItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) {
            if (i < 9 || i >= 45 || i % 9 == 0 || i % 9 == 8) {
                inventory.setItem(i, border);
            }
        }

        // 分隔线
        ItemStack divider = createItem(Material.BLACK_STAINED_GLASS_PANE, "<dark_gray>|");
        for (int i = 4; i < 54; i += 9) {
            inventory.setItem(i, divider);
        }

        // 我的区域标签
        inventory.setItem(9, createItem(Material.LIME_STAINED_GLASS_PANE, "<green>你的物品"));
        inventory.setItem(13, createItem(Material.RED_STAINED_GLASS_PANE, "<red>对方物品"));

        // 金币显示
        updateCoinsDisplay();

        // 确认按钮
        updateConfirmButton();

        // 取消按钮
        inventory.setItem(CANCEL_SLOT, createItem(Material.RED_WOOL, "<red>取消交易"));
    }

    private void updateCoinsDisplay() {
        double myCoins = isPlayer1 ? session.player1Coins : session.player2Coins;
        double theirCoins = isPlayer1 ? session.player2Coins : session.player1Coins;

        inventory.setItem(MY_COINS_SLOT, createItem(Material.GOLD_INGOT,
                "<gold>你的金币: <yellow>" + plugin.getBalanceManager().getCurrency().format(myCoins)));
        inventory.setItem(THEIR_COINS_SLOT, createItem(Material.GOLD_INGOT,
                "<gold>对方金币: <yellow>" + plugin.getBalanceManager().getCurrency().format(theirCoins)));
    }

    private void updateConfirmButton() {
        boolean myConfirm = isPlayer1 ? session.player1Confirmed : session.player2Confirmed;
        boolean theirConfirm = isPlayer1 ? session.player2Confirmed : session.player1Confirmed;

        Material material;
        String name;
        if (myConfirm && theirConfirm) {
            material = Material.LIME_WOOL;
            name = "<green>交易完成！";
        } else if (myConfirm) {
            material = Material.ORANGE_WOOL;
            name = "<yellow>等待对方确认...";
        } else {
            material = Material.YELLOW_WOOL;
            name = "<yellow>点击确认交易";
        }

        inventory.setItem(CONFIRM_SLOT, createItem(material, name));
    }

    private ItemStack createItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(StringUtil.toComponent(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    public void open() {
        player.openInventory(inventory);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /**
     * 处理点击事件。
     */
    public void onClick(InventoryClickEvent event) {
        int slot = event.getSlot();

        // 自己的物品栏
        if (isMySlot(slot)) {
            // 允许放入物品，更新会话
            updateSessionItems();
            return;
        }

        // 确认按钮
        if (slot == CONFIRM_SLOT) {
            handleConfirm();
            return;
        }

        // 取消按钮
        if (slot == CANCEL_SLOT) {
            plugin.getTradeManager().cancelTrade(player);
            player.closeInventory();
            return;
        }

        // 阻止其他点击
        event.setCancelled(true);
    }

    private boolean isMySlot(int slot) {
        for (int s : MY_SLOTS) {
            if (s == slot) return true;
        }
        return false;
    }

    private void updateSessionItems() {
        // 同步物品到会话
        var items = isPlayer1 ? session.player1Items : session.player2Items;
        items.clear();
        for (int slot : MY_SLOTS) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                items.add(item.clone());
            }
        }
    }

    private void handleConfirm() {
        // 先更新物品
        updateSessionItems();

        var result = plugin.getTradeManager().confirmTrade(player);
        if (!result.success && result.messageKey != null) {
            plugin.getMessageManager().send(player, result.messageKey);
            return;
        }

        if (result.waiting) {
            updateConfirmButton();
            player.updateInventory();
        } else {
            // 交易完成，关闭界面
            player.closeInventory();
            Player other = Bukkit.getPlayer(session.getOtherPlayer(player.getUniqueId()));
            if (other != null && other.getOpenInventory().getTopInventory().getHolder() instanceof TradeGUI) {
                other.closeInventory();
            }
        }
    }

    /**
     * 处理关闭事件。
     */
    public void onClose(InventoryCloseEvent event) {
        // 如果交易未完成，取消交易
        if (plugin.getTradeManager().getSession(player.getUniqueId()) == session) {
            plugin.getTradeManager().cancelTrade(player);
        }
    }
}
