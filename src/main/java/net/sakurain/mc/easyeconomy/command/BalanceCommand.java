package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.currency.Currency;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * /balance 指令 - 查看余额
 * /balance [玩家] - 查看他人余额（需要权限）
 */
public class BalanceCommand implements CommandExecutor {

    private final EasyEconomy plugin;

    public BalanceCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Currency currency = plugin.getBalanceManager().getCurrency();

        // /balance <玩家> - 查看他人余额
        if (args.length >= 1) {
            if (!sender.hasPermission("EasyEconomy.balance.others")) {
                plugin.getMessageManager().send(sender, "no-permission");
                return true;
            }

            String targetName = args[0];
            Player target = Bukkit.getPlayerExact(targetName);

            if (target == null) {
                plugin.getMessageManager().send(sender, "invalid-player");
                return true;
            }

            double balance = plugin.getBalanceManager().getBalance(target.getUniqueId());
            plugin.getMessageManager().send(sender, "balance-other",
                    "player", target.getName(),
                    "balance", currency.format(balance));
            return true;
        }

        // /balance - 查看自己的余额
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return true;
        }

        double balance = plugin.getBalanceManager().getBalance(player.getUniqueId());
        plugin.getMessageManager().send(player, "balance-self",
                "balance", currency.format(balance));
        return true;
    }
}
