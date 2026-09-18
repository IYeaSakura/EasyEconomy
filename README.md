# EasyEconomy

<div align="center">

[![Java](https://img.shields.io/badge/Java-25-007396?logo=openjdk)](https://openjdk.org/)
[![PaperMC](https://img.shields.io/badge/PaperMC-26.1.2--26.2-004B8D?logo=minecraft)](https://papermc.io/)
[![Maven](https://img.shields.io/badge/Maven-3.9-C71A36?logo=apache-maven)](https://maven.apache.org/)
[![SQLite](https://img.shields.io/badge/SQLite-3-003B57?logo=sqlite)](https://www.sqlite.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql)](https://www.mysql.com/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

A high-performance, highly configurable virtual currency economy plugin for PaperMC 26.x servers.

[Features](#features) | [Compatibility](#compatibility) | [Tech Stack](#tech-stack) | [Project Structure](#project-structure) | [Getting Started](#getting-started) | [Commands](#commands) | [Configuration](#configuration) | [API Reference](#api-reference) | [Performance](#performance) | [Troubleshooting](#troubleshooting) | [Contributing](#contributing) | [License](#license)

</div>

---

## Features

### Virtual Currency System
- Configurable currency name, symbol, format, and decimal places
- Memory-cached balances with O(1) read/write performance
- Asynchronous batch persistence to database every 5 minutes
- Dirty-data tracking to minimize database writes
- Automatic initial balance for new players
- Maximum balance cap per player

### System Shop
- Category-based shop organization (crops, minerals, building blocks, etc.)
- Permission-controlled shop categories
- Discount/premium system based on permission groups (VIP, SVIP)
- Left-click for single trade, right-click for maximum trade
- Configurable item prices and quantities

### Player Market
- Browse all active player listings
- Search by item name or seller name
- Sort by time, price, or quantity
- Pagination support
- "My Listings" management GUI
- One-click listing cancellation
- Automatic expiration handling with mailbox return

### Player Trade (/trade)
- Send trade requests to nearby players
- Accept or deny incoming requests
- Timeout protection (60 seconds default)
- Distance limitation (10 blocks default)
- Dual-confirmation GUI trading
- Support for item and currency exchange
- Automatic rollback on cancellation

### Mailbox System
- Offline transaction delivery
- Automatic currency aggregation
- Item return for cancelled or expired listings
- Configurable maximum entries per player

### Balance Top Leaderboard
- `/balancetop` command to display richest players
- Configurable display count
- Asynchronous database queries

### Developer API
- `EasyEconomyAPI` for external plugin integration
- `BalanceUpdateEvent` for balance change notifications
- `TradeCompleteEvent` for trade completion notifications
- `TradeListener` interface for custom trade handling

---

## Compatibility

### Server Support Matrix

| Server Core | Version | Support Status | Notes |
|-------------|---------|----------------|-------|
| **Paper** | 26.1.2 – 26.2 | ✅ Fully supported | Primary target; compiled against `paper-api:26.1.2.build.74-stable` |
| **Purpur** | 26.1.2 – 26.2 | ✅ Fully supported | Drop-in Paper replacement; no Purpur-specific API used |
| **Folia** | any | ❌ Not supported | See below |
| Spigot / CraftBukkit | any | ❌ Not supported | Paper hardfork — Paper-only API (Adventure, Paper schedulers) |

### Details

- **Java 25 (LTS) required** — the entire Paper 26.x line requires Java 25; older Java versions fail at startup with `UnsupportedClassVersionError`.
- **`api-version: '26.1.2'`** — the plugin loads on both Paper 26.1.2 and 26.2 servers. Declaring the lowest supported API version guarantees forward compatibility within the 26.x line.
- **Compiled against the lowest supported stable build** (`26.1.2.build.74-stable`), so no post-26.1.2 API can slip in — the exact same JAR is guaranteed to load on 26.2.
- **Paper schedulers only** — all asynchronous work uses `AsyncScheduler` / `GlobalRegionScheduler` (not the legacy `Bukkit.getScheduler()`), which is the forward-compatible choice on 26.x.

### Why Not Folia?

Folia's regionised multithreading imposes requirements this plugin does not currently meet:

- No `folia-supported: true` flag — Folia will refuse to load the plugin at all.
- The player trade system lets two players share one trade session and modify each other's inventories. On Folia those players may tick in different regions, so session state and inventory access would need region-aware synchronization (a non-trivial redesign).

The scheduler migration above is the first step; full Folia support is tracked as future work.

---

## Tech Stack

### Core Technologies

| Category | Technology | Version |
|----------|------------|---------|
| Language | Java | 25 LTS |
| Server API | PaperMC API | 26.1.2.build.74-stable (runs on 26.1.2 & 26.2) |
| Build Tool | Maven | 3.9.x |
| Database (Default) | SQLite | 3.x |
| Database (Optional) | MySQL | 8.x |
| Connection Pool | HikariCP | 5.1.0 |

### Additional Libraries

- **Adventure API**: MiniMessage for text formatting
- **Paper Schedulers**: `AsyncScheduler` / `GlobalRegionScheduler` for asynchronous task management (Folia-forward, legacy `Bukkit.getScheduler()` free)
- **MySQL Connector**: Optional MySQL database support

---

## Project Structure

```
EasyEconomy/
├── src/
│   └── main/
│       ├── java/net/sakurain/mc/easyeconomy/
│       │   ├── EasyEconomy.java              # Main plugin class
│       │   ├── api/                           # Public API layer
│       │   │   ├── EasyEconomyAPI.java       # Main API entry point
│       │   │   ├── ShopAPI.java               # Legacy API (deprecated)
│       │   │   └── events/                    # Event classes
│       │   │       ├── BalanceUpdateEvent.java    # Balance change event
│       │   │       ├── TradeCompleteEvent.java    # Trade completion event
│       │   │       └── TradeListener.java         # Trade listener interface
│       │   ├── command/                       # Command handlers
│       │   │   ├── BalanceCommand.java        # /balance command
│       │   │   ├── BalanceTopCommand.java     # /balancetop command
│       │   │   ├── CommandManager.java        # Tab completer for /shop
│       │   │   ├── EconomyTabCompleter.java   # Tab completer for economy commands
│       │   │   ├── PayCommand.java            # /pay command
│       │   │   ├── ShopCommand.java           # /shop command
│       │   │   └── TradeCommand.java          # /trade command
│       │   ├── config/                        # Configuration management
│       │   │   ├── ConfigManager.java         # Configuration loader
│       │   │   ├── MessageManager.java        # Message formatting
│       │   │   └── YamlConfig.java            # YAML configuration wrapper
│       │   ├── currency/                      # Currency system
│       │   │   ├── BalanceManager.java        # Balance cache and persistence
│       │   │   └── Currency.java              # Currency configuration
│       │   ├── database/                      # Database layer
│       │   │   ├── dao/                       # Data access objects
│       │   │   │   ├── BalanceDAO.java        # Balance database operations
│       │   │   │   ├── MailboxDAO.java        # Mailbox database operations
│       │   │   │   ├── PlayerListingDAO.java  # Listing database operations
│       │   │   │   └── TradeRecordDAO.java    # Trade record operations
│       │   │   ├── impl/                      # Database implementations
│       │   │   │   ├── MySQLDatabase.java     # MySQL with HikariCP
│       │   │   │   └── SQLiteDatabase.java    # SQLite with WAL mode
│       │   │   ├── DatabaseManager.java       # Database coordinator
│       │   │   └── DatabaseType.java          # Database type enum
│       │   ├── gui/                           # GUI system
│       │   │   ├── AbstractGUI.java           # Base GUI class (legacy)
│       │   │   ├── ConfigurableGUI.java       # Configurable GUI base
│       │   │   ├── GuiLayoutManager.java      # GUI layout loader
│       │   │   ├── GUIManager.java            # GUI state manager
│       │   │   ├── ShopBuyGUI.java            # System buy GUI
│       │   │   ├── ShopConfirmGUI.java        # Purchase confirmation GUI
│       │   │   ├── ShopHistoryGUI.java        # Trade history GUI
│       │   │   ├── ShopMailboxGUI.java        # Mailbox GUI
│       │   │   ├── ShopMainGUI.java           # Main menu GUI
│       │   │   ├── ShopMyListingsGUI.java     # My listings GUI
│       │   │   ├── ShopPlayerGUI.java         # Player market GUI
│       │   │   └── ShopSellGUI.java           # System sell GUI
│       │   ├── listener/                      # Event listeners
│       │   │   ├── InventoryClickListener.java    # GUI click handler
│       │   │   ├── InventoryDragListener.java     # GUI drag prevention
│       │   │   └── PlayerJoinListener.java        # Player join/quit handler
│       │   ├── model/                         # Data models
│       │   │   ├── ListingStatus.java         # Listing status enum
│       │   │   ├── MailboxEntry.java          # Mailbox entry model
│       │   │   ├── MailboxType.java           # Mailbox type enum
│       │   │   ├── PlayerListing.java         # Player listing model
│       │   │   ├── TradeRecord.java           # Trade record model
│       │   │   └── TradeType.java             # Trade type enum
│       │   ├── shop/                          # Shop system
│       │   │   └── PriceManager.java          # Price calculation with discounts
│       │   ├── task/                          # Scheduled tasks
│       │   │   └── ExpiredListingTask.java    # Expired listing processor
│       │   ├── trade/                         # Player trade system
│       │   │   ├── TradeGUI.java              # Trade interface
│       │   │   └── TradeManager.java          # Trade session manager
│       │   ├── transaction/                   # Transaction processing
│       │   │   ├── TransactionManager.java    # Transaction coordinator
│       │   │   └── TransactionResult.java     # Transaction result wrapper
│       │   └── util/                          # Utility classes
│       │       ├── InventoryUtil.java         # Inventory operations
│       │       ├── ItemUtil.java              # Item serialization
│       │       ├── StringUtil.java            # Text formatting
│       │       └── TimeUtil.java              # Time formatting
│       └── resources/
│           ├── config.yml                     # Main configuration
│           ├── currency.yml                   # Currency settings (deprecated)
│           ├── gui.yml                        # GUI layout configuration
│           ├── messages.yml                   # Message configuration
│           ├── plugin.yml                     # Plugin metadata
│           └── prices.yml                     # Shop price configuration
├── LICENSE                                    # MIT License
├── pom.xml                                    # Maven build configuration
└── README.md                                  # This file
```

---

## Getting Started

### Prerequisites

- **Java**: 25 LTS or higher
- **Maven**: 3.9.x or higher
- **PaperMC Server**: 26.1.2 or higher

### Installation

```bash
# Clone the repository
git clone https://github.com/IYeaSakura/EasyEconomy.git
cd EasyEconomy

# Build the plugin
mvn clean package

# The JAR file will be generated at:
# target/easyeconomy-1.0.0-SNAPSHOT.jar
```

### Server Deployment

1. Copy `target/easyeconomy-1.0.0-SNAPSHOT.jar` to your PaperMC server's `plugins/` directory
2. Restart the server or run `/reload`
3. The plugin will generate default configuration files in `plugins/EasyEconomy/`

### First-Time Configuration

Edit `plugins/EasyEconomy/config.yml`:

```yaml
currency:
  id: "coin"
  display-name: "金币"
  symbol: "&6⛁"
  format: "%symbol%%amount%"
  decimal-places: 0
  starting-balance: 100
  max-balance: 999999999
```

---

## Commands

### Player Commands

| Command | Aliases | Permission | Description |
|---------|---------|------------|-------------|
| `/shop` | - | `easyeconomy.command.shop` | Open the main shop menu |
| `/shop buy` | - | `easyeconomy.shop.buy` | Open system buy GUI |
| `/shop sell` | - | `easyeconomy.shop.sell` | Open system sell GUI |
| `/shop market` | `ah`, `market` | `easyeconomy.shop.market` | Open player market GUI |
| `/shop mailbox` | `mail` | `easyeconomy.shop.mailbox` | Open trade mailbox |
| `/shop history` | - | `easyeconomy.shop.history` | View trade history |
| `/shop add <price>` | - | `easyeconomy.command.add` | List item in hand on market |
| `/balance` | `bal`, `money` | `easyeconomy.balance` | Check your balance |
| `/balance <player>` | - | `easyeconomy.balance.others` | Check another player's balance |
| `/pay <player> <amount>` | - | `easyeconomy.pay` | Transfer currency to player |
| `/trade <player>` | - | `easyeconomy.trade` | Send trade request |
| `/trade accept` | - | `easyeconomy.trade` | Accept trade request |
| `/trade deny` | - | `easyeconomy.trade` | Deny trade request |
| `/balancetop` | `baltop` | `easyeconomy.balancetop` | View balance leaderboard |

### Admin Commands

| Command | Permission | Description |
|---------|------------|-------------|
| `/shop reload` | `easyeconomy.command.reload` | Reload all configurations |

---

## Configuration

### config.yml

Main plugin configuration:

```yaml
# Database settings
database:
  type: SQLITE          # SQLITE or MYSQL
  mysql:
    host: localhost
    port: 3306
    database: easyeconomy
    username: root
    password: ""
    pool-size: 10

# Currency settings
currency:
  id: "coin"
  display-name: "金币"
  symbol: "&6⛁"
  format: "%symbol%%amount%"
  decimal-places: 0
  starting-balance: 100
  max-balance: 999999999

# Trade settings
trade:
  player-trade:
    enabled: true
    request-timeout-seconds: 60
    max-distance: 10.0
    tax-percent: 0

  market:
    enabled: true
    max-listings-per-player: 8
    listing-duration-hours: 24
    listing-tax-percent: 2
    sale-tax-percent: 5
    allow-unstackable: false

  system-shop:
    enabled: true
    tax-percent: 0

# Cache settings
cache:
  balance:
    maximum-size: 10000
    expire-minutes: 30
  listing:
    maximum-size: 5000
    expire-minutes: 5
  flush-interval-minutes: 5

# GUI settings
gui:
  default-rows: 6
  border-item: GRAY_STAINED_GLASS_PANE
  border-name: " "

# Feature toggles
features:
  system-shop: true
  player-market: true
  player-trade: true
  mailbox: true
  trade-history: true
  balance-top: true
```

### prices.yml

Shop price configuration with categories and discounts:

```yaml
shops:
  buy:
    display-name: "<green>系统收购"
    icon: EMERALD_BLOCK
    permission: "easyeconomy.shop.buy"
    categories:
      crops:
        display-name: "<yellow>农作物"
        icon: WHEAT
        items:
          wheat:
            material: WHEAT
            amount: 48
            reward: 1.0

  sell:
    display-name: "<blue>系统出售"
    icon: DIAMOND_BLOCK
    permission: "easyeconomy.shop.sell"
    categories:
      building:
        display-name: "<gray>建材"
        icon: OAK_LOG
        items:
          oak_log:
            material: OAK_LOG
            amount: 16
            cost: 1.0

discounts:
  vip:
    permission: "easyeconomy.discount.vip"
    buy-multiplier: 1.1    # VIP sells for 10% more
    sell-multiplier: 0.9   # VIP buys for 10% less
```

### gui.yml

GUI layout configuration:

```yaml
main-menu:
  title: "<gold>系统商店"
  rows: 6
  border:
    material: GRAY_STAINED_GLASS_PANE
    name: " "
  items:
    system-buy:
      slot: 20
      material: EMERALD_BLOCK
      name: "<green>系统收购"
      action: "open:buy"
    # ... more items
```

### messages.yml

All plugin messages with MiniMessage formatting:

```yaml
prefix: "<gold>[商店] <reset>"

messages:
  balance-self: "<green>你的余额: <yellow>%balance%"
  pay-success: "<green>成功转账 <yellow>%amount% <green>给 <yellow>%player%"
  # ... more messages
```

---

## API Reference

### EasyEconomyAPI

Main API class for external plugin integration:

```java
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;

public class YourPlugin {
    private final EasyEconomyAPI api = EasyEconomyAPI.getInstance();

    public void example() {
        // Get player balance
        double balance = api.getBalance(playerUuid);

        // Check if player has enough currency
        boolean hasEnough = api.has(playerUuid, 1000.0);

        // Withdraw currency
        boolean success = api.withdraw(playerUuid, 500.0, "Purchase reason");

        // Deposit currency
        double deposited = api.deposit(playerUuid, 200.0, "Reward reason");

        // Transfer between players
        boolean transferred = api.transfer(fromUuid, toUuid, 100.0, "Trade");

        // Format currency display
        String formatted = api.format(1234.5);           // "⛁1,234"
        String withName = api.formatWithName(1234.5);    // "1,234 金币"
    }
}
```

### Events

Listen to economy events:

```java
import net.sakurain.mc.easyeconomy.api.events.BalanceUpdateEvent;
import net.sakurain.mc.easyeconomy.api.events.TradeCompleteEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public class EconomyListener implements Listener {

    @EventHandler
    public void onBalanceUpdate(BalanceUpdateEvent event) {
        UUID player = event.getPlayerUuid();
        double oldBalance = event.getOldBalance();
        double newBalance = event.getNewBalance();
        String reason = event.getReason();

        // Your logic here
    }

    @EventHandler
    public void onTradeComplete(TradeCompleteEvent event) {
        TradeType type = event.getTradeType();
        UUID buyer = event.getBuyer();
        UUID seller = event.getSeller();
        String item = event.getItemType();
        double price = event.getPrice();

        // Your logic here
    }
}
```

### TradeListener

Custom trade handling:

```java
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;
import net.sakurain.mc.easyeconomy.api.events.TradeListener;
import org.bukkit.entity.Player;

public class CustomTradeListener implements TradeListener {

    @Override
    public void onPlayerTrade(Player buyer, Player seller, String itemType, int amount, long price) {
        // Custom logic for player trades
    }

    @Override
    public void onSystemBuy(Player seller, String itemType, int amount, long reward) {
        // Custom logic for system buys
    }

    @Override
    public void onSystemSell(Player buyer, String itemType, int amount, long cost) {
        // Custom logic for system sells
    }
}

// Register listener
EasyEconomyAPI.getInstance().registerTradeListener(new CustomTradeListener());
```

---

## Performance

### Optimization Strategies

- **Memory Caching**: All balances stored in ConcurrentHashMap for O(1) access
- **Dirty Data Tracking**: Only modified balances are written to database
- **Asynchronous Batch Writes**: Database writes batched every 5 minutes
- **HikariCP Connection Pooling**: Efficient database connection management
- **SQLite WAL Mode**: Optimized for concurrent reads
- **GUI Lazy Loading**: Items loaded only when GUI opens

### Performance Metrics

| Metric | Target | Implementation |
|--------|--------|----------------|
| Balance Query | O(1) | ConcurrentHashMap lookup |
| Balance Update | O(1) | In-memory modification + dirty flag |
| Database Write | Batch | Every 5 minutes or on shutdown |
| GUI Open | < 50ms | Cached configuration |
| Market List Load | < 100ms | Paginated database query |

### Database Schema

```sql
-- Player balances
CREATE TABLE player_balances (
    player_uuid VARCHAR(36) PRIMARY KEY,
    balance DOUBLE NOT NULL DEFAULT 0,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Player listings
CREATE TABLE player_listings (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    seller VARCHAR(36) NOT NULL,
    seller_name VARCHAR(16) NOT NULL,
    item_type VARCHAR(64) NOT NULL,
    item_amount INTEGER NOT NULL,
    price DOUBLE NOT NULL,
    post_time TIMESTAMP NOT NULL,
    status VARCHAR(16) DEFAULT 'ACTIVE'
);

-- Trade records
CREATE TABLE trade_records (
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

-- Mailbox
CREATE TABLE mailbox (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    player_uuid VARCHAR(36) NOT NULL,
    entry_type VARCHAR(16) NOT NULL,
    item_type VARCHAR(64),
    item_amount INTEGER,
    currency_amount DOUBLE,
    received BOOLEAN DEFAULT FALSE,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
```

---

## Troubleshooting

### Build Failures

**Problem**: Maven build fails with dependency resolution errors

**Solution**:
```bash
# Clear local Maven cache
rm -rf ~/.m2/repository/net/sakurain
mvn clean install
```

### Runtime Issues

**Problem**: Plugin fails to enable with database errors

**Solution**:
- Check database configuration in `config.yml`
- For SQLite: Ensure `plugins/EasyEconomy/` directory is writable
- For MySQL: Verify connection credentials and database exists

**Problem**: Balances not persisting after restart

**Solution**:
- Check server logs for "BalanceManager shutdown" message
- Verify database files exist in `plugins/EasyEconomy/`
- Ensure proper server shutdown (not force kill)

### Performance Issues

**Problem**: Slow GUI opening

**Solution**:
- Reduce number of items in `prices.yml`
- Increase `cache.listing.expire-minutes` value
- Check server TPS with `/spark tps`

**Problem**: Database connection timeouts

**Solution**:
- For MySQL: Increase `pool-size` in config
- Check network latency to database server
- Verify HikariCP settings in database configuration

---

## Contributing

Contributions are welcome. Please follow this workflow:

1. Fork the repository
2. Create a feature branch: `git checkout -b feature/your-feature`
3. Make changes following code style guidelines
4. Build and test: `mvn clean package`
5. Commit: `git commit -m 'feat: add new feature'`
6. Push: `git push origin feature/your-feature`
7. Open a Pull Request

### Code Quality Requirements

Before submitting a PR:

- [ ] Code compiles without warnings
- [ ] All new features are documented
- [ ] Configuration options are added to default configs
- [ ] Messages are added to `messages.yml`
- [ ] No hardcoded strings (use MessageManager)

### Code Style

| Item | Convention | Example |
|------|------------|---------|
| Classes | PascalCase | `BalanceManager.java` |
| Methods | camelCase | `getBalance`, `deposit` |
| Variables | camelCase | `playerBalance`, `maxListings` |
| Constants | SCREAMING_SNAKE_CASE | `DEFAULT_TIMEOUT`, `MAX_BALANCE` |
| Packages | lowercase | `net.sakurain.mc.easyeconomy` |

---

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE) file for details.

```
MIT License

Copyright (c) 2026 Yuyang.Wang

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

---

## Acknowledgments

This project is built with the help of many open-source projects:

- [PaperMC](https://papermc.io/) - High-performance Minecraft server
- [Adventure](https://kyori.adventure/) - Text formatting library
- [HikariCP](https://github.com/brettwooldridge/HikariCP) - Database connection pool
- [SQLite](https://www.sqlite.org/) - Embedded database engine
- [MySQL](https://www.mysql.com/) - Relational database management system

---

## Contact

- **Author**: Yuyang.Wang
- **Email**: [Yae_SakuRain@outlook.com](mailto:Yae_SakuRain@outlook.com)
- **GitHub**: [https://github.com/IYeaSakura](https://github.com/IYeaSakura)
- **Repository**: [https://github.com/IYeaSakura/EasyEconomy](https://github.com/IYeaSakura/EasyEconomy)

---

<p align="center">
  Made by Yuyang.Wang
</p>
