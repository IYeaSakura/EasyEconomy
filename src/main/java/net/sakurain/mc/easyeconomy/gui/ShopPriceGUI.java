package net.sakurain.mc.easyeconomy.gui;

import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.shop.PriceManager;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 系统商店价格管理界面的基类。
 *
 * <p>面向管理员，提供「不用记指令、不用改 YAML」的可视化配置入口：
 * 选中物品 → 点按钮调价 / 调限购 / 设权限，改动立即写入数据库。</p>
 *
 * <p>所有界面文案都放在语言文件的 {@code gui.price-admin} 节点下，
 * 中英文保持完全一致的键。</p>
 */
public abstract class ShopPriceGUI implements GuiHandler {

    /** 界面行数（6 行 = 54 格） */
    protected static final int ROWS = 6;
    /** 界面总格数 */
    protected static final int SIZE = ROWS * 9;

    protected final EasyEconomy plugin;
    protected final Player player;
    protected final PriceManager priceManager;
    /** 当前界面操作的商店方向，主界面为 null */
    protected final ShopType shopType;
    protected final Inventory inventory;

    protected ShopPriceGUI(Player player, String titlePath, ShopType shopType, String... placeholders) {
        this.plugin = EasyEconomy.getInstance();
        this.player = player;
        this.priceManager = plugin.getPriceManager();
        this.shopType = shopType;
        this.inventory = Bukkit.createInventory(this, SIZE, buildTitle(titlePath, withTypePlaceholder(placeholders)));
    }

    /**
     * 界面文案统一支持 {@code %type%} 占位符（当前商店方向的可读名称）。
     */
    private String[] withTypePlaceholder(String[] placeholders) {
        if (shopType == null) {
            return placeholders;
        }
        String[] result = new String[placeholders.length + 2];
        result[0] = "type";
        result[1] = typeName(shopType);
        System.arraycopy(placeholders, 0, result, 2, placeholders.length);
        return result;
    }

    private Component buildTitle(String titlePath, String... placeholders) {
        String raw = plugin.getMessageManager().guiRaw(titlePath, placeholders);
        return raw == null ? Component.text(titlePath) : StringUtil.toComponent(raw);
    }

    // ==================== 文案与图标工具 ====================

    /**
     * 取一条界面文案，未配置时返回键名本身，方便排查。
     *
     * <p>除调用方自己传入的占位符外，这里还会自动把 {@code %type%}
     * 替换成当前商店方向的可读名称，避免界面里残留占位符。</p>
     */
    protected String lang(String path, String... placeholders) {
        String raw = plugin.getMessageManager().guiRaw(path, placeholders);
        return raw == null ? path : applyTypePlaceholder(raw);
    }

    /**
     * 取一组界面文案。
     */
    protected List<String> langList(String path, String... placeholders) {
        List<String> raw = plugin.getMessageManager().guiRawList(path, placeholders);
        List<String> result = new ArrayList<>(raw.size());
        for (String line : raw) {
            result.add(applyTypePlaceholder(line));
        }
        return result;
    }

    /**
     * 替换界面文案里的 {@code %type%} 占位符。
     */
    private String applyTypePlaceholder(String text) {
        if (text == null || shopType == null || text.indexOf("%type%") < 0) {
            return text;
        }
        return text.replace("%type%", typeName(shopType));
    }

    /**
     * 构建一个带名称与说明的图标。
     */
    protected ItemStack icon(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null && !name.isEmpty()) {
                meta.displayName(StringUtil.toComponent(name));
            }
            if (lore != null && !lore.isEmpty()) {
                meta.lore(lore.stream().map(StringUtil::toComponent).collect(Collectors.toList()));
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 用同一种材质填满整个界面（作为背景板）。
     */
    protected void fillAll(Material material) {
        ItemStack filler = icon(material, lang("price-admin.filler"), null);
        for (int i = 0; i < SIZE; i++) {
            inventory.setItem(i, filler);
        }
    }

    /**
     * 放置一个图标。
     */
    protected void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    /**
     * 单价格式化：整数不带小数位，小数保留两位（0.1 → 0.10）。
     *
     * <p>不用 BigDecimal 去尾零，是为了保证最低两位小数——
     * 管理员设置 0.01 时必须能原样看到 0.01，而不是被抹成 0。</p>
     */
    protected String formatPrice(double value) {
        if (value < 0) {
            value = 0;
        }
        return StringUtil.formatAmount(value);
    }

    /**
     * 带货币单位的价格文本。
     */
    protected String formatPriceWithCurrency(double value) {
        return formatPrice(value) + " " + plugin.getEconomy().currencyName();
    }

    /**
     * 最低单价：0.01。再低就没有实际意义了。
     */
    protected static double minPrice() {
        return 0.01;
    }

    /**
     * 商店方向的可读名称。
     */
    protected String typeName(ShopType type) {
        return plugin.getMessageManager().featureName(type == ShopType.BUY ? "system-buy" : "system-sell");
    }

    /**
     * 四舍五入到 4 位小数，避免浮点误差累积。
     */
    protected double round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    // ==================== GuiHandler ====================

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public Player getPlayer() {
        return player;
    }

    public void open() {
        player.openInventory(inventory);
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
    }
}
