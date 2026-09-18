package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * /balance 和 /pay 指令的 Tab 补全器。
 */
public class EconomyTabCompleter implements TabCompleter {

    private final EasyEconomy plugin;

    public EconomyTabCompleter(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> results = new ArrayList<>();

        if (command.getName().equalsIgnoreCase("balance")) {
            if (args.length == 1 && sender.hasPermission("EasyEconomy.balance.others")) {
                return filterStartingWith(getOnlinePlayerNames(), args[0]);
            }
        }

        if (command.getName().equalsIgnoreCase("pay")) {
            if (args.length == 1) {
                return filterStartingWith(getOnlinePlayerNames(), args[0]);
            }
            if (args.length == 2) {
                // 建议常见金额
                results.add("100");
                results.add("1000");
                results.add("10000");
                return filterStartingWith(results, args[1]);
            }
        }

        return results;
    }

    private List<String> getOnlinePlayerNames() {
        return plugin.getServer().getOnlinePlayers().stream()
                .map(Player::getName)
                .collect(Collectors.toList());
    }

    private List<String> filterStartingWith(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        return options.stream()
                .filter(s -> s.toLowerCase().startsWith(lower))
                .collect(Collectors.toList());
    }
}
