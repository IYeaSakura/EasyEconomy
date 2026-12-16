package net.sakurain.mc.easyeconomy.command;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.model.ShopPrice;
import net.sakurain.mc.easyeconomy.model.ShopType;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import net.sakurain.mc.easyeconomy.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * 系统商店价格管理：{@code /shop price ...}。
 *
 * <p>价格表保存在数据库里，管理员手持物品执行命令即可新增、修改、移除单价与限购，
 * 不再需要改 YAML 配置。</p>
 *
 * <pre>
 * /shop price gui                          打开可视化价格管理界面（傻瓜模式）
 * /shop price set buy 0.02              设置系统收购单价（手持物品）
 * /shop price set sell 1.5 100 24h      设置系统出售单价 + 全服限购（100 个 / 24 小时）
 * /shop price limit buy 500 1w          只改限购，单价不变
 * /shop price remove buy                从系统收购中移除该物品
 * /shop price permission sell easyeconomy.shop.sell.special   设置物品权限
 * /shop price info                      查看手持物品在两个商店中的配置
 * /shop price list buy 1                查看系统收购价格表（第 1 页）
 * /shop price import                    从 prices.yml 重新导入价格表
 * </pre>
 */
public class ShopPriceCommand {

    /** 权限节点 */
    public static final String PERMISSION = "easyeconomy.admin.price";
    /** 每页显示的条目数 */
    private static final int PAGE_SIZE = 20;
    /** 最低单价：0.01 */
    private static final double MIN_PRICE = 0.01;

    private final EasyEconomy plugin;

    public ShopPriceCommand(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    /**
     * 处理 {@code /shop price} 子命令。
     */
    public void execute(CommandSender sender, String[] args) {
        if (!sender.hasPermission(PERMISSION)) {
            plugin.getMessageManager().send(sender, "no-permission");
            return;
        }

        if (args.length == 0) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        switch (args[0].toLowerCase()) {
            case "gui", "menu", "界面" -> handleGui(sender);
            case "set", "add" -> handleSet(sender, args);
            case "limit" -> handleLimit(sender, args);
            case "remove", "delete" -> handleRemove(sender, args);
            case "permission", "perm" -> handlePermission(sender, args);
            case "info" -> handleInfo(sender);
            case "list" -> handleList(sender, args);
            case "import" -> handleImport(sender);
            default -> plugin.getMessageManager().send(sender, "price-usage");
        }
    }

    // ==================== 子命令 ====================

    /**
     * 打开可视化价格管理界面。
     */
    private void handleGui(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return;
        }
        new net.sakurain.mc.easyeconomy.gui.ShopPriceMainGUI(player).open();
    }

    /**
     * 设置单价（可同时设置限购）。
     */
    private void handleSet(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return;
        }
        if (args.length < 3) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        ShopType type = ShopType.fromKey(args[1]);
        if (type == null) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        double price;
        try {
            price = Double.parseDouble(args[2]);
        } catch (NumberFormatException e) {
            plugin.getMessageManager().send(sender, "invalid-price");
            return;
        }
        if (!Double.isFinite(price) || price < MIN_PRICE) {
            plugin.getMessageManager().send(sender, "price-below-minimum",
                    "min", StringUtil.formatAmount(MIN_PRICE));
            return;
        }

        Material material = heldMaterial(player);
        if (material == null) {
            plugin.getMessageManager().send(sender, "hand-empty");
            return;
        }

        Integer limitAmount = null;
        Long periodSeconds = null;

        if (args.length >= 4) {
            try {
                limitAmount = Math.max(0, Integer.parseInt(args[3]));
            } catch (NumberFormatException e) {
                plugin.getMessageManager().send(sender, "price-usage");
                return;
            }
        }
        if (args.length >= 5) {
            periodSeconds = TimeUtil.parsePeriod(args[4]);
            if (periodSeconds <= 0) {
                plugin.getMessageManager().send(sender, "invalid-period", "input", args[4]);
                return;
            }
        }

        ShopPrice saved = plugin.getPriceManager().savePrice(type, material, price, limitAmount, periodSeconds);
        if (saved == null) {
            plugin.getMessageManager().send(sender, "price-save-failed");
            return;
        }

        plugin.getMessageManager().send(sender, "price-set-success",
                "item", saved.getItemType(),
                "type", shopTypeName(type),
                "price", plugin.getEconomy().format(price),
                "limit", limitText(saved));
    }

    /**
     * 只修改限购。
     */
    private void handleLimit(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return;
        }
        if (args.length < 3) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        ShopType type = ShopType.fromKey(args[1]);
        if (type == null) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        int limitAmount;
        try {
            limitAmount = Math.max(0, Integer.parseInt(args[2]));
        } catch (NumberFormatException e) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        long periodSeconds = 0;
        if (args.length >= 4) {
            periodSeconds = TimeUtil.parsePeriod(args[3]);
            if (periodSeconds <= 0) {
                plugin.getMessageManager().send(sender, "invalid-period", "input", args[3]);
                return;
            }
        }

        Material material = heldMaterial(player);
        if (material == null) {
            plugin.getMessageManager().send(sender, "hand-empty");
            return;
        }

        String itemType = material.getKey().getKey();
        ShopPrice saved = plugin.getPriceManager().saveLimit(type, itemType, limitAmount, periodSeconds);
        if (saved == null) {
            plugin.getMessageManager().send(sender, "price-not-found", "item", itemType, "type", shopTypeName(type));
            return;
        }

        plugin.getMessageManager().send(sender, "price-limit-success",
                "item", saved.getItemType(),
                "type", shopTypeName(type),
                "limit", limitText(saved));
    }

    /**
     * 从商店中移除手持物品。
     */
    private void handleRemove(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return;
        }
        if (args.length < 2) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        ShopType type = ShopType.fromKey(args[1]);
        if (type == null) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        Material material = heldMaterial(player);
        if (material == null) {
            plugin.getMessageManager().send(sender, "hand-empty");
            return;
        }

        String itemType = material.getKey().getKey();
        if (!plugin.getPriceManager().removePrice(type, itemType)) {
            plugin.getMessageManager().send(sender, "price-not-found", "item", itemType, "type", shopTypeName(type));
            return;
        }

        plugin.getMessageManager().send(sender, "price-removed",
                "item", itemType,
                "type", shopTypeName(type));
    }

    /**
     * 设置物品的访问权限，{@code -} 或 {@code none} 表示取消限制。
     */
    private void handlePermission(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return;
        }
        if (args.length < 3) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        ShopType type = ShopType.fromKey(args[1]);
        if (type == null) {
            plugin.getMessageManager().send(sender, "price-usage");
            return;
        }

        Material material = heldMaterial(player);
        if (material == null) {
            plugin.getMessageManager().send(sender, "hand-empty");
            return;
        }

        String itemType = material.getKey().getKey();
        String permission = args[2];
        if (permission.equalsIgnoreCase("-") || permission.equalsIgnoreCase("none")) {
            permission = null;
        }

        ShopPrice saved = plugin.getPriceManager().savePermission(type, itemType, permission);
        if (saved == null) {
            plugin.getMessageManager().send(sender, "price-not-found", "item", itemType, "type", shopTypeName(type));
            return;
        }

        plugin.getMessageManager().send(sender, "price-permission-success",
                "item", saved.getItemType(),
                "type", shopTypeName(type),
                "permission", permission == null ? "-" : permission);
    }

    /**
     * 查看手持物品在两个商店中的配置。
     */
    private void handleInfo(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.getMessageManager().send(sender, "player-only");
            return;
        }

        Material material = heldMaterial(player);
        if (material == null) {
            plugin.getMessageManager().send(sender, "hand-empty");
            return;
        }

        String itemType = material.getKey().getKey();
        plugin.getMessageManager().send(sender, "price-info-header", "item", itemType);

        for (ShopType type : ShopType.values()) {
            ShopPrice price = plugin.getPriceManager().find(type, itemType).orElse(null);
            if (price == null) {
                plugin.getMessageManager().send(sender, "price-info-none",
                        "type", shopTypeName(type));
                continue;
            }
            plugin.getMessageManager().send(sender, "price-info-entry",
                    "type", shopTypeName(type),
                    "price", plugin.getEconomy().format(price.getUnitPrice()),
                    "limit", limitText(price),
                    "permission", price.getPermission() == null ? "-" : price.getPermission());
        }
    }

    /**
     * 查看价格表（分页）。
     */
    private void handleList(CommandSender sender, String[] args) {
        ShopType type = ShopType.BUY;
        if (args.length >= 2) {
            ShopType parsed = ShopType.fromKey(args[1]);
            if (parsed == null) {
                plugin.getMessageManager().send(sender, "price-usage");
                return;
            }
            type = parsed;
        }

        int page = 1;
        if (args.length >= 3) {
            try {
                page = Math.max(1, Integer.parseInt(args[2]));
            } catch (NumberFormatException e) {
                plugin.getMessageManager().send(sender, "price-usage");
                return;
            }
        }

        List<ShopPrice> prices = plugin.getPriceManager().getPrices(type);
        if (prices.isEmpty()) {
            plugin.getMessageManager().send(sender, "price-list-empty", "type", shopTypeName(type));
            return;
        }

        int totalPages = (prices.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        if (page > totalPages) {
            page = totalPages;
        }
        int start = (page - 1) * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, prices.size());

        plugin.getMessageManager().send(sender, "price-list-header",
                "type", shopTypeName(type),
                "page", String.valueOf(page),
                "pages", String.valueOf(totalPages),
                "count", String.valueOf(prices.size()));

        for (int i = start; i < end; i++) {
            ShopPrice price = prices.get(i);
            plugin.getMessageManager().send(sender, "price-list-entry",
                    "item", price.getItemType(),
                    "price", plugin.getEconomy().format(price.getUnitPrice()),
                    "limit", limitText(price),
                    "permission", price.getPermission() == null ? "-" : price.getPermission());
        }
    }

    /**
     * 从 prices.yml 重新导入价格表。
     */
    private void handleImport(CommandSender sender) {
        int imported = plugin.getPriceManager().importFromYaml(true);
        if (imported <= 0) {
            plugin.getMessageManager().send(sender, "price-import-empty");
            return;
        }
        plugin.getMessageManager().send(sender, "price-import-success",
                "count", String.valueOf(imported));
    }

    // ==================== 工具方法 ====================

    /**
     * 取玩家主手物品的材质。
     */
    private Material heldMaterial(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType().isAir()) {
            return null;
        }
        return item.getType();
    }

    /**
     * 限购的可读描述。
     */
    private String limitText(ShopPrice price) {
        if (!price.hasLimit()) {
            return plugin.getMessageManager().rawText("price-limit-unlimited");
        }
        String period = TimeUtil.formatDuration(plugin.getPriceManager().effectivePeriod(price));
        return plugin.getMessageManager().rawText("price-limit-value",
                "limit", String.valueOf(price.getLimitAmount()),
                "period", period);
    }

    /**
     * 商店方向的可读名称。
     */
    private String shopTypeName(ShopType type) {
        return plugin.getMessageManager().featureName(type == ShopType.BUY ? "system-buy" : "system-sell");
    }

    /**
     * Tab 补全用的候选值。
     */
    public List<String> suggest(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return List.of("gui", "set", "limit", "remove", "permission", "info", "list", "import");
        }
        String sub = args[0].toLowerCase();
        if (args.length == 2) {
            return switch (sub) {
                case "set", "add", "limit", "remove", "delete", "permission", "perm" ->
                        List.of("buy", "sell");
                case "list" -> List.of("buy", "sell");
                default -> List.of();
            };
        }
        if (args.length == 3 && (sub.equals("list"))) {
            return List.of("1", "2", "3");
        }
        return List.of();
    }
}
