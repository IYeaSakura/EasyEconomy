package net.sakurain.mc.easyeconomy.database;

import net.sakurain.mc.easyeconomy.EasyEconomy;
import net.sakurain.mc.easyeconomy.database.dao.BalanceDAO;
import net.sakurain.mc.easyeconomy.database.dao.MailboxDAO;
import net.sakurain.mc.easyeconomy.database.dao.PlayerListingDAO;
import net.sakurain.mc.easyeconomy.database.dao.ShopPriceDAO;
import net.sakurain.mc.easyeconomy.database.dao.ShopTradeLogDAO;
import net.sakurain.mc.easyeconomy.database.dao.TradeRecordDAO;
import net.sakurain.mc.easyeconomy.database.impl.MySQLDatabase;
import net.sakurain.mc.easyeconomy.database.impl.SQLiteDatabase;

import java.sql.Connection;
import java.sql.SQLException;

public class DatabaseManager {

    private final EasyEconomy plugin;
    private DatabaseType type;
    private SQLiteDatabase sqlite;
    private MySQLDatabase mysql;

    private PlayerListingDAO playerListingDAO;
    private TradeRecordDAO tradeRecordDAO;
    private MailboxDAO mailboxDAO;
    private BalanceDAO balanceDAO;
    private ShopPriceDAO shopPriceDAO;
    private ShopTradeLogDAO shopTradeLogDAO;

    public DatabaseManager(EasyEconomy plugin) {
        this.plugin = plugin;
    }

    public void initialize() {
        String typeStr = plugin.getConfigManager().getString("database.type", "SQLITE").toUpperCase();
        try {
            this.type = DatabaseType.valueOf(typeStr);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Invalid database type '" + typeStr + "', defaulting to SQLITE.");
            this.type = DatabaseType.SQLITE;
        }

        switch (type) {
            case MYSQL -> {
                this.mysql = new MySQLDatabase(plugin);
                this.mysql.connect();
            }
            default -> {
                this.sqlite = new SQLiteDatabase(plugin);
                this.sqlite.connect();
            }
        }

        createTables();

        this.playerListingDAO = new PlayerListingDAO(this);
        this.tradeRecordDAO = new TradeRecordDAO(this);
        this.mailboxDAO = new MailboxDAO(this);
        this.balanceDAO = new BalanceDAO(this);
        this.shopPriceDAO = new ShopPriceDAO(this);
        this.shopTradeLogDAO = new ShopTradeLogDAO(this);
    }

    public Connection getConnection() throws SQLException {
        return switch (type) {
            case MYSQL -> mysql.getConnection();
            default -> sqlite.getConnection();
        };
    }

    public void close() {
        if (sqlite != null) {
            sqlite.disconnect();
        }
        if (mysql != null) {
            mysql.disconnect();
        }
    }

    public DatabaseType getType() {
        return type;
    }

    public PlayerListingDAO getPlayerListingDAO() {
        return playerListingDAO;
    }

    public TradeRecordDAO getTradeRecordDAO() {
        return tradeRecordDAO;
    }

    public MailboxDAO getMailboxDAO() {
        return mailboxDAO;
    }

    public BalanceDAO getBalanceDAO() {
        return balanceDAO;
    }

    /**
     * 系统商店价格表（单价与全服限购）。
     */
    public ShopPriceDAO getShopPriceDAO() {
        return shopPriceDAO;
    }

    /**
     * 系统商店成交流水（用于统计限购用量）。
     */
    public ShopTradeLogDAO getShopTradeLogDAO() {
        return shopTradeLogDAO;
    }

    private void createTables() {
        String listingsSql = """
                CREATE TABLE IF NOT EXISTS player_listings (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    seller VARCHAR(36) NOT NULL,
                    seller_name VARCHAR(16) NOT NULL,
                    item_type VARCHAR(64) NOT NULL,
                    item_amount INTEGER NOT NULL,
                    item_data TEXT,
                    price DOUBLE NOT NULL,
                    post_time TIMESTAMP NOT NULL,
                    status VARCHAR(16) DEFAULT 'ACTIVE'
                );
                """;

        String recordsSql = """
                CREATE TABLE IF NOT EXISTS trade_records (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    trade_type VARCHAR(16) NOT NULL,
                    buyer VARCHAR(36),
                    buyer_name VARCHAR(16),
                    seller VARCHAR(36),
                    seller_name VARCHAR(16),
                    item_type VARCHAR(64) NOT NULL,
                    item_amount INTEGER NOT NULL,
                    price DOUBLE NOT NULL,
                    trade_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
                """;

        String mailboxSql = """
                CREATE TABLE IF NOT EXISTS mailbox (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    player_uuid VARCHAR(36) NOT NULL,
                    entry_type VARCHAR(16) NOT NULL,
                    item_type VARCHAR(64),
                    item_amount INTEGER,
                    item_data TEXT,
                    currency_amount DOUBLE,
                    received BOOLEAN DEFAULT FALSE,
                    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
                """;

        String balancesSql = """
                CREATE TABLE IF NOT EXISTS player_balances (
                    player_uuid VARCHAR(36) PRIMARY KEY,
                    balance DOUBLE NOT NULL DEFAULT 0,
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
                """;

        // 系统商店价格表：单价 + 全服限购（周期内全服可交易数量上限，0 表示不限制）
        String shopPricesSql = """
                CREATE TABLE IF NOT EXISTS shop_prices (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    shop_type VARCHAR(8) NOT NULL,
                    item_type VARCHAR(64) NOT NULL,
                    unit_price DOUBLE NOT NULL DEFAULT 0,
                    limit_amount INTEGER NOT NULL DEFAULT 0,
                    limit_seconds INTEGER NOT NULL DEFAULT 0,
                    permission VARCHAR(64),
                    display_name VARCHAR(128),
                    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                    UNIQUE (shop_type, item_type)
                );
                """;

        // 系统商店成交流水：用于统计限购周期内全服已交易数量
        String shopLogsSql = """
                CREATE TABLE IF NOT EXISTS shop_trade_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    player_uuid VARCHAR(36) NOT NULL,
                    shop_type VARCHAR(8) NOT NULL,
                    item_type VARCHAR(64) NOT NULL,
                    amount INTEGER NOT NULL,
                    trade_time TIMESTAMP NOT NULL
                );
                """;

        if (type == DatabaseType.MYSQL) {
            listingsSql = listingsSql.replace("AUTOINCREMENT", "AUTO_INCREMENT");
            recordsSql = recordsSql.replace("AUTOINCREMENT", "AUTO_INCREMENT");
            mailboxSql = mailboxSql.replace("AUTOINCREMENT", "AUTO_INCREMENT");
            shopPricesSql = shopPricesSql.replace("AUTOINCREMENT", "AUTO_INCREMENT");
            shopLogsSql = shopLogsSql.replace("AUTOINCREMENT", "AUTO_INCREMENT");
            listingsSql = listingsSql.replace("BOOLEAN", "TINYINT(1)");
            mailboxSql = mailboxSql.replace("BOOLEAN", "TINYINT(1)");
        }

        try (Connection conn = getConnection();
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.execute(listingsSql);
            stmt.execute(recordsSql);
            stmt.execute(mailboxSql);
            stmt.execute(balancesSql);
            stmt.execute(shopPricesSql);
            stmt.execute(shopLogsSql);
            plugin.getLogger().info("Database tables created/verified.");
        } catch (SQLException e) {
            plugin.getLogger().severe("Failed to create database tables: " + e.getMessage());
            e.printStackTrace();
        }

        // 旧版本数据库升级：补充 item_data 列，保留完整物品数据
        addColumnIfMissing("player_listings", "item_data", "TEXT");
        addColumnIfMissing("mailbox", "item_data", "TEXT");
        // 外部经济插件模式下用余额快照做排行榜，需要记录玩家名
        addColumnIfMissing("player_balances", "name", "VARCHAR(16)");

        // 限购统计查询的索引（已存在时忽略）
        createIndexIfMissing("shop_trade_logs", "idx_shop_logs_lookup",
                "CREATE INDEX idx_shop_logs_lookup ON shop_trade_logs (shop_type, item_type, trade_time)");
        // 玩家市场/信箱/历史记录的高频查询索引
        createIndexIfMissing("player_listings", "idx_listings_status_post_time",
                "CREATE INDEX idx_listings_status_post_time ON player_listings (status, post_time)");
        createIndexIfMissing("player_listings", "idx_listings_seller",
                "CREATE INDEX idx_listings_seller ON player_listings (seller, status)");
        createIndexIfMissing("mailbox", "idx_mailbox_player_received",
                "CREATE INDEX idx_mailbox_player_received ON mailbox (player_uuid, received)");
        createIndexIfMissing("trade_records", "idx_records_buyer_time",
                "CREATE INDEX idx_records_buyer_time ON trade_records (buyer, trade_time)");
        createIndexIfMissing("trade_records", "idx_records_seller_time",
                "CREATE INDEX idx_records_seller_time ON trade_records (seller, trade_time)");
    }

    /**
     * 创建索引：已存在则跳过；其他失败（SQL 写错、权限不足等）输出警告而不是静默吞掉。
     */
    private void createIndexIfMissing(String table, String indexName, String sql) {
        try (Connection conn = getConnection();
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.execute(sql);
        } catch (SQLException e) {
            if (indexExists(table, indexName)) {
                return;
            }
            plugin.getLogger().warning("Failed to create index " + indexName + " on " + table
                    + ": " + e.getMessage());
        }
    }

    private boolean indexExists(String table, String indexName) {
        try (Connection conn = getConnection();
             java.sql.ResultSet rs = conn.getMetaData().getIndexInfo(
                     conn.getCatalog(), null, table, false, false)) {
            while (rs.next()) {
                String name = rs.getString("INDEX_NAME");
                if (name != null && name.equalsIgnoreCase(indexName)) {
                    return true;
                }
            }
        } catch (SQLException ignored) {
            // 元数据不可用时按“不存在”处理，让上层输出创建失败的警告
        }
        return false;
    }

    /**
     * 为旧表补充字段。列已存在时数据库会报错，这里直接忽略。
     */
    private void addColumnIfMissing(String table, String column, String definition) {
        try (Connection conn = getConnection();
             java.sql.Statement stmt = conn.createStatement()) {
            stmt.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            plugin.getLogger().info("Database migrated: added " + table + "." + column);
        } catch (SQLException ignored) {
            // 列已存在
        }
    }
}
