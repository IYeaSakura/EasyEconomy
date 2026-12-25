# EasyEconomy

<div align="center">

[![Java](https://img.shields.io/badge/Java-17+-007396?logo=openjdk)](https://openjdk.org/)
[![PaperMC](https://img.shields.io/badge/PaperMC-1.20.1--26.4.1-004B8D?logo=minecraft)](https://papermc.io/)
[![Maven](https://img.shields.io/badge/Maven-3.9-C71A36?logo=apache-maven)](https://maven.apache.org/)
[![SQLite](https://img.shields.io/badge/SQLite-3-003B57?logo=sqlite)](https://www.sqlite.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql)](https://www.mysql.com/)
[![Vault](https://img.shields.io/badge/Vault-compatible-brightgreen)](https://github.com/MilkBowl/VaultAPI)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

A high-performance, highly configurable virtual currency economy plugin for PaperMC / Purpur **1.20.1 – 26.4.1**.
One JAR across all versions, optional Vault economy integration, independently switchable features, and built-in Chinese/English localization.

[Features](#features) | [Compatibility](#compatibility) | [Tech Stack](#tech-stack) | [Project Structure](#project-structure) | [Getting Started](#getting-started) | [Commands](#commands) | [Configuration](#configuration) | [Localization](#localization) | [Vault Integration](#vault-integration) | [Feature Switches](#feature-switches) | [API Reference](#api-reference) | [Performance](#performance) | [Troubleshooting](#troubleshooting) | [Contributing](#contributing) | [License](#license)

</div>

---

## Features

### Virtual Currency System
- Configurable currency name, symbol, format, and decimal places; symbol supports MiniMessage colors
- Memory-cached balances with O(1) read/write performance
- Scheduled asynchronous batch persistence (5 minutes by default), with a **synchronous flush on shutdown** so no balance is ever lost
- Dirty-data tracking — only modified accounts are written
- Automatic starting balance for new players, with a configurable per-account cap
- Bounded balance cache: offline players are flushed and evicted when the limit is reached

### Pluggable Economy Backend (Internal / Vault)
- **Vault by default**: `economy.provider: AUTO` uses Vault whenever a usable Vault economy is detected (EssentialsX, CMI, Craftconomy, etc.)
- If Vault is missing or no enabled economy plugin is registered, it **degrades gracefully to the built-in currency** with a console notice — the plugin still starts
- `economy.provider: VAULT` — force Vault; the plugin **refuses to enable** if it is unavailable, so balances are never silently moved to another source
- `economy.provider: INTERNAL` — force the built-in currency, ignoring Vault entirely
- Items are always managed by this plugin and stay decoupled from the currency source, so switching backends never loses items

### System Shop
- System buy (players sell to the server) and system sell (players buy from the server) are **independently switchable**
- **Prices live in the database, not in YAML**: admins change them with `/shop price` while **holding the item** — add, edit, remove unit prices and limits, effective immediately and surviving restarts
- Each item needs **only a unit price** (the price of one item); the old "items per trade" `amount` field is gone
- **Items are flat** — no more "category → item" level; the GUI paginates 28 items per page
- Shop-level permissions gate the whole shop; individual items can carry their own permission
- Discount/premium multipliers driven by permission groups (VIP, SVIP)
- **Left click 1 / Right click 1 stack / Middle click the whole inventory**:
  - Left click: buy / sell **1 item**
  - Right click: buy / sell **one stack** (the item's max stack size — usually 64, 16 for snowballs and ender pearls, 1 for tools and armor)
  - Middle click: system buy sells **everything** of that item in your inventory to the server; system sell buys **as many as possible** within your balance and inventory space
- **Server-wide limits**: the period can be configured in hours / days / weeks; once the **whole server** reaches the quantity cap inside that period, trading of that item pauses (a limit amount of `0` means unlimited)
- Configurable system-buy tax

### Player Market
- Browse all active listings with search, sorting, and pagination
- Sort by time / price / quantity, cycled from the GUI
- "My Listings" management screen with one-click cancellation
- Listing fee and sale tax configured separately
- Automatic expiry, with items returned to the mailbox
- Listings store the **complete item data** (NBT, enchantments, durability, custom name), not just the material name
- **Tools, armor and other unstackable items can be listed** (`trade.market.allow-unstackable`, on by default), with enchantments and durability preserved
- A listing sells the **whole stack** in your main hand, so the GUI shows the **total price** only — never a unit price

### Player Trade (/trade)
- Send a trade request to any player (no distance limit by default, cross-world allowed); they can accept or deny
- **The target replies by clicking [Accept] / [Deny] right in chat**, same as EasyTP's TPA — no command, no pop-up screen
- Request timeout (60s default; both sides are told when it expires)
- Supports **currency trades** and **barter**, and a mix of both (e.g. A pays 500 coins for B's 3 stacks of diamonds)
- **Money comes in three steps, each shown with a different material** (the display name **never uses the item's own name**, so it can't be mistaken for a real gold ingot):

  | Material | Display name | Per step | Notes |
  |------|--------------|----------|-------|
  | Nugget | `Nugget · 1 coins` | 1 | small amounts |
  | Ingot | `Ingot · 1000 coins` | 1000 | medium amounts |
  | Block | `Block · 100000 coins` | 100000 | large amounts |

  Left click adds one step, right click removes one, **Shift click uses 10x**; **you can never offer more than your balance** — the amount is capped and you get a hint
- **Hover info**: each step icon keeps three short lines — **offered**, **balance → after paying**, and **how this slot is clicked** (left +1 / right -1 / Shift ×10). The longer rules (the offer cap) live on the **Ready** button instead of being repeated in every slot
  - The **your offer** emerald is the full summary: current balance, amount put in, and the balance after the trade (only the money you pay out)
  - The partner's offer slot is an **emerald**; hovering it reveals their **balance** and their **offer**. If they put in no money it reads "No offer yet"
- **Layout** (a 6×9 grid, mirrored left/right, split down the middle by a vertical countdown column):

  ```
  Col 0        Col 1-3           Col 4         Col 5-7         Col 8
  [your head]  [gray] [gray] [gray] [countdown] [gray] [gray] [gray] [their head]
  [your ready] [your items 1-3]     [countdown] [their items 1-3]   [their ready]
  [gray]       [your items 4-6]     [countdown] [their items 4-6]   [gray]
  [gray]       [your items 7-9]     [countdown] [their items 7-9]   [gray]
  [gray][gray] [your offer][gray]   [countdown] [gray][their offer][gray][gray]
  [gray][nugget][ingot][block][gray][gray][gray][gray][cancel trade]
  ```

  - Two **player head info cards** at the top show the avatar, name, **balance**, **offer** and **ready state** of each side — no hovering required
  - A **vertical 5-pane countdown** runs down the middle column: pink while waiting, turning **green one by one from top to bottom** once it starts, with the remaining seconds in the centre pane. It doubles as the divider between the two sides
  - Each side gets a **9-slot item area** (3 rows × 3 columns); the right side is read-only
  - **Emerald = offer**: hovering shows the balance, the amount placed and the balance after the trade
  - **The ready pane is the switch**: red when not ready, green when ready, click to toggle — it sits right under your own head
  - **Barrier in the bottom right = cancel the trade**, equivalent to closing the GUI: items are returned intact
- **Countdown sound**: once both sides are ready, a "ding" plays every second (`trade.player-trade.countdown-sound`, note block pling at pitch 1.2 by default). **The last second uses a higher pitch** (`final-pitch`, 1.8 by default), so you hear the settlement coming
- **Player-to-player trades are not taxed by default** (`trade.player-trade.tax-percent` defaults to `0.00`); set it above 0 if you want to charge a fee
- **Ready → countdown → automatic settlement**:
  1. Both sides place their money and/or items, then click the pane **right under their own head** (red → green)
  2. Once both sides are ready, a **5 second countdown** starts: the middle column turns **from pink to green top to bottom** with a "ding" every second
  3. The trade completes automatically when the countdown reaches zero
- **Empty trades are allowed**: both sides can ready up with nothing placed. Nothing is moved, no tax is charged, and no history record is written (handy as a "handshake")
- **Either side can abort during the countdown**: click **Cancel the trade** in the bottom right, or just close the GUI
- Changing any item or coin resets both ready flags, so both sides have to get ready again
- Items are returned intact on cancel or unexpected close
- The trade GUI mirrors the partner's slot changes in real time
- Completed trades are written to the trade history, visible via `/shop history`
- **Self-trade** (for admins testing): `/trade self` lets one player act as both sides; items can be placed on either side (money only via the bottom-left three steps), and one ready click completes the trade. Disable it with `trade.player-trade.allow-self-trade`

#### Self-Trade (testing)

When no second player is around, an admin can trade with themselves to verify the trade GUI, item flow, currency settlement, and tax calculation.

| Switch | Where | Description |
|--------|-------|-------------|
| `trade.player-trade.allow-self-trade` | `config.yml` | Master switch; set to `false` to remove self-trading entirely |
| `easyeconomy.trade.self` | Permission | Defaults to OP; the player needs it to self-trade |

**Both** must allow it — disabling either one makes the command return the matching error message.

```bash
/trade self          # open the self-trade GUI
/trade <own name>    # equivalent
```

The GUI behaves like a normal trade, except both sides are operated by you:

- Left = the items and money you give, right = the part you "receive" — both sides accept items
- One confirm click counts as both confirmations, there is no partner to wait for
- Both item sets end up back in your own inventory (the counterparty is you), while **money is reduced by the configured tax** — the most direct way to verify tax settlement
- Closing the GUI or clicking cancel returns the items from both sides
- The result is written to the trade history and can be found in `/shop history`

> Useful for testing: the trade GUI slots and coin adjustment, whether items are returned reliably, whether the tax is computed correctly, the "inventory full" error path, and whether trade records reach the database.

### Mailbox
- Offline earnings delivery and automatic currency aggregation
- Item return for cancelled or expired listings
- Items that do not fit the buyer's inventory are delivered to the mailbox instead of dropping on the ground
- Configurable maximum entries per player

### Death Penalty
- Random money deduction when a player dies, default **300-500** per death, configurable in `death-penalty`
- If the balance is lower than the roll, it is **deducted down to 0** and never goes negative
- Creative / spectator deaths are ignored by default; an optional permission can exempt specific players
- Uses the active economy provider (internal or Vault) and notifies the player of the amount and remaining balance

### Balance Leaderboard
- `/balancetop` shows the richest players with a configurable display count
- **Vault is supported**: with an external economy plugin (EssentialsX, CMI, …) the plugin keeps a "player name + balance" snapshot so the top ten can still be listed
  - A snapshot is taken when a player joins and refreshed after every transaction made through this plugin
  - Online players are queried live from the external economy plugin, offline players use the snapshot
  - `balance-top.vault-refresh-all` forces a live query for every player, including offline ones
- Asynchronous database query — never blocks the main thread

### Full Bilingual Support
- Chinese (`zh_CN`, default) and English (`en_US`) language files
- `language: auto` follows the server locale
- **All configuration file comments are in Chinese**

### Developer API
- `EasyEconomyAPI` for external plugin integration
- `BalanceUpdateEvent` for balance changes
- `TradeCompleteEvent` for completed trades
- `TradeListener` for custom trade handling

---

## Compatibility

### Server Support Matrix

| Server Core | Version | Support Status | Notes |
|-------------|---------|----------------|-------|
| **Paper** | 1.20.1 – 26.4.1 | ✅ Fully supported | Primary target; compiled against `paper-api:1.20.1-R0.1-SNAPSHOT` |
| **Purpur** | 1.20.1 – 26.4.1 | ✅ Fully supported | Drop-in Paper replacement; no Purpur-specific API used |
| **Spigot / CraftBukkit** | any | ❌ Not supported | Uses Adventure text and Paper schedulers |
| **Folia** | any | ❌ Not supported | See below |

Paper 26.4.1 build 90 is the newest Paper build as of 2026-12-25 but is still beta; 26.3 is the
current stable line. On 2026-12-25 the source was verified to compile against the 1.20.1 baseline
and cross-compiled against `26.4.1.build.90-beta`; a Paper 26.4.1 build 90 beta server smoke test
also loaded and enabled the plugin.

### Why One JAR Covers 1.20.1 – 26.4.1

Three rules together guarantee this:

1. **Compiled against the lowest supported version** — `paper-api:1.20.1-R0.1-SNAPSHOT`. The Bukkit/Paper API is essentially additive: if the code only touches API that existed in 1.20.1, it runs on every newer version.
2. **Bytecode target pinned to Java 17** — `maven.compiler.release=17`. Newer JVMs load older class files, so a Java 17 build runs on Java 21 / 25 servers. Compiling with Java 25 instead would make a 1.20.1 server (Java 17) fail with `UnsupportedClassVersionError`.
3. **`api-version: '1.20'`** — declares the minimum supported API version, so Paper accepts the plugin on every server from 1.20 upward.

The schedulers used (`AsyncScheduler` / `GlobalRegionScheduler`) and item serialization (`ItemStack.serializeAsBytes()`) all exist in the 1.20.1 API, so **no reflection or version branches are needed**.

> Deliberately avoided: legacy `Bukkit.getScheduler()` for task scheduling, and hand-assembled item data via `ItemMeta` (now replaced by native item byte serialization).

### Why Not Folia?

Folia's regionised multithreading imposes requirements this plugin does not currently meet:

- No `folia-supported: true` flag — Folia refuses to load the plugin at all.
- The player trade system lets two players share one trade session and modify each other's inventories. On Folia those players may tick in different regions, so session state and inventory access would need region-aware synchronization (a non-trivial redesign).

All scheduling has already migrated to the Paper schedulers as the first step; full Folia support is tracked as future work.

---

## Tech Stack

### Core Technologies

| Category | Technology | Version |
|----------|------------|---------|
| Language | Java | 17+ (release target 17) |
| Server API | PaperMC API | 1.20.1-R0.1-SNAPSHOT (runs on 1.20.1 – 26.4.1) |
| Economy Bridge | VaultAPI | 1.7 (`provided`, not shaded into the JAR) |
| Build Tool | Maven | 3.9.x |
| Database (Default) | SQLite | 3.x |
| Database (Optional) | MySQL | 8.x |
| Connection Pool | HikariCP | 5.1.0 |

### Additional Libraries

- **Adventure API**: MiniMessage for all player-facing text
- **Paper Schedulers**: `AsyncScheduler` / `GlobalRegionScheduler` for async and timed tasks
- **VaultAPI**: `provided` scope — no class-loading errors when Vault is absent
- **MySQL Connector**: optional MySQL support

---

## Project Structure

```
EasyEconomy/
├── src/
│   └── main/
│       ├── java/net/sakurain/mc/easyeconomy/
│       │   ├── EasyEconomy.java              # Main plugin class (enable / reload / disable)
│       │   ├── api/                           # Public API layer
│       │   │   ├── EasyEconomyAPI.java       # Main API entry point
│       │   │   ├── ShopAPI.java               # Legacy API (deprecated)
│       │   │   └── events/                    # Event classes
│       │   │       ├── BalanceUpdateEvent.java
│       │   │       ├── TradeCompleteEvent.java
│       │   │       └── TradeListener.java
│       │   ├── command/                       # Command handlers
│       │   │   ├── BalanceCommand.java        # /balance
│       │   │   ├── BalanceTopCommand.java     # /balancetop
│       │   │   ├── CommandManager.java        # Registration + tab completion dispatch
│       │   │   ├── EconomyTabCompleter.java
│       │   │   ├── PayCommand.java            # /pay
│       │   │   ├── ShopCommand.java           # /shop (buy/sell/market/history/mailbox/add/show/reload)
│       │   │   ├── ShopPriceCommand.java       # /shop price (unit price + server-wide limit)
│       │   │   └── TradeCommand.java          # /trade
│       │   ├── config/                        # Configuration
│       │   │   ├── ConfigManager.java         # config.yml / gui.yml / prices.yml / lang
│       │   │   ├── MessageManager.java        # MiniMessage + placeholder rendering
│       │   │   └── YamlConfig.java
│       │   ├── economy/                       # Economy abstraction layer
│       │   │   ├── EconomyProvider.java       # Unified economy interface
│       │   │   ├── InternalEconomyProvider.java   # Built-in currency backend
│       │   │   ├── VaultEconomyProvider.java      # Vault bridge backend
│       │   │   └── EconomyService.java        # Provider selection and lifecycle
│       │   ├── feature/                       # Feature switches
│       │   │   ├── Feature.java               # Feature enum
│       │   │   └── FeatureService.java        # Switch checks and action mapping
│       │   ├── currency/                      # Built-in currency
│       │   │   ├── BalanceManager.java        # Balance cache and persistence
│       │   │   └── Currency.java              # Currency settings
│       │   ├── database/                      # Database layer
│       │   │   ├── dao/                       # Data access objects
│       │   │   │   ├── BalanceDAO.java
│       │   │   │   ├── MailboxDAO.java
│       │   │   │   ├── PlayerListingDAO.java
│       │   │   │   ├── ShopPriceDAO.java         # 系统商店价格表
│       │   │   │   ├── ShopTradeLogDAO.java      # 限购成交流水
│       │   │   │   └── TradeRecordDAO.java
│       │   │   ├── impl/
│       │   │   │   ├── MySQLDatabase.java     # MySQL with HikariCP
│       │   │   │   └── SQLiteDatabase.java    # SQLite with WAL
│       │   │   ├── DatabaseManager.java       # Coordinator + schema migration
│       │   │   └── DatabaseType.java
│       │   ├── gui/                           # GUI system
│       │   │   ├── GuiHandler.java            # Unified GUI interaction interface
│       │   │   ├── AbstractGUI.java
│       │   │   ├── ConfigurableGUI.java       # Layout-driven GUI base class
│       │   │   ├── TradeRequestGUI.java       # Trade request screen (accept / deny)
│       │   │   ├── GUIManager.java            # Open-GUI state tracking
│       │   │   ├── ShopMainGUI.java           # Main menu
│       │   │   ├── ShopBuyGUI.java            # System buy
│       │   │   ├── ShopSellGUI.java           # System sell
│       │   │   ├── ShopPlayerGUI.java         # Player market
│       │   │   ├── ShopMyListingsGUI.java     # My listings
│       │   │   ├── ShopConfirmGUI.java        # Purchase confirmation
│       │   │   ├── ShopHistoryGUI.java        # Trade history
│       │   │   └── ShopMailboxGUI.java        # Mailbox
│       │   ├── listener/                      # Event listeners
│       │   │   ├── InventoryClickListener.java    # GUI click dispatch
│       │   │   ├── InventoryCloseListener.java    # GUI close dispatch
│       │   │   ├── InventoryDragListener.java     # GUI drag blocking
│       │   │   ├── PlayerDeathListener.java       # Death penalty
│       │   │   └── PlayerJoinListener.java        # Join/quit handling
│       │   ├── model/                         # Data models
│       │   │   ├── ListingStatus.java
│       │   │   ├── MailboxEntry.java
│       │   │   ├── MailboxType.java
│       │   │   ├── PlayerListing.java
│       │   │   ├── ShopPrice.java              # System shop unit price + server-wide limit
│       │   │   ├── ShopType.java               # Buy / sell direction
│       │   │   ├── TradeRecord.java
│       │   │   └── TradeType.java
│       │   ├── shop/
│       │   │   ├── PriceManager.java          # Database-backed price table with discounts
│       │   │   └── ShopLimitTracker.java       # Server-wide limit usage tracking
│       │   ├── task/
│       │   │   └── ExpiredListingTask.java    # Expired listing sweeper
│       │   ├── trade/                         # Player trading
│       │   │   ├── TradeGUI.java              # Trade interface
│       │   │   └── TradeManager.java          # Trade session manager
│       │   ├── transaction/
│       │   │   ├── TransactionManager.java    # Coordinator (all money via EconomyService)
│       │   │   └── TransactionResult.java
│       │   └── util/
│       │       ├── InventoryUtil.java         # Inventory ops (main 36 slots only)
│       │       ├── ItemCodec.java             # Item byte serialization (Base64)
│       │       ├── ItemUtil.java
│       │       ├── StringUtil.java
│       │       └── TimeUtil.java
│       └── resources/
│           ├── config.yml                     # Main config (Chinese comments)
│           ├── gui.yml                        # Layout only (rows/slots/materials/actions)
│           ├── prices.yml                     # Shop prices and discounts
│           ├── plugin.yml                     # Metadata (api-version: 1.20)
│           └── lang/
│               ├── zh_CN.yml                  # Simplified Chinese (default)
│               └── en_US.yml                  # English
├── LICENSE
├── pom.xml
└── README.md
```

---

## Getting Started

### Requirements

- **Java**: 17 or newer (release target 17; runs on Java 21 / 25 servers too)
- **Maven**: 3.9.x or newer (build time only)
- **Server**: Paper / Purpur 1.20.1 – 26.4.1
- **Optional**: Vault + an economy plugin (installing them makes the default `AUTO` mode use Vault instead of the built-in currency)

### Build

```bash
git clone https://github.com/IYeaSakura/EasyEconomy.git
cd EasyEconomy

mvn clean package

# Output:
# target/EasyEconomy-1.20.1_26.4.1-1.jar
```

VaultAPI is resolved from JitPack, so the first build needs network access (the `https://jitpack.io` repository is already configured in `pom.xml`).

Release artifacts follow `<ProjectName>-<minSupportedPaper>_<maxSupportedPaper>-<build>.jar`,
for example `EasyEconomy-1.20.1_26.4.1-1.jar`; the build number increments for every release.

### One-command Build & Deploy (local development)

The repo ships `build-deploy.sh`, which builds, backs up the previous JAR, and copies the result to the test server:

```bash
./build-deploy.sh              # build + deploy
./build-deploy.sh --no-build   # deploy the existing artifact only
```

The deploy target is defined at the top of the script (`SERVER_DIR`) — adjust it to your test server path.

### Deploy

1. Copy `target/EasyEconomy-1.20.1_26.4.1-1.jar` into the server's `plugins/` directory
2. Restart the server (recommended) or run `/reload`
3. Default configuration and language files are generated in `plugins/EasyEconomy/`

### First Configuration

Edit `plugins/EasyEconomy/config.yml`:

```yaml
language: zh_CN

economy:
  provider: AUTO          # default: use Vault when available, fall back to the built-in currency

currency:
  id: "coin"
  display-name: "金币"
  symbol: "<gold>⛁"
  format: "%symbol%%amount%"
  decimal-places: 0
  starting-balance: 100
  max-balance: 999999999
```

Run `/shop reload` to apply changes without restarting.

---

## Commands

### Player Commands

| Command | Aliases | Permission | Description |
|---------|---------|------------|-------------|
| `/shop` | - | `easyeconomy.command.shop` | Open the main shop menu |
| `/shop buy` | - | `easyeconomy.command.buy` | Open the system buy menu (players sell to the server) |
| `/shop sell` | - | `easyeconomy.command.sell` | Open the system sell menu (players buy from the server) |
| `/shop market [keyword]` | - | `easyeconomy.command.market` | Open the player market, optionally pre-filtered |
| `/shop mailbox` | - | `easyeconomy.command.mailbox` | Open the trade mailbox |
| `/shop history` | - | `easyeconomy.command.history` | View recent trade history |
| `/shop add <price>` | - | `easyeconomy.command.add` | List the item in your main hand |
| `/shop show` | - | `easyeconomy.command.show` | Show current currency info |
| `/balance` | `bal`, `money` | `easyeconomy.balance` | Check your balance |
| `/balance <player>` | - | `easyeconomy.balance.others` | Check another player's balance |
| `/pay <player> <amount>` | - | `easyeconomy.pay` | Pay another player |
| `/trade <player>` | - | `easyeconomy.trade` | Send a trade request |
| `/trade accept` | - | `easyeconomy.trade` | Accept a trade request |
| `/trade deny` | - | `easyeconomy.trade` | Deny a trade request |
| `/trade self` | - | `easyeconomy.trade.self` | Self-trade (trading with yourself, for testing; also needs the config switch) |
| `/balancetop [limit]` | `baltop`, `moneytop` | `easyeconomy.balancetop` | View the balance leaderboard |

### Admin Commands

| Command | Permission | Description |
|---------|------------|-------------|
| `/shop reload` | `easyeconomy.command.reload` | Reload config, language, prices, and economy backend |
| `/shop price gui` | `easyeconomy.admin.price` | **Open the visual price manager** (recommended fool-proof mode, see below) |
| `/shop price set buy\|sell <price> [limit] [period]` | `easyeconomy.admin.price` | Set the system buy / sell unit price of the held item (limit optional) |
| `/shop price limit buy\|sell <limit> [period]` | `easyeconomy.admin.price` | Only change the server-wide limit of the held item |
| `/shop price remove buy\|sell` | `easyeconomy.admin.price` | Remove the held item from that shop |
| `/shop price permission buy\|sell <permission\|->` | `easyeconomy.admin.price` | Set the permission required for the held item |
| `/shop price info` | `easyeconomy.admin.price` | Show the settings of the held item in both shops |
| `/shop price list [buy\|sell] [page]` | `easyeconomy.admin.price` | List the price table |
| `/shop price import` | `easyeconomy.admin.price` | Re-import the price table from `prices.yml` |

#### Visual Price Manager (`/shop price gui`)

No commands to memorise, no YAML to edit - just click:

**Main menu** - pick a direction or edit the item in your hand

```
Row 1   [What is this]  [Price table overview]  [How to use]
Row 3         [System Buy]          [System Sell]
Row 4                   [How to use]
Row 6         [Re-import from prices.yml]  [Edit held item]  [Close]
```

**Item list** - sorted by item name, click anything to edit it

```
Row 1   [About this table]   [N items]   [Add held item]
Rows 2-5  item entries (unit price, limit and permission on each)
Row 6         [Back]  [Previous]  [Page]  [Next]  [How to use]
```

**Item editor** - every setting has its own button, changes apply instantly

```
Row 1   [Current shop]     [Item card]     [Other shop status]
Row 2   [Type exact price] [/2] [-10] [-1] [-0.1] [+0.1] [+1] [+10] [x2]
Row 3   [Limit toggle] [-10] [-1] [+1] [+10] [Prev period] [Next period] [Clear limit] [Limit status]
Row 4   [Permission card] [Set permission] [Clear permission]
Row 5   [Copy to other shop] [Remove] [Back to list] [Switch to other shop]
Row 6   [How to use]              [Back to main menu]        [Close]
```

- **Price**: `±0.1 / ±1 / ±10` fine tuning, `÷2 / ×2` to halve or double; for an exact value (e.g. `0.35`) click "Type an exact price" and type the number **in chat** (type `cancel` to abort)
- **Global limit**: one-click toggle, cap adjustable by `±1 / ±10`, period cycles through `1h / 6h / 24h / 7d`; "Clear limit" sets it to unlimited
- **Permission**: click "Set permission" and type the node in chat (e.g. `easyeconomy.shop.vip`), or clear it to allow everyone
- **Every change is written to the database immediately** - there is no save button and nothing is lost on restart
- "Copy to the other shop" syncs the current price and limit to the opposite shop in one click

> Tip: "Add held item" in the list lets you add whatever you are holding without hunting for it first.

### Permission Reference

| Permission | Default | Description |
|------------|---------|-------------|
| `easyeconomy.command.shop` | everyone | Open the main menu |
| `easyeconomy.command.buy` | everyone | System buy |
| `easyeconomy.command.sell` | everyone | System sell |
| `easyeconomy.command.market` | everyone | Player market |
| `easyeconomy.command.add` | everyone | Create a listing |
| `easyeconomy.command.mailbox` | everyone | Mailbox |
| `easyeconomy.command.history` | everyone | Trade history |
| `easyeconomy.command.show` | everyone | Currency info |
| `easyeconomy.command.reload` | OP | Reload configuration |
| `easyeconomy.balance` | everyone | Own balance |
| `easyeconomy.balance.others` | OP | Others' balance |
| `easyeconomy.pay` | everyone | Pay |
| `easyeconomy.trade` | everyone | Player trading |
| `easyeconomy.trade.self` | OP | Self-trading (trading with yourself, for testing) |
| `easyeconomy.balancetop` | everyone | Leaderboard |
| `easyeconomy.admin` | OP | Admin (includes reload, viewing others' balance, price management) |
| `easyeconomy.admin.price` | OP | Manage system shop prices and server-wide limits |
| `easyeconomy.shop.buy` / `easyeconomy.shop.sell` | - | Access to the whole system buy / sell shop (defined in `config.yml` under `trade.system-shop`) |
| `easyeconomy.discount.vip` | - | Example discount group (defined in `config.yml` under `trade.system-shop.discounts`) |

> Permissions only gate *command access*; whether a feature is open is decided by `features` in `config.yml`. **Both** must pass before a GUI opens.

---

## Configuration

All configuration lives in `plugins/EasyEconomy/`, with Chinese comments throughout.

| File | Purpose |
|------|---------|
| `config.yml` | Language, economy backend, database, taxes, cache, feature switches |
| `prices.yml` | System shop prices and discount groups |
| `gui.yml` | **Layout only**: rows, slots, materials, actions |
| `lang/zh_CN.yml` | Chinese text (default) |
| `lang/en_US.yml` | English text |

> The legacy `messages.yml` and `currency.yml` are **removed**. Messages now live in `lang/*.yml`, and currency settings moved into the `currency` node of `config.yml`. Old files can be safely deleted when upgrading.

### config.yml

```yaml
# ===== Language =====
# zh_CN (Simplified Chinese, default), en_US (English), auto (follow server locale)
language: zh_CN

# ===== Economy backend =====
economy:
  # AUTO    : default. Use Vault when available, fall back to the built-in currency
  # VAULT   : force Vault; the plugin refuses to enable if it is unavailable
  # INTERNAL: force the built-in currency, ignoring Vault
  provider: AUTO

# ===== Database =====
database:
  type: SQLITE          # SQLITE or MYSQL
  mysql:
    host: localhost
    port: 3306
    database: easyeconomy
    username: root
    password: ""
    pool-size: 10

# ===== Built-in currency (INTERNAL only) =====
currency:
  id: "coin"
  display-name: "金币"
  symbol: "<gold>⛁"
  format: "%symbol%%amount%"
  decimal-places: 0
  starting-balance: 100
  max-balance: 999999999

# ===== Trading =====
trade:
  player-trade:
    request-timeout-seconds: 60   # Request timeout
    max-distance: 0               # Max distance between traders in blocks; 0 = unlimited (default)
    tax-percent: 0.00             # Player trade tax (no tax by default)
    # The three money steps are fixed (small 1 / medium 1000 / large 100000, Shift = 10x), nothing to configure
    allow-self-trade: true        # Allow self-trading (testing only; also needs easyeconomy.trade.self)

  market:
    max-listings-per-player: 8    # Max concurrent listings per player
    listing-duration-hours: 24    # Listing lifetime
    expiry-check-minutes: 60      # Expiry sweep interval
    listing-tax-percent: 2        # Listing fee
    sale-tax-percent: 5           # Sale tax
    allow-unstackable: true       # Allow listing unstackable items (tools, armor, ...)

  system-shop:
    tax-percent: 0                # System buy tax

  history:
    max-records: 20               # Records shown by /shop history

# ===== Death Penalty =====
death-penalty:
  enabled: true
  min: 300                      # Minimum random deduction
  max: 500                      # Maximum random deduction
  ignore-creative: true         # Skip creative / spectator deaths
  exempt-permission: ""         # Permission to exempt players; empty disables it

# ===== Mailbox =====
mailbox:
  max-entries: 100

# ===== Cache (INTERNAL only) =====
cache:
  balance:
    maximum-size: 10000
  flush-interval-minutes: 5

# ===== Interface =====
gui:
  default-rows: 6
  border-item: GRAY_STAINED_GLASS_PANE
  border-name: " "

# ===== Feature switches =====
features:
  system-buy: true
  system-sell: true
  player-market: true
  player-trade: true
  mailbox: true
  trade-history: true
  balance-top: true
  pay: true

# ===== Leaderboard =====
balance-top:
  display-count: 10
```

### prices.yml

The **initial price table** for the system shop. Prices actually live in the database: the plugin imports this file once on first start, and from then on you adjust them with `/shop price` (no restart needed).

**Every entry only needs a unit price**:

```yaml
shops:
  # System buy (players sell to the server)
  buy:
    items:
      cobblestone:
        price: 0.02           # Unit price: selling 1 cobblestone earns 0.02 coins

  # System sell (players buy from the server)
  sell:
    items:
      villager_spawn_egg:
        price: 32.0           # Unit price: buying 1 villager spawn egg costs 32 coins
        permission: "easyeconomy.shop.sell.special"   # Optional per-item permission
```

| Field | Description |
|-------|-------------|
| `price` | **Unit price** (price of a single item), required, decimals allowed |
| `limit-amount` | Server-wide limit: how many items the whole server may trade inside the period, `0` = unlimited, optional |
| `limit-period` | Server-wide limit period: `30m` / `6h` / `2d` / `1w`; defaults to `config.yml` |
| `permission` | Item-level permission, optional |
| `display-name` | Custom display name, optional; defaults to the material name (auto-localized by the game client) |

> Discount / premium groups now live in `config.yml` under `trade.system-shop.discounts`; the legacy `prices.yml` section still works.

#### Using the server-wide limit

The limit is **server-wide**: once every player combined reaches the quantity cap inside the period, the server stops buying / selling that item. It keeps a busy server from being drained in one sitting (e.g. by a cobblestone generator).

```bash
# Holding diamonds: system buy price 1.0, at most 500 diamonds bought server-wide every 24 hours
/shop price set buy 1.0 500 24h

# Only change the limit, keep the price: at most 100 sold server-wide per week
/shop price limit sell 100 1w

# Remove the limit (0 means unlimited)
/shop price limit sell 0
```

The GUI shows the live "used / cap (per period)" and players get a message when the limit blocks a trade.

#### The bundled default price table

The shipped `prices.yml` is a **ready-to-use, small-to-medium survival server** price table: 95 buy entries and 92 sell entries covering building blocks, wood, crops, raw and cooked food, ores and minerals, nether/end materials, mob drops, tools and armor.

**Value anchor**: `1 coin ≈ 1 diamond ≈ 8 iron ingots ≈ 16 gold ingots ≈ 16 copper ingots ≈ 64 cobblestone`. Players convert gathered resources into coins; the shop is where those coins get recycled.

The defaults were priced against a set of **anti-arbitrage rules** (also documented in the header comment of `prices.yml`):

1. **No flipping**: the sell price is always ≥ the buy price, so buy → sell round-trips always lose money.
2. **No crafting arbitrage**: the buy price never exceeds the sum of the material prices, so "buy materials, craft, sell back" always loses money. That closes loops like smelting or baking bread and selling it back (raw iron and iron ingots are priced identically for exactly this reason).
3. **Capped markup**: the sell price never exceeds 3× the cheapest way for the player to assemble the item — the server never earns more than 3×.
4. Non-renewable resources (ingots, diamonds, netherite) and their products carry the full 3× markup; they are the server's main coin sink.

> Read the rule comment at the top of `prices.yml` before editing prices. **Raising only the buy price** of an item (e.g. diamond from 1 to 10) instantly creates a "buy diamonds → craft → sell back" money printer.

> **Upgrade note**: the old "category → item" structure and the `amount` / `reward` / `cost` fields are no longer recommended, but the plugin still auto-flattens legacy category files and converts `reward ÷ amount` into a unit price (and says so in the console).

### gui.yml

**Layout only — no text.** Titles and item names/lore are all maintained under the `gui` node in `lang/*.yml`.

```yaml
main-menu:
  rows: 6
  border:
    material: GRAY_STAINED_GLASS_PANE
  items:
    system-buy:
      slot: 20
      material: EMERALD_BLOCK
      action: "open:buy"       # open:<menu> / close / back / sort / search / prev-page / next-page
    # ...
```

Available actions:

| Action | Meaning |
|--------|---------|
| `open:main` / `open:buy` / `open:sell` / `open:market` / `open:mailbox` / `open:history` / `open:my-listings` | Navigate to a menu |
| `back` | Go up one level |
| `close` | Close the GUI |
| `prev-page` / `next-page` | Pagination |
| `sort` | Cycle the sort mode |
| `search` | Show search usage hint |
| `confirm` / `cancel` | Confirm / cancel |
| `none` | Display only, ignores clicks |

> If a menu item's `action` maps to a feature disabled in `features`, the entry is hidden automatically — no dead buttons that do nothing when clicked.

### lang/*.yml

All player-facing text, in MiniMessage syntax, with `%name%` placeholders:

```yaml
prefix: "<gold>[Economy] <reset>"

messages:
  balance-self: "<green>Your balance: <yellow>%balance%"
  pay-success: "<green>Paid <yellow>%amount% <green>to <yellow>%player%"
  feature-disabled: "<red>%feature% is currently disabled."
  # ...

feature-names:
  system-buy: "System Buy"
  player-market: "Player Market"
  # ...

gui:
  main-menu:
    title: "<dark_gray>EasyEconomy"
    items:
      system-buy:
        name: "<green>System Buy"
        lore:
          - "<gray>Sell items to the server for currency"
```

---

## Localization

| Value | Behavior |
|-------|----------|
| `zh_CN` (default) | Simplified Chinese |
| `en_US` | English |
| `auto` | Follows the server default locale: `zh*` → Chinese, otherwise English |

Shorthands are accepted too: `zh` / `cn` / `chinese` / `en` / `english`.

- Language files live in `plugins/EasyEconomy/lang/` and are extracted from the JAR on first start
- If the configured language file is missing, the plugin falls back to `zh_CN` and logs a warning — players never see raw key names
- **Adding a language**: copy `lang/en_US.yml` to `lang/<code>.yml`, translate it, and set `language` to that code
- `gui.yml` is fully decoupled from language files: one layout works with any language, and switching languages never overwrites the layout

---

## Vault Integration

### Three Economy Modes

| `economy.provider` | Behavior |
|--------------------|----------|
| `AUTO` (default) | Prefers Vault; when no usable Vault economy is detected it **degrades to the built-in currency** with a console notice and the plugin starts normally |
| `VAULT` | Forces Vault; if it is unavailable the plugin **refuses to enable** and prints exactly what to fix |
| `INTERNAL` | Forces the built-in currency, ignoring Vault even when it is installed |

### Enabling Vault

1. Install [Vault](https://www.spigotmc.org/resources/vault.34315/) plus any economy plugin (EssentialsX, CMI, Craftconomy, etc.)
2. Keep the default `provider: AUTO` (Vault is picked up automatically once installed), or set `VAULT` / `INTERNAL` as needed
3. Run `/shop reload` or restart the server

Once Vault is active:

- The plugin **stops reading and writing its own balance table**; every money operation (query, withdraw, deposit, transfer) is forwarded to the economy plugin behind Vault
- The `currency` and `cache` nodes no longer apply (formatting and caps are controlled by the other plugin)
- `/balancetop` keeps working: the plugin tracks a "player name + balance" snapshot so the leaderboard can still be shown (online players are queried live)
- System shop, player market, player trading, and `/pay` keep working — only settlement goes through Vault

### Why a Strict `VAULT` Mode Exists

`AUTO` silently falls back to the internal currency when Vault breaks. That is convenient for a single-server setup, but on a multi-server network sharing EssentialsX balances it means players suddenly see a balance that appeared from nowhere.

Use `VAULT` when Vault is mandatory: without a working Vault economy the plugin **refuses to start** and says why, instead of quietly switching to a different ledger.

### Upgrading from an Older Config

Older `config.yml` files carry `economy.provider: INTERNAL`. That is an explicit choice, so it is **never rewritten automatically** (avoiding a silent switch of where balances live). Change it to `AUTO` or `VAULT` to enable Vault; the console also reports the active mode.

### Items Are Independent of Economy

Regardless of the economy backend, **items are always managed by this plugin**: listing, mailbox, and trade-GUI item data is stored in this plugin's database, fully decoupled from currency. Switching economy backends at any time never loses items.

---

## Feature Switches

Each feature can be toggled independently in the `features` node of `config.yml`:

| Switch | Effect when disabled |
|--------|----------------------|
| `system-buy` | System buy GUI unavailable, main-menu entry hidden, settlement rejected |
| `system-sell` | System sell GUI unavailable, main-menu entry hidden, settlement rejected |
| `player-market` | Listing and browsing disabled, `/shop add` rejected, expiry sweep paused |
| `player-trade` | `/trade` unavailable; requests cannot be sent or accepted |
| `mailbox` | Mailbox unavailable; items that don't fit the inventory drop instead |
| `trade-history` | Trade history unavailable |
| `balance-top` | `/balancetop` unavailable |
| `pay` | `/pay` unavailable |

Disabling is **defence in depth**: the GUI entry is hidden, and both the command layer and the transaction settlement layer re-check the switch, so players cannot bypass it through any other path.

---

## API Reference

### EasyEconomyAPI

Main API class for external plugins. Every money operation automatically follows the active economy backend (internal or Vault):

```java
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;

public class YourPlugin {
    private final EasyEconomyAPI api = EasyEconomyAPI.getInstance();

    public void example() {
        // Active backend: INTERNAL or VAULT
        String provider = api.getProviderName();

        double balance = api.getBalance(playerUuid);
        boolean hasEnough = api.has(playerUuid, 1000.0);
        boolean success = api.withdraw(playerUuid, 500.0, "purchase");

        // Returns the amount actually deposited (respects the balance cap)
        double deposited = api.deposit(playerUuid, 200.0, "reward");

        boolean transferred = api.transfer(fromUuid, toUuid, 100.0, "trade");

        String formatted = api.format(1234.5);           // "⛁1,234"
        String withName = api.formatWithName(1234.5);    // "1,234 金币"
    }
}
```

> `deposit` returns the actually-credited amount rather than a boolean, so callers can compensate when a balance cap truncates the deposit.

### Events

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
    }

    @EventHandler
    public void onTradeComplete(TradeCompleteEvent event) {
        TradeType type = event.getTradeType();
        UUID buyer = event.getBuyer();
        UUID seller = event.getSeller();
        String item = event.getItemType();
        double price = event.getPrice();
        double tax = event.getTax();      // Tax actually deducted for this trade
    }
}
```

### TradeListener

```java
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;
import net.sakurain.mc.easyeconomy.api.events.TradeListener;
import org.bukkit.entity.Player;

public class CustomTradeListener implements TradeListener {

    @Override
    public void onPlayerTrade(Player buyer, Player seller, String itemType, int amount, long price) { }

    @Override
    public void onSystemBuy(Player seller, String itemType, int amount, long reward) { }

    @Override
    public void onSystemSell(Player buyer, String itemType, int amount, long cost) { }
}

EasyEconomyAPI.getInstance().registerTradeListener(new CustomTradeListener());
```

---

## Performance

### Strategy

- **In-memory cache**: balances held in a concurrent map, O(1) access
- **Dirty tracking**: only modified balances enter the write queue, flushed in batches of 200
- **Scheduled async flush**: every 5 minutes by default, plus a **synchronous flush on shutdown**
- **HikariCP**: efficient connection management (SQLite uses pool size 1 with WAL enabled)
- **Lazy GUI loading**: items are built only when a menu opens
- **Layout/text separation**: `gui.yml` holds layout only, so changing language never rebuilds configuration

### Targets

| Metric | Target | Implementation |
|--------|--------|----------------|
| Balance lookup | O(1) | Concurrent map lookup |
| Balance update | O(1) | In-memory change + dirty enqueue |
| DB writes | Batched | Every 5 min / 200 per batch |
| GUI open | < 50ms | Cached layout |
| Market list load | < 100ms | Paginated queries |

### Database Schema

```sql
-- Player balances (only when economy.provider = INTERNAL)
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
    item_data TEXT,                    -- Base64 item byte stream (full NBT)
    price DOUBLE NOT NULL,
    post_time TIMESTAMP NOT NULL,
    status VARCHAR(16) DEFAULT 'ACTIVE'
);

-- Trade records
CREATE TABLE trade_records (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    trade_type VARCHAR(16) NOT NULL,
    buyer VARCHAR(36), buyer_name VARCHAR(16),
    seller VARCHAR(36), seller_name VARCHAR(16),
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
    item_data TEXT,
    currency_amount DOUBLE,
    received BOOLEAN DEFAULT FALSE,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
```

**About `item_data`**: earlier versions stored only `item_type` (the material name), so enchantments, durability, and custom names were lost when a listing expired and returned. Items are now serialized with `ItemStack.serializeAsBytes()`, Base64-encoded, and stored in `item_data`, so items round-trip **exactly**.

**Automatic migration**: on startup the database layer checks whether `player_listings` and `mailbox` have an `item_data` column and runs `ALTER TABLE ... ADD COLUMN` if missing. Old databases need no manual changes; legacy rows (with `item_data` NULL) fall back to `item_type` + `item_amount`.

---

## Troubleshooting

### Build Failures

**Problem**: Maven cannot resolve `VaultAPI`
```bash
# JitPack needs network access; clear the cache and retry
rm -rf ~/.m2/repository/com/github/MilkBowl
mvn clean install
```

### Runtime Issues

**Problem**: Plugin fails to enable with a database error

- Check the database settings in `config.yml`
- SQLite: ensure `plugins/EasyEconomy/` is writable
- MySQL: verify credentials and that the database exists

**Problem**: Balances lost after a restart

- The plugin flushes synchronously on shutdown; the log should show `BalanceManager` persistence entries
- **Never use `kill -9`** on the server — `onDisable` will not run
- Verify the database file or connection is healthy

**Problem**: Vault is configured but balances look like the internal currency

- Search the console for the `economy.provider` warning
- Confirm Vault is installed *and* an economy plugin is registered
- Run `/shop reload` and check again

**Problem**: `/balancetop` shows nothing (or an empty list)

- The leaderboard is based on the balances this server has seen; under Vault only players who joined this server are tracked
- Run `/balancetop` again after a player has joined once (their snapshot is written on join)
- Or `features.balance-top` is set to `false`

**Problem**: Players could see a GUI but items got stolen (older versions)

- Fixed by a unified `GuiHandler` dispatch: clicks are cancelled first at `LOWEST` priority and only dispatched for the top inventory, so preview items can no longer be dragged out

### Performance Issues

**Problem**: GUIs open slowly

- Trim the number of items in `prices.yml`
- Raise the relevant `cache` limits
- Check server TPS with `/spark tps`

**Problem**: Database connection timeouts

- MySQL: increase `database.mysql.pool-size`
- Check network latency to the database host

---

## Contributing

1. Fork the repository
2. Create a branch: `git checkout -b feature/your-feature`
3. Make changes and build: `mvn clean package`
4. Commit: `git commit -m 'feat: add new feature'`
5. Push and open a Pull Request

### Pre-Submit Checklist

- [ ] `mvn clean package` succeeds
- [ ] New features honour a `Feature` switch (if they are toggleable trade features)
- [ ] All player-facing text added to **both** `lang/zh_CN.yml` and `lang/en_US.yml`
- [ ] New config options added to `config.yml` **with Chinese comments**
- [ ] Money operations go through `plugin.getEconomy()`, never `BalanceManager` directly (otherwise Vault mode breaks)
- [ ] No API introduced that does not exist in 1.20.1 (it would break single-JAR compatibility)

### Code Style

| Item | Convention | Example |
|------|------------|---------|
| Classes | PascalCase | `BalanceManager.java` |
| Methods | camelCase | `getBalance`, `deposit` |
| Variables | camelCase | `playerBalance`, `maxListings` |
| Constants | SCREAMING_SNAKE_CASE | `DEFAULT_TIMEOUT` |
| Packages | lowercase | `net.sakurain.mc.easyeconomy` |

---

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).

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

## Acknowledgements

- [PaperMC](https://papermc.io/) - High-performance Minecraft server
- [Adventure](https://kyori.adventure/) - Text formatting library
- [Vault](https://github.com/MilkBowl/VaultAPI) - Unified economy interface
- [HikariCP](https://github.com/brettwooldridge/HikariCP) - JDBC connection pool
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
