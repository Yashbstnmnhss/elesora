# 03 · 酿造系统（brainstorm）

药水实例内容、原版效果和实际可倾倒库存的边界，以及旧栈与世界初始化问题见 [统一物质与全相态物化计划](../UNIFIED-MATTER-PLAN.md)。效果或颜色不足以唯一确定物种和数量。


<a id="play-03"></a>

## 原版玩法实验 · 玻璃瓶就是第一件取样工具（设计提案）

标记沿用[接入与验收说明](../MC_INTEGRATION.md#play-guide)。下列均为待验证目标，原版动作与新增效果分别说明。

### 扩展 · 分层取样

**玩家操作**。站在透明容器旁，分别瞄准上层与下层取样。把两瓶放到同一背景前，再各倒回一半，比较相容性与分层恢复。

**接入与结算**。BottleItem 已有原版取样分支，优先保留水瓶与龙息。仅对自有显式取样口按命中高度选择真实层，封闭壁不能穿透，只有顶部开口时只允许取可接触层。瓶内按 P1/P2 分离壳和内容。

**画面与反馈**。视线命中有效口时只勾勒可取层，液位与瓶中主色同步更新。两种无色液体可看起来相同，已知剂量另在详情显示。

**对照验收**。摇换视角、空瓶不足、目标层太薄、原版龙息与取样口重叠分别测。单次交互最多成功一个入口。

### 沿用 · 追踪一次多瓶酿造

**玩家操作**。先放一瓶，再以相同投入条件放多瓶，比较每瓶成品和总消耗；另用同批内容做分装对照。

**接入与结算**。按实际酿造转换前后逐槽匹配瓶、内容和药材。原版效果保留，物理剂量仅在输入足够且剂量已知时分配。不能把多瓶出现相同效果解释为每瓶都吸收了整份原料。

**画面与反馈**。保留原版进度与瓶槽。完成后并列每瓶量、效果与未解释差额，颜色不额外揭示隐蔽成分。

**对照验收**。中途换瓶、漏斗移走、无效材料和满输出时逐槽核算。普通分装不延长总可供剂量。

**稳定与变化**。瓶的用途和转换资格稳定。极性和相分配可以变化，未知输入不以随机药效填空。

---

## 动态配液与回收 · L21（实施提案）

基液和投入物按瓶记录，原版效果与时长作为对照。先区分溶解、稀释、反应和装瓶；没有反应时活性物只能在各瓶及残液之间重新分配。

**验收场景**。同一批溶液分到不同体积的瓶中，浓度相同、剂量随取样量变化。制作药箭要扣除实际转移量，空瓶不复制原液。

**视觉**。瓶内色调与澄清度来自液相；效果图标和剂量另列。相同颜色的两瓶可有不同效果。

[原版接入与回退](../MC_INTEGRATION.md) · [任务分工](../SYSTEM_REVIEW.md)

---

> 状态：v1 已实现（P1、P2、P3、P10–P17）；决策见 `DECISIONS.md`（P1–P17），P4–P9 仍提案。
> 一句话：**药水物品是组合物，内部是混合物；效果从官能 tag + 配比涌现。**

---

## 1. 已确认的结构缺口

- `PotionBrewing` 不是 `Recipe`，不在 `RecipeGraph`；
- `minecraft:potion` 只有一种 item，差异在 `POTION_CONTENTS`；
- 因此必须单独建“药水关系 + 混合物”，不能只按 item 写一个式。

---

## 2. 两层结构

```
药水物品 = COMPOSITE(容器, 内容物)
内容物   = MIXTURE(溶剂, 骨架, 官能, 修饰)     ← 配比可变，组分身份保留
```

| 层 | 原语 | 说明 |
|---|---|---|
| 外层 | `COMPOSITE` | 瓶/箭 + 内容物，可分离 |
| 内层 | `MIXTURE` | 多组分按 parts 配比，不是化合物 |
| 形态 | `COMPOSITE` | 喷溅/滞留/药水箭只加推进剂/气溶胶/载体 |

---

## 3. 角色

| 现实概念 | role | 游戏对应 |
|---|---|---|
| 溶剂 | `solvent` | 水 |
| 底物/骨架 | `primer` | 下界疣 |
| 官能团 | `functional` | 效果原料（糖、岩浆膏、金胡萝卜…） |
| 链延长剂 | `extender` | 红石 |
| 浓缩剂 | `concentrator` | 萤石 |
| 反转剂 | `inverter` | 发酵蛛眼 |
| 推进剂 | `propellant` | 火药 |
| 气溶胶 | `aerosol` | 龙息 |
| 载体 | `carrier` | 箭 |

角色只选元素，代码不出现具体物品名。

---

## 4. 混合物数据

```json
// potions/mixtures/swiftness.json
{
  "id": "elesora:swiftness",
  "components": [
    { "role": "elesora:solvent",    "parts": 1 },
    { "role": "elesora:primer",     "parts": 1 },
    { "role": "elesora:functional", "parts": 1, "tag": "energy" }
  ]
}
```

- 用**整数 parts**，归一化不漂移；
- `tag` 决定官能类别（效果预测）；
- 物品式 = 容器支撑 ∪ 各组分元素并集。

---

## 5. 关系

### 5.1 内容酿造（potion id 层）

```json
[
  { "id": "elesora:brew_awkward",   "base": "minecraft:water",     "ingredient": "minecraft:nether_wart", "result": "minecraft:awkward",       "kind": "brew" },
  { "id": "elesora:brew_swiftness", "base": "minecraft:awkward",   "ingredient": "minecraft:sugar",       "result": "minecraft:swiftness",     "kind": "brew" },
  { "id": "elesora:extend_swiftness",     "base": "minecraft:swiftness", "ingredient": "minecraft:redstone",       "result": "minecraft:long_swiftness",   "kind": "extend" },
  { "id": "elesora:strengthen_swiftness", "base": "minecraft:swiftness", "ingredient": "minecraft:glowstone_dust", "result": "minecraft:strong_swiftness", "kind": "strengthen" }
]
```

### 5.2 形态

```json
[
  { "id": "elesora:form_splash",    "from": "normal",    "to": "splash",       "item": "minecraft:gunpowder",     "kind": "propel" },
  { "id": "elesora:form_lingering", "from": "splash",    "to": "lingering",    "item": "minecraft:dragon_breath", "kind": "aerosol" },
  { "id": "elesora:form_arrow",     "from": "lingering", "to": "tipped_arrow", "item": "minecraft:arrow", "count": 8, "kind": "carrier" }
]
```

---

## 6. 效果涌现

```json
// potions/effects/poison.json
{ "id": "elesora:poison", "requires": { "tag": "toxic", "min": 1 },
  "duration": "backbone", "amplifier": "functional" }
```

| 官能 tag | 预测效果 |
|---|---|
| `toxic` | 中毒 |
| `thermal` | 抗火 |
| `luminescent` | 夜视 |
| `energy` | 力量/迅捷 |
| `antidote` | 治疗/再生 |
| `solvent` | 水肺 |
| `insulating` | 缓降 |
| `hard` | 抗性 |

- `duration ∝ 骨架 parts`，`amplifier ∝ 官能 parts`；
- 与 `Potion` 注册表真实值做**一致性审计**，偏差记录而不是静默。

---

## 7. 身份与实现边界

- 键：`(potionId, form)`；新增 `PotionBinding`，不改核心 `CompositionStore`；
- tooltip/审计通过 stack 解析键；
- `tipped_arrow` = 箭 + 内容物（无瓶）。

---

## 8. 守恒

- `brew`：输出支撑 ⊆ 水 ∪ 原料；
- `extend`/`strengthen`：只改配比，不新增组分；
- `invert`：替换官能，所需元素由反转剂提供；
- `form`：推进剂/气溶胶/载体作为新增输入；
- parts 归一化，不凭空增加组分。

---

## 9. 审计

```
brewing: N mixes, N forms
binding potions: N mixtures, consistency=K/N
binding audit: unsourced=0 mismatch=0
```

---

## 10. 已定（2026-12-14）

1. `parts` 用整数并归一化（P10）。
2. 效果预测 + 一致性审计是验收项；偏差只 WARN（P14）。
3. 反转 = 替换官能组分（P12）。
4. tooltip 默认摘要，Shift 显示配比（P13）。

补充：浓度由 parts 派生（P11）；内层身份用 `Bundle`（P10）；药水箭时长由 parts 归一化（P15）；烈焰粉是燃料不进组成（P16）；tag→效果映射进 datapack（P17）。
