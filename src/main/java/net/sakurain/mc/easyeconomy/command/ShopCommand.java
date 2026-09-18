package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.gui.ShopHistoryGUI;
import net.sakurain.mc.easyeconomy.gui.ShopMailboxGUI;
import net.sakurain.mc.easyeconomy.gui.ShopMainGUI;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class ShopCommand implements CommandExecutor {

    private final EasyEconomy plugin;

    public ShopCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return true;
        }

        if (args.length == 0) {
            new ShopMainGUI(player).open();
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "history" -> {
                if (!player.hasPermission("EasyEconomy.command.history")) {
                    plugin.getMessageManager().send(player, "no-permission");
                    return true;
                }
                new ShopHistoryGUI(player).open();
            }
            case "reload" -> {
                if (!player.hasPermission("EasyEconomy.command.reload")) {
                    plugin.getMessageManager().send(player, "no-permission");
                    return true;
                }
                plugin.reload();
                plugin.getMessageManager().send(player, "reload-success");
            }
            case "mailbox" -> {
                if (!player.hasPermission("EasyEconomy.command.mailbox")) {
                    plugin.getMessageManager().send(player, "no-permission");
                    return true;
                }
                new ShopMailboxGUI(player, 0).open();
            }
            case "add" -> handleAdd(player, args);
            case "show" -> handleShow(player);
            default -> new ShopMainGUI(player).open();
        }

        return true;
    }

    private void handleAdd(Player player, String[] args) {
        if (!player.hasPermission("EasyEconomy.command.add")) {
            plugin.getMessageManager().send(player, "no-permission");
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

        if (price <= 0) {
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
        var currency = plugin.getBalanceManager().getCurrency();
        double balance = plugin.getBalanceManager().getBalance(player.getUniqueId());

        plugin.getMessageManager().send(player, "balance-self",
                "balance", currency.format(balance));
    }
}
