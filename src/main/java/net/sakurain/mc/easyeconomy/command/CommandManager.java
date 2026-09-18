package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;

public class CommandManager implements TabCompleter {

    private final EasyEconomy plugin;

    public CommandManager(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> results = new ArrayList<>();
        if (command.getName().equalsIgnoreCase("shop")) {
            if (args.length == 1) {
                if (sender.hasPermission("EasyEconomy.command.add")) {
                    results.add("add");
                }
                if (sender.hasPermission("EasyEconomy.command.show")) {
                    results.add("show");
                }
                if (sender.hasPermission("EasyEconomy.command.history")) {
                    results.add("history");
                }
                if (sender.hasPermission("EasyEconomy.command.mailbox")) {
                    results.add("mailbox");
                }
                if (sender.hasPermission("EasyEconomy.command.reload")) {
                    results.add("reload");
                }
            }
        }
        return results;
    }
}
