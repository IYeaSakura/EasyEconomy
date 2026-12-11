package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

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
        if (args.length >= 1) {
            if (!sender.hasPermission("easyeconomy.balance.others")) {
                plugin.getMessageManager().send(sender, "no-permission");
                return true;
            }

            Player target = Bukkit.getPlayerExact(args[0]);
            if (target == null) {
                plugin.getMessageManager().send(sender, "invalid-player");
                return true;
            }

            double balance = plugin.getEconomy().getBalance(target.getUniqueId());
            plugin.getMessageManager().send(sender, "balance-other",
                    "player", target.getName(),
                    "balance", plugin.getEconomy().format(balance));
            return true;
        }

        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return true;
        }

        double balance = plugin.getEconomy().getBalance(player.getUniqueId());
        plugin.getMessageManager().send(player, "balance-self",
                "balance", plugin.getEconomy().format(balance));
        return true;
    }
}
