# 02 · Breaking / Materials / Tiers / Durability

> 来源：`tools/.wiki/Breaking.txt`、`Materials.txt`、`Tiers.txt`、`Durability.txt`。
> 落地状态（2026-12-15）：`binding/generated/block_properties.json` ✅；`binding/block_property/` ✅（4 条特例）；`tool_speed_*/durability_*/hardness_tolerance/tier_tolerance` ⏳。

---

## 1. 观测（wiki 事实）

- 每方块有 **hardness**；基础破坏时间 = hardness × 系数。
- 工具按材质分 **tier**：wood(0) / stone(1) / iron(2) / diamond(3)，netherite 为未使用的第 4 级。
- 方块用标签 `minecraft:needs_stone_tool` / `needs_iron_tool` / `needs_diamond_tool` 表示所需采矿等级。
- 正确工具给速度倍率；Efficiency/Haste 再乘。
- 工具/护甲有 **durability**（使用次数）。

---

## 2. Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| hardness | `cohesion` ↑ | FORM/EXTRACT | verify + seed |
| tool tier | `valence` ↑、`affinity` 中 | FORM | verify |
| durability | `cohesion` + `density` | COMPOSITE | verify |
| 材质类别（stone/wood/metal…） | identity | 关系/tag | identity |

**官能团**

```
LATTICE      = cohesion 高 ∧ density 中高        → 硬、需要工具
VALENT_METAL = valence 高 ∧ affinity 中          → 高 tier 工具/金属
TOOL_EDGE    = cohesion 高 ∧ valence 高          → 刃/镐
```

---

## 3. 数值映射

| 量 | 公式/来源 | provider |
|---|---|---|
| hardness | `defaultDestroyTime` | `binding/block_property/<id>.json` |
| tier | 0–3（标签） | 同上 |
| tool speed | 表值 | `binding/value/`（计划 `tool_speed_<tier>`） |
| durability | 使用次数 | `binding/count/`（计划 `durability_<tier>`） |
| hardness→cohesion | `hardness_to_cohesion`（`rules/properties.json`，默认 1.2） | `binding/value/` 可覆盖 |

**verify**

```
predictedCohesion(组成) ≈ f(hardness)      容差 binding/value/（计划 hardness_tolerance）
predictedValence(组成) ≈ tier               容差 binding/value/（计划 tier_tolerance）
```

---

## 4. JSON 结构

`binding/block_property/<id>.json` 仅用于**覆盖**生成值或特例（原版 `Block` 已能给出的 hardness/blast/friction/gravity/waterloggable 由 `binding/generated/block_properties.json` 生成）。
示例：`binding/block_property/soul_sand.json` 覆盖 `friction: 0.4`。
审计输出 `binding properties: 1060 blocks (gravity=23, waterloggable=337, lowFriction=1)`，证明生成属性被实际读取。

```json
{
  "id": "minecraft:obsidian",
  "hardness": 50.0,
  "blast": 1200.0,
  "tier": 3,
  "tool": "pickaxe",
  "durability": 0
}
```

`tier` 可由 `minecraft:needs_*_tool` 标签推导（identity 数据），也可显式写。

---

## 5. 不硬编码

- 代码只读 `hardness`/`tier`/`durability` 与轴，不读物品名。
- 采矿等级用 **标签**（`needs_*_tool`）作为关系证据，不在代码里列方块。
- 材质类别只作 identity（分组/投影），不直接决定组成。

---

## 6. 验收

- `binding/block_property` 覆盖有硬度/工具意义的方块。
- `predictedCohesion`/`predictedValence` 与实测在容差内，否则 `defect`。
- 工具 tier 与 `minecraft:needs_*_tool` 一致（同一数据源）。
