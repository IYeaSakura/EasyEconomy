package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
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

        if (!plugin.getFeatures().isEnabled(Feature.PLAYER_TRADE)) {
            plugin.getMessageManager().send(player, "feature-disabled",
                    "feature", Feature.PLAYER_TRADE.getDisplayName());
            return true;
        }

        if (args.length == 0) {
            plugin.getMessageManager().send(player, "invalid-player");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "accept" -> handleAccept(player);
            case "deny" -> handleDeny(player);
            case "self" -> handleSelf(player);
            default -> handleRequest(player, args[0]);
        }

        return true;
    }

    /**
     * 自助交易：与自己交易，用于测试交易流程。
     */
    private void handleSelf(Player player) {
        var result = plugin.getTradeManager().startSelfTrade(player);
        if (!result.success) {
            if (result.messageKey != null) {
                plugin.getMessageManager().send(player, result.messageKey);
            }
            return;
        }
        openTradeGUI(player);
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
            return;
        }

        // 与自己交易不走"请求 / 接受"流程，会话立即建立，需要直接打开界面
        if (plugin.getTradeManager().isSelfTrade(requester.getUniqueId())) {
            openTradeGUI(requester);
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
        if (session == null) {
            return;
        }

        if (session.isSelfTrade()) {
            // 自助交易只有一个人，只开一个界面，左右两侧都由本人操作
            new net.sakurain.mc.easyeconomy.trade.TradeGUI(player, session).open();
            return;
        }

        Player other = Bukkit.getPlayer(session.getOtherPlayer(player.getUniqueId()));
        if (other == null) {
            plugin.getTradeManager().cancelTrade(player);
            return;
        }

        new net.sakurain.mc.easyeconomy.trade.TradeGUI(player, session).open();
        new net.sakurain.mc.easyeconomy.trade.TradeGUI(other, session).open();
    }
}
