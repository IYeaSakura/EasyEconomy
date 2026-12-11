import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 配置与语言文件校验：
 * 1. YAML 能否正常解析
 * 2. 中英文语言文件键集是否完全一致
 * 3. prices.yml 里的材质名在目标版本是否存在
 */
public class ValidateConfigs {

    public static void main(String[] args) throws Exception {
        String base = args[0];

        YamlConfiguration config = load(base + "/config.yml");
        YamlConfiguration prices = load(base + "/prices.yml");
        YamlConfiguration gui = load(base + "/gui.yml");
        YamlConfiguration zh = load(base + "/lang/zh_CN.yml");
        YamlConfiguration en = load(base + "/lang/en_US.yml");

        System.out.println("[OK] 所有 YAML 文件解析成功");

        // 语言键集对比
        Set<String> zhKeys = collect(zh, "");
        Set<String> enKeys = collect(en, "");
        Set<String> onlyZh = new TreeSet<>(zhKeys);
        onlyZh.removeAll(enKeys);
        Set<String> onlyEn = new TreeSet<>(enKeys);
        onlyEn.removeAll(zhKeys);
        System.out.println("zh 键数: " + zhKeys.size() + " / en 键数: " + enKeys.size());
        if (!onlyZh.isEmpty()) {
            System.out.println("[FAIL] 仅中文存在: " + onlyZh);
        }
        if (!onlyEn.isEmpty()) {
            System.out.println("[FAIL] 仅英文存在: " + onlyEn);
        }
        if (onlyZh.isEmpty() && onlyEn.isEmpty()) {
            System.out.println("[OK] 中英文键集完全一致");
        }

        // 价格表校验
        ConfigurationSection buy = prices.getConfigurationSection("shops.buy.items");
        ConfigurationSection sell = prices.getConfigurationSection("shops.sell.items");
        System.out.println("收购条目: " + (buy == null ? 0 : buy.getKeys(false).size())
                + " / 出售条目: " + (sell == null ? 0 : sell.getKeys(false).size()));

        List<String> problems = new ArrayList<>();
        checkMaterials(buy, problems);
        checkMaterials(sell, problems);

        // 同一物品：出售价必须 ≥ 收购价
        if (buy != null && sell != null) {
            for (String key : sell.getKeys(false)) {
                ConfigurationSection s = sell.getConfigurationSection(key);
                ConfigurationSection b = buy.getConfigurationSection(key);
                if (s == null || b == null) continue;
                double sellPrice = s.getDouble("price", 0);
                double buyPrice = b.getDouble("price", 0);
                if (sellPrice < buyPrice) {
                    problems.add("价格倒挂: " + key + " 收购 " + buyPrice + " < 出售 " + sellPrice);
                }
            }
        }

        // 限购字段校验
        for (ConfigurationSection section : new ConfigurationSection[]{buy, sell}) {
            if (section == null) continue;
            for (String key : section.getKeys(false)) {
                ConfigurationSection item = section.getConfigurationSection(key);
                if (item == null) continue;
                if (!item.contains("price")) {
                    problems.add("缺少 price: " + key);
                }
                if (item.contains("limit-period")) {
                    String period = item.getString("limit-period");
                    if (!period.matches("^\\d+[mhdw]$")) {
                        problems.add("limit-period 格式错误: " + key + " -> " + period);
                    }
                }
            }
        }

        if (problems.isEmpty()) {
            System.out.println("[OK] 价格表校验通过");
        } else {
            for (String problem : problems) {
                System.out.println("[FAIL] " + problem);
            }
        }
    }

    private static void checkMaterials(ConfigurationSection section, List<String> problems) {
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            ConfigurationSection item = section.getConfigurationSection(key);
            if (item == null) continue;
            String name = item.getString("material", key);
            Material material = Material.matchMaterial(name.toLowerCase());
            if (material == null) material = Material.getMaterial(name.toUpperCase());
            if (material == null) {
                problems.add("未知材质: " + key + " -> " + name);
            }
        }
    }

    private static Set<String> collect(ConfigurationSection section, String path) {
        Set<String> keys = new TreeSet<>();
        for (String key : section.getKeys(true)) {
            keys.add(path + key);
        }
        return keys;
    }

    private static YamlConfiguration load(String path) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(new File(path));
        return config;
    }
}
