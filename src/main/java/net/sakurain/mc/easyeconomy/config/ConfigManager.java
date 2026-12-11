package net.sakurain.mc.easyeconomy.config;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public class ConfigManager {

    private final EasyEconomy plugin;

    private YamlConfig config;
    private YamlConfig pricesConfig;
    private YamlConfig guiConfig;

    private YamlConfiguration lang;
    private String languageCode = "zh_CN";

    public ConfigManager(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        config = new YamlConfig(plugin, "config.yml");
        pricesConfig = new YamlConfig(plugin, "prices.yml");
        guiConfig = new YamlConfig(plugin, "gui.yml");
        loadLanguage();
    }

    public void reloadAll() {
        config.reload();
        pricesConfig.reload();
        guiConfig.reload();
        loadLanguage();
    }

    public YamlConfiguration getConfig() {
        return config.getConfig();
    }

    public YamlConfiguration getPrices() {
        return pricesConfig.getConfig();
    }

    public YamlConfiguration getGui() {
        return guiConfig.getConfig();
    }

    /**
     * 当前语言文件（lang/&lt;code&gt;.yml）。
     */
    public YamlConfiguration getLang() {
        if (lang == null) {
            loadLanguage();
        }
        return lang;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    /**
     * 解析 language 配置：zh_CN / en_US / auto。
     * auto 会跟随服务端默认语言，非中文一律使用英文。
     */
    private String resolveLanguage(String configured) {
        if (configured == null || configured.isBlank()) {
            return "zh_CN";
        }
        String value = configured.trim();
        if (value.equalsIgnoreCase("auto")) {
            String tag = Locale.getDefault().toString().toLowerCase(Locale.ROOT);
            return tag.startsWith("zh") ? "zh_CN" : "en_US";
        }
        if (value.equalsIgnoreCase("zh") || value.equalsIgnoreCase("zh_cn")
                || value.equalsIgnoreCase("cn") || value.equalsIgnoreCase("chinese")) {
            return "zh_CN";
        }
        if (value.equalsIgnoreCase("en") || value.equalsIgnoreCase("en_us")
                || value.equalsIgnoreCase("english")) {
            return "en_US";
        }
        return value;
    }

    private void loadLanguage() {
        String configured = getConfig().getString("language", "zh_CN");
        this.languageCode = resolveLanguage(configured);
        this.lang = readLanguage(languageCode);

        // 配置的语言文件缺失时回退到默认中文，避免玩家看到原始键名
        if (lang == null && !"zh_CN".equals(languageCode)) {
            plugin.getLogger().warning("Language file lang/" + languageCode
                    + ".yml not found, falling back to zh_CN.");
            this.languageCode = "zh_CN";
            this.lang = readLanguage("zh_CN");
        }
        if (lang == null) {
            this.lang = new YamlConfiguration();
        }
    }

    private YamlConfiguration readLanguage(String code) {
        String resourcePath = "lang/" + code + ".yml";
        File file = new File(plugin.getDataFolder(), resourcePath);
        if (!file.exists() && plugin.getResource(resourcePath) != null) {
            file.getParentFile().mkdirs();
            plugin.saveResource(resourcePath, false);
        }
        if (!file.exists()) {
            return null;
        }
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);
        InputStream defaults = plugin.getResource(resourcePath);
        if (defaults != null) {
            loaded.setDefaults(YamlConfiguration.loadConfiguration(
                    new InputStreamReader(defaults, StandardCharsets.UTF_8)));
        }
        return loaded;
    }

    public int getInt(String path, int defaultValue) {
        return getConfig().getInt(path, defaultValue);
    }

    public boolean getBoolean(String path, boolean defaultValue) {
        return getConfig().getBoolean(path, defaultValue);
    }

    public String getString(String path, String defaultValue) {
        return getConfig().getString(path, defaultValue);
    }

    public double getDouble(String path, double defaultValue) {
        return getConfig().getDouble(path, defaultValue);
    }

    public java.util.List<String> getStringList(String path) {
        return getConfig().getStringList(path);
    }
}
