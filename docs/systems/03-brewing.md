# 03 · 酿造系统（brainstorm）

> 状态：设计草案；决策见 `DECISIONS.md`（P1–P5 + 待定）。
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

## 10. 待定

1. parts 用整数（推荐）还是浮点比例？
2. 效果预测 + 一致性审计是否作为验收项？
3. 反转：替换官能（推荐）还是保留原官能加标记？
4. tooltip 是否显示混合物配比（`溶剂 1 / 骨架 1 / 官能 1`）？
