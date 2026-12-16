package net.sakurain.mc.easyeconomy.trade;

import net.kyori.adventure.text.Component;
import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.gui.GuiHandler;
import net.sakurain.mc.easyeconomy.util.InventoryUtil;
import net.sakurain.mc.easyeconomy.util.StringUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 玩家交易界面。
 *
 * <p>6 行 9 列的箱子式布局，左右镜像对称，中间一条竖排倒计时把两侧隔开：</p>
 * <pre>
 *        列 0        列 1-3            列 4          列 5-7         列 8
 *   行 1  [己方头颅]  [灰] [灰] [灰]   [倒计时]   [灰] [灰] [灰]  [对方头颅]
 *   行 2  [己方准备]  [己方物品 1-3]   [倒计时]   [对方物品 1-3]  [对方准备]
 *   行 3  [灰]        [己方物品 4-6]   [倒计时]   [对方物品 4-6]  [灰]
 *   行 4  [灰]        [己方物品 7-9]   [倒计时]   [对方物品 7-9]  [灰]
 *   行 5  [灰] [灰]   [己方报价] [灰]  [倒计时]   [灰] [对方报价] [灰] [灰]
 *   行 6  [灰] [金粒] [金锭] [金块] [灰] [灰] [灰] [灰] [取消交易]
 * </pre>
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li><b>中间竖排倒计时</b>：第 5 列从上到下 5 格，等待时整体为粉色，开始后自上而下逐个变绿，
 *       正中一格显示剩余秒数。它同时是左右两侧的分界线，不需要额外的分隔条；</li>
 *   <li><b>准备状态即按钮</b>：己方头颅正下方那格就是准备开关，未准备为红色、已准备为绿色，
 *       点击切换。不再单独占用一个按钮格，操作路径更短；</li>
 *   <li><b>双方各 9 格物品区</b>（3 行 × 3 列），右侧为只读展示；</li>
 *   <li><b>绿宝石 = 报价</b>：悬停显示余额、已放入金额与交易后余额；</li>
 *   <li><b>右下角屏障 = 取消交易</b>：与「关闭界面」等价，物品原样归还。</li>
 * </ul>
 *
 * <p>货币分三档，用不同材质表示金额量级：金粒 = 1 币，金锭 = 1000 币，金块 = 100000 币。
 * 左键加一档、右键减一档、Shift 点击为 10 倍。报价不允许超过自己的余额。</p>
 *
 * <p>关闭界面或取消交易时，界面里的物品会原样归还本人，不会凭空消失或被复制。</p>
 */
public class TradeGUI implements GuiHandler {

    private final EasyEconomy plugin;
    private final Player player;
    private final TradeManager.TradeSession session;
    private final Inventory inventory;
    private final boolean isPlayer1;
    /** 是否为交易发起方：发起方是「准备完成」，被交易方是「接收交易」 */
    private final boolean isRequester;
    /** 自助交易：同一个玩家扮演双方，左右两侧都可编辑 */
    private final boolean selfTrade;

    // ==================== 槽位定义 ====================

    /** 自己的物品区（3 行 × 3 列 = 9 格） */
    private static final int[] MY_SLOTS = {
            10, 11, 12,
            19, 20, 21,
            28, 29, 30
    };
    /** 对方的物品区（3 行 × 3 列 = 9 格），普通交易为只读展示 */
    private static final int[] THEIR_SLOTS = {
            14, 15, 16,
            23, 24, 25,
            32, 33, 34
    };

    /** 顶部信息卡：自己 / 对方 */
    private static final int MY_CARD_SLOT = 0;
    private static final int THEIR_CARD_SLOT = 8;

    /**
     * 准备状态玻璃板：紧贴双方头颅卡正下方（第 2 行第一格与最后一格）。
     * 红色 = 未准备，绿色 = 已准备。己方那格同时是切换按钮。
     */
    private static final int MY_READY_SLOT = 9;
    private static final int THEIR_READY_SLOT = 17;

    /** 倒计时玻璃板：中间一列，自上而下 5 格 */
    private static final int[] COUNTDOWN_SLOTS = {4, 13, 22, 31, 40};
    /** 倒计时读数显示在正中间那一格 */
    private static final int COUNTDOWN_CENTER = 22;

    /** 「你的报价」汇总位（绿宝石） */
    private static final int MY_OFFER_SLOT = 38;
    /** 「对方报价」汇总位（绿宝石） */
    private static final int THEIR_OFFER_SLOT = 42;

    /** 自己的三档货币（底部左侧） */
    private static final int MY_NUGGET_SLOT = 46;
    private static final int MY_INGOT_SLOT = 47;
    private static final int MY_BLOCK_SLOT = 48;

    /** 「取消交易」按钮（右下角屏障） */
    private static final int CANCEL_SLOT = 53;

    // ==================== 材质 ====================

    /** 倒计时未点亮时的颜色（粉色，与中间分隔列合为一体） */
    private static final Material COUNTDOWN_IDLE = Material.PINK_STAINED_GLASS_PANE;
    /** 倒计时点亮后的颜色（逐个变绿） */
    private static final Material COUNTDOWN_LIT = Material.LIME_STAINED_GLASS_PANE;
    /** 界面底色 */
    private static final Material EDGE = Material.GRAY_STAINED_GLASS_PANE;

    /** 已打开的界面，用于双方内容实时同步 */
    private static final Map<UUID, TradeGUI> OPEN = new ConcurrentHashMap<>();

    /**
     * 货币档位：一个图标代表一档金额。
     *
     * <p>图标沿用金粒 / 金锭 / 金块三档材质，标题里直接标出该档金额与货币名
     * （如「金粒 · 1 金币」），让玩家一眼看出这不是一件可以拿去交易的真实金锭。</p>
     */
    private static final class CoinTier {
        final int slot;
        final Material material;
        final double value;
        final String nameKey;
        final String fallbackName;
        /** 语言文件缺键时的兜底标签（中文默认） */
        final String fallbackLabel;

        CoinTier(int slot, Material material, double value, String nameKey, String fallbackLabel) {
            this.slot = slot;
            this.material = material;
            this.value = value;
            this.nameKey = nameKey;
            this.fallbackLabel = fallbackLabel;
            this.fallbackName = "<yellow>" + fallbackLabel + " <gray>· <white>" + plainAmount(value) + " <gray>金币";
        }
    }

    /** 己方的三档货币：左侧依次为小额、中额、大额 */
    private static final List<CoinTier> MY_TIERS = List.of(
            new CoinTier(MY_NUGGET_SLOT, Material.GOLD_NUGGET, 1D,
                    "gui.trade-menu.coin-nugget", "小额"),
            new CoinTier(MY_INGOT_SLOT, Material.GOLD_INGOT, 1000D,
                    "gui.trade-menu.coin-ingot", "中额"),
            new CoinTier(MY_BLOCK_SLOT, Material.GOLD_BLOCK, 100000D,
                    "gui.trade-menu.coin-block", "大额")
    );

    public TradeGUI(Player player, TradeManager.TradeSession session) {
        this.plugin = EasyEconomy.getInstance();
        this.player = player;
        this.session = session;
        this.isPlayer1 = session.player1.equals(player.getUniqueId());
        this.isRequester = session.player1.equals(player.getUniqueId());
        this.selfTrade = session.isSelfTrade();

        this.inventory = Bukkit.createInventory(this, 54, StringUtil.toComponent(
                selfTrade
                        ? text("gui.trade-menu.title-self", "<yellow>自助交易 / Self Trade")
                        : text("gui.trade-menu.title", "<yellow>玩家交易 / Trade")));

        setupInventory();
    }

    /**
     * 刷新指定会话的所有已打开界面（倒计时与准备状态变化时调用）。
     */
    public static void refreshSession(TradeManager.TradeSession session) {
        for (TradeGUI gui : OPEN.values()) {
            if (gui.session == session) {
                gui.refreshView();
            }
        }
    }

    /**
     * 关闭指定会话的所有界面（成交或中止时调用）。
     */
    public static void closeSession(TradeManager.TradeSession session) {
        for (TradeGUI gui : new ArrayList<>(OPEN.values())) {
            if (gui.session == session && gui.player != null && gui.player.isOnline()) {
                gui.player.closeInventory();
            }
        }
    }

    /**
     * 取语言文件中的界面文案。
     */
    private String text(String path, String fallback, String... placeholders) {
        String value = plugin.getMessageManager().guiRaw(path, placeholders);
        return value == null ? fallback : value;
    }

    /**
     * 金额格式化（带货币符号）。
     */
    private String money(double amount) {
        return plugin.getEconomy().format(amount);
    }

    /**
     * 档位金额的朴素写法：整数直接显示，不带小数位与货币符号。
     *
     * <p>用于档位标题（如「小额 · 1」「中额 · 1000」），比「⛁1,000.00」更直观。</p>
     */
    private static String plainAmount(double amount) {
        if (amount == Math.floor(amount) && !Double.isInfinite(amount)) {
            return String.valueOf((long) amount);
        }
        return String.valueOf(amount);
    }

    /**
     * 我这一侧放入的货币。
     */
    private double myOffer() {
        return isPlayer1 ? session.player1Coins : session.player2Coins;
    }

    /**
     * 对方放入的货币。
     */
    private double theirOffer() {
        return isPlayer1 ? session.player2Coins : session.player1Coins;
    }

    private void setMyOffer(double amount) {
        if (isPlayer1) {
            session.player1Coins = amount;
        } else {
            session.player2Coins = amount;
        }
    }

    /**
     * 对方玩家的 UUID（自助交易时就是自己）。
     */
    private UUID otherUuid() {
        return session.getOtherPlayer(player.getUniqueId());
    }

    /**
     * 对方玩家的名字。
     */
    private String otherName() {
        Player other = Bukkit.getPlayer(otherUuid());
        if (other != null) {
            return other.getName();
        }
        String name = plugin.getEconomy().playerName(otherUuid());
        return name == null ? "?" : name;
    }

    /**
     * 自己已经占用的金额（自助交易时两侧都出自同一个钱包）。
     */
    private double reservedAmount() {
        double total = myOffer();
        if (selfTrade) {
            total += theirOffer();
        }
        return total;
    }

    /**
     * 初始化界面：铺好底色，功能格由 {@link #refreshView()} 填充，物品区留空。
     */
    private void setupInventory() {
        String fillerName = text("gui.trade-menu.border", " ");
        for (int i = 0; i < 54; i++) {
            inventory.setItem(i, createItem(EDGE, fillerName, null));
        }
        for (int slot : MY_SLOTS) {
            inventory.setItem(slot, null);
        }
        for (int slot : THEIR_SLOTS) {
            inventory.setItem(slot, null);
        }

        refreshView();
    }

    /**
     * 刷新整个界面：双方物品、货币、准备按钮、倒计时、信息卡。
     */
    private void refreshView() {
        fillOtherItems();
        updateCards();
        updateCoinDisplay();
        updateReadyPanes();
        updateCountdownDisplay();
    }

    private void fillOtherItems() {
        if (selfTrade) {
            // 自助交易时右侧是玩家自己编辑的槽位，不能用会话内容覆盖，
            // 否则玩家刚放下的物品会被下一次刷新抹掉
            return;
        }
        for (int slot : THEIR_SLOTS) {
            inventory.setItem(slot, null);
        }
        List<ItemStack> theirItems = isPlayer1 ? session.player2Items : session.player1Items;
        int index = 0;
        for (ItemStack item : theirItems) {
            if (index >= THEIR_SLOTS.length) {
                break;
            }
            inventory.setItem(THEIR_SLOTS[index++], item.clone());
        }
    }

    /**
     * 顶部两张信息卡：头像 + 名字 + 余额 + 出价 + 准备状态。
     *
     * <p>关键信息直接摆在卡面上，不用悬停也能一眼看到双方状态。</p>
     */
    private void updateCards() {
        boolean myReady = isPlayer1 ? session.player1Ready : session.player2Ready;
        boolean theirReady = isPlayer1 ? session.player2Ready : session.player1Ready;

        String yes = text("gui.trade-menu.ready-yes", "<green>已准备");
        String no = text("gui.trade-menu.ready-no", "<gray>未准备");

        inventory.setItem(MY_CARD_SLOT, createHeadItem(player.getUniqueId(),
                text("gui.trade-menu.card-mine", "<green>%player%",
                        "player", player.getName()),
                cardLore(plugin.getEconomy().getBalance(player.getUniqueId()), myOffer(), myReady ? yes : no)));

        inventory.setItem(THEIR_CARD_SLOT, createHeadItem(otherUuid(),
                text("gui.trade-menu.card-theirs", "<red>%player%",
                        "player", otherName()),
                cardLore(plugin.getEconomy().getBalance(otherUuid()), theirOffer(), theirReady ? yes : no)));
    }

    /**
     * 信息卡的说明行：余额 / 出价 / 准备状态。
     */
    private List<String> cardLore(double balance, double offer, String status) {
        List<String> lore = new ArrayList<>();
        lore.add(text("gui.trade-menu.card-balance", "<gray>余额: <white>%amount%",
                "amount", money(balance)));
        lore.add(text("gui.trade-menu.card-offer", "<gray>出价: <white>%amount%",
                "amount", money(offer)));
        lore.add(text("gui.trade-menu.card-status", "<gray>状态: <white>%status%",
                "status", status));
        return lore;
    }

    /**
     * 刷新货币相关槽位：两侧报价汇总与自己的三档货币。
     */
    private void updateCoinDisplay() {
        double balance = plugin.getEconomy().getBalance(player.getUniqueId());
        double myCoins = myOffer();
        double theirCoins = theirOffer();

        inventory.setItem(MY_OFFER_SLOT, createMyOfferItem(myCoins, balance));
        inventory.setItem(THEIR_OFFER_SLOT, createTheirOfferItem(theirCoins));

        for (CoinTier tier : MY_TIERS) {
            inventory.setItem(tier.slot, createEditableCoinItem(tier, myCoins, balance));
        }
    }

    /**
     * 「你的报价」显示位：悬停显示当前余额、已放入金额与交易后余额。
     */
    private ItemStack createMyOfferItem(double offer, double balance) {
        double after = Math.max(0, balance - reservedAmount());

        List<String> lore = new ArrayList<>();
        lore.add(text("gui.trade-menu.your-balance", "<gold>当前余额: <white>%amount%",
                "amount", money(balance)));
        lore.add(text("gui.trade-menu.your-offer", "<gold>已放入货币: <white>%amount%",
                "amount", money(offer)));
        lore.add(text("gui.trade-menu.after-balance", "<green>交易后余额: <white>%amount%",
                "amount", money(after)));
        lore.add(text("gui.trade-menu.after-balance-note", "<gray>（只计算自己付出的部分）"));

        String name = offer > 0
                ? text("gui.trade-menu.offer-own", "<green>你的报价 <gray>· <white>%amount%",
                        "amount", money(offer))
                : text("gui.trade-menu.offer-own-empty", "<gray>你还没有出价");
        return createItem(Material.EMERALD, name, lore);
    }

    /**
     * 「对方报价」显示位：悬停显示对方余额与出价。
     */
    private ItemStack createTheirOfferItem(double theirCoins) {
        if (theirCoins <= 0) {
            return createItem(Material.EMERALD,
                    text("gui.trade-menu.offer-their-empty", "<gray>对方未出价"),
                    List.of(text("gui.trade-menu.offer-empty-note", "<gray>对方没有放入货币")));
        }

        double otherBalance = plugin.getEconomy().getBalance(otherUuid());

        List<String> lore = new ArrayList<>();
        lore.add(text("gui.trade-menu.their-coin-note", "<gray>%player% 使用了货币交易",
                "player", otherName()));
        lore.add("");
        lore.add(text("gui.trade-menu.their-balance", "<gold>对方余额: <white>%amount%",
                "amount", money(otherBalance)));
        lore.add(text("gui.trade-menu.their-offer", "<gold>对方出价: <white>%amount%",
                "amount", money(theirCoins)));

        return createItem(Material.EMERALD,
                text("gui.trade-menu.offer-their", "<green>对方报价 <gray>· <white>%amount%",
                        "amount", money(theirCoins)),
                lore);
    }

    /**
     * 底部的可编辑货币图标。
     *
     * <p>三档图标的悬停信息保持极短：金额已经在标题里（如「金粒 · 1 金币」），
     * 所以正文只留三行——已放入、余额与交易后的变化、以及这一格的点击方式。
     * 更长的规则（报价上限等）统一写在「准备」按钮上，避免同一段话在三个格子里各重复一遍。</p>
     */
    private ItemStack createEditableCoinItem(CoinTier tier, double offer, double balance) {
        double after = Math.max(0, balance - reservedAmount());
        String currency = plugin.getEconomy().currencyName();
        String amountText = plainAmount(tier.value);

        List<String> lore = new ArrayList<>();
        lore.add(text("gui.trade-menu.coin-offer", "<gray>已放入 <white>%amount%",
                "amount", money(offer)));
        lore.add(text("gui.trade-menu.coin-balance", "<gray>余额 <white>%balance% <dark_gray>→ <white>%after%",
                "balance", money(balance), "after", money(after)));
        lore.add(text("gui.trade-menu.coin-click",
                "<gray>左键 <white>+1<gray> · 右键 <white>-1<gray> · Shift <white>×10"));

        return createItem(tier.material,
                text(tier.nameKey, tier.fallbackName, "value", amountText, "currency", currency),
                lore);
    }

    /**
     * 双方准备状态玻璃板：紧贴头颅卡正下方。
     *
     * <p>己方那格是<b>开关</b>：未准备为红色、已准备为绿色，点击切换。
     * 对方那格只读，仅用来显示对方是否就绪。</p>
     */
    private void updateReadyPanes() {
        boolean myReady = isPlayer1 ? session.player1Ready : session.player2Ready;
        boolean theirReady = isPlayer1 ? session.player2Ready : session.player1Ready;

        String name;
        List<String> lore;
        if (isRequester) {
            name = myReady
                    ? text("gui.trade-menu.ready-done", "<green>已准备完成")
                    : text("gui.trade-menu.ready", "<yellow>点击准备完成");
            lore = plugin.getMessageManager().guiRawList("gui.trade-menu.ready-lore");
        } else {
            name = myReady
                    ? text("gui.trade-menu.accepted", "<green>已接收交易")
                    : text("gui.trade-menu.accept-trade", "<yellow>点击接收交易");
            lore = plugin.getMessageManager().guiRawList("gui.trade-menu.accept-lore");
        }
        // 已准备时补一行「再点一次取消」，否则玩家不知道这格是开关
        if (myReady) {
            lore = new ArrayList<>(lore);
            lore.add(text("gui.trade-menu.ready-toggle-off", "<gray>再点一次可取消准备"));
        }

        inventory.setItem(MY_READY_SLOT, createItem(
                myReady ? Material.GREEN_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                name, lore));

        inventory.setItem(THEIR_READY_SLOT, createItem(
                theirReady ? Material.GREEN_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
                text(theirReady ? "gui.trade-menu.ready-status-theirs-yes" : "gui.trade-menu.ready-status-theirs-no",
                        "<green>对方已准备", "<red>对方未准备",
                        "player", otherName()),
                null));
    }

    /**
     * 倒计时玻璃板：中间一列 5 格，等待阶段整体为粉色并在正中显示双方准备状态，
     * 倒计时阶段自上而下逐个变绿，中间一格显示剩余秒数。
     */
    private void updateCountdownDisplay() {
        boolean myReady = isPlayer1 ? session.player1Ready : session.player2Ready;
        boolean theirReady = isPlayer1 ? session.player2Ready : session.player1Ready;

        String yes = text("gui.trade-menu.ready-yes", "<green>已准备");
        String no = text("gui.trade-menu.ready-no", "<gray>未准备");

        int remaining = Math.max(0, session.countdownRemaining);
        int lit = session.countdownActive
                ? Math.min(COUNTDOWN_SLOTS.length, COUNTDOWN_SLOTS.length - remaining + 1)
                : 0;

        for (int i = 0; i < COUNTDOWN_SLOTS.length; i++) {
            Material material = session.countdownActive && i < lit
                    ? COUNTDOWN_LIT
                    : COUNTDOWN_IDLE;

            // 只有正中间那格显示文字，其余保持纯色，整列看起来就是一条进度条
            if (COUNTDOWN_SLOTS[i] != COUNTDOWN_CENTER) {
                inventory.setItem(COUNTDOWN_SLOTS[i], createItem(material, text("gui.trade-menu.border", " "), null));
                continue;
            }

            String name;
            List<String> lore;
            if (session.countdownActive) {
                name = text("gui.trade-menu.countdown", "<yellow>交易将在 <white>%time% <yellow>秒后完成",
                        "time", String.valueOf(remaining));
                lore = plugin.getMessageManager().guiRawList("gui.trade-menu.countdown-lore",
                        "time", String.valueOf(remaining));
            } else {
                name = text("gui.trade-menu.waiting", "<gray>等待双方准备完成");
                lore = plugin.getMessageManager().guiRawList("gui.trade-menu.ready-status",
                        "me", myReady ? yes : no,
                        "other", theirReady ? yes : no);
            }

            inventory.setItem(COUNTDOWN_SLOTS[i], createItem(material, name, lore));
        }

        // 取消按钮：倒计时期间依然可用，随时能中止
        inventory.setItem(CANCEL_SLOT, createItem(Material.BARRIER,
                text("gui.trade-menu.cancel-trade", "<red>取消交易"),
                plugin.getMessageManager().guiRawList("gui.trade-menu.cancel-trade-lore")));
    }

    private ItemStack createItem(Material material, String name) {
        return createItem(material, name, null);
    }

    private ItemStack createItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(StringUtil.toComponent(name));
            if (lore != null && !lore.isEmpty()) {
                List<Component> components = new ArrayList<>(lore.size());
                for (String line : lore) {
                    components.add(StringUtil.toComponent(line));
                }
                meta.lore(components);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    /**
     * 顶部信息卡：玩家头颅 + 名字 + 状态说明。
     *
     * <p>头颅皮肤解析可能失败（离线、服务器未登录 Mojang 等），此时降级成普通头颅，
     * 不影响界面其余部分。</p>
     */
    private ItemStack createHeadItem(UUID owner, String name, List<String> lore) {
        ItemStack item = new ItemStack(Material.PLAYER_HEAD);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        try {
            if (meta instanceof SkullMeta skull) {
                OfflinePlayer offline = Bukkit.getOfflinePlayer(owner);
                skull.setOwningPlayer(offline);
            }
        } catch (Exception ignored) {
            // 皮肤解析失败时保留普通头颅，不影响使用
        }
        meta.displayName(StringUtil.toComponent(name));
        if (lore != null && !lore.isEmpty()) {
            List<Component> components = new ArrayList<>(lore.size());
            for (String line : lore) {
                components.add(StringUtil.toComponent(line));
            }
            meta.lore(components);
        }
        item.setItemMeta(meta);
        return item;
    }

    public void open() {
        if (!player.isOnline()) {
            return;
        }
        // 同一玩家若仍停留在旧交易界面，先关闭旧界面（触发其 onClose 归还物品并清理旧会话），
        // 避免新界面覆盖 OPEN 引用后旧界面失去同步或残留物品
        TradeGUI previous = OPEN.get(player.getUniqueId());
        if (previous != null && previous != this) {
            OPEN.remove(player.getUniqueId(), previous);
            if (player.getOpenInventory().getTopInventory().getHolder() == previous) {
                player.closeInventory();
            }
        }
        OPEN.put(player.getUniqueId(), this);
        player.openInventory(inventory);
    }

    /**
     * 玩家退出时移除其界面引用，避免静态 map 残留。
     */
    public static void forget(UUID uuid) {
        OPEN.remove(uuid);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    @Override
    public boolean allowsPlayerInventoryInteraction() {
        return true;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        int slot = event.getSlot();

        // 倒计时进行中：锁定所有可编辑内容，只保留「取消交易」
        // （准备开关此时也不再生效，避免玩家以为可以靠取消准备停下来）
        if (session.countdownActive && slot != CANCEL_SLOT) {
            event.setCancelled(true);
            return;
        }

        if (isMySlot(slot)) {
            // 允许整理自己的交易槽，1 tick 后同步会话内容
            event.setCancelled(false);
            plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, t -> onSlotChanged(), 1L);
            return;
        }

        if (selfTrade && isTheirSlot(slot)) {
            // 自助交易：右侧也是自己编辑的槽位
            event.setCancelled(false);
            plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, t -> onSlotChanged(), 1L);
            return;
        }

        for (CoinTier tier : MY_TIERS) {
            if (slot == tier.slot) {
                adjustCoins(event, tier);
                return;
            }
        }

        if (slot == MY_READY_SLOT) {
            // 准备状态那格就是开关：未准备则准备，已准备则取消
            handleToggleReady();
            return;
        }

        if (slot == CANCEL_SLOT) {
            handleCancelTrade();
            return;
        }

        event.setCancelled(true);
    }

    private boolean isMySlot(int slot) {
        for (int s : MY_SLOTS) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }

    private boolean isTheirSlot(int slot) {
        for (int s : THEIR_SLOTS) {
            if (s == slot) {
                return true;
            }
        }
        return false;
    }

    /**
     * 点击货币图标调整金额：左键加一档，右键减一档，Shift 点击为 10 倍。
     *
     * <p>报价不允许超过自己的余额：加到上限时自动截断并提示。</p>
     */
    private void adjustCoins(InventoryClickEvent event, CoinTier tier) {
        event.setCancelled(true);

        double step = tier.value * (event.getClick().isShiftClick() ? 10D : 1D);
        boolean increase = !event.getClick().isRightClick();

        double balance = plugin.getEconomy().getBalance(player.getUniqueId());
        double current = myOffer();

        // 报价上限就是自己的余额；自助交易两侧出自同一个钱包，
        // 一侧最多只能占用余额减去另一侧已经占用的部分
        double limit = selfTrade ? Math.max(0, balance - theirOffer()) : balance;

        double updated;
        boolean capped = false;
        if (increase) {
            double target = current + step;
            if (target > limit) {
                // 报价不能超过余额；余额已经低于当前报价时保持原值，
                // 不能因为点「加」反而把报价改小
                target = Math.max(current, limit);
                capped = true;
            }
            updated = target;
        } else {
            updated = Math.max(0, current - step);
        }

        setMyOffer(updated);

        if (capped) {
            plugin.getMessageManager().send(player, "trade-balance-limit", "amount", money(limit));
        }

        resetReadiness();

        refreshView();
        refreshPartner();
    }

    /**
     * 槽位内容变化后同步会话（物品移动发生在下一个 tick）。
     */
    private void onSlotChanged() {
        updateSessionItems();
        resetReadiness();
        refreshView();
        refreshPartner();
    }

    /**
     * 内容变化后，双方的准备状态都作废，需要重新准备。
     */
    private void resetReadiness() {
        session.player1Ready = false;
        session.player2Ready = false;
    }

    private void updateSessionItems() {
        var items = isPlayer1 ? session.player1Items : session.player2Items;
        items.clear();
        for (int slot : MY_SLOTS) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                items.add(item.clone());
            }
        }

        if (selfTrade) {
            // 自助交易：右侧同样是玩家自己放进去的物品
            session.player2Items.clear();
            for (int slot : THEIR_SLOTS) {
                ItemStack item = inventory.getItem(slot);
                if (item != null && !item.getType().isAir()) {
                    session.player2Items.add(item.clone());
                }
            }
        }
    }

    /**
     * 刷新对方的界面，让双方实时看到对方放入的物品。
     */
    private void refreshPartner() {
        if (selfTrade) {
            refreshView();
            return;
        }
        TradeGUI other = OPEN.get(session.getOtherPlayer(player.getUniqueId()));
        if (other != null && other.session == session) {
            other.refreshView();
        }
    }

    /**
     * 点击准备开关：未准备则准备，已准备则取消准备。
     */
    private void handleToggleReady() {
        boolean myReady = isPlayer1 ? session.player1Ready : session.player2Ready;
        if (myReady) {
            handleCancelReady();
        } else {
            handleReady();
        }
    }

    /**
     * 点击「准备完成」。
     */
    private void handleReady() {
        updateSessionItems();
        var result = plugin.getTradeManager().markReady(player);
        if (!result.success && result.messageKey != null) {
            plugin.getMessageManager().send(player, result.messageKey, result.placeholders);
            refreshView();
            refreshPartner();
        }
    }

    /**
     * 再次点击准备开关：撤销自己的准备状态（倒计时期间改为中止交易）。
     */
    private void handleCancelReady() {
        var result = plugin.getTradeManager().cancelReady(player);
        if (!result.success && result.messageKey != null) {
            plugin.getMessageManager().send(player, result.messageKey, result.placeholders);
        }
        refreshView();
        refreshPartner();
    }

    /**
     * 点击「取消交易」：立刻中止整笔交易，双方界面关闭、物品原样归还。
     */
    private void handleCancelTrade() {
        plugin.getTradeManager().abortTrade(player);
    }

    @Override
    public void onClose(InventoryCloseEvent event) {
        OPEN.remove(player.getUniqueId(), this);

        if (session.completed) {
            inventory.clear();
            return;
        }

        // 未完成：把自己放进去的物品原样归还
        returnMyItems();

        if (plugin.getTradeManager().getSession(player.getUniqueId()) == session) {
            plugin.getTradeManager().cancelTrade(player);
        }

        // 顺带关掉对方界面，避免对方停留在已失效的会话里
        Player other = Bukkit.getPlayer(session.getOtherPlayer(player.getUniqueId()));
        if (other != null && !other.equals(player)) {
            TradeGUI otherGui = OPEN.get(other.getUniqueId());
            if (otherGui != null && otherGui.session == session) {
                other.closeInventory();
            }
        }

        inventory.clear();
    }

    private void returnMyItems() {
        returnSlots(MY_SLOTS);
        if (selfTrade) {
            // 自助交易：右侧的物品同样是玩家放进去的，一并归还
            returnSlots(THEIR_SLOTS);
        }
    }

    private void returnSlots(int[] slots) {
        for (int slot : slots) {
            ItemStack item = inventory.getItem(slot);
            if (item != null && !item.getType().isAir()) {
                InventoryUtil.giveItems(player, item.clone());
                inventory.setItem(slot, null);
            }
        }
    }
}
