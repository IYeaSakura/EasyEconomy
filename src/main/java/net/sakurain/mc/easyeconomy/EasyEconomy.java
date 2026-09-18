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
import net.sakurain.mc.easyeconomy.gui.GUIManager;
import net.sakurain.mc.easyeconomy.listener.InventoryClickListener;
import net.sakurain.mc.easyeconomy.listener.InventoryDragListener;
import net.sakurain.mc.easyeconomy.listener.PlayerJoinListener;
import net.sakurain.mc.easyeconomy.shop.PriceManager;
import net.sakurain.mc.easyeconomy.task.ExpiredListingTask;
import net.sakurain.mc.easyeconomy.trade.TradeManager;
import net.sakurain.mc.easyeconomy.transaction.TransactionManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public class EasyEconomy extends JavaPlugin {

    private static EasyEconomy instance;

    private ConfigManager configManager;
    private MessageManager messageManager;
    private DatabaseManager databaseManager;
    private BalanceManager balanceManager;
    private TransactionManager transactionManager;
    private GUIManager guiManager;
    private PriceManager priceManager;
    private TradeManager tradeManager;

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();
        saveResourceIfMissing("prices.yml");
        saveResourceIfMissing("messages.yml");
        saveResourceIfMissing("gui.yml");

        // 1. Config
        this.configManager = new ConfigManager(this);
        this.configManager.loadAll();
        this.messageManager = new MessageManager(this.configManager);

        // 2. Database
        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.initialize();

        // 3. Currency & Balance
        Currency currency = Currency.fromConfig(configManager.getConfig());
        this.balanceManager = new BalanceManager(this, currency, databaseManager.getBalanceDAO());
        this.balanceManager.start();

        // 4. Price Manager
        this.priceManager = new PriceManager(this);

        // 5. Trade Manager
        this.tradeManager = new TradeManager(this);

        // 6. Transaction
        this.transactionManager = new TransactionManager(this);

        // 7. GUI
        this.guiManager = new GUIManager(this);

        // 8. Commands
        getCommand("shop").setExecutor(new ShopCommand(this));
        getCommand("shop").setTabCompleter(new CommandManager(this));
        getCommand("balance").setExecutor(new BalanceCommand(this));
        getCommand("balance").setTabCompleter(new EconomyTabCompleter(this));
        getCommand("pay").setExecutor(new PayCommand(this));
        getCommand("pay").setTabCompleter(new EconomyTabCompleter(this));
        getCommand("trade").setExecutor(new TradeCommand(this));
        getCommand("balancetop").setExecutor(new BalanceTopCommand(this));

        // 8. Events
        Bukkit.getPluginManager().registerEvents(new InventoryClickListener(this), this);
        Bukkit.getPluginManager().registerEvents(new InventoryDragListener(), this);
        Bukkit.getPluginManager().registerEvents(new PlayerJoinListener(this), this);

        // 9. Tasks（使用 Paper 异步调度器：Paper/Purpur 上安全，且为 Folia 兼容的前向选择）
        getServer().getAsyncScheduler().runAtFixedRate(this,
                task -> new ExpiredListingTask(this).run(), 1L, 1L, java.util.concurrent.TimeUnit.HOURS);

        getLogger().info("EasyEconomy v2.0 enabled successfully. Currency: " + currency.getDisplayName());
    }

    @Override
    public void onDisable() {
        // 取消所有调度器任务（Paper 调度器：GlobalRegion + Async）
        getServer().getGlobalRegionScheduler().cancelTasks(this);
        getServer().getAsyncScheduler().cancelTasks(this);

        // Flush remaining balances
        if (balanceManager != null) {
            balanceManager.shutdown();
        }

        if (databaseManager != null) {
            databaseManager.close();
        }
        getLogger().info("EasyEconomy disabled.");
    }

    public void reload() {
        configManager.reloadAll();
        priceManager.reload();
        // Recreate currency from reloaded config
        Currency currency = Currency.fromConfig(configManager.getConfig());
        // Note: BalanceManager keeps running with old currency reference
        // For full currency change, restart is recommended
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

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public BalanceManager getBalanceManager() {
        return balanceManager;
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
}
