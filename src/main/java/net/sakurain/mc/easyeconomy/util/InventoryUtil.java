package net.sakurain.mc.easyeconomy.util;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.Map;

public class InventoryUtil {

    public static boolean canHold(Player player, Material material, int amount) {
        return getFreeSpace(player, material) >= amount;
    }

    public static int getFreeSpace(Player player, Material material) {
        int space = 0;
        int maxStack = material.getMaxStackSize();

        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) {
                space += maxStack;
            } else if (item.getType() == material && item.getAmount() < maxStack) {
                space += maxStack - item.getAmount();
            }
        }
        return space;
    }

    public static int getEmptySlots(Player player) {
        int empty = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) {
                empty++;
            }
        }
        return empty;
    }

    /**
     * 统计背包内（不含盔甲与副手）指定材质的数量。
     */
    public static int countItems(Player player, Material material) {
        int count = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == material) {
                count += item.getAmount();
            }
        }
        return count;
    }

    /**
     * 从背包（不含盔甲与副手）移除指定数量的物品。
     */
    public static void removeItems(Player player, Material material, int amount) {
        Inventory inv = player.getInventory();
        ItemStack[] contents = inv.getStorageContents();
        int remaining = amount;
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack item = contents[i];
            if (item != null && item.getType() == material) {
                int remove = Math.min(remaining, item.getAmount());
                item.setAmount(item.getAmount() - remove);
                if (item.getAmount() <= 0) {
                    contents[i] = null;
                }
                remaining -= remove;
            }
        }
        inv.setStorageContents(contents);
    }

    /**
     * 把物品放进玩家背包。超出堆叠上限时自动拆分，背包放不下的部分掉落在脚边，
     * 避免物品凭空消失。
     *
     * @return 是否全部放入背包
     */
    public static boolean giveItems(Player player, ItemStack stack) {
        if (stack == null || stack.getType().isAir()) {
            return true;
        }

        boolean allStored = true;
        int remaining = stack.getAmount();
        int maxStack = Math.max(1, stack.getMaxStackSize());

        while (remaining > 0) {
            ItemStack part = stack.clone();
            part.setAmount(Math.min(maxStack, remaining));
            Map<Integer, ItemStack> leftover = player.getInventory().addItem(part);
            for (ItemStack left : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), left);
                allStored = false;
            }
            remaining -= part.getAmount();
        }
        return allStored;
    }
}
