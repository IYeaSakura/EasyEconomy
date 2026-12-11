package net.sakurain.mc.easyeconomy.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 消息与界面文案管理器。
 * 所有文案来自 lang/&lt;语言&gt;.yml，使用 MiniMessage 语法，支持 %占位符% 替换。
 */
public class MessageManager {

    private final ConfigManager configManager;
    private final MiniMessage miniMessage;

    public MessageManager(ConfigManager configManager) {
        this.configManager = configManager;
        this.miniMessage = MiniMessage.miniMessage();
    }

    public String getLanguageCode() {
        return configManager.getLanguageCode();
    }

    /**
     * 取一条消息（自动加前缀）。
     */
    public Component getMessage(String key, String... placeholders) {
        String prefix = configManager.getLang().getString("messages.prefix", "");
        String raw = configManager.getLang().getString("messages." + key);
        if (raw == null) {
            raw = "<red>Missing message: " + key;
        }
        return miniMessage.deserialize(applyPlaceholders(prefix + raw, placeholders));
    }

    /**
     * 取一条消息（不加前缀）。
     */
    public Component getRaw(String key, String... placeholders) {
        String raw = configManager.getLang().getString("messages." + key, "");
        return miniMessage.deserialize(applyPlaceholders(raw, placeholders));
    }

    /**
     * 取一条消息的原始字符串（不加前缀、不做颜色解析），便于拼接进其他文本。
     */
    public String rawText(String key, String... placeholders) {
        String raw = configManager.getLang().getString("messages." + key, "");
        return applyPlaceholders(raw, placeholders);
    }

    public void send(CommandSender sender, String key, String... placeholders) {
        sender.sendMessage(getMessage(key, placeholders));
    }

    public void send(Player player, String key, String... placeholders) {
        player.sendMessage(getMessage(key, placeholders));
    }

    /**
     * 取功能模块名称，用于“功能已关闭”提示。
     */
    public String featureName(String key) {
        return configManager.getLang().getString("messages.feature-names." + key);
    }

    /**
     * 取界面文案：路径相对于 lang 文件的 gui 节点，例如 "main-menu.items.system-buy.name"。
     *
     * @return 未配置时返回 null，调用方可以回退到 gui.yml 里的内联文案
     */
    public Component gui(String path, String... placeholders) {
        String raw = guiRaw(path, placeholders);
        return raw == null ? null : miniMessage.deserialize(raw);
    }

    /**
     * 取界面文案的原始字符串。
     */
    public String guiRaw(String path, String... placeholders) {
        String raw = configManager.getLang().getString("gui." + normalize(path));
        return raw == null ? null : applyPlaceholders(raw, placeholders);
    }

    /**
     * 取界面文案列表。
     */
    public List<Component> guiList(String path, String... placeholders) {
        List<String> raw = configManager.getLang().getStringList("gui." + normalize(path));
        List<Component> result = new ArrayList<>(raw.size());
        for (String line : raw) {
            result.add(miniMessage.deserialize(applyPlaceholders(line, placeholders)));
        }
        return result;
    }

    public List<String> guiRawList(String path, String... placeholders) {
        List<String> raw = configManager.getLang().getStringList("gui." + normalize(path));
        List<String> result = new ArrayList<>(raw.size());
        for (String line : raw) {
            result.add(applyPlaceholders(line, placeholders));
        }
        return result;
    }

    /**
     * 允许调用方带或不带 "gui." 前缀。
     */
    private String normalize(String path) {
        return path.startsWith("gui.") ? path.substring(4) : path;
    }

    private String applyPlaceholders(String message, String... placeholders) {
        String result = message;
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            result = result.replace("%" + placeholders[i] + "%", placeholders[i + 1]);
        }
        return result;
    }
}
