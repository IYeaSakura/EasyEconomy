package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.feature.Feature;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * /shop 的 Tab 补全。只列出玩家有权限并且服务器已启用的子指令。
 */
public class CommandManager implements TabCompleter {

    private final EasyEconomy plugin;
    private final ShopPriceCommand priceCommand;

    public CommandManager(EasyEconomy plugin) {
        this.plugin = plugin;
        this.priceCommand = new ShopPriceCommand(plugin);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> results = new ArrayList<>();
        if (!command.getName().equalsIgnoreCase("shop")) {
            return results;
        }
        if (!sender.hasPermission("easyeconomy.command.shop")) {
            return results;
        }

        // /shop price ...
        if (args.length >= 2 && args[0].equalsIgnoreCase("price")) {
            if (!sender.hasPermission(ShopPriceCommand.PERMISSION)) {
                return results;
            }
            String[] rest = Arrays.copyOfRange(args, 1, args.length);
            List<String> suggestions = priceCommand.suggest(sender, rest);
            String prefix = rest[rest.length - 1].toLowerCase();
            return suggestions.stream().filter(s -> s.startsWith(prefix)).toList();
        }

        if (args.length != 1) {
            return results;
        }

        addIf(results, sender, "buy", "easyeconomy.command.buy", Feature.SYSTEM_BUY);
        addIf(results, sender, "sell", "easyeconomy.command.sell", Feature.SYSTEM_SELL);
        addIf(results, sender, "market", "easyeconomy.command.market", Feature.PLAYER_MARKET);
        addIf(results, sender, "add", "easyeconomy.command.add", Feature.PLAYER_MARKET);
        addIf(results, sender, "history", "easyeconomy.command.history", Feature.TRADE_HISTORY);
        addIf(results, sender, "mailbox", "easyeconomy.command.mailbox", Feature.MAILBOX);
        if (sender.hasPermission("easyeconomy.command.show")) {
            results.add("show");
        }
        if (sender.hasPermission("easyeconomy.command.reload")) {
            results.add("reload");
        }
        if (sender.hasPermission(ShopPriceCommand.PERMISSION)) {
            results.add("price");
        }

        String prefix = args[0].toLowerCase();
        return results.stream().filter(s -> s.startsWith(prefix)).toList();
    }

    private void addIf(List<String> results, CommandSender sender, String sub,
                       String permission, Feature feature) {
        if (sender.hasPermission(permission) && plugin.getFeatures().isEnabled(feature)) {
            results.add(sub);
        }
    }
}
