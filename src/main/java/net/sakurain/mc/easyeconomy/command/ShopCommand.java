package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
import net.sakurain.mc.easyeconomy.gui.ShopBuyGUI;
import net.sakurain.mc.easyeconomy.gui.ShopHistoryGUI;
import net.sakurain.mc.easyeconomy.gui.ShopMailboxGUI;
import net.sakurain.mc.easyeconomy.gui.ShopMainGUI;
import net.sakurain.mc.easyeconomy.gui.ShopPlayerGUI;
import net.sakurain.mc.easyeconomy.gui.ShopSellGUI;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class ShopCommand implements CommandExecutor {

    private final EasyEconomy plugin;
    private final ShopPriceCommand priceCommand;

    public ShopCommand(EasyEconomy plugin) {
        this.plugin = plugin;
        this.priceCommand = new ShopPriceCommand(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 价格管理允许控制台使用（list / import），其余子命令需要玩家
        if (args.length >= 1 && args[0].equalsIgnoreCase("price")) {
            priceCommand.execute(sender, java.util.Arrays.copyOfRange(args, 1, args.length));
            return true;
        }

        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return true;
        }

        if (args.length == 0) {
            new ShopMainGUI(player).open();
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "buy" -> {
                if (!require(player, "easyeconomy.command.buy") || !requireFeature(player, Feature.SYSTEM_BUY)) {
                    return true;
                }
                new ShopBuyGUI(player).open();
            }
            case "sell" -> {
                if (!require(player, "easyeconomy.command.sell") || !requireFeature(player, Feature.SYSTEM_SELL)) {
                    return true;
                }
                new ShopSellGUI(player).open();
            }
            case "market" -> {
                if (!require(player, "easyeconomy.command.market") || !requireFeature(player, Feature.PLAYER_MARKET)) {
                    return true;
                }
                String keyword = args.length > 1
                        ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length))
                        : null;
                ShopPlayerGUI.openAsync(player, 0, ShopPlayerGUI.SortType.TIME_NEWEST, keyword);
            }
            case "history" -> {
                if (!require(player, "easyeconomy.command.history") || !requireFeature(player, Feature.TRADE_HISTORY)) {
                    return true;
                }
                ShopHistoryGUI.openAsync(player);
            }
            case "reload" -> {
                if (!require(player, "easyeconomy.command.reload")) {
                    return true;
                }
                plugin.reload();
                plugin.getMessageManager().send(player, "reload-success");
            }
            case "mailbox" -> {
                if (!require(player, "easyeconomy.command.mailbox") || !requireFeature(player, Feature.MAILBOX)) {
                    return true;
                }
                ShopMailboxGUI.openAsync(player, 0);
            }
            case "add" -> handleAdd(player, args);
            case "show" -> handleShow(player);
            default -> new ShopMainGUI(player).open();
        }

        return true;
    }

    private boolean require(Player player, String permission) {
        if (!player.hasPermission(permission)) {
            plugin.getMessageManager().send(player, "no-permission");
            return false;
        }
        return true;
    }

    private boolean requireFeature(Player player, Feature feature) {
        if (!plugin.getFeatures().isEnabled(feature)) {
            plugin.getMessageManager().send(player, "feature-disabled", "feature", feature.getDisplayName());
            return false;
        }
        return true;
    }

    private void handleAdd(Player player, String[] args) {
        if (!require(player, "easyeconomy.command.add") || !requireFeature(player, Feature.PLAYER_MARKET)) {
            return;
        }

        if (args.length < 2) {
            plugin.getMessageManager().send(player, "invalid-price");
            return;
        }

        double price;
        try {
            price = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            plugin.getMessageManager().send(player, "invalid-price");
            return;
        }

        if (!Double.isFinite(price) || price <= 0) {
            plugin.getMessageManager().send(player, "invalid-price");
            return;
        }

        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType().isAir()) {
            plugin.getMessageManager().send(player, "hand-empty");
            return;
        }

        var result = plugin.getTransactionManager().createListing(player, item, price);
        plugin.getMessageManager().send(player, result.getMessageKey(), result.getPlaceholders());
    }

    private void handleShow(Player player) {
        double balance = plugin.getEconomy().getBalance(player.getUniqueId());
        plugin.getMessageManager().send(player, "balance-self",
                "balance", plugin.getEconomy().format(balance));
    }
}
