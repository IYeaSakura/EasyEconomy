package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * /trade 指令 - 玩家交易
 */
public class TradeCommand implements CommandExecutor {

    private final EasyEconomy plugin;

    public TradeCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return true;
        }

        if (!plugin.getConfigManager().getBoolean("trade.player-trade.enabled", true)) {
            plugin.getMessageManager().send(player, "no-permission");
            return true;
        }

        if (args.length == 0) {
            plugin.getMessageManager().send(player, "invalid-player");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "accept" -> handleAccept(player);
            case "deny" -> handleDeny(player);
            default -> handleRequest(player, args[0]);
        }

        return true;
    }

    private void handleRequest(Player requester, String targetName) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            plugin.getMessageManager().send(requester, "invalid-player");
            return;
        }

        var result = plugin.getTradeManager().sendRequest(requester, target);
        if (!result.success && result.messageKey != null) {
            plugin.getMessageManager().send(requester, result.messageKey);
        }
    }

    private void handleAccept(Player accepter) {
        var result = plugin.getTradeManager().acceptRequest(accepter);
        if (!result.success) {
            if (result.messageKey != null) {
                plugin.getMessageManager().send(accepter, result.messageKey);
            }
            return;
        }

        // 打开交易 GUI
        openTradeGUI(accepter);
    }

    private void handleDeny(Player denier) {
        var result = plugin.getTradeManager().denyRequest(denier);
        if (!result.success && result.messageKey != null) {
            plugin.getMessageManager().send(denier, result.messageKey);
        }
    }

    private void openTradeGUI(Player player) {
        var session = plugin.getTradeManager().getSession(player.getUniqueId());
        if (session == null) return;

        Player other = Bukkit.getPlayer(session.getOtherPlayer(player.getUniqueId()));
        if (other == null) {
            plugin.getTradeManager().cancelTrade(player);
            return;
        }

        // 打开交易 GUI（双方）
        new net.sakurain.mc.easyeconomy.trade.TradeGUI(player, session).open();
        new net.sakurain.mc.easyeconomy.trade.TradeGUI(other, session).open();
    }
}
