package net.sakurain.mc.easyeconomy.gui;

import net.sakurain.mc.easyeconomy.model.ShopPrice;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 单个物品的价格编辑面板。
 *
 * <p>管理员不用记任何指令：一个界面里同时看到「系统收购」和「系统出售」两边的状态，
 * 改完单价与限购后，直接点底部的保存按钮即可上架或更新。</p>
 *
 * <p>改动先落在工作副本上，点「保存到系统收购 / 系统出售」才真正写入数据库，
 * 避免误改到别的商店。</p>
 */
public class ShopPriceEditGUI extends ShopPriceGUI {

    // 第 1 行（槽 0-8）：物品本身 + 两个方向的状态
    private static final int SLOT_ITEM_CARD = 0;
    private static final int SLOT_BUY_CARD = 4;
    private static final int SLOT_SELL_CARD = 8;

    // 第 2 行（槽 9-17）：单价调节
    private static final int SLOT_INPUT_PRICE = 9;
    private static final int SLOT_DIV_2 = 10;
    private static final int SLOT_MINUS_10 = 11;
    private static final int SLOT_MINUS_1 = 12;
    private static final int SLOT_MINUS_01 = 13;
    private static final int SLOT_PLUS_01 = 14;
    private static final int SLOT_PLUS_1 = 15;
    private static final int SLOT_PLUS_10 = 16;
    private static final int SLOT_TIMES_2 = 17;

    // 第 3 行（槽 18-26）：限购调节
    private static final int SLOT_LIMIT_TOGGLE = 18;
    private static final int SLOT_INPUT_LIMIT = 19;
    private static final int SLOT_LIMIT_MINUS_10 = 20;
    private static final int SLOT_LIMIT_MINUS_1 = 21;
    private static final int SLOT_LIMIT_PLUS_1 = 22;
    private static final int SLOT_LIMIT_PLUS_10 = 23;
    private static final int SLOT_PERIOD_PREV = 24;
    private static final int SLOT_PERIOD_NEXT = 25;
    private static final int SLOT_LIMIT_CARD = 26;

    // 第 4 行（槽 27-35）：权限
    private static final int SLOT_PERMISSION_CARD = 27;
    private static final int SLOT_PERMISSION_SET = 28;
    private static final int SLOT_PERMISSION_CLEAR = 29;

    // 第 5 行（槽 36-44）：保存 / 移除 / 返回
    private static final int SLOT_SAVE_BUY = 36;
    private static final int SLOT_REMOVE_BUY = 37;
    private static final int SLOT_SAVE_SELL = 38;
    private static final int SLOT_REMOVE_SELL = 39;
    private static final int SLOT_BACK = 40;
    private static final int SLOT_HELP = 42;
    private static final int SLOT_CLOSE = 44;

    // 第 6 行（槽 45-53）
    private static final int SLOT_BACK_MAIN = 49;

    /** 限购周期预设（秒）：1 小时 / 6 小时 / 24 小时 / 7 天 */
    private static final int[] PERIOD_PRESETS = {3600, 6 * 3600, 24 * 3600, 7 * 24 * 3600};
    /** 开启限购时的默认上限数量 */
    private static final int DEFAULT_LIMIT_AMOUNT = 64;

    private final Material material;
    private final String itemType;
    /** 进入这个面板的来源列表方向；为空表示从主界面进来的 */
    private final ShopType sourceType;
    /** 当前编辑中的配置（工作副本，点保存才写回数据库） */
    private final ShopPrice price;

    /**
     * @param sourceType 来源列表方向（可为空，表示从主界面进入）
     */
    public ShopPriceEditGUI(Player player, ShopType sourceType, Material material) {
        super(player, "price-admin.edit.title", null,
                "item", material.getKey().getKey().toLowerCase(Locale.ROOT));
        this.material = material;
        this.itemType = material.getKey().getKey().toLowerCase(Locale.ROOT);
        this.sourceType = sourceType;
        this.price = loadWorkingCopy();
        build();
    }

    /**
     * 带工作副本的构造，用于聊天输入后重新打开界面（保留尚未保存的改动）。
     */
    private ShopPriceEditGUI(Player player, ShopType sourceType, Material material, ShopPrice workingCopy) {
        super(player, "price-admin.edit.title", null,
                "item", material.getKey().getKey().toLowerCase(Locale.ROOT));
        this.material = material;
        this.itemType = material.getKey().getKey().toLowerCase(Locale.ROOT);
        this.sourceType = sourceType;
        this.price = workingCopy;
        build();
    }

    /**
     * 工作副本的初始值：优先取来源方向已有的配置，其次取任一方向已有的配置，都没有就新建。
     */
    private ShopPrice loadWorkingCopy() {
        ShopPrice existing = sourceType == null ? null : priceManager.find(sourceType, itemType).orElse(null);
        if (existing == null) {
            existing = priceManager.find(ShopType.BUY, itemType).orElse(null);
        }
        if (existing == null) {
            existing = priceManager.find(ShopType.SELL, itemType).orElse(null);
        }
        return existing == null ? newEntry() : copyOf(existing);
    }

    private ShopPrice newEntry() {
        ShopPrice created = new ShopPrice();
        created.setShopType(ShopType.BUY);
        created.setItemType(itemType);
        created.setMaterial(material);
        created.setUnitPrice(minPrice());
        created.setLimitAmount(0);
        created.setLimitSeconds(0);
        created.setPermission(null);
        return created;
    }

    private ShopPrice copyOf(ShopPrice source) {
        ShopPrice copy = new ShopPrice();
        copy.setShopType(source.getShopType());
        copy.setItemType(source.getItemType());
        copy.setMaterial(source.getMaterial());
        copy.setUnitPrice(source.getUnitPrice());
        copy.setLimitAmount(source.getLimitAmount());
        copy.setLimitSeconds(source.getLimitSeconds());
        copy.setPermission(source.getPermission());
        copy.setDisplayName(source.getDisplayName());
        return copy;
    }

    // ==================== 渲染 ====================

    private void build() {
        fillAll(Material.GRAY_STAINED_GLASS_PANE);

        buildHeader();
        buildPriceRow();
        buildLimitRow();
        buildPermissionRow();
        buildActionRow();
    }

    private void buildHeader() {
        set(SLOT_ITEM_CARD, icon(material,
                lang("price-admin.edit.item-card", "item", itemType),
                langList("price-admin.edit.item-lore",
                        "price", formatPrice(price.getUnitPrice()),
                        "currency", plugin.getEconomy().currencyName(),
                        "limit", limitText(),
                        "permission", price.getPermission() == null
                                ? lang("price-admin.list.no-permission") : price.getPermission())));

        set(SLOT_BUY_CARD, directionCard(ShopType.BUY, "price-admin.edit.buy-card",
                "price-admin.edit.buy-card-lore", "price-admin.edit.buy-card-empty"));
        set(SLOT_SELL_CARD, directionCard(ShopType.SELL, "price-admin.edit.sell-card",
                "price-admin.edit.sell-card-lore", "price-admin.edit.sell-card-empty"));
    }

    /**
     * 某个方向的状态卡：已上架就显示单价、限购与权限，没上架就提示可以上架。
     */
    private ItemStack directionCard(ShopType type, String nameKey, String loreKey, String emptyKey) {
        ShopPrice saved = priceManager.find(type, itemType).orElse(null);
        if (saved == null) {
            return icon(Material.GRAY_DYE, lang(nameKey), langList(emptyKey));
        }
        List<String> lore = new ArrayList<>(langList(loreKey,
                "price", formatPrice(saved.getUnitPrice()),
                "currency", plugin.getEconomy().currencyName(),
                "limit", limitText(saved),
                "permission", saved.getPermission() == null
                        ? lang("price-admin.list.no-permission") : saved.getPermission()));
        return icon(type == ShopType.BUY ? Material.EMERALD_BLOCK : Material.DIAMOND_BLOCK,
                lang(nameKey), lore);
    }

    private void buildPriceRow() {
        set(SLOT_INPUT_PRICE, icon(Material.WRITABLE_BOOK,
                lang("price-admin.edit.input-price"),
                langList("price-admin.edit.input-price-lore",
                        "price", formatPrice(price.getUnitPrice()))));

        set(SLOT_DIV_2, icon(Material.LIGHT_BLUE_STAINED_GLASS_PANE,
                lang("price-admin.edit.div2"), langList("price-admin.edit.div2-lore")));
        set(SLOT_MINUS_10, icon(Material.RED_STAINED_GLASS_PANE,
                lang("price-admin.edit.minus-10"), langList("price-admin.edit.minus-lore", "value", "10")));
        set(SLOT_MINUS_1, icon(Material.RED_STAINED_GLASS_PANE,
                lang("price-admin.edit.minus-1"), langList("price-admin.edit.minus-lore", "value", "1")));
        set(SLOT_MINUS_01, icon(Material.RED_STAINED_GLASS_PANE,
                lang("price-admin.edit.minus-01"), langList("price-admin.edit.minus-lore", "value", "0.1")));
        set(SLOT_PLUS_01, icon(Material.LIME_STAINED_GLASS_PANE,
                lang("price-admin.edit.plus-01"), langList("price-admin.edit.plus-lore", "value", "0.1")));
        set(SLOT_PLUS_1, icon(Material.LIME_STAINED_GLASS_PANE,
                lang("price-admin.edit.plus-1"), langList("price-admin.edit.plus-lore", "value", "1")));
        set(SLOT_PLUS_10, icon(Material.LIME_STAINED_GLASS_PANE,
                lang("price-admin.edit.plus-10"), langList("price-admin.edit.plus-lore", "value", "10")));
        set(SLOT_TIMES_2, icon(Material.ORANGE_STAINED_GLASS_PANE,
                lang("price-admin.edit.times2"), langList("price-admin.edit.times2-lore")));
    }

    private void buildLimitRow() {
        set(SLOT_LIMIT_TOGGLE, icon(price.hasLimit() ? Material.LIME_DYE : Material.GRAY_DYE,
                lang(price.hasLimit() ? "price-admin.edit.limit-on" : "price-admin.edit.limit-off"),
                langList(price.hasLimit() ? "price-admin.edit.limit-on-lore" : "price-admin.edit.limit-off-lore")));

        set(SLOT_INPUT_LIMIT, icon(Material.WRITABLE_BOOK,
                lang("price-admin.edit.input-limit"),
                langList("price-admin.edit.input-limit-lore",
                        "limit", String.valueOf(price.getLimitAmount()))));

        set(SLOT_LIMIT_MINUS_10, icon(Material.RED_STAINED_GLASS_PANE,
                lang("price-admin.edit.limit-minus-10"), langList("price-admin.edit.limit-minus-lore", "value", "10")));
        set(SLOT_LIMIT_MINUS_1, icon(Material.RED_STAINED_GLASS_PANE,
                lang("price-admin.edit.limit-minus-1"), langList("price-admin.edit.limit-minus-lore", "value", "1")));
        set(SLOT_LIMIT_PLUS_1, icon(Material.LIME_STAINED_GLASS_PANE,
                lang("price-admin.edit.limit-plus-1"), langList("price-admin.edit.limit-plus-lore", "value", "1")));
        set(SLOT_LIMIT_PLUS_10, icon(Material.LIME_STAINED_GLASS_PANE,
                lang("price-admin.edit.limit-plus-10"), langList("price-admin.edit.limit-plus-lore", "value", "10")));

        set(SLOT_PERIOD_PREV, icon(Material.CLOCK,
                lang("price-admin.edit.period-prev"),
                langList("price-admin.edit.period-lore", "period", currentPeriodText())));
        set(SLOT_PERIOD_NEXT, icon(Material.CLOCK,
                lang("price-admin.edit.period-next"),
                langList("price-admin.edit.period-lore", "period", currentPeriodText())));

        set(SLOT_LIMIT_CARD, icon(Material.PAPER,
                lang("price-admin.edit.limit-card"),
                langList("price-admin.edit.limit-card-lore",
                        "limit", limitText(),
                        "period", currentPeriodText(),
                        "used", usedText())));
    }

    private void buildPermissionRow() {
        set(SLOT_PERMISSION_CARD, icon(Material.NAME_TAG,
                lang("price-admin.edit.permission-card"),
                langList("price-admin.edit.permission-card-lore",
                        "permission", price.getPermission() == null
                                ? lang("price-admin.list.no-permission") : price.getPermission())));
        set(SLOT_PERMISSION_SET, icon(Material.WRITABLE_BOOK,
                lang("price-admin.edit.permission-set"),
                langList("price-admin.edit.permission-set-lore")));
        set(SLOT_PERMISSION_CLEAR, icon(Material.BARRIER,
                lang("price-admin.edit.permission-clear"),
                langList("price-admin.edit.permission-clear-lore")));
    }

    private void buildActionRow() {
        set(SLOT_SAVE_BUY, icon(Material.EMERALD_BLOCK,
                lang("price-admin.edit.save-buy"),
                langList("price-admin.edit.save-buy-lore")));
        set(SLOT_REMOVE_BUY, removeIcon(ShopType.BUY,
                "price-admin.edit.remove-buy", "price-admin.edit.remove-buy-lore"));

        set(SLOT_SAVE_SELL, icon(Material.DIAMOND_BLOCK,
                lang("price-admin.edit.save-sell"),
                langList("price-admin.edit.save-sell-lore")));
        set(SLOT_REMOVE_SELL, removeIcon(ShopType.SELL,
                "price-admin.edit.remove-sell", "price-admin.edit.remove-sell-lore"));

        set(SLOT_BACK, icon(Material.ARROW,
                lang("price-admin.edit.back"), langList("price-admin.edit.back-lore")));
        set(SLOT_HELP, icon(Material.BOOK,
                lang("price-admin.edit.help"), langList("price-admin.edit.help-lore")));
        set(SLOT_CLOSE, icon(Material.BARRIER,
                lang("price-admin.main.close"), langList("price-admin.main.close-lore")));

        set(SLOT_BACK_MAIN, icon(Material.ARROW,
                lang("price-admin.main.back-title"), langList("price-admin.edit.back-main-lore")));
    }

    /**
     * 移除按钮：该方向没有上架时显示为灰色不可用。
     */
    private ItemStack removeIcon(ShopType type, String nameKey, String loreKey) {
        if (priceManager.find(type, itemType).isEmpty()) {
            return icon(Material.GRAY_DYE,
                    lang("price-admin.edit.remove-none"),
                    langList("price-admin.edit.remove-none-lore"));
        }
        return icon(Material.TNT, lang(nameKey), langList(loreKey));
    }

    // ==================== 交互 ====================

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getSlot();
        boolean right = event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT;

        switch (slot) {
            // ---------- 单价 ----------
            case SLOT_INPUT_PRICE -> promptPrice();
            case SLOT_DIV_2 -> adjustPrice(price.getUnitPrice() / 2.0);
            case SLOT_TIMES_2 -> adjustPrice(price.getUnitPrice() * 2.0);
            case SLOT_MINUS_10 -> adjustPrice(price.getUnitPrice() - (right ? -10 : 10));
            case SLOT_MINUS_1 -> adjustPrice(price.getUnitPrice() - (right ? -1 : 1));
            case SLOT_MINUS_01 -> adjustPrice(price.getUnitPrice() - (right ? -0.1 : 0.1));
            case SLOT_PLUS_01 -> adjustPrice(price.getUnitPrice() + (right ? -0.1 : 0.1));
            case SLOT_PLUS_1 -> adjustPrice(price.getUnitPrice() + (right ? -1 : 1));
            case SLOT_PLUS_10 -> adjustPrice(price.getUnitPrice() + (right ? -10 : 10));

            // ---------- 限购 ----------
            case SLOT_LIMIT_TOGGLE -> toggleLimit();
            case SLOT_INPUT_LIMIT -> promptLimit();
            case SLOT_LIMIT_MINUS_10 -> adjustLimit(price.getLimitAmount() + (right ? 10 : -10));
            case SLOT_LIMIT_MINUS_1 -> adjustLimit(price.getLimitAmount() + (right ? 1 : -1));
            case SLOT_LIMIT_PLUS_1 -> adjustLimit(price.getLimitAmount() + (right ? -1 : 1));
            case SLOT_LIMIT_PLUS_10 -> adjustLimit(price.getLimitAmount() + (right ? -10 : 10));
            case SLOT_PERIOD_PREV -> shiftPeriod(-1);
            case SLOT_PERIOD_NEXT -> shiftPeriod(1);

            // ---------- 权限 ----------
            case SLOT_PERMISSION_SET -> promptPermission();
            case SLOT_PERMISSION_CLEAR -> clearPermission();

            // ---------- 保存 / 移除 ----------
            case SLOT_SAVE_BUY -> save(ShopType.BUY);
            case SLOT_SAVE_SELL -> save(ShopType.SELL);
            case SLOT_REMOVE_BUY -> remove(ShopType.BUY);
            case SLOT_REMOVE_SELL -> remove(ShopType.SELL);

            // ---------- 导航 ----------
            case SLOT_BACK -> goBack();
            case SLOT_BACK_MAIN -> new ShopPriceMainGUI(player).open();
            case SLOT_CLOSE -> player.closeInventory();
            case SLOT_HELP -> {
                // 帮助卡
            }
            default -> {
            }
        }
    }

    // ==================== 修改动作 ====================

    private void adjustPrice(double value) {
        if (!Double.isFinite(value)) {
            return;
        }
        price.setUnitPrice(round(Math.max(minPrice(), value)));
        build();
    }

    private void adjustLimit(int value) {
        price.setLimitAmount(Math.max(0, value));
        build();
    }

    private void toggleLimit() {
        if (price.hasLimit()) {
            price.setLimitAmount(0);
        } else {
            price.setLimitAmount(DEFAULT_LIMIT_AMOUNT);
            if (price.getLimitSeconds() <= 0) {
                price.setLimitSeconds(PERIOD_PRESETS[periodIndex()]);
            }
        }
        build();
    }

    private void shiftPeriod(int direction) {
        int index = periodIndex() + direction;
        if (index < 0) {
            index = PERIOD_PRESETS.length - 1;
        } else if (index >= PERIOD_PRESETS.length) {
            index = 0;
        }
        price.setLimitSeconds(PERIOD_PRESETS[index]);
        build();
    }

    /**
     * 清除权限：两个方向的权限节点都会清掉。
     */
    private void clearPermission() {
        price.setPermission(null);
        for (ShopType type : ShopType.values()) {
            if (priceManager.find(type, itemType).isPresent()) {
                priceManager.savePermission(type, itemType, null);
            }
        }
        plugin.getMessageManager().send(player, "price-permission-cleared", "item", itemType);
        build();
    }

    /**
     * 把当前工作副本写入指定方向：没上架就上架，已上架就更新价格与限制。
     */
    private void save(ShopType type) {
        if (!Double.isFinite(price.getUnitPrice()) || price.getUnitPrice() < minPrice()) {
            plugin.getMessageManager().send(player, "price-below-minimum",
                    "min", formatPrice(minPrice()));
            return;
        }
        ShopPrice saved = priceManager.savePrice(type, material, price.getUnitPrice(),
                price.getLimitAmount(), (long) price.getLimitSeconds());
        if (saved == null) {
            plugin.getMessageManager().send(player, "price-save-failed");
            return;
        }
        if (price.getPermission() != null) {
            priceManager.savePermission(type, itemType, price.getPermission());
        }
        plugin.getMessageManager().send(player, "price-set-success",
                "item", itemType,
                "type", typeName(type),
                "price", formatPriceWithCurrency(price.getUnitPrice()),
                "limit", limitText());
        build();
    }

    /**
     * 从指定方向移除这个物品。
     */
    private void remove(ShopType type) {
        if (priceManager.find(type, itemType).isEmpty()) {
            plugin.getMessageManager().send(player, "price-not-found",
                    "item", itemType,
                    "type", typeName(type));
            return;
        }
        if (!priceManager.removePrice(type, itemType)) {
            plugin.getMessageManager().send(player, "price-save-failed");
            return;
        }
        plugin.getMessageManager().send(player, "price-removed",
                "item", itemType,
                "type", typeName(type));
        build();
    }

    /**
     * 聊天栏输入精确单价。
     *
     * <p>最低 0.01：再低就没有意义了，也不允许设成 0。</p>
     */
    private void promptPrice() {
        plugin.getMessageManager().send(player, "price-prompt-price",
                "current", formatPrice(price.getUnitPrice()));
        // 先登记输入请求再关界面，避免关闭事件与输入请求竞态
        plugin.getChatPromptManager().prompt(player, message -> {
            if (isCancelWord(message)) {
                plugin.getMessageManager().send(player, "price-prompt-cancelled");
            } else {
                try {
                    double value = Double.parseDouble(message.trim());
                    if (!Double.isFinite(value)) {
                        plugin.getMessageManager().send(player, "invalid-price");
                        reopen();
                        return;
                    }
                    if (value < minPrice()) {
                        plugin.getMessageManager().send(player, "price-below-minimum",
                                "min", formatPrice(minPrice()));
                        reopen();
                        return;
                    }
                    price.setUnitPrice(round(value));
                    plugin.getMessageManager().send(player, "price-change-hint",
                            "item", itemType,
                            "price", formatPriceWithCurrency(price.getUnitPrice()));
                } catch (NumberFormatException e) {
                    plugin.getMessageManager().send(player, "invalid-price");
                }
            }
            reopen();
        });
        player.closeInventory();
    }

    /**
     * 聊天栏输入限购数量。
     *
     * <p>限购往往很大（一万、十万），用 +/- 点太慢，所以给一个直接输入的口子；
     * 输入 0 表示不限量。</p>
     */
    private void promptLimit() {
        plugin.getMessageManager().send(player, "price-prompt-limit",
                "current", String.valueOf(price.getLimitAmount()));
        plugin.getChatPromptManager().prompt(player, message -> {
            if (isCancelWord(message)) {
                plugin.getMessageManager().send(player, "price-prompt-cancelled");
            } else {
                try {
                    int value = Integer.parseInt(message.trim());
                    if (value < 0) {
                        throw new NumberFormatException();
                    }
                    price.setLimitAmount(value);
                    if (value > 0 && price.getLimitSeconds() <= 0) {
                        price.setLimitSeconds(PERIOD_PRESETS[periodIndex()]);
                    }
                    plugin.getMessageManager().send(player, "price-change-hint",
                            "item", itemType,
                            "price", formatPriceWithCurrency(price.getUnitPrice()));
                } catch (NumberFormatException e) {
                    plugin.getMessageManager().send(player, "invalid-limit");
                }
            }
            reopen();
        });
        player.closeInventory();
    }

    /**
     * 聊天栏输入权限节点。
     */
    private void promptPermission() {
        plugin.getMessageManager().send(player, "price-prompt-permission",
                "current", price.getPermission() == null
                        ? lang("price-admin.list.no-permission") : price.getPermission());
        plugin.getChatPromptManager().prompt(player, message -> {
            if (isCancelWord(message)) {
                plugin.getMessageManager().send(player, "price-prompt-cancelled");
            } else {
                String permission = message.trim();
                if (permission.equals("-") || permission.equalsIgnoreCase("none")) {
                    permission = null;
                }
                price.setPermission(permission);
                // 已经上架的方向立即生效；还没上架的方向在保存时写入
                for (ShopType type : ShopType.values()) {
                    if (priceManager.find(type, itemType).isPresent()) {
                        priceManager.savePermission(type, itemType, permission);
                    }
                }
                plugin.getMessageManager().send(player, "price-permission-success",
                        "item", itemType,
                        "type", typeName(sourceType == null ? ShopType.BUY : sourceType),
                        "permission", permission == null ? "-" : permission);
            }
            reopen();
        });
        player.closeInventory();
    }

    /**
     * 聊天输入完成后重新打开编辑面板（玩家已离线时不再打开）。
     *
     * <p>沿用当前工作副本，避免未保存的改动被数据库里的旧值覆盖。</p>
     */
    private void reopen() {
        if (!player.isOnline()) {
            return;
        }
        new ShopPriceEditGUI(player, sourceType, material, price).open();
    }

    /**
     * 返回上一个界面：从列表进来的回列表，从主界面进来的回主界面。
     */
    private void goBack() {
        if (sourceType != null) {
            new ShopPriceListGUI(player, sourceType).open();
        } else {
            new ShopPriceMainGUI(player).open();
        }
    }

    private boolean isCancelWord(String message) {
        String value = message.trim();
        return value.equalsIgnoreCase("cancel") || value.equals("取消") || value.equalsIgnoreCase("q");
    }

    // ==================== 辅助 ====================

    /**
     * 当前限购周期的可读文本。
     */
    private String currentPeriodText() {
        int seconds = price.getLimitSeconds() > 0 ? price.getLimitSeconds() : priceManager.effectivePeriod(price);
        return TimeUtil.formatDuration(seconds);
    }

    /**
     * 限购的可读描述（工作副本）。
     */
    private String limitText() {
        if (!price.hasLimit()) {
            return lang("price-admin.list.unlimited");
        }
        return lang("price-admin.list.limit-value",
                "limit", String.valueOf(price.getLimitAmount()),
                "period", currentPeriodText());
    }

    /**
     * 限购的可读描述（数据库中已保存的配置）。
     */
    private String limitText(ShopPrice saved) {
        if (!saved.hasLimit()) {
            return lang("price-admin.list.unlimited");
        }
        return lang("price-admin.list.limit-value",
                "limit", String.valueOf(saved.getLimitAmount()),
                "period", TimeUtil.formatDuration(priceManager.effectivePeriod(saved)));
    }

    /**
     * 本周期已使用的数量。
     */
    private String usedText() {
        if (!price.hasLimit()) {
            return "-";
        }
        int remaining = priceManager.getRemaining(sourceType == null ? ShopType.BUY : sourceType, price);
        int limit = price.getLimitAmount();
        return Math.max(0, limit - remaining) + " / " + limit;
    }

    /**
     * 当前限购周期在预设列表中的位置。
     */
    private int periodIndex() {
        int current = price.getLimitSeconds() > 0 ? price.getLimitSeconds() : priceManager.effectivePeriod(price);
        for (int i = 0; i < PERIOD_PRESETS.length; i++) {
            if (PERIOD_PRESETS[i] == current) {
                return i;
            }
        }
        int best = 0;
        for (int i = 1; i < PERIOD_PRESETS.length; i++) {
            if (Math.abs(PERIOD_PRESETS[i] - current) < Math.abs(PERIOD_PRESETS[best] - current)) {
                best = i;
            }
        }
        return best;
    }
}
