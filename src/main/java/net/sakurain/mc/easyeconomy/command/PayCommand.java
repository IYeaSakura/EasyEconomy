package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.currency.Currency;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /pay <玩家> <金额> - 转账给其他玩家
 */
public class PayCommand implements CommandExecutor {

    private final EasyEconomy plugin;

    public PayCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return true;
        }

        if (args.length < 2) {
            plugin.getMessageManager().send(player, "invalid-amount");
            return true;
        }

        String targetName = args[0];
        Player target = Bukkit.getPlayerExact(targetName);

        if (target == null) {
            plugin.getMessageManager().send(player, "invalid-player");
            return true;
        }

        if (target.equals(player)) {
            plugin.getMessageManager().send(player, "pay-self");
            return true;
        }

        double amount;
        try {
            amount = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            plugin.getMessageManager().send(player, "invalid-amount");
            return true;
        }

        if (amount <= 0) {
            plugin.getMessageManager().send(player, "invalid-amount");
            return true;
        }

        Currency currency = plugin.getBalanceManager().getCurrency();
        if (amount > currency.getMaxBalance()) {
            plugin.getMessageManager().send(player, "invalid-amount");
            return true;
        }

        // 执行转账
        boolean success = plugin.getBalanceManager().transfer(
                player.getUniqueId(),
                target.getUniqueId(),
                amount,
                "Player payment via /pay"
        );

        if (!success) {
            plugin.getMessageManager().send(player, "pay-insufficient",
                    "amount", currency.format(amount));
            return true;
        }

        // 发送消息
        plugin.getMessageManager().send(player, "pay-success",
                "player", target.getName(),
                "amount", currency.format(amount));

        plugin.getMessageManager().send(target, "pay-received",
                "from", player.getName(),
                "amount", currency.format(amount));

        return true;
    }
}
