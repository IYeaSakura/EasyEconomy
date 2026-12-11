package net.sakurain.mc.easyeconomy.util;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class ItemUtil {

    /**
     * 跨版本材质名别名。
     * 1.20.3 起 GRASS 改名为 SHORT_GRASS，1.20.5 起生鲜类去掉了 RAW_ 前缀，
     * 这里做双向兼容，保证同一份配置在 1.20.1 与 26.x 上都能解析出同一个材质。
     */
    private static final Map<String, String> MATERIAL_ALIASES = new HashMap<>();

    static {
        alias("grass", "short_grass");
        alias("raw_beef", "beef");
        alias("raw_chicken", "chicken");
        alias("raw_mutton", "mutton");
        alias("raw_porkchop", "porkchop");
        alias("raw_cod", "cod");
        alias("raw_salmon", "salmon");
    }

    private static void alias(String a, String b) {
        MATERIAL_ALIASES.put(a, b);
        MATERIAL_ALIASES.put(b, a);
    }

    /**
     * 统一解析材质名。
     * 挂单与交易记录里保存的是小写材质键（如 diamond_sword），
     * 配置文件里写的大多是大写枚举名，这里两种都支持，并处理版本间的改名。
     */
    public static Material matchMaterial(String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("minecraft:")) {
            key = key.substring("minecraft:".length());
        }
        if (key.isEmpty()) {
            return null;
        }

        Material material = Material.matchMaterial(key);
        if (material == null) {
            material = Material.getMaterial(key.toUpperCase(Locale.ROOT));
        }
        if (material != null) {
            return material;
        }

        String alias = MATERIAL_ALIASES.get(key);
        if (alias != null) {
            material = Material.getMaterial(alias.toUpperCase(Locale.ROOT));
            if (material == null) {
                material = Material.matchMaterial(alias);
            }
        }
        return material;
    }

    public static String getTypeId(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        return item.getType().getKey().getKey().toLowerCase();
    }

    public static String getTypeIdWithNamespace(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        return item.getType().getKey().toString();
    }

    public static ItemStack createItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(StringUtil.toComponent(name));
            if (lore != null && !lore.isEmpty()) {
                meta.lore(lore.stream().map(StringUtil::toComponent).collect(Collectors.toList()));
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public static boolean isType(ItemStack item, String typeId) {
        if (item == null || item.getType().isAir() || typeId == null) {
            return false;
        }
        String itemType = getTypeId(item);
        return itemType != null && itemType.equalsIgnoreCase(typeId);
    }

    public static boolean isSimilarEnough(ItemStack a, ItemStack b) {
        if (a == null || b == null) return false;
        return a.getType() == b.getType();
    }
}
