package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /pay &lt;玩家&gt; &lt;金额&gt; - 转账给其他玩家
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

        if (!plugin.getFeatures().isEnabled(Feature.PAY)) {
            plugin.getMessageManager().send(player, "feature-disabled", "feature", Feature.PAY.getDisplayName());
            return true;
        }

        if (args.length < 2) {
            plugin.getMessageManager().send(player, "invalid-amount");
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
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

        if (!Double.isFinite(amount) || amount <= 0) {
            plugin.getMessageManager().send(player, "invalid-amount");
            return true;
        }

        // 提前拦截“对方余额已满会被截断”的情况，避免提示金额与实际到账不一致
        if (!plugin.getEconomy().canReceive(target.getUniqueId(), amount)) {
            plugin.getMessageManager().send(player, "pay-target-full", "player", target.getName());
            return true;
        }

        boolean success = plugin.getEconomy().transfer(
                player.getUniqueId(),
                target.getUniqueId(),
                amount,
                "Player payment via /pay"
        );

        if (!success) {
            plugin.getMessageManager().send(player, "pay-insufficient",
                    "amount", plugin.getEconomy().format(amount));
            return true;
        }

        plugin.getMessageManager().send(player, "pay-success",
                "player", target.getName(),
                "amount", plugin.getEconomy().format(amount));

        plugin.getMessageManager().send(target, "pay-received",
                "from", player.getName(),
                "amount", plugin.getEconomy().format(amount));

        return true;
    }
}
