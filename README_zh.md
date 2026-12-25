# EasyEconomy

<div align="center">

[![Java](https://img.shields.io/badge/Java-17+-007396?logo=openjdk)](https://openjdk.org/)
[![PaperMC](https://img.shields.io/badge/PaperMC-1.20.1--26.4.1-004B8D?logo=minecraft)](https://papermc.io/)
[![Maven](https://img.shields.io/badge/Maven-3.9-C71A36?logo=apache-maven)](https://maven.apache.org/)
[![SQLite](https://img.shields.io/badge/SQLite-3-003B57?logo=sqlite)](https://www.sqlite.org/)
[![MySQL](https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql)](https://www.mysql.com/)
[![Vault](https://img.shields.io/badge/Vault-compatible-brightgreen)](https://github.com/MilkBowl/VaultAPI)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

一款面向 PaperMC / Purpur **1.20.1 – 26.4.1** 的高性能、高可配置性虚拟货币经济插件。
单 JAR 覆盖全部版本、可选对接 Vault 经济体系、所有交易功能独立开关、内置中英双语。

[功能特性](#功能特性) | [兼容性](#兼容性) | [技术栈](#技术栈) | [项目结构](#项目结构) | [快速开始](#快速开始) | [指令列表](#指令列表) | [配置文件](#配置文件) | [多语言](#多语言) | [Vault 对接](#vault-对接) | [功能开关](#功能开关) | [API 参考](#api-参考) | [性能优化](#性能优化) | [故障排除](#故障排除) | [贡献指南](#贡献指南) | [许可证](#许可证)

</div>

---

## 功能特性

### 虚拟货币系统
- 可配置货币名称、符号、格式和小数位，符号支持 MiniMessage 颜色
- 内存缓存余额，O(1) 读写性能
- 定时异步批量持久化（默认 5 分钟），关服时**同步强制落库**，不丢余额
- 脏数据追踪，只写被修改过的账户
- 新玩家自动发放初始余额，支持单账户余额上限
- 余额缓存容量上限，超出后离线玩家自动落库并移出内存

### 经济来源可插拔（内置 / Vault）
- **默认走 Vault**：`economy.provider: AUTO`，检测到可用的 Vault 经济就用它（EssentialsX、CMI、Craftconomy 等）
- Vault 未安装或没有已启用的经济插件时，**自动退化为内置货币系统**，控制台给出提示，插件照常启动
- `economy.provider: VAULT` —— 强制使用 Vault；不可用时**拒绝启用插件**，避免玩家余额被悄悄切到另一个来源
- `economy.provider: INTERNAL` —— 强制使用内置货币，即使装了 Vault 也完全不使用
- 物品始终由本插件管理，与货币来源解耦，随时切换经济来源不会丢物品

### 系统商店
- 系统收购（玩家把物品卖给系统）与系统出售（玩家用货币向系统购买）**各自独立开关**
- **价格表存在数据库里，改价不再改 YAML**：管理员**手持物品**执行 `/shop price` 指令即可新增、修改、移除单价与限购，改完立即生效、重启不丢
- 每个物品**只需一个单价**（单个物品的价格），不再有"每笔多少个"的 `amount` 字段
- **物品单层平铺**，不再有"分类 → 物品"的中间层级，界面按每页 28 个分页展示
- 商店级权限控制整个商店，单个物品还可另设权限
- 基于权限组的折扣/溢价系统（VIP、SVIP）
- **左键 1 个 / 右键 1 组 / 中键整个背包**：
  - 左键：买 / 卖 **1 个**
  - 右键：买 / 卖 **1 组**（按物品最大堆叠数，通常 64，雪球与末影珍珠 16，工具装备 1）
  - 中键：系统收购 = 把背包里该物品**全部**卖给系统；系统出售 = 在余额与背包空间允许的范围内**尽量多买**
- **全服限购**：可按小时 / 天 / 周设置周期，周期内**全服**累计交易数量达到上限后该物品暂停交易（上限数量填 0 表示不限制）
- 可配置收购税率

### 玩家市场
- 浏览所有活跃玩家挂单，支持站内搜索、排序、分页
- 按时间 / 价格 / 数量排序，排序方式可在界面循环切换
- "我的挂单"管理界面，一键下架
- 挂单手续费与成交税率分开配置
- 到期自动下架，物品退回信箱
- 挂单保存**完整物品数据**（NBT、附魔、耐久、自定义名称），不再只存材质名
- **工具、装备等不可堆叠物品也能上架**（`trade.market.allow-unstackable`，默认开启），附魔与耐久原样保留
- 挂单代表**整组出售**（主手那一摞全部挂出去），所以界面只显示**总价**，不显示单价

### 玩家交易 (/trade)
- 向任意玩家（默认不限距离，跨世界也可以）发送交易请求，支持接受 / 拒绝
- **被请求方在聊天栏里直接点【接受】/【拒绝】**，和 EasyTP 的 TPA 一样，无需输入指令、不会弹出界面
- 超时保护（默认 60 秒，双方都会收到超时提示）
- 支持**货币交易**与**以物易物**，也可以两者混合（例如 A 给 500 币换 B 的 3 组钻石）
- **货币分三档，用不同材质表示金额量级**（显示名**不使用物品原名**，避免被误当成真实金锭）：

  | 材质 | 显示名 | 一档金额 | 说明 |
  |------|--------|----------|------|
  | 金粒 | `金粒 · 1 金币` | 1 | 小额，适合零头 |
  | 金锭 | `金锭 · 1000 金币` | 1000 | 中额 |
  | 金块 | `金块 · 100000 金币` | 100000 | 大额 |

  左键加一档、右键减一档、**Shift 点击为 10 倍**；**报价不允许超过自己的余额**，加到上限会自动截断并提示
- **悬停信息**：三档图标只留三行——**已放入**、**余额 → 交易后**、以及这一格的**点击方式**（左键 +1 / 右键 -1 / Shift ×10）。更长的规则（报价上限等）统一写在「准备」按钮上，不在每个格子里重复
  - 「自己报价」那颗绿宝石才是完整汇总：当前余额、已放入货币、交易后余额（只计算自己付出的部分）
  - 对方的报价位是一颗**绿宝石**，悬停可查看**对方余额**与**对方出价**；对方没出钱时显示「对方未出价」
- **界面布局**（6 行 9 列，左右镜像对称，中间一列竖排倒计时把两侧隔开）：

  ```
  列 0        列 1-3            列 4          列 5-7         列 8
  [己方头颅]  [灰] [灰] [灰]   [倒计时]   [灰] [灰] [灰]  [对方头颅]
  [己方准备]  [己方物品 1-3]   [倒计时]   [对方物品 1-3]  [对方准备]
  [灰]        [己方物品 4-6]   [倒计时]   [对方物品 4-6]  [灰]
  [灰]        [己方物品 7-9]   [倒计时]   [对方物品 7-9]  [灰]
  [灰] [灰]   [己方报价] [灰]  [倒计时]   [灰] [对方报价] [灰] [灰]
  [灰] [金粒] [金锭] [金块] [灰] [灰] [灰] [灰] [取消交易]
  ```

  - 顶部两张**玩家头颅信息卡**直接显示头像、名字、**余额**、**出价**与**准备状态**，不用悬停就能看清双方情况
  - **中间一列竖排倒计时**：5 格，等待时整体为粉色，开始后**自上而下逐个变绿**，正中一格显示剩余秒数；它同时充当左右两侧的分界线
  - 双方各 **9 格**物品区（3 行 × 3 列），右侧为只读展示
  - **绿宝石 = 报价**：悬停显示余额、已放入金额与交易后余额
  - **准备状态那格就是开关**：未准备为红色、已准备为绿色，点击切换，位置就在己方头颅正下方
  - **右下角屏障 = 取消交易**：与关闭界面等价，物品原样归还
- **倒计时音效**：双方都准备后每秒播放一次「叮」（`trade.player-trade.countdown-sound`，默认音符盒 pling、音调 1.2）；**最后一秒音调更高**（`final-pitch`，默认 1.8），听声音就知道马上成交
- **玩家之间的交易默认不扣税**（`trade.player-trade.tax-percent` 默认 `0.00`），需要收税时自行改成大于 0 的值
- **准备 → 倒计时 → 自动成交**：
  1. 双方把货币和（或）物品放好后，点击**己方头颅正下方那格**（红色 → 绿色）
  2. 双方都准备好后进入 **5 秒倒计时**，中间一列**自上而下由粉变绿**，每秒「叮」一声
  3. 倒计时结束**自动成交**
- **允许空交易**：双方什么都没放也能点准备并成交，此时不转移任何东西、不扣税，也不会写入交易记录（可以当「握手」用）
- **倒计时期间任何一方都可以中止**：点击右下角「取消交易」，或直接关闭界面
- 任一方改动物品或金币，双方的准备状态都会作废，需要重新准备
- 取消或异常关闭时物品原样退回，不会丢失
- 交易界面实时同步对方槽位变化
- 成交后写入交易记录，`/shop history` 可查
- **自助交易**（管理员测试用）：`/trade self` 让同一个人同时扮演交易双方，左右两侧都能放物品（货币只走左下三档），点击一次准备即完成；可用 `trade.player-trade.allow-self-trade` 关闭

#### 自助交易（测试用）

服务器上没有第二个玩家时，管理员可以自己和自己交易，用来验证交易界面、物品流转、金币结算与税率是否正常。

| 开关 | 位置 | 说明 |
|------|------|------|
| `trade.player-trade.allow-self-trade` | `config.yml` | 总开关，设为 `false` 后自助交易完全不可用 |
| `easyeconomy.trade.self` | 权限 | 默认仅 OP，赋予权限后才能自助交易 |

两者**同时放行**才能使用；关掉任一项，指令都会返回对应的错误提示。

```bash
/trade self        # 打开自助交易界面
/trade <自己的名字>  # 等价写法
```

界面行为与普通交易一致，但左右两侧都由本人操作：

- 左侧 = 自己给出的物品与金币，右侧 = 自己"收到"的部分，两侧都可以放物品
- 点击一次确认即视为双方确认，无需等待对方
- 两侧物品最终都会回到自己背包（因为交易对手就是自己），**金币按配置的税率扣除**，这是验证税费结算最直观的方式
- 关闭界面或点击取消，两侧的物品都会原样退回
- 结算结果会写入交易记录，`/shop history` 里可以查到这条记录

> 适合用来测试：交易界面的槽位与金币调整、物品返还是否可靠、税率计算是否正确、背包空间不足时的报错、交易记录是否落库。

### 信箱系统
- 离线交易收益投递、货币自动聚合
- 取消或过期挂单物品退回
- 背包满时成交物品转投信箱，避免掉落地面
- 可配置每玩家最大条目数

### 死亡惩罚
- 玩家死亡时随机扣除货币，默认每次随机 **300-500**（含两端），可在 `death-penalty` 中开关与调整范围
- 余额不足时**扣到 0 为止**，不会变成负数
- 默认创造 / 旁观模式不扣钱，可配置权限节点豁免特定玩家
- 扣款走当前经济来源（内置 / Vault），并在聊天栏提示扣除金额与剩余余额

### 余额排行榜
- `/balancetop` 显示富豪榜，可配置显示数量
- **支持 Vault**：使用外部经济插件（EssentialsX、CMI 等）时，本插件会维护一份「玩家名 + 余额」快照，同样能列出前十名
  - 玩家进服时记录一次快照，每次通过本插件的收支也会同步
  - 在线玩家展示时实时向外部经济插件查询最新余额，离线玩家使用快照
  - `balance-top.vault-refresh-all` 可强制对所有玩家（含离线）实时查询
- 异步数据库查询，不阻塞主线程

### 完整双语
- 中文（`zh_CN`，默认）与英文（`en_US`）双语言文件
- `language: auto` 可跟随服务端语言自动选择
- **配置文件内所有注释为中文**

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
| **Paper** | 1.20.1 – 26.4.1 | ✅ 完全支持 | 主要目标；基于 `paper-api:1.20.1-R0.1-SNAPSHOT` 编译 |
| **Purpur** | 1.20.1 – 26.4.1 | ✅ 完全支持 | Paper 的直接替代品，无需任何改动 |
| **Spigot / CraftBukkit** | 任意 | ❌ 不支持 | 使用 Adventure 文本与 Paper 调度器 |
| **Folia** | 任意 | ❌ 不支持 | 原因见下文 |

截至 2026-12-25，Paper 26.4.1 build 90 仍处于 beta 阶段，26.3 是当前稳定线。当天已验证源码在
1.20.1 基线下编译通过，并使用 `26.4.1.build.90-beta` 交叉编译通过；Paper 26.4.1 build 90 beta
服务端冒烟测试也成功加载并启用了插件。

### 为什么一个 JAR 能覆盖 1.20.1 – 26.4.1

这是本插件兼容性设计的核心，三条规则共同保证：

1. **只以最低支持版本编译** —— `paper-api:1.20.1-R0.1-SNAPSHOT`。Bukkit/Paper 的 API 基本只增不减，只要代码只用 1.20.1 就存在的 API，更高版本一定能跑。
2. **字节码目标锁在 Java 17** —— `maven.compiler.release=17`。高版本 JVM 可以加载低版本 class 文件（向下兼容），所以 Java 17 编译的插件能在 Java 21 / 25 服务端上运行。若反过来用 Java 25 编译，1.20.1 服务器（Java 17）会直接抛 `UnsupportedClassVersionError`。
3. **`api-version: '1.20'`** —— 声明最低支持的 API 版本，Paper 会据此放行 1.20 以上的所有服务端。

使用的调度器 `AsyncScheduler` / `GlobalRegionScheduler`、物品序列化 `ItemStack.serializeAsBytes()` 在 1.20.1 API 中均已存在，因此**无需任何反射或版本判断分支**。

> 不使用的旧接口：`Bukkit.getScheduler()`（任务调度）、`ItemMeta` 手工拼装物品数据（已改为原生物品字节序列化）。

### 为什么不支持 Folia？

Folia 的区域化多线程对插件有额外要求，而本插件目前不满足：

- 未声明 `folia-supported: true` —— Folia 会拒绝加载本插件。
- 玩家交易系统允许两名玩家共享同一会话并修改对方背包。在 Folia 上这两名玩家可能处于不同区域（Region）并行 tick，会话状态和背包操作需要按区域同步（这是一次不小的重构）。

调度器已全部迁移到 Paper 调度器，这是 Folia 支持的第一步；完整支持将作为后续工作。

---

## 技术栈

### 核心技术

| 类别 | 技术 | 版本 |
|------|------|------|
| 语言 | Java | 17+（编译目标 17） |
| 服务器 API | PaperMC API | 1.20.1-R0.1-SNAPSHOT（可运行于 1.20.1 – 26.4.1） |
| 经济对接 | VaultAPI | 1.7（`provided`，不打包进 JAR） |
| 构建工具 | Maven | 3.9.x |
| 数据库（默认） | SQLite | 3.x |
| 数据库（可选） | MySQL | 8.x |
| 连接池 | HikariCP | 5.1.0 |

### 附加库

- **Adventure API**：MiniMessage 文本格式化（所有玩家可见文案）
- **Paper 调度器**：`AsyncScheduler` / `GlobalRegionScheduler` 异步与定时任务
- **VaultAPI**：`provided` 作用域，未安装 Vault 时不会引发类加载错误
- **MySQL Connector**：可选 MySQL 数据库支持

---

## 项目结构

```
EasyEconomy/
├── src/
│   └── main/
│       ├── java/net/sakurain/mc/easyeconomy/
│       │   ├── EasyEconomy.java              # 主插件类（初始化 / 重载 / 关服）
│       │   ├── api/                           # 公共 API 层
│       │   │   ├── EasyEconomyAPI.java       # 主 API 入口
│       │   │   ├── ShopAPI.java               # 旧版 API（已弃用）
│       │   │   └── events/                    # 事件类
│       │   │       ├── BalanceUpdateEvent.java    # 余额变更事件
│       │   │       ├── TradeCompleteEvent.java    # 交易完成事件
│       │   │       └── TradeListener.java         # 交易监听器接口
│       │   ├── command/                       # 指令处理器
│       │   │   ├── BalanceCommand.java        # /balance
│       │   │   ├── BalanceTopCommand.java     # /balancetop
│       │   │   ├── CommandManager.java        # 指令注册与 Tab 补全分发
│       │   │   ├── EconomyTabCompleter.java   # 经济指令 Tab 补全
│       │   │   ├── PayCommand.java            # /pay
│       │   │   ├── ShopCommand.java           # /shop（含 buy/sell/market/history/mailbox/add/show/reload）
│       │   │   ├── ShopPriceCommand.java       # /shop price（单价与全服限购管理）
│       │   │   └── TradeCommand.java          # /trade
│       │   ├── config/                        # 配置管理
│       │   │   ├── ConfigManager.java         # config.yml / gui.yml / prices.yml / lang
│       │   │   ├── MessageManager.java        # 消息格式化（MiniMessage + 占位符）
│       │   │   └── YamlConfig.java            # YAML 配置包装器
│       │   ├── economy/                       # 经济来源抽象层
│       │   │   ├── EconomyProvider.java       # 统一经济接口
│       │   │   ├── InternalEconomyProvider.java   # 内置货币实现
│       │   │   ├── VaultEconomyProvider.java      # Vault 桥接实现
│       │   │   └── EconomyService.java        # 提供者选择与生命周期
│       │   ├── feature/                       # 功能开关
│       │   │   ├── Feature.java               # 功能枚举
│       │   │   └── FeatureService.java        # 开关判定与动作映射
│       │   ├── currency/                      # 内置货币
│       │   │   ├── BalanceManager.java        # 余额缓存与持久化
│       │   │   └── Currency.java              # 货币配置
│       │   ├── database/                      # 数据库层
│       │   │   ├── dao/                       # 数据访问对象
│       │   │   │   ├── BalanceDAO.java
│       │   │   │   ├── MailboxDAO.java
│       │   │   │   ├── PlayerListingDAO.java
│       │   │   │   ├── ShopPriceDAO.java         # 系统商店价格表
│       │   │   │   ├── ShopTradeLogDAO.java      # 限购成交流水
│       │   │   │   └── TradeRecordDAO.java
│       │   │   ├── impl/
│       │   │   │   ├── MySQLDatabase.java     # MySQL with HikariCP
│       │   │   │   └── SQLiteDatabase.java    # SQLite with WAL
│       │   │   ├── DatabaseManager.java       # 数据库协调器 + 表结构迁移
│       │   │   └── DatabaseType.java
│       │   ├── gui/                           # GUI 系统
│       │   │   ├── GuiHandler.java            # GUI 交互统一接口
│       │   │   ├── AbstractGUI.java           # 基础 GUI 类
│       │   │   ├── ConfigurableGUI.java       # 布局驱动 GUI 基类
│       │   │   ├── TradeRequestGUI.java       # 交易请求确认界面（接受 / 拒绝）
│       │   │   ├── GUIManager.java            # GUI 打开状态管理
│       │   │   ├── ShopMainGUI.java           # 主菜单
│       │   │   ├── ShopBuyGUI.java            # 系统收购
│       │   │   ├── ShopSellGUI.java           # 系统出售
│       │   │   ├── ShopPlayerGUI.java         # 玩家市场
│       │   │   ├── ShopMyListingsGUI.java     # 我的挂单
│       │   │   ├── ShopConfirmGUI.java        # 购买确认
│       │   │   ├── ShopHistoryGUI.java        # 交易记录
│       │   │   └── ShopMailboxGUI.java        # 信箱
│       │   ├── listener/                      # 事件监听器
│       │   │   ├── InventoryClickListener.java    # GUI 点击分发
│       │   │   ├── InventoryCloseListener.java    # GUI 关闭分发
│       │   │   ├── InventoryDragListener.java     # GUI 拖拽阻止
│       │   │   ├── PlayerDeathListener.java       # 死亡惩罚
│       │   │   └── PlayerJoinListener.java        # 玩家加入/退出
│       │   ├── model/                         # 数据模型
│       │   │   ├── ListingStatus.java
│       │   │   ├── MailboxEntry.java
│       │   │   ├── MailboxType.java
│       │   │   ├── PlayerListing.java
│       │   │   ├── ShopPrice.java              # 系统商店单价与全服限购
│       │   │   ├── ShopType.java               # 收购 / 出售方向
│       │   │   ├── TradeRecord.java
│       │   │   └── TradeType.java
│       │   ├── shop/
│       │   │   ├── PriceManager.java          # 数据库价格表（含折扣/溢价）
│       │   │   └── ShopLimitTracker.java       # 全服限购用量统计
│       │   ├── task/
│       │   │   └── ExpiredListingTask.java    # 过期挂单巡检
│       │   ├── trade/                         # 玩家交易
│       │   │   ├── TradeGUI.java              # 交易界面
│       │   │   └── TradeManager.java          # 交易会话管理
│       │   ├── transaction/
│       │   │   ├── TransactionManager.java    # 交易协调器（统一走 EconomyService）
│       │   │   └── TransactionResult.java
│       │   └── util/
│       │       ├── InventoryUtil.java         # 背包操作（仅主背包 36 格）
│       │       ├── ItemCodec.java             # 物品字节序列化（Base64）
│       │       ├── ItemUtil.java
│       │       ├── StringUtil.java
│       │       └── TimeUtil.java
│       └── resources/
│           ├── config.yml                     # 主配置（中文注释）
│           ├── gui.yml                        # 界面布局（仅行数/槽位/材质/动作）
│           ├── prices.yml                     # 商店价格与折扣
│           ├── plugin.yml                     # 插件元数据（api-version: 1.20）
│           └── lang/
│               ├── zh_CN.yml                  # 简体中文（默认）
│               └── en_US.yml                  # 英文
├── LICENSE
├── pom.xml
└── README.md
```

---

## 快速开始

### 前置要求

- **Java**: 17 或更高（编译目标为 17；在 Java 21 / 25 服务端同样可运行）
- **Maven**: 3.9.x 或更高（仅构建时需要）
- **服务端**: Paper / Purpur 1.20.1 – 26.4.1
- **可选**: Vault + 一个经济插件（装上后默认的 `AUTO` 模式就会走 Vault，而不是内置货币）

### 构建

```bash
git clone https://github.com/IYeaSakura/EasyEconomy.git
cd EasyEconomy

mvn clean package

# 产物：
# target/EasyEconomy-1.20.1_26.4.1-1.jar
```

VaultAPI 来自 JitPack，首次构建会联网拉取（已在 `pom.xml` 配置 `https://jitpack.io` 仓库）。

发布产物遵循 `<项目名>-<最低支持Paper版本>_<最高支持Paper版本>-<构建次数>.jar`，
例如 `EasyEconomy-1.20.1_26.4.1-1.jar`；每次发布递增构建次数。

### 一键构建并部署（本地开发）

仓库自带 `build-deploy.sh`，构建后自动备份旧版本并复制到测试服：

```bash
./build-deploy.sh              # 构建 + 部署
./build-deploy.sh --no-build   # 跳过构建，仅部署现有产物
```

部署目标写在脚本头部（`SERVER_DIR`），请按自己的测试服路径修改。

### 部署

1. 复制 `target/EasyEconomy-1.20.1_26.4.1-1.jar` 到服务端 `plugins/` 目录
2. 重启服务器（推荐）或 `/reload`
3. 插件会在 `plugins/EasyEconomy/` 生成默认配置与语言文件

### 首次配置

编辑 `plugins/EasyEconomy/config.yml`：

```yaml
language: zh_CN

economy:
  provider: AUTO          # 默认：有 Vault 用 Vault，没有则退化为内置货币

currency:
  id: "coin"
  display-name: "金币"
  symbol: "<gold>⛁"
  format: "%symbol%%amount%"
  decimal-places: 0
  starting-balance: 100
  max-balance: 999999999
```

改完执行 `/shop reload` 即可生效（无需重启）。

---

## 指令列表

### 玩家指令

| 指令 | 别名 | 权限 | 描述 |
|------|------|------|------|
| `/shop` | - | `easyeconomy.command.shop` | 打开商店主菜单 |
| `/shop buy` | - | `easyeconomy.command.buy` | 打开系统收购界面（玩家卖物品给系统） |
| `/shop sell` | - | `easyeconomy.command.sell` | 打开系统出售界面（玩家向系统购买） |
| `/shop market [关键词]` | - | `easyeconomy.command.market` | 打开玩家市场，可带搜索关键词 |
| `/shop mailbox` | - | `easyeconomy.command.mailbox` | 打开交易信箱 |
| `/shop history` | - | `easyeconomy.command.history` | 查看最近交易记录 |
| `/shop add <价格>` | - | `easyeconomy.command.add` | 将主手物品上架市场 |
| `/shop show` | - | `easyeconomy.command.show` | 查看当前货币信息 |
| `/balance` | `bal`, `money` | `easyeconomy.balance` | 查看自己的余额 |
| `/balance <玩家>` | - | `easyeconomy.balance.others` | 查看他人余额 |
| `/pay <玩家> <金额>` | - | `easyeconomy.pay` | 转账给其他玩家 |
| `/trade <玩家>` | - | `easyeconomy.trade` | 发送交易请求 |
| `/trade accept` | - | `easyeconomy.trade` | 接受交易请求 |
| `/trade deny` | - | `easyeconomy.trade` | 拒绝交易请求 |
| `/trade self` | - | `easyeconomy.trade.self` | 自助交易（自己与自己交易，用于测试，需配置开关放行） |
| `/balancetop [数量]` | `baltop`, `moneytop` | `easyeconomy.balancetop` | 查看余额排行榜 |

### 管理员指令

| 指令 | 权限 | 描述 |
|------|------|------|
| `/shop reload` | `easyeconomy.command.reload` | 重载配置、语言、价格、经济来源 |
| `/shop price gui` | `easyeconomy.admin.price` | **打开可视化价格管理界面**（推荐傻瓜模式，见下文） |
| `/shop price set buy\|sell <单价> [限购数量] [周期]` | `easyeconomy.admin.price` | 设置手持物品的系统收购 / 出售单价（可同时设置限购） |
| `/shop price limit buy\|sell <限购数量> [周期]` | `easyeconomy.admin.price` | 只改手持物品的全服限购，单价不变 |
| `/shop price remove buy\|sell` | `easyeconomy.admin.price` | 把手持物品从该商店移除 |
| `/shop price permission buy\|sell <权限\|->` | `easyeconomy.admin.price` | 设置手持物品的访问权限 |
| `/shop price info` | `easyeconomy.admin.price` | 查看手持物品在两个商店中的配置 |
| `/shop price list [buy\|sell] [页码]` | `easyeconomy.admin.price` | 查看价格表 |
| `/shop price import` | `easyeconomy.admin.price` | 从 `prices.yml` 重新导入价格表 |

#### 可视化价格管理界面（`/shop price gui`）

不想记指令、不想改 YAML 的管理员，直接用这个界面：

**主界面** — 选择方向或直接编辑手持物品

```
第 1 行   [这是什么]  [价格表统计]  [使用说明]
第 3 行        [系统收购]          [系统出售]
第 4 行                  [使用说明]
第 6 行        [从 prices.yml 重新导入]  [编辑手持物品]  [关闭]
```

**物品列表** — 按物品名排序，点击任意物品即可编辑

```
第 1 行   [价格表说明]   [共 N 项]   [新增手持物品]
第 2~5 行  物品条目（每格显示单价、限购、权限）
第 6 行        [返回]  [上一页]  [页码]  [下一页]  [使用说明]
```

**单品编辑界面** — 每一项都有专门的按钮，改完立即生效

```
第 1 行   [当前商店]     [物品信息卡]     [另一商店状态]
第 2 行   [输入精确单价] [÷2] [-10] [-1] [-0.1] [+0.1] [+1] [+10] [×2]
第 3 行   [限购开关] [-10] [-1] [+1] [+10] [上一档周期] [下一档周期] [取消限购] [限购状态]
第 4 行   [权限状态] [设置权限] [清除权限]
第 5 行   [复制到另一商店] [从商店移除] [返回列表] [切换到另一商店]
第 6 行   [使用说明]              [返回主界面]        [关闭]
```

- **单价**：`±0.1 / ±1 / ±10` 微调，`÷2 / ×2` 翻倍；需要精确值（比如 `0.35`）点「输入精确单价」，在**聊天栏**输入数字即可（输入 `取消` 放弃）
- **全服限购**：一键开关，上限 `±1 / ±10` 调整，周期在 `1h / 6h / 24h / 7d` 之间切换；「取消限购」即设为不限量
- **访问权限**：点「设置权限」在聊天栏输入权限节点（如 `easyeconomy.shop.vip`），或一键清除让所有人可用
- **所有改动立即写入数据库**，不需要点「保存」，重启也不会丢
- 「复制到另一商店」可以把当前单价与限购一次性同步到收购 / 出售的另一边

> 提示：列表里点「新增手持物品」可以直接把手上的东西加进商店，不必先翻列表找。

### 权限节点总览

| 权限 | 默认 | 说明 |
|------|------|------|
| `easyeconomy.command.shop` | 所有人 | 打开主菜单 |
| `easyeconomy.command.buy` | 所有人 | 系统收购 |
| `easyeconomy.command.sell` | 所有人 | 系统出售 |
| `easyeconomy.command.market` | 所有人 | 玩家市场 |
| `easyeconomy.command.add` | 所有人 | 挂单 |
| `easyeconomy.command.mailbox` | 所有人 | 信箱 |
| `easyeconomy.command.history` | 所有人 | 交易记录 |
| `easyeconomy.command.show` | 所有人 | 货币信息 |
| `easyeconomy.command.reload` | OP | 重载配置 |
| `easyeconomy.balance` | 所有人 | 查看自己余额 |
| `easyeconomy.balance.others` | OP | 查看他人余额 |
| `easyeconomy.pay` | 所有人 | 转账 |
| `easyeconomy.trade` | 所有人 | 玩家交易 |
| `easyeconomy.trade.self` | OP | 自助交易（自己与自己交易，仅用于测试） |
| `easyeconomy.balancetop` | 所有人 | 排行榜 |
| `easyeconomy.admin` | OP | 管理权限（含 reload、查看他人余额、价格管理） |
| `easyeconomy.admin.price` | OP | 管理系统商店的单价与全服限购 |
| `easyeconomy.shop.buy` / `easyeconomy.shop.sell` | - | 系统收购 / 出售整店的访问权限（在 `config.yml` 的 `trade.system-shop` 中定义） |
| `easyeconomy.discount.vip` | - | 折扣组示例（在 `config.yml` 的 `trade.system-shop.discounts` 中定义） |

> 权限只管"能不能用指令"，功能是否开放由 `config.yml` 的 `features` 决定，两者**都要**通过才会打开界面。

---

## 配置文件

配置文件全部位于 `plugins/EasyEconomy/`，注释均为中文。

| 文件 | 作用 |
|------|------|
| `config.yml` | 主配置：语言、经济来源、数据库、交易税率、缓存、功能开关 |
| `prices.yml` | 系统商店价格与折扣组 |
| `gui.yml` | **仅布局**：行数、槽位、材质、动作 |
| `lang/zh_CN.yml` | 中文文案（默认） |
| `lang/en_US.yml` | 英文文案 |

> 旧版本的 `messages.yml` 与 `currency.yml` **已移除**。消息文案统一进 `lang/*.yml`，货币设置统一进 `config.yml` 的 `currency` 节点。升级时旧文件可安全删除。

### config.yml

```yaml
# ===== 语言 =====
# zh_CN（简体中文，默认）、en_US（英文）、auto（跟随服务端）
language: zh_CN

# ===== 经济来源 =====
economy:
  # AUTO    ：默认。检测到可用的 Vault 经济就用它，没检测到就退化为内置货币
  # VAULT   ：强制使用 Vault；不可用时插件拒绝启用
  # INTERNAL：强制使用内置货币，即使装了 Vault 也不使用
  provider: AUTO

# ===== 数据库 =====
database:
  type: SQLITE          # SQLITE 或 MYSQL
  mysql:
    host: localhost
    port: 3306
    database: easyeconomy
    username: root
    password: ""
    pool-size: 10

# ===== 内置货币（仅 INTERNAL 生效） =====
currency:
  id: "coin"
  display-name: "金币"
  symbol: "<gold>⛁"
  format: "%symbol%%amount%"
  decimal-places: 0
  starting-balance: 100
  max-balance: 999999999

# ===== 交易设置 =====
trade:
  player-trade:
    request-timeout-seconds: 60   # 请求超时
    max-distance: 0               # 双方最大距离（格），0 = 不限（默认）
    tax-percent: 0.00             # 玩家间交易税率（默认不扣税）
    # 货币三档金额固定（小额 1 / 中额 1000 / 大额 100000，Shift 为 10 倍），无需配置
    allow-self-trade: true        # 是否允许自助交易（自己与自己交易，仅测试用，还需 easyeconomy.trade.self 权限）

  market:
    max-listings-per-player: 8    # 每人最大挂单数
    listing-duration-hours: 24    # 挂单有效期
    expiry-check-minutes: 60      # 过期巡检间隔
    listing-tax-percent: 2        # 挂单手续费
    sale-tax-percent: 5           # 成交税率
    allow-unstackable: true       # 是否允许上架不可堆叠物品（工具、装备等）

  system-shop:
    tax-percent: 0                # 系统收购税率

  history:
    max-records: 20               # /shop history 显示条数

# ===== 死亡惩罚 =====
death-penalty:
  enabled: true
  min: 300                      # 随机扣除的最小金额
  max: 500                      # 随机扣除的最大金额
  ignore-creative: true         # 创造 / 旁观模式不扣钱
  exempt-permission: ""         # 豁免权限，留空表示不启用

# ===== 信箱 =====
mailbox:
  max-entries: 100

# ===== 缓存（仅 INTERNAL 生效） =====
cache:
  balance:
    maximum-size: 10000
  flush-interval-minutes: 5

# ===== 界面 =====
gui:
  default-rows: 6
  border-item: GRAY_STAINED_GLASS_PANE
  border-name: " "

# ===== 功能开关 =====
features:
  system-buy: true
  system-sell: true
  player-market: true
  player-trade: true
  mailbox: true
  trade-history: true
  balance-top: true
  pay: true

# ===== 排行榜 =====
balance-top:
  display-count: 10
```

### prices.yml

系统商店的**初始价格表**。价格真正的存放位置是数据库，插件第一次启动时会把本文件导入一次；之后的日常调整请用 `/shop price` 指令（无需重启）。

**每一项只需要写单价**：

```yaml
shops:
  # 系统收购（玩家卖给系统）
  buy:
    items:
      cobblestone:
        price: 0.02           # 单价：卖 1 个圆石得到 0.02 币

  # 系统出售（玩家向系统购买）
  sell:
    items:
      villager_spawn_egg:
        price: 32.0           # 单价：买 1 个村民刷怪蛋花费 32 币
        permission: "easyeconomy.shop.sell.special"   # 单个物品的权限，选填
```

| 字段 | 说明 |
|------|------|
| `price` | **单价**（单个物品的价格），必填，允许小数 |
| `limit-amount` | 全服限购数量：周期内全服最多能交易多少个，`0` 表示不限制，选填 |
| `limit-period` | 全服限购周期：`30m` / `6h` / `2d` / `1w`，不写则用 `config.yml` 里的默认周期 |
| `permission` | 物品级访问权限，选填 |
| `display-name` | 自定义显示名，选填；不写则用材质原名（随游戏语言自动本地化） |

> 折扣 / 溢价组现在放在 `config.yml` 的 `trade.system-shop.discounts` 下；旧的 `prices.yml` 折扣段仍然兼容。

#### 全服限购怎么用

限购是**全服维度**的：某个物品在限购周期内，全服所有玩家累计交易的数量达到上限后，系统就不再收购 / 出售这个物品。用于防止服务器被一次性搬空（比如刷石机）。

```bash
# 手持钻石：系统收购单价 1.0，每 24 小时全服最多收购 500 个
/shop price set buy 1.0 500 24h

# 只改限购，单价不变：每 1 周全服最多卖 100 个
/shop price limit sell 100 1w

# 取消限购（0 表示不限制）
/shop price limit sell 0
```

界面里会实时显示"已用 / 上限（每周期）"，限购触发时会提示玩家。

#### 内置默认价格表

随插件附带的 `prices.yml` 已经是一张**开箱即用、面向中小型生存服**的完整价格表：收购 95 项、出售 92 项，覆盖基础建材、木材、农作物、生鲜与加工食品、矿石与矿物、下界与末地材料、怪物掉落、工具与装备。

**价值锚点**：`1 币 ≈ 1 钻石 ≈ 8 铁锭 ≈ 16 金锭 ≈ 16 铜锭 ≈ 64 圆石`。玩家靠采集换币，商店是货币的回收站。

默认表是按一套**防套利规则**配出来的（规则也写在 `prices.yml` 顶部注释里）：

1. **倒卖无利**：同一物品的出售价 ≥ 收购价，`系统买 → 系统卖` 一定亏。
2. **合成无利**：收购价 ≤ 材料收购价之和。买材料自己合成再卖回给系统一定亏，所以"熔炼 → 卖回""烤面包 → 卖回"这类循环都堵死了（铁锭与粗铁同价就是这个道理）。
3. **加价有上限**：出售价 ≤ 玩家凑齐材料的最低成本 × 3，服务器最多赚 3 倍差价。
4. 不可再生资源（矿锭、钻石、下界合金）及其制品享受 3 倍加价，它们是服务器的主要货币回收口。

> 想改价请先读 `prices.yml` 顶部的规则注释。**只调高某一侧的收购价**（比如把钻石收购价从 1 改成 10）会立刻制造出"买钻石合成 → 卖回"的刷钱漏洞。

> **升级提示**：旧版 `prices.yml` 的"分类 → 物品"结构与 `amount` / `reward` / `cost` 写法已不再推荐，但插件仍会自动拍平旧分类结构、并把 `reward ÷ amount` 换算成单价继续工作（在控制台提示）。

### gui.yml

**只描述布局，不含任何文字。** 标题与物品名称/描述全部在 `lang/*.yml` 的 `gui` 节点中维护。

```yaml
main-menu:
  rows: 6
  border:
    material: GRAY_STAINED_GLASS_PANE
  items:
    system-buy:
      slot: 20
      material: EMERALD_BLOCK
      action: "open:buy"       # 动作：open:<界面> / close / back / sort / search / prev-page / next-page
    # ...
```

可用动作：

| 动作 | 含义 |
|------|------|
| `open:main` / `open:buy` / `open:sell` / `open:market` / `open:mailbox` / `open:history` / `open:my-listings` | 跳转界面 |
| `back` | 返回上一级 |
| `close` | 关闭界面 |
| `prev-page` / `next-page` | 翻页 |
| `sort` | 循环切换排序方式 |
| `search` | 提示搜索用法 |
| `confirm` / `cancel` | 确认 / 取消 |
| `none` | 纯展示，不响应点击 |

> 若某个物品的 `action` 对应功能被 `features` 关闭，该入口会自动从界面隐藏，不会留下点不动的死按钮。

### lang/*.yml

所有玩家可见文本，MiniMessage 语法，占位符用 `%name%` 形式：

```yaml
prefix: "<gold>[经济] <reset>"

messages:
  balance-self: "<green>你的余额: <yellow>%balance%"
  pay-success: "<green>成功转账 <yellow>%amount% <green>给 <yellow>%player%"
  feature-disabled: "<red>%feature% 功能当前已关闭。"
  # ...

feature-names:
  system-buy: "系统收购"
  player-market: "玩家市场"
  # ...

gui:
  main-menu:
    title: "<dark_gray>EasyEconomy"
    items:
      system-buy:
        name: "<green>系统收购"
        lore:
          - "<gray>把物品卖给系统换取货币"
```

---

## 多语言

| 配置值 | 行为 |
|--------|------|
| `zh_CN`（默认） | 简体中文 |
| `en_US` | 英文 |
| `auto` | 跟随服务端默认语言：Locale 以 `zh` 开头用中文，其余用英文 |

也接受简写：`zh` / `cn` / `chinese` / `en` / `english`。

- 语言文件位于 `plugins/EasyEconomy/lang/`，首次启动自动从 JAR 释放
- 指定语言的配置文件缺失时，自动回退到 `zh_CN` 并输出控制台告警，玩家不会看到裸键名
- **新增语言**：复制 `lang/en_US.yml` 改名为 `lang/<代码>.yml`，翻译后把 `language` 设为该代码即可
- `gui.yml` 与语言文件彻底解耦：一份布局可搭配任意语言，互不覆盖

---

## Vault 对接

### 三档经济来源

| `economy.provider` | 行为 |
|--------------------|------|
| `AUTO`（默认） | 优先使用 Vault；检测不到可用的 Vault 经济时**自动退化为内置货币**并输出提示，插件正常启动 |
| `VAULT` | 强制使用 Vault；未安装 Vault 或没有已启用的经济插件时**拒绝启用插件**并给出修复指引 |
| `INTERNAL` | 强制使用内置货币系统，即使服务器装了 Vault 也完全不使用 |

### 开启 Vault

1. 安装 [Vault](https://www.spigotmc.org/resources/vault.34315/) 及任意经济插件（EssentialsX、CMI、Craftconomy 等）
2. `config.yml` 保持默认 `provider: AUTO` 即可（装了 Vault 就自动生效），或按需改为 `VAULT` / `INTERNAL`
3. `/shop reload` 或重启服务器

启用 Vault 后：

- 本插件**不再读写自己的余额表**，所有金额操作（查询、扣除、存入、转账）全部转发给 Vault 背后的经济插件
- `currency` 与 `cache` 节点失效（显示格式与余额上限改由对方插件决定）
- `/balancetop` 自动禁用并提示改用对方插件的排行榜（因为本插件不再拥有余额数据）
- 系统商店、玩家市场、玩家交易、`/pay` 依然可用，只是结算走 Vault

### 为什么提供 `VAULT` 强制模式

`AUTO` 在 Vault 故障时会静默切回内置货币——对个人服务器很友好，但多服共用 EssentialsX 余额的场景下，静默切换意味着玩家突然看到一份"凭空出现"的余额。

因此需要"必须用 Vault"时用 `VAULT` 模式：一旦拿不到 Vault 经济，插件**拒绝启动**并在控制台明确写出原因，而不是悄悄换一套账。

### 老版本配置升级

旧版 `config.yml` 中 `economy.provider` 的值是 `INTERNAL`，属于显式选择，**升级后不会被自动改写**（避免余额来源被静默切换）。想启用 Vault 请手动改成 `AUTO` 或 `VAULT`；控制台也会提示当前模式。

### 物品与货币分离

无论用哪种经济来源，**物品始终由本插件管理**：挂单、信箱、玩家交易界面里的物品数据完整保存在本插件数据库中，与货币系统解耦。因此随时切换经济来源都不会丢失物品。

---

## 功能开关

`config.yml` 的 `features` 节点可独立开关每个功能：

| 开关 | 关闭后的效果 |
|------|--------------|
| `system-buy` | 无法打开系统收购界面，主菜单入口隐藏，结算被拒绝 |
| `system-sell` | 无法打开系统出售界面，主菜单入口隐藏，结算被拒绝 |
| `player-market` | 无法挂单、无法浏览市场，`/shop add` 被拒绝，过期巡检停止 |
| `player-trade` | `/trade` 不可用，无法发起或接受交易 |
| `mailbox` | 无法打开信箱，背包满时的物品改投为直接掉落 |
| `trade-history` | 无法查看交易记录 |
| `balance-top` | `/balancetop` 不可用 |
| `pay` | `/pay` 不可用 |

关闭是**纵深防御**式的：不仅隐藏界面入口，指令层与事务结算层都会二次校验，即使玩家通过其他方式触发也无法绕过。

---

## API 参考

### EasyEconomyAPI

外部插件集成主 API 类。所有金额操作都自动跟随当前经济来源（内置或 Vault）：

```java
import net.sakurain.mc.easyeconomy.api.EasyEconomyAPI;

public class YourPlugin {
    private final EasyEconomyAPI api = EasyEconomyAPI.getInstance();

    public void example() {
        // 当前经济来源：INTERNAL 或 VAULT
        String provider = api.getProviderName();

        // 获取玩家余额
        double balance = api.getBalance(playerUuid);

        // 检查玩家是否有足够货币
        boolean hasEnough = api.has(playerUuid, 1000.0);

        // 扣除货币
        boolean success = api.withdraw(playerUuid, 500.0, "购买原因");

        // 存入货币，返回实际到账金额（受余额上限影响）
        double deposited = api.deposit(playerUuid, 200.0, "奖励原因");

        // 玩家间转账
        boolean transferred = api.transfer(fromUuid, toUuid, 100.0, "交易");

        // 格式化货币显示
        String formatted = api.format(1234.5);           // "⛁1,234"
        String withName = api.formatWithName(1234.5);    // "1,234 金币"
    }
}
```

> `deposit` 返回实际到账金额而非布尔值，方便上层在余额上限时做补偿处理。

### 事件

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
        double tax = event.getTax();      // 本次实际扣除的税额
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

## 性能优化

### 优化策略

- **内存缓存**：余额存于并发容器，O(1) 访问
- **脏数据追踪**：仅被修改的余额进入写入队列，按 200 条一批刷盘
- **定时异步批量写入**：默认每 5 分钟，**关服时同步强制刷盘**
- **HikariCP 连接池**：高效数据库连接管理（SQLite 池大小为 1 并启用 WAL）
- **GUI 懒加载**：物品仅在界面打开时构建
- **布局与文案分离**：`gui.yml` 只存布局，切换语言无需重建配置

### 性能指标

| 指标 | 目标 | 实现方式 |
|------|------|----------|
| 余额查询 | O(1) | 内存并发容器查找 |
| 余额更新 | O(1) | 内存修改 + 脏标记入队 |
| 数据库写入 | 批量 | 每 5 分钟 / 200 条一批 |
| 界面打开 | < 50ms | 布局缓存 |
| 市场列表加载 | < 100ms | 分页查询 |

### 数据库结构

```sql
-- 玩家余额（仅 economy.provider = INTERNAL 时使用）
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
    item_data TEXT,                    -- Base64 物品字节流（完整 NBT）
    price DOUBLE NOT NULL,
    post_time TIMESTAMP NOT NULL,
    status VARCHAR(16) DEFAULT 'ACTIVE'
);

-- 交易记录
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

-- 信箱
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

**关于 `item_data`**：早期版本只保存 `item_type`（材质名），导致附魔、耐久、自定义名称在挂单/过期退回后全部丢失。现在改用 `ItemStack.serializeAsBytes()` 序列化整个物品再 Base64 编码存入 `item_data`，物品**原样**往返。

**自动迁移**：数据库层在启动时检查 `player_listings` 与 `mailbox` 是否缺少 `item_data` 列，缺失则执行 `ALTER TABLE ... ADD COLUMN`。老数据库无需手工改动，老数据（`item_data` 为 NULL）会自动按 `item_type` + `item_amount` 降级还原。

---

## 故障排除

### 构建失败

**问题**：Maven 无法解析 `VaultAPI`
```bash
# JitPack 需要联网；清掉缓存重试
rm -rf ~/.m2/repository/com/github/MilkBowl
mvn clean install
```

### 运行时问题

**问题**：插件启用失败，数据库错误

- 检查 `config.yml` 的数据库配置
- SQLite：确保 `plugins/EasyEconomy/` 可写
- MySQL：验证凭据与库是否存在

**问题**：重启后余额丢失

- 插件关闭时会同步刷盘，日志应出现 `BalanceManager` 落库记录
- **不要用 `kill -9`** 结束服务端，否则 `onDisable` 不会执行
- 确认数据库文件/连接正常

**问题**：配置了 Vault 但余额显示的是内置货币

- 控制台检索 `economy.provider` 告警
- 确认 Vault 已安装且已安装至少一个经济插件
- 执行 `/shop reload` 后再次检查

**问题**：`/balancetop` 提示不可用

- 使用 Vault 经济时该指令按设计禁用（本插件不拥有余额数据）
- 或 `features.balance-top` 被设为 `false`

**问题**：玩家能看到界面但物品被拿走（旧版本）

- 已在 GUI 层引入统一 `GuiHandler` 派发：点击在 `LOWEST` 优先级先被取消，只有顶部界面内的点击才分发；预展示物品无法被拖走

### 性能问题

**问题**：界面打开缓慢

- 精简 `prices.yml` 的物品数量
- 提高 `cache` 相关上限
- 用 `/spark tps` 确认服务端 TPS

**问题**：数据库连接超时

- MySQL：增大 `database.mysql.pool-size`
- 检查到数据库的网络延迟

---

## 贡献指南

1. Fork 仓库
2. 创建分支：`git checkout -b feature/your-feature`
3. 修改并构建：`mvn clean package`
4. 提交：`git commit -m 'feat: add new feature'`
5. 推送并发起 Pull Request

### 提交前检查

- [ ] `mvn clean package` 通过
- [ ] 新功能已实现 `Feature` 开关（如属于可关闭的交易功能）
- [ ] 所有玩家可见文本已加入 `lang/zh_CN.yml` **与** `lang/en_US.yml`
- [ ] 新增配置项已写入 `config.yml`，且**注释为中文**
- [ ] 金额操作用 `plugin.getEconomy()`，不直接调 `BalanceManager`（否则 Vault 模式失效）
- [ ] 不引入 1.20.1 API 中不存在的方法（会破坏单 JAR 兼容）

### 代码风格

| 项目 | 约定 | 示例 |
|------|------|------|
| 类 | PascalCase | `BalanceManager.java` |
| 方法 | camelCase | `getBalance`, `deposit` |
| 变量 | camelCase | `playerBalance`, `maxListings` |
| 常量 | SCREAMING_SNAKE_CASE | `DEFAULT_TIMEOUT` |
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

- [PaperMC](https://papermc.io/) - 高性能 Minecraft 服务器
- [Adventure](https://kyori.adventure/) - 文本格式化库
- [Vault](https://github.com/MilkBowl/VaultAPI) - 经济插件统一接口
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
