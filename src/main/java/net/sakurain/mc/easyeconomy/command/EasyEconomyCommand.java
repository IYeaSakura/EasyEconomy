package net.sakurain.mc.easyeconomy.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.milkbowl.vault.economy.Economy;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.database.DatabaseType;
import net.sakurain.mc.easyeconomy.economy.EconomyService;
import net.sakurain.mc.easyeconomy.economy.VaultEconomyProvider;
import net.sakurain.mc.easyeconomy.feature.Feature;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * /easyeconomy 管理命令。
 *
 * <p>目前提供 {@code /easyeconomy info}：输出经济来源、实际挂载的货币插件、
 * Vault 服务实现、数据库类型等诊断信息，便于排查「余额不一致」类问题。</p>
 */
public class EasyEconomyCommand implements TabExecutor {

    public static final String PERMISSION = "easyeconomy.command.info";

    private final EasyEconomy plugin;
    private final MiniMessage miniMessage = MiniMessage.miniMessage();

    public EasyEconomyCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            plugin.getMessageManager().send(sender, "no-permission");
            return true;
        }
        if (args.length == 0 || !args[0].equalsIgnoreCase("info")) {
            sender.sendMessage(miniMessage.deserialize(
                    "<gold>用法：<yellow>/easyeconomy info <gray>查看经济系统诊断信息"));
            return true;
        }
        sendInfo(sender);
        return true;
    }

    private void sendInfo(CommandSender sender) {
        EconomyService economy = plugin.getEconomy();
        String configured = plugin.getConfigManager().getString("economy.provider", "AUTO");
        if (configured == null || configured.isBlank()) {
            configured = "AUTO";
        }

        sender.sendMessage(miniMessage.deserialize(
                "<gold>===== EasyEconomy 诊断信息 ====="));
        line(sender, "插件版本", plugin.getDescription().getVersion());
        line(sender, "服务器", Bukkit.getName() + " " + Bukkit.getVersion());
        line(sender, "配置经济模式", configured.toUpperCase());
        line(sender, "实际经济来源", economy.provider().name());

        // Vault 相关细节
        Plugin vault = Bukkit.getPluginManager().getPlugin("Vault");
        if (vault != null) {
            line(sender, "Vault 版本", vault.getDescription().getVersion());
        } else {
            sender.sendMessage(miniMessage.deserialize(
                    "<gray>  Vault: <red>未安装"));
        }
        if (economy.isVault()) {
            VaultEconomyProvider vaultProvider = (VaultEconomyProvider) economy.provider();
            Economy backend = vaultProvider.economy();
            line(sender, "  货币插件名", backend.getName());
            line(sender, "  实现类", vaultProvider.economyImplementationClass());
            line(sender, "  货币单位", backend.currencyNamePlural());
            line(sender, "  服务可用", backend.isEnabled() ? "<green>是" : "<red>否");
        } else {
            sender.sendMessage(miniMessage.deserialize(
                    "<gray>  货币插件: <yellow>内置货币（INTERNAL）<gray>，未挂载 Vault"));
        }

        // 数据库与内置余额状态
        DatabaseType dbType = plugin.getDatabaseManager().getType();
        line(sender, "数据库类型", dbType == null ? "未知" : dbType.name());
        line(sender, "内置余额系统", economy.isInternal()
                ? "<green>运行中（余额存于本插件数据库）"
                : "<gray>已关闭（余额由外部货币插件管理）");

        // 功能开关
        line(sender, "功能开关", featureSummary());

        sender.sendMessage(miniMessage.deserialize(
                "<gold>=============================="));
    }

    private String featureSummary() {
        StringBuilder sb = new StringBuilder();
        for (Feature feature : Feature.values()) {
            if (sb.length() > 0) {
                sb.append("<gray>, ");
            }
            sb.append(plugin.getFeatures().isEnabled(feature) ? "<green>" : "<red>")
                    .append(feature.getDisplayName()).append("<reset>");
        }
        return sb.toString();
    }

    private void line(CommandSender sender, String label, String value) {
        sender.sendMessage(miniMessage.deserialize(
                "<gray>" + label + ": <yellow>" + value));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            return List.of();
        }
        if (args.length == 1) {
            return List.of("info").stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        }
        return List.of();
    }
}
