# 05 · 装备装甲 & 合金系统（brainstorm）

> 状态：设计草案。
> 一句话：**档位/护甲材料/耐久从代码 API 生成；合金是“固定配比的混合物”，单独走 `alloys/` 关系。**
> 实现状态（2026-12-16）：v1 已落地。`binding/alloy/netherite.json` 以 Bundle/Formulation 固定配比建模下界合金（不新增 ALLOY 原语，组分身份保留）；`binding/storage/netherite.json` 单向“块 = 锭 × 9”（无环）；`binding/geo_environment/` 地质环境 role+count 与生物环境同构；`rules/equipment.json` + `binding/equipment/` 承载 Tier/ArmorMaterial 硬约束审计、密度质量因子、tint/defect 视图与 `values/repair_bonus`；`binding/generated/item_tier.json`、`item_armor.json` 从注册表生成其余数值，JSON 仅覆盖锚点。铜四态/铁砧三段关系保持未压平。证据：19 个新增 JUnit 全绿，全量 506/0。

---

## 1. 边界

| 做 | 不做 |
|---|---|
| `Tier`（工具/武器）与 `ArmorMaterial`（护甲）生成 | 附魔树/附魔效果 |
| 耐久（`MAX_DAMAGE`）、修复标签、纹饰关系 | 战斗伤害公式 |
| 合金（netherite 及自定义）配比与守恒 | 熔炉温度曲线 |

---

## 2. 生成源

工具/护甲属性直接读运行时物品组件（`MAX_DAMAGE`/`MAX_STACK_SIZE`/`Tier` 等），**没有**物品级 `generated/item/*.json` 数据文件；历史草案中的 `generated/item/tier.json`、`generated/item/armor.json` 是未实现路径，现统一为 `binding/generated/item/<name>.json` 仅作将来扩展位。

### 工具/武器（`Tier` / `TieredItem`）

| 字段 | 来源 |
|---|---|
| durability | `Tier.getUses()` / `MAX_DAMAGE` |
| speed | `Tier.getSpeed()` |
| attack bonus | `Tier.getAttackDamageBonus()` |
| enchantability | `Tier.getEnchantmentValue()` |
| repair ingredient | `Tier.getRepairIngredient()`（tag） |

### 护甲（`ArmorMaterial` / `ArmorItem`）

| 字段 | 来源 |
|---|---|
| durability multiplier | `ArmorMaterial.durability()` × 槽位基值 |
| defense（head/chest/legs/feet/body） | `ArmorMaterial.defense()` |
| toughness | `ArmorMaterial.toughness()` |
| knockback resistance | `ArmorMaterial.knockbackResistance()` |
| enchantability | `ArmorMaterial.enchantmentValue()` |
| repair tag | `#repairs_*_armor`（游戏数据） |

JSON 只做覆盖（模组装备），如：

```json
// equipment/overrides/<id>.json
{ "id": "mod:custom_chestplate", "defense": 9, "toughness": 3 }
```

---

## 3. 组成

| 形态 | 原语 | 说明 |
|---|---|---|
| 单一材料工具（木镐） | `FORM` / `VARIANT` | 头 + 柄同材料 |
| 多材料工具（铁镐：铁头 + 木柄） | `COMPOSITE` | 部件可分离，支撑并集 |
| 护甲 | `COMPOSITE` / `FORM` | 按配方材料数决定 |
| 纹饰（trim） | `COMPOSITE`（coating） | 增加纹饰材料，不改基体 |
| 下界合金升级 | `COMPOSITE` | 钻石装备 + 下界合金锭 |
| 修复 | `VARIANT` | 同物品，组成不变，只改变耐久计数 |

---

## 4. 合金（alloy）

**定义**：固定配比、组分身份保留的均匀混合物（区别于化合物：不形成新身份；区别于组合物：不可机械拆分）。

```json
// alloys/netherite.json
{
  "id": "elesora:netherite_ingot",
  "components": [
    { "item": "minecraft:netherite_scrap", "count": 4 },
    { "item": "minecraft:gold_ingot", "count": 4 }
  ],
  "result": "minecraft:netherite_ingot",
  "role": "elesora:alloying"
}
```

生成器优先读 `SmithingRecipe` / 自定义配方；`alloys/` 只放**配方图之外的固定配比**（如 4+4 熔炼语义）。

守恒：

- 支撑 = 组分支撑并集；
- 质量 ≤ 组分质量之和（冶炼损失允许）；
- 配比固定（计数比例），不随物品 NBT 变化。

---

## 5. 矿物材料硬约束

矿物/金属材料不是普通材料，单独加三层约束（见 `DECISIONS.md` M1–M6）：

### 5.1 地质环境因子

- 生成环境参与组成：主岩（stone/deepslate/netherrack/end_stone）、深度、维度、热；
- 与生物 `environment` 同构，走 `environments/<env>.json`（role + count）；
- 例：铜在 stone 与 deepslate 环境可只差环境元素；下界矿物带 `thermal`。

### 5.2 原版数值是硬约束

- 金工具：**耐久低、效率高**；下界合金：耐久高、效率高；钻石：耐久高、速度中；
- 组成不能推翻这些数值，只能解释它们；
- 审计：`Tier`/`ArmorMaterial`/`MAX_DAMAGE` 与组成推导值对照，偏差进 review（M6）。

### 5.3 阶段式内容是硬约束

原版里已经“分阶段、可解释”的内容必须保留阶段：

- 铜氧化 4 态（copper→exposed→weathered→oxidized）；
- 铁砧 3 段（anvil→chipped→damaged→air）；
- 合金化流程（scrap+gold→ingot→装备）。

关系表必须保序，不得压平成一步。

---

## 6. 下界合金现状诊断（验收样例）

来自 `bind_audit.tsv`：

```
netherite_ingot   COMPOSITE  DEErOtROnRyLeEt   edge=craftingx9/1  flags=mass
netherite_block   EXTRACT    DE                forcedCounts=9
netherite_scrap   EXTRACT    E4OtLe4           m=127.94
ancient_debris    SUBSTANCE  E4OtLe4           m=127.94
```

问题：

1. **块↔锭成环**：求解器选了“块→9 锭”，锭组成来自块种子，不是 4+4 合金；
2. **支撑被压平**：块的 `forcedCounts` 有 9 元素，公式却只剩 `DE`；
3. **质量尺度过大**：废料 127.94 > 下界合金块 94.50。

修复方向：

```json
// storage/netherite.json
{ "id": "elesora:netherite", "item": "minecraft:netherite_ingot",
  "block": "minecraft:netherite_block", "count": 9 }

// alloys/netherite.json   （已有草案）
{ "id": "elesora:netherite_ingot",
  "components": [{ "item": "minecraft:netherite_scrap", "count": 4 },
                 { "item": "minecraft:gold_ingot", "count": 4 }],
  "result": "minecraft:netherite_ingot", "role": "elesora:alloying" }
```

预期：

```
scrap  E4OtLe4
ingot  MIXTURE(scrap×4 + gold×4)
block  VARIANT(ingot ×9)        ← 不再 DE
mass   scrap < ingot < block，且 block ≈ 9×ingot
```

---

## 7. 审计

```
binding equipment: N tiered, N armored, N trims, N repairs
alloys: N entries, storage: N entries
binding audit: unsourced=0 mismatch=0 ledgerError=0
```

- 每个工具/护甲有 tier/armor 数据或覆盖；
- 每个 trim 有 coating 关系；
- 每个 alloy 支撑 ⊆ 组分支撑，质量不增；
- 修复不改变组成（VARIANT）；
- 存储方块 = 数量关系，禁止环；
- 组成数值与原版 stats 一致（M6）。

---

## 8. 已定（2026-12-14）

1. 合金身份 = `Bundle`/`Formulation`，不新增 `ALLOY` 原语（M7）。
2. 纹饰颜色 = tint 视图（M8）。
3. 档位影响 `MassFactor`（M9）。
4. 附魔不进 binding，归附魔子系统（M10）。
5. 修复 bonus 走 `values/repair_bonus`（M11）。
6. 地质环境从 worldgen 数据生成 + JSON 覆盖（M12）。
7. 存储方块单向“块 = 锭 × 9”（M13）。
