# -*- coding: utf-8 -*-
"""生成 prices.yml（单价结构）。仅用于一次性重建默认价格表。"""
import io

NL = chr(10)

HEADER = """# ============================================================
#  系统商店初始价格表
# ============================================================
# 说明：
#   1. 本文件只是「初始价格表」。插件第一次启动时会把它导入数据库，
#      之后价格由指令管理：/shop price set|remove|limit ...
#      想重新导入可以执行 /shop price import。
#   2. 每一项只需要写单价 price（单个物品的价格）。
#      界面里的图标永远只显示 1 个物品：
#        左键 = 买/卖 1 个，右键 = 1 组（按物品最大堆叠数），中键 = 整个背包。
#   3. 可选字段：
#        limit-amount  限购数量：全服在限购周期内最多能交易的数量，0 表示不限制
#        limit-period  限购周期：30m / 6h / 2d / 1w，不写则用 config.yml 的默认周期
#        permission    该物品的访问权限，不写表示所有人可用
#        display-name  自定义显示名，不写则使用游戏自带的物品名
#
# ------------------------------------------------------------
#  默认价格梯度（面向中小型生存服）
# ------------------------------------------------------------
#   价值锚点：1 币 ≈ 1 钻石 ≈ 8 铁锭 ≈ 16 金锭 ≈ 16 铜锭 ≈ 64 圆石
#   玩家靠采集资源换币，商店是货币的回收站。
#
#   定价规则（改价时请务必遵守，否则一定会出现无限刷钱）：
#   1. 同一物品的出售价 ≥ 收购价。倒卖（系统买 → 系统卖）不可能赚钱。
#   2. 收购价 ≤ 材料的收购价之和。"买材料自己合成再卖回给系统"是亏本的，
#      所以收购表里不会出现无限刷钱的循环（熔炼、合成、附魔台等）。
#   3. 出售价 ≤ 玩家凑齐材料的最低成本 × 3。系统的加价最多 3 倍，
#      玩家自己造反而更划算的部分不会出现。
#   4. 不可再生资源（矿锭、钻石、下界合金）及其制品享受 3 倍加价，
#      它们是服务器的主要货币回收口。
#
#   注意：单价允许小数，建议把 config.yml 的 currency.decimal-places 设为 2。
# ============================================================
"""

BUY_GROUPS = [
    ("---------- 基础建材 ----------", [
        ("cobblestone", 0.02), ("stone", 0.02), ("dirt", 0.02), ("sand", 0.02),
        ("gravel", 0.03), ("netherrack", 0.02), ("deepslate", 0.02), ("cobbled_deepslate", 0.02),
        ("tuff", 0.02), ("glass", 0.03), ("terracotta", 0.03), ("white_wool", 0.03),
        ("clay_ball", 0.03), ("brick", 0.03), ("sandstone", 0.04), ("smooth_stone", 0.03),
        ("glowstone", 0.06), ("ice", 0.03),
    ]),
    ("---------- 木材 ----------", [
        ("oak_log", 0.06), ("birch_log", 0.06), ("spruce_log", 0.06), ("jungle_log", 0.06),
        ("acacia_log", 0.06), ("dark_oak_log", 0.06), ("mangrove_log", 0.09),
    ]),
    ("---------- 农作物与生鲜 ----------", [
        ("wheat", 0.02), ("carrot", 0.02), ("potato", 0.02), ("beetroot", 0.02),
        ("melon_slice", 0.02), ("pumpkin", 0.03), ("sugar_cane", 0.03), ("cactus", 0.06),
        ("apple", 0.03), ("beef", 0.06), ("chicken", 0.06), ("mutton", 0.06),
        ("porkchop", 0.06), ("cod", 0.06), ("salmon", 0.06),
    ]),
    ("---------- 加工食品 ----------", [
        # 收购价不高于原料价，避免"种麦子→烤面包→卖系统"的循环
        ("bread", 0.03), ("cooked_beef", 0.06), ("cooked_chicken", 0.06), ("cooked_mutton", 0.06),
        ("cooked_porkchop", 0.06), ("cooked_cod", 0.06), ("cooked_salmon", 0.06),
        ("golden_carrot", 0.06), ("honey_bottle", 0.06), ("golden_apple", 1.00),
    ]),
    ("---------- 矿石与矿物 ----------", [
        ("coal", 0.02), ("coal_ore", 0.03), ("iron_ore", 0.13), ("raw_iron", 0.13),
        # 铁锭与粗铁同价，熔炼不会产生收益，杜绝无限刷钱
        ("iron_ingot", 0.13), ("copper_ore", 0.06), ("raw_copper", 0.06),
        ("copper_ingot", 0.06), ("gold_ore", 0.25), ("raw_gold", 0.25), ("gold_ingot", 0.25),
        ("redstone", 0.02), ("lapis_lazuli", 0.03), ("diamond", 1.00), ("diamond_ore", 1.00),
        ("emerald", 1.00), ("diamond_block", 9.00), ("emerald_block", 9.00),
        ("netherite_scrap", 7.00), ("ancient_debris", 8.00),
    ]),
    ("---------- 下界与末地 ----------", [
        ("nether_wart", 0.06), ("ender_pearl", 0.50), ("blaze_rod", 0.50), ("blaze_powder", 0.13),
        ("ghast_tear", 0.50), ("magma_cream", 0.13), ("slime_ball", 0.06), ("shulker_shell", 6.00),
        ("end_crystal", 8.00), ("nether_star", 8.00), ("heart_of_the_sea", 3.00),
        ("totem_of_undying", 16.00),
    ]),
    ("---------- 怪物掉落 ----------", [
        ("bone", 0.04), ("string", 0.04), ("gunpowder", 0.06), ("rotten_flesh", 0.03),
        ("spider_eye", 0.04), ("ender_eye", 0.13), ("leather", 0.13), ("feather", 0.03),
        ("egg", 0.03), ("prismarine_shard", 0.13), ("ink_sac", 0.06), ("glow_ink_sac", 0.13),
        ("honeycomb", 0.06),
    ]),
]

SELL_GROUPS = [
    ("---------- 建材（多数可自制，这里提供少量便利品） ----------", [
        ("oak_planks", 0.02), ("spruce_planks", 0.02), ("glass", 0.06), ("glass_pane", 0.02),
        ("white_wool", 0.09), ("bricks", 0.13), ("sandstone", 0.06), ("smooth_stone", 0.05),
        ("glowstone", 0.06), ("slime_block", 0.19), ("torch", 0.14), ("ladder", 0.19),
        ("crafting_table", 0.06), ("furnace", 0.13), ("chest", 0.38), ("bookshelf", 0.28),
        ("hopper", 2.25), ("cauldron", 2.60), ("brewing_stand", 0.38), ("shulker_box", 0.25),
        ("anvil", 10.00), ("enchanting_table", 6.00),
    ]),
    ("---------- 食品 ----------", [
        ("bread", 0.05), ("golden_carrot", 0.25), ("golden_apple", 6.00), ("honey_bottle", 0.06),
        ("apple", 0.09), ("beef", 0.19), ("chicken", 0.19), ("mutton", 0.19), ("porkchop", 0.19),
        ("cod", 0.19), ("salmon", 0.19), ("cooked_beef", 0.09), ("cooked_chicken", 0.09),
        ("cooked_mutton", 0.09), ("cooked_porkchop", 0.09), ("cooked_cod", 0.09),
        ("cooked_salmon", 0.09),
    ]),
    ("---------- 矿物（不可再生，可加价出售） ----------", [
        ("coal", 0.05), ("raw_iron", 0.38), ("iron_ingot", 0.38), ("raw_copper", 0.19),
        ("copper_ingot", 0.19), ("raw_gold", 0.75), ("gold_ingot", 0.75), ("redstone", 0.05),
        ("lapis_lazuli", 0.09), ("diamond", 3.00), ("emerald", 3.00), ("netherite_scrap", 8.00),
        ("netherite_ingot", 24.00),
    ]),
    ("---------- 下界与怪物掉落 ----------", [
        ("ender_pearl", 1.50), ("blaze_rod", 1.50), ("blaze_powder", 0.38), ("ghast_tear", 0.75),
        ("nether_wart", 0.19), ("gunpowder", 0.19), ("bone", 0.13), ("string", 0.13),
        ("leather", 0.38), ("slime_ball", 0.19), ("feather", 0.09), ("egg", 0.09),
        ("rotten_flesh", 0.03),
    ]),
    ("---------- 铁制工具与装备 ----------", [
        ("iron_shovel", 0.55), ("iron_sword", 0.80), ("iron_pickaxe", 1.15), ("iron_axe", 1.15),
        ("iron_helmet", 1.80), ("iron_chestplate", 2.90), ("iron_leggings", 2.50),
        ("iron_boots", 1.40),
    ]),
    ("---------- 钻石工具与装备 ----------", [
        ("diamond_shovel", 9.00), ("diamond_sword", 9.00), ("diamond_pickaxe", 9.50),
        ("diamond_axe", 9.50), ("diamond_helmet", 12.00), ("diamond_chestplate", 18.00),
        ("diamond_leggings", 18.00), ("diamond_boots", 12.00),
    ]),
    ("---------- 下界合金工具与装备 ----------", [
        ("netherite_shovel", 70.00), ("netherite_sword", 70.00), ("netherite_pickaxe", 70.00),
        ("netherite_axe", 70.00), ("netherite_helmet", 78.00), ("netherite_chestplate", 110.00),
        ("netherite_leggings", 98.00), ("netherite_boots", 72.00),
    ]),
    ("---------- 特殊物品（需要权限） ----------", [
        ("elytra", 200.00), ("totem_of_undying", 48.00), ("villager_spawn_egg", 32.00),
    ]),
]

SPECIAL_PERMISSION = {
    "elytra": "easyeconomy.shop.sell.special",
    "totem_of_undying": "easyeconomy.shop.sell.special",
    "villager_spawn_egg": "easyeconomy.shop.sell.special",
}


def fmt(value):
    text = ("%.2f" % value).rstrip("0").rstrip(".")
    return text if text else "0"


def emit(groups, permission_map=None):
    blocks = []
    for title, items in groups:
        lines = ["      # " + title]
        for key, price in items:
            line = "      %s:" % key + NL + "        price: %s" % fmt(price)
            if permission_map and key in permission_map:
                line += NL + '        permission: "%s"' % permission_map[key]
            lines.append(line)
        blocks.append(NL.join(lines))
    return (NL * 2).join(blocks)


def main():
    content = HEADER
    content += "shops:" + NL
    content += "  # ===== 系统收购（玩家卖给系统） =====" + NL
    content += "  buy:" + NL
    content += "    items:" + NL
    content += emit(BUY_GROUPS) + NL * 2
    content += "  # ===== 系统出售（玩家从系统购买） =====" + NL
    content += "  sell:" + NL
    content += "    items:" + NL
    content += emit(SELL_GROUPS, SPECIAL_PERMISSION) + NL
    io.open("src/main/resources/prices.yml", "w", encoding="utf-8", newline=NL).write(content)
    print("written", len(content))


main()
