package net.sakurain.mc.easyeconomy;

import net.sakurain.mc.easyeconomy.command.BalanceCommand;
import net.sakurain.mc.easyeconomy.command.BalanceTopCommand;
import net.sakurain.mc.easyeconomy.command.CommandManager;
import net.sakurain.mc.easyeconomy.command.EconomyTabCompleter;
import net.sakurain.mc.easyeconomy.command.PayCommand;
import net.sakurain.mc.easyeconomy.command.ShopCommand;
import net.sakurain.mc.easyeconomy.command.TradeCommand;
import net.sakurain.mc.easyeconomy.config.ConfigManager;
import net.sakurain.mc.easyeconomy.config.MessageManager;
import net.sakurain.mc.easyeconomy.currency.BalanceManager;
import net.sakurain.mc.easyeconomy.currency.Currency;
import net.sakurain.mc.easyeconomy.database.DatabaseManager;
import net.sakurain.mc.easyeconomy.economy.EconomyService;
import net.sakurain.mc.easyeconomy.economy.InternalEconomyProvider;
import net.sakurain.mc.easyeconomy.feature.FeatureService;
import net.sakurain.mc.easyeconomy.gui.GUIManager;
import net.sakurain.mc.easyeconomy.listener.ChatInputListener;
import net.sakurain.mc.easyeconomy.listener.InventoryClickListener;
import net.sakurain.mc.easyeconomy.listener.InventoryCloseListener;
import net.sakurain.mc.easyeconomy.listener.InventoryDragListener;
import net.sakurain.mc.easyeconomy.listener.PlayerJoinListener;
import net.sakurain.mc.easyeconomy.shop.PriceManager;
import net.sakurain.mc.easyeconomy.task.ExpiredListingTask;
import net.sakurain.mc.easyeconomy.trade.TradeManager;
import net.sakurain.mc.easyeconomy.transaction.TransactionManager;
import net.sakurain.mc.easyeconomy.util.ChatPromptManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.concurrent.TimeUnit;

public class EasyEconomy extends JavaPlugin {

    private static EasyEconomy instance;

    private ConfigManager configManager;
    private MessageManager messageManager;
    private FeatureService featureService;
    private DatabaseManager databaseManager;
    private BalanceManager balanceManager;
    private EconomyService economy;
    private TransactionManager transactionManager;
    private GUIManager guiManager;
    private PriceManager priceManager;
    private TradeManager tradeManager;
    private ChatPromptManager chatPromptManager;

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();
        saveResourceIfMissing("prices.yml");
        saveResourceIfMissing("gui.yml");

        // 1. 配置与语言
        this.configManager = new ConfigManager(this);
        this.configManager.loadAll();
        this.messageManager = new MessageManager(this.configManager);
        net.sakurain.mc.easyeconomy.feature.Feature.bind(this.messageManager);
        this.featureService = new FeatureService(this);

        // 2. 数据库
        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.initialize();

        // 3. 经济来源（内置 / Vault）
        Currency currency = Currency.fromConfig(configManager.getConfig());
        this.balanceManager = new BalanceManager(this, currency, databaseManager.getBalanceDAO());
        this.economy = new EconomyService(this, new InternalEconomyProvider(balanceManager));
        this.economy.initialize();
        if (economy.isInternal()) {
            balanceManager.start();
        }

        // 4. 价格、交易、结算
        this.priceManager = new PriceManager(this);
        this.tradeManager = new TradeManager(this);
        this.transactionManager = new TransactionManager(this);

        // 5. GUI
        this.guiManager = new GUIManager(this);
        this.chatPromptManager = new ChatPromptManager(this);

        // 6. 指令
        getCommand("shop").setExecutor(new ShopCommand(this));
        getCommand("shop").setTabCompleter(new CommandManager(this));
        getCommand("balance").setExecutor(new BalanceCommand(this));
        getCommand("balance").setTabCompleter(new EconomyTabCompleter(this));
        getCommand("pay").setExecutor(new PayCommand(this));
        getCommand("pay").setTabCompleter(new EconomyTabCompleter(this));
        getCommand("trade").setExecutor(new TradeCommand(this));
        getCommand("balancetop").setExecutor(new BalanceTopCommand(this));

        // 7. 事件
        Bukkit.getPluginManager().registerEvents(new InventoryClickListener(this), this);
        Bukkit.getPluginManager().registerEvents(new InventoryDragListener(), this);
        Bukkit.getPluginManager().registerEvents(new InventoryCloseListener(this), this);
        Bukkit.getPluginManager().registerEvents(new PlayerJoinListener(this), this);
        Bukkit.getPluginManager().registerEvents(new ChatInputListener(this), this);

        // 8. 过期挂单巡检（异步，不占用主线程）
        int expiryMinutes = Math.max(1, configManager.getInt("trade.market.expiry-check-minutes", 60));
        getServer().getAsyncScheduler().runAtFixedRate(this,
                task -> new ExpiredListingTask(this).run(), 1L, expiryMinutes, TimeUnit.MINUTES);

        // 9. 交易请求过期清理（需要给玩家发提示，必须跑在主线程）
        getServer().getGlobalRegionScheduler().runAtFixedRate(this,
                task -> tradeManager.cleanupExpiredRequests(), 20L * 30, 20L * 30);

        // 10. 清理过期的商店成交流水（限购统计用），异步执行
        getServer().getAsyncScheduler().runAtFixedRate(this,
                task -> priceManager.purgeOldLogs(), 20L * 60, 20L * 60 * 6, TimeUnit.SECONDS);

        getLogger().info("EasyEconomy v" + getDescription().getVersion() + " enabled. provider="
                + economy.provider().name() + ", language=" + messageManager.getLanguageCode());
        warnAboutDecimalPlaces();
    }

    /**
     * 单价可能是小数（例如圆石 0.02 币），余额显示的小数位太少会全部显示成 0，
     * 这里给管理员一个明确的提醒。
     */
    private void warnAboutDecimalPlaces() {
        int decimals = configManager.getInt("currency.decimal-places", 0);
        if (decimals >= 2) {
            return;
        }
        boolean hasFraction = false;
        for (var price : priceManager.getPrices(net.sakurain.mc.easyeconomy.model.ShopType.BUY)) {
            if (price.getUnitPrice() < 1) {
                hasFraction = true;
                break;
            }
        }
        if (hasFraction) {
            getLogger().warning("系统商店存在小于 1 的单价，建议把 config.yml 的 currency.decimal-places "
                    + "改为 2 或更大，否则单价会显示成 0。");
        }
    }

    @Override
    public void onDisable() {
        // 取消调度器任务（Paper 调度器：GlobalRegion + Async）
        getServer().getGlobalRegionScheduler().cancelTasks(this);
        getServer().getAsyncScheduler().cancelTasks(this);

        // 最终落库：同步写入，不依赖调度器
        if (economy != null) {
            economy.shutdown();
        }

        if (databaseManager != null) {
            databaseManager.close();
        }
        getLogger().info("EasyEconomy disabled.");
    }

    public void reload() {
        configManager.reloadAll();
        priceManager.reload();

        // 重新读取货币定义与语言
        Currency currency = Currency.fromConfig(configManager.getConfig());
        balanceManager.updateCurrency(currency);

        // 重新选择经济来源（可能在 内置 / Vault 之间切换）
        try {
            economy.initialize();
        } catch (IllegalStateException e) {
            // 强制 VAULT 但 Vault 不可用：保持原有经济来源不变，避免余额来源被切换
            getLogger().severe("重载失败：" + e.getMessage());
            getLogger().severe("经济来源保持为 " + economy.provider().name() + "。");
            return;
        }

        if (economy.isInternal()) {
            if (!balanceManager.isRunning()) {
                balanceManager.start();
            }
        } else if (balanceManager.isRunning()) {
            balanceManager.shutdown();
        }
    }

    private void saveResourceIfMissing(String resourcePath) {
        File file = new File(getDataFolder(), resourcePath);
        if (!file.exists()) {
            saveResource(resourcePath, false);
        }
    }

    public static EasyEconomy getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public FeatureService getFeatures() {
        return featureService;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public BalanceManager getBalanceManager() {
        return balanceManager;
    }

    public EconomyService getEconomy() {
        return economy;
    }

    public TransactionManager getTransactionManager() {
        return transactionManager;
    }

    public GUIManager getGuiManager() {
        return guiManager;
    }

    public PriceManager getPriceManager() {
        return priceManager;
    }

    public TradeManager getTradeManager() {
        return tradeManager;
    }

    public ChatPromptManager getChatPromptManager() {
        return chatPromptManager;
    }
}
