package net.sakurain.mc.easyeconomy.util;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.Base64;

/**
 * 物品完整序列化。
 * 只保存材质和数量会丢失附魔、改名、NBT/PDC 等数据，因此挂单与信箱统一保存
 * {@link ItemStack#serializeAsBytes()} 的 Base64 结果，兼容 1.20.1 - 26.x。
 */
public final class ItemCodec {

    private ItemCodec() {
    }

    /**
     * 序列化物品为 Base64 字符串，失败返回 null。
     */
    public static String encode(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return null;
        }
        try {
            return Base64.getEncoder().encodeToString(item.serializeAsBytes());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 反序列化物品，失败返回 null。
     */
    public static ItemStack decode(String data) {
        if (data == null || data.isEmpty()) {
            return null;
        }
        try {
            return ItemStack.deserializeBytes(Base64.getDecoder().decode(data));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 优先使用完整数据重建物品；旧数据没有 item_data 时退回材质 + 数量。
     * 数量会被夹到该材质的堆叠上限内，避免旧数据里超量数量导致构造异常。
     */
    public static ItemStack restore(String data, String materialName, int amount) {
        ItemStack restored = decode(data);
        if (restored != null) {
            return restored;
        }
        Material material = materialName == null ? null : ItemUtil.matchMaterial(materialName);
        if (material == null) {
            return null;
        }
        int safeAmount = Math.max(1, Math.min(amount, material.getMaxStackSize()));
        return new ItemStack(material, safeAmount);
    }
}
