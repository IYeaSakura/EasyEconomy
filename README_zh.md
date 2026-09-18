# EasyEconomy

<div align="center">

[![Java](https://img.shields.io/badge/Java-25-007396?logo=openjdk)](https://openjdk.org/)
[![PaperMC](https://img.shields.io/badge/PaperMC-26.1.2--26.2-004B8D?logo=minecraft)](https://papermc.io/)
[![Maven](https://img.shields.io/badge/Maven-3.9-C71A36?logo=apache-maven)](https://maven.apache.org/)
[![SQLite](https://img.shields.io/badge/SQLite-3-003B57?logo=sqlite)](https://www.sqlite.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql)](https://www.mysql.com/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

一款为 PaperMC 26.x 服务器开发的高性能、高可配置性虚拟货币经济插件。

[功能特性](#功能特性) | [兼容性](#兼容性) | [技术栈](#技术栈) | [项目结构](#项目结构) | [快速开始](#快速开始) | [指令列表](#指令列表) | [配置文件](#配置文件) | [API 参考](#api-参考) | [性能优化](#性能优化) | [故障排除](#故障排除) | [贡献指南](#贡献指南) | [许可证](#许可证)

</div>

---

## 功能特性

### 虚拟货币系统
- 可配置货币名称、符号、格式和小数位
- 内存缓存余额，O(1) 读写性能
- 每 5 分钟异步批量持久化到数据库
- 脏数据追踪，最小化数据库写入
- 新玩家自动发放初始余额
- 单玩家余额上限

### 系统商店
- 分类商店组织（农作物、矿物、建材等）
- 权限控制商店分类
- 基于权限组的折扣/溢价系统（VIP、SVIP）
- 左键单次交易，右键最大量交易
- 可配置物品价格和数量

### 玩家市场
- 浏览所有活跃玩家挂单
- 按物品名称或卖家名称搜索
- 按时间、价格、数量排序
- 分页浏览支持
- "我的挂单"管理界面
- 一键下架挂单
- 自动过期处理，物品退回信箱

### 玩家交易 (/trade)
- 向附近玩家发送交易请求
- 接受或拒绝 incoming 请求
- 超时保护（默认 60 秒）
- 距离限制（默认 10 格）
- 双方确认交易界面
- 支持物品和货币交换
- 取消时自动回滚

### 信箱系统
- 离线交易收益投递
- 货币自动聚合
- 取消或过期挂单物品退回
- 可配置每玩家最大条目数

### 余额排行榜
- `/balancetop` 指令显示富豪榜
- 可配置显示数量
- 异步数据库查询

### 开发者 API
- `EasyEconomyAPI` 外部插件集成接口
- `BalanceUpdateEvent` 余额变更事件
- `TradeCompleteEvent` 交易完成事件
- `TradeListener` 自定义交易处理接口

---

## 兼容性

### 核心支持矩阵

| 服务器核心 | 版本 | 支持状态 | 说明 |
|------------|------|----------|------|
| **Paper** | 26.1.2 – 26.2 | ✅ 完全支持 | 主要目标；基于 `paper-api:26.1.2.build.74-stable` 编译 |
| **Purpur** | 26.1.2 – 26.2 | ✅ 完全支持 | Paper 的直接替代品，无需任何改动 |
| **Folia** | 任意 | ❌ 不支持 | 原因见下文 |
| Spigot / CraftBukkit | 任意 | ❌ 不支持 | Paper 硬分叉后仅支持 Paper API（Adventure、Paper 调度器） |

### 详细说明

- **要求 Java 25（LTS）** — 整个 Paper 26.x 系列需要 Java 25；旧版本 Java 会在启动时报 `UnsupportedClassVersionError`。
- **`api-version: '26.1.2'`** — 插件可同时加载于 Paper 26.1.2 与 26.2 服务器。声明最低支持的 API 版本可保证 26.x 系列内的向前兼容。
- **基于最低支持版本的 stable 构建编译**（`26.1.2.build.74-stable`），不会意外使用 26.2 独占的新 API —— 同一个 JAR 保证可在 26.2 上加载。
- **仅使用 Paper 调度器** — 所有异步任务均通过 `AsyncScheduler` / `GlobalRegionScheduler` 执行（不使用旧版 `Bukkit.getScheduler()`），这是 26.x 上向前兼容的推荐做法。

### 为什么不支持 Folia？

Folia 的区域化多线程对插件有额外要求，而本插件目前不满足：

- 未声明 `folia-supported: true` —— Folia 会拒绝加载本插件。
- 玩家交易系统允许两名玩家共享同一会话并修改对方背包。在 Folia 上这两名玩家可能处于不同区域（Region）并行 tick，会话状态和背包操作需要按区域同步（这是一次不小的重构）。

上述调度器迁移是第一步；完整的 Folia 支持将作为后续工作。

---

## 技术栈

### 核心技术

| 类别 | 技术 | 版本 |
|------|------|------|
| 语言 | Java | 25 LTS |
| 服务器 API | PaperMC API | 26.1.2.build.74-stable（可运行于 26.1.2 与 26.2） |
| 构建工具 | Maven | 3.9.x |
| 数据库（默认） | SQLite | 3.x |
| 数据库（可选） | MySQL | 8.x |
| 连接池 | HikariCP | 5.1.0 |

### 附加库

- **Adventure API**: MiniMessage 文本格式化
- **Paper 调度器**: `AsyncScheduler` / `GlobalRegionScheduler` 异步任务管理（面向 Folia 前向兼容，不使用旧版 `Bukkit.getScheduler()`）
- **MySQL Connector**: 可选 MySQL 数据库支持

---

## 项目结构

```
EasyEconomy/
├── src/
│   └── main/
│       ├── java/net/sakurain/mc/easyeconomy/
│       │   ├── EasyEconomy.java              # 主插件类
│       │   ├── api/                           # 公共 API 层
│       │   │   ├── EasyEconomyAPI.java       # 主 API 入口
│       │   │   ├── ShopAPI.java               # 旧版 API（已弃用）
│       │   │   └── events/                    # 事件类
│       │   │       ├── BalanceUpdateEvent.java    # 余额变更事件
│       │   │       ├── TradeCompleteEvent.java    # 交易完成事件
│       │   │       └── TradeListener.java         # 交易监听器接口
│       │   ├── command/                       # 指令处理器
│       │   │   ├── BalanceCommand.java        # /balance 指令
│       │   │   ├── BalanceTopCommand.java     # /balancetop 指令
│       │   │   ├── CommandManager.java        # /shop Tab 补全
│       │   │   ├── EconomyTabCompleter.java   # 经济指令 Tab 补全
│       │   │   ├── PayCommand.java            # /pay 指令
│       │   │   ├── ShopCommand.java           # /shop 指令
│       │   │   └── TradeCommand.java          # /trade 指令
│       │   ├── config/                        # 配置管理
│       │   │   ├── ConfigManager.java         # 配置加载器
│       │   │   ├── MessageManager.java        # 消息格式化
│       │   │   └── YamlConfig.java            # YAML 配置包装器
│       │   ├── currency/                      # 货币系统
│       │   │   ├── BalanceManager.java        # 余额缓存和持久化
│       │   │   └── Currency.java              # 货币配置
│       │   ├── database/                      # 数据库层
│       │   │   ├── dao/                       # 数据访问对象
│       │   │   │   ├── BalanceDAO.java        # 余额数据库操作
│       │   │   │   ├── MailboxDAO.java        # 信箱数据库操作
│       │   │   │   ├── PlayerListingDAO.java  # 挂单数据库操作
│       │   │   │   └── TradeRecordDAO.java    # 交易记录操作
│       │   │   ├── impl/                      # 数据库实现
│       │   │   │   ├── MySQLDatabase.java     # MySQL with HikariCP
│       │   │   │   └── SQLiteDatabase.java    # SQLite with WAL mode
│       │   │   ├── DatabaseManager.java       # 数据库协调器
│       │   │   └── DatabaseType.java          # 数据库类型枚举
│       │   ├── gui/                           # GUI 系统
│       │   │   ├── AbstractGUI.java           # 基础 GUI 类（旧版）
│       │   │   ├── ConfigurableGUI.java       # 可配置 GUI 基类
│       │   │   ├── GuiLayoutManager.java      # GUI 布局加载器
│       │   │   ├── GUIManager.java            # GUI 状态管理器
│       │   │   ├── ShopBuyGUI.java            # 系统收购 GUI
│       │   │   ├── ShopConfirmGUI.java        # 购买确认 GUI
│       │   │   ├── ShopHistoryGUI.java        # 交易历史 GUI
│       │   │   ├── ShopMailboxGUI.java        # 信箱 GUI
│       │   │   ├── ShopMainGUI.java           # 主菜单 GUI
│       │   │   ├── ShopMyListingsGUI.java     # 我的挂单 GUI
│       │   │   ├── ShopPlayerGUI.java         # 玩家市场 GUI
│       │   │   └── ShopSellGUI.java           # 系统出售 GUI
│       │   ├── listener/                      # 事件监听器
│       │   │   ├── InventoryClickListener.java    # GUI 点击处理器
│       │   │   ├── InventoryDragListener.java     # GUI 拖拽阻止
│       │   │   └── PlayerJoinListener.java        # 玩家加入/退出处理器
│       │   ├── model/                         # 数据模型
│       │   │   ├── ListingStatus.java         # 挂单状态枚举
│       │   │   ├── MailboxEntry.java          # 信箱条目模型
│       │   │   ├── MailboxType.java           # 信箱类型枚举
│       │   │   ├── PlayerListing.java         # 玩家挂单模型
│       │   │   ├── TradeRecord.java           # 交易记录模型
│       │   │   └── TradeType.java             # 交易类型枚举
│       │   ├── shop/                          # 商店系统
│       │   │   └── PriceManager.java          # 价格计算（含折扣）
│       │   ├── task/                          # 定时任务
│       │   │   └── ExpiredListingTask.java    # 过期挂单处理器
│       │   ├── trade/                         # 玩家交易系统
│       │   │   ├── TradeGUI.java              # 交易界面
│       │   │   └── TradeManager.java          # 交易会话管理器
│       │   ├── transaction/                   # 交易处理
│       │   │   ├── TransactionManager.java    # 交易协调器
│       │   │   └── TransactionResult.java     # 交易结果包装器
│       │   └── util/                          # 工具类
│       │       ├── InventoryUtil.java         # 背包操作
│       │       ├── ItemUtil.java              # 物品序列化
│       │       ├── StringUtil.java            # 文本格式化
│       │       └── TimeUtil.java              # 时间格式化
│       └── resources/
│           ├── config.yml                     # 主配置
│           ├── currency.yml                   # 货币设置（已弃用）
│           ├── gui.yml                        # GUI 布局配置
│           ├── messages.yml                   # 消息配置
│           ├── plugin.yml                     # 插件元数据
│           └── prices.yml                     # 商店价格配置
├── LICENSE                                    # MIT 许可证
├── pom.xml                                    # Maven 构建配置
└── README.md                                  # 本文件
```

---

## 快速开始

### 前置要求

- **Java**: 25 LTS 或更高
- **Maven**: 3.9.x 或更高
- **PaperMC 服务器**: 26.1.2 或更高

### 安装

```bash
# 克隆仓库
git clone https://github.com/IYeaSakura/EasyEconomy.git
cd EasyEconomy

# 构建插件
mvn clean package

# JAR 文件将生成在:
# target/easyeconomy-1.0.0-SNAPSHOT.jar
```

### 服务器部署

1. 复制 `target/easyeconomy-1.0.0-SNAPSHOT.jar` 到 PaperMC 服务器的 `plugins/` 目录
2. 重启服务器或运行 `/reload`
3. 插件将在 `plugins/EasyEconomy/` 生成默认配置文件

### 首次配置

编辑 `plugins/EasyEconomy/config.yml`:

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

## 指令列表

### 玩家指令

| 指令 | 别名 | 权限 | 描述 |
|------|------|------|------|
| `/shop` | - | `easyeconomy.command.shop` | 打开商店主菜单 |
| `/shop buy` | - | `easyeconomy.shop.buy` | 打开系统收购 GUI |
| `/shop sell` | - | `easyeconomy.shop.sell` | 打开系统出售 GUI |
| `/shop market` | `ah`, `market` | `easyeconomy.shop.market` | 打开玩家市场 GUI |
| `/shop mailbox` | `mail` | `easyeconomy.shop.mailbox` | 打开交易信箱 |
| `/shop history` | - | `easyeconomy.shop.history` | 查看交易历史 |
| `/shop add <价格>` | - | `easyeconomy.command.add` | 将手中物品上架市场 |
| `/balance` | `bal`, `money` | `easyeconomy.balance` | 查看余额 |
| `/balance <玩家>` | - | `easyeconomy.balance.others` | 查看他人余额 |
| `/pay <玩家> <金额>` | - | `easyeconomy.pay` | 转账给玩家 |
| `/trade <玩家>` | - | `easyeconomy.trade` | 发送交易请求 |
| `/trade accept` | - | `easyeconomy.trade` | 接受交易请求 |
| `/trade deny` | - | `easyeconomy.trade` | 拒绝交易请求 |
| `/balancetop` | `baltop` | `easyeconomy.balancetop` | 查看余额排行榜 |

### 管理员指令

| 指令 | 权限 | 描述 |
|------|------|------|
| `/shop reload` | `easyeconomy.command.reload` | 重载所有配置 |

---

## 配置文件

### config.yml

主插件配置:

```yaml
# 数据库设置
database:
  type: SQLITE          # SQLITE 或 MYSQL
  mysql:
    host: localhost
    port: 3306
    database: easyeconomy
    username: root
    password: ""
    pool-size: 10

# 货币设置
currency:
  id: "coin"
  display-name: "金币"
  symbol: "&6⛁"
  format: "%symbol%%amount%"
  decimal-places: 0
  starting-balance: 100
  max-balance: 999999999

# 交易设置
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

# 缓存设置
cache:
  balance:
    maximum-size: 10000
    expire-minutes: 30
  listing:
    maximum-size: 5000
    expire-minutes: 5
  flush-interval-minutes: 5

# GUI 设置
gui:
  default-rows: 6
  border-item: GRAY_STAINED_GLASS_PANE
  border-name: " "

# 功能开关
features:
  system-shop: true
  player-market: true
  player-trade: true
  mailbox: true
  trade-history: true
  balance-top: true
```

### prices.yml

商店价格配置（含分类和折扣）:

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
    buy-multiplier: 1.1    # VIP 多卖 10%
    sell-multiplier: 0.9   # VIP 少花 10%
```

### gui.yml

GUI 布局配置:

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
    # ... 更多物品
```

### messages.yml

所有插件消息（MiniMessage 格式）:

```yaml
prefix: "<gold>[商店] <reset>"

messages:
  balance-self: "<green>你的余额: <yellow>%balance%"
  pay-success: "<green>成功转账 <yellow>%amount% <green>给 <yellow>%player%"
  # ... 更多消息
```

---

## API 参考

### EasyEconomyAPI

外部插件集成主 API 类:

```java
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;

public class YourPlugin {
    private final EasyEconomyAPI api = EasyEconomyAPI.getInstance();

    public void example() {
        // 获取玩家余额
        double balance = api.getBalance(playerUuid);

        // 检查玩家是否有足够货币
        boolean hasEnough = api.has(playerUuid, 1000.0);

        // 扣除货币
        boolean success = api.withdraw(playerUuid, 500.0, "购买原因");

        // 存入货币
        double deposited = api.deposit(playerUuid, 200.0, "奖励原因");

        // 玩家间转账
        boolean transferred = api.transfer(fromUuid, toUuid, 100.0, "交易");

        // 格式化货币显示
        String formatted = api.format(1234.5);           // "⛁1,234"
        String withName = api.formatWithName(1234.5);    // "1,234 金币"
    }
}
```

### 事件

监听经济事件:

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

        // 你的逻辑
    }

    @EventHandler
    public void onTradeComplete(TradeCompleteEvent event) {
        TradeType type = event.getTradeType();
        UUID buyer = event.getBuyer();
        UUID seller = event.getSeller();
        String item = event.getItemType();
        double price = event.getPrice();

        // 你的逻辑
    }
}
```

### TradeListener

自定义交易处理:

```java
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;
import net.sakurain.mc.easyeconomy.api.events.TradeListener;
import org.bukkit.entity.Player;

public class CustomTradeListener implements TradeListener {

    @Override
    public void onPlayerTrade(Player buyer, Player seller, String itemType, int amount, long price) {
        // 玩家交易自定义逻辑
    }

    @Override
    public void onSystemBuy(Player seller, String itemType, int amount, long reward) {
        // 系统收购自定义逻辑
    }

    @Override
    public void onSystemSell(Player buyer, String itemType, int amount, long cost) {
        // 系统出售自定义逻辑
    }
}

// 注册监听器
EasyEconomyAPI.getInstance().registerTradeListener(new CustomTradeListener());
```

---

## 性能优化

### 优化策略

- **内存缓存**: 所有余额存储在 ConcurrentHashMap 中，O(1) 访问
- **脏数据追踪**: 仅被修改的余额写入数据库
- **异步批量写入**: 每 5 分钟批量写入数据库
- **HikariCP 连接池**: 高效数据库连接管理
- **SQLite WAL 模式**: 优化并发读取
- **GUI 懒加载**: 物品仅在 GUI 打开时加载

### 性能指标

| 指标 | 目标 | 实现方式 |
|------|------|----------|
| 余额查询 | O(1) | ConcurrentHashMap 查找 |
| 余额更新 | O(1) | 内存修改 + 脏标记 |
| 数据库写入 | 批量 | 每 5 分钟或关闭时 |
| GUI 打开 | < 50ms | 缓存配置 |
| 市场列表加载 | < 100ms | 分页数据库查询 |

### 数据库结构

```sql
-- 玩家余额
CREATE TABLE player_balances (
    player_uuid VARCHAR(36) PRIMARY KEY,
    balance DOUBLE NOT NULL DEFAULT 0,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 玩家挂单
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

-- 交易记录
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

-- 信箱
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

## 故障排除

### 构建失败

**问题**: Maven 构建失败，依赖解析错误

**解决方案**:
```bash
# 清除本地 Maven 缓存
rm -rf ~/.m2/repository/net/sakurain
mvn clean install
```

### 运行时问题

**问题**: 插件启用失败，数据库错误

**解决方案**:
- 检查 `config.yml` 中的数据库配置
- SQLite: 确保 `plugins/EasyEconomy/` 目录可写
- MySQL: 验证连接凭据和数据库存在

**问题**: 重启后余额未保存

**解决方案**:
- 检查服务器日志中的 "BalanceManager shutdown" 消息
- 验证数据库文件存在于 `plugins/EasyEconomy/`
- 确保正确关闭服务器（非强制杀死）

### 性能问题

**问题**: GUI 打开缓慢

**解决方案**:
- 减少 `prices.yml` 中的物品数量
- 增加 `cache.listing.expire-minutes` 值
- 使用 `/spark tps` 检查服务器 TPS

**问题**: 数据库连接超时

**解决方案**:
- MySQL: 增加配置中的 `pool-size`
- 检查到数据库服务器的网络延迟
- 验证数据库配置中的 HikariCP 设置

---

## 贡献指南

欢迎贡献。请遵循以下工作流程：

1. Fork 仓库
2. 创建功能分支: `git checkout -b feature/your-feature`
3. 遵循代码风格指南进行更改
4. 构建和测试: `mvn clean package`
5. 提交: `git commit -m 'feat: add new feature'`
6. 推送: `git push origin feature/your-feature`
7. 打开 Pull Request

### 代码质量要求

提交 PR 前:

- [ ] 代码编译无警告
- [ ] 所有新功能已文档化
- [ ] 配置选项已添加到默认配置
- [ ] 消息已添加到 `messages.yml`
- [ ] 无硬编码字符串（使用 MessageManager）

### 代码风格

| 项目 | 约定 | 示例 |
|------|------|------|
| 类 | PascalCase | `BalanceManager.java` |
| 方法 | camelCase | `getBalance`, `deposit` |
| 变量 | camelCase | `playerBalance`, `maxListings` |
| 常量 | SCREAMING_SNAKE_CASE | `DEFAULT_TIMEOUT`, `MAX_BALANCE` |
| 包 | lowercase | `net.sakurain.mc.easyeconomy` |

---

## 许可证

本项目采用 MIT 许可证。详见 [LICENSE](LICENSE) 文件。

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

## 致谢

本项目基于以下开源项目构建:

- [PaperMC](https://papermc.io/) - 高性能 Minecraft 服务器
- [Adventure](https://kyori.adventure/) - 文本格式化库
- [HikariCP](https://github.com/brettwooldridge/HikariCP) - 数据库连接池
- [SQLite](https://www.sqlite.org/) - 嵌入式数据库引擎
- [MySQL](https://www.mysql.com/) - 关系型数据库管理系统

---

## 联系方式

- **作者**: Yuyang.Wang
- **邮箱**: [Yae_SakuRain@outlook.com](mailto:Yae_SakuRain@outlook.com)
- **GitHub**: [https://github.com/IYeaSakura](https://github.com/IYeaSakura)
- **仓库**: [https://github.com/IYeaSakura/EasyEconomy](https://github.com/IYeaSakura/EasyEconomy)

---

<p align="center">
  Made by Yuyang.Wang
</p>
