# 01 · 生物系统（brainstorm）

> 状态：v1 已实现（已定决策 B1–B6、B10–B17；B9 提案、B18 植物/加工食物边界待后续）；§3.2 生物物质生成源（`item/biomass`）已实现；决策见 `DECISIONS.md`（B1–B18）。
> 一句话：**实体只提供“来源”和“痕迹”，不提供可编造的元素组成；生物物质走“链 × 环境 × 器官”。**

---

## 1. 边界

| 做 | 不做 |
|---|---|
| 实体 drops → 物品来源 | 实体 AI / 生命 / 伤害 |
| 生物物质 = `backbone × environment × organ` | 刷怪蛋（已忽略） |
| 方块↔实体转换（仅影响生物掉落时） | 实体间转换的完整表 |
| `entity_trace` 复用器官元素 | 给每种生物硬编码元素 |

---

## 2. 生物物质三因子

| 因子 | 现实参照 | 选择方式 | 数量 |
|---|---|---|---|
| `backbone` 链 | 碳链/多糖链 | `valence` 最大 | small=1 / medium=2 / large=3 |
| `environment` 环境 | 水生/干燥/下界/末地 | `environments/<env>.json` → role + count | 0 或 1 |
| `organ` 器官 | 毛/皮/骨/肉 | `organs/<organ>.json`，内部 tag 选元素 | 1 |

**器官即官能团**：不再有独立 functional 轴；器官内部 tag 只用于选元素，tooltip 不展示。

动物器官 4 大类：`fibrous`（毛/丝/羽）、`hide`（皮/膜）、`skeletal`（骨/甲）、`flesh`（肉/内脏）；
`toxic` / `gel` / `membrane` 是修饰 tag，不升成新器官。

植物器官见 `06-plants-crops.md`（root/stem/wood/leaf/fruit/seed/flower）。

---

## 3. 数据草案

### 3.1 drops（已有）

`LootSourceHolder` + 原版 loot table 覆盖“实体掉落 → 物品”。只读运行时数据，不抄 wiki 表。

### 3.2 生物物质（生成源，**未实现**）

```json
// 计划路径：binding/generated/item/biomass.json（生成器尚未实现，当前无物品级 generated 源）
{ "source": "item/biomass", "type": "elesora:source" }

// 计划路径：binding/organ/skeletal.json
{ "id": "elesora:skeletal", "tag": "hard", "backbone": 2, "items": ["#elesora:biomass/skeletal"] }
```

生成器对命中 item 计算 `backbone×size + environment + organ`；环境来自来源实体（category/dimension/traits），无实体来源时用 `sources/` 的 origin 兜底。

### 3.3 entity_trace（已落地）

```json
// roles/entity_trace.json
{ "id": "elesora:entity_trace", "tag": "skeletal" }
```

已用于 7 种 `infested_*`：`base + trace`，`STATE`。痕迹复用器官元素，不单造元素。

### 3.4 mob conversion（可选）

只记录**会改变生物物质掉落**的转换（如 mooshroom→cow）；`to` 是实体 id，不进 `conversions/`。
默认不实现。

---

## 4. 组成与守恒

- 实体本身没有组成；`entity_trace` 只表示“有生物痕迹”，不区分物种。
- 侵染块是**状态**：石头 + 痕迹；挖掉掉蠹虫（痕迹离开，基体仍在）。
- 守恒：生物物质/侵染支撑 ⊆ 基体 ∪ 痕迹；不新增物种专属元素。

---

## 5. 审计

```
binding biology: N biomass, N infested, N entity drops
binding conversions: ... missing=0
```

- 每个 biomass item 命中一个器官；
- 每个 infested 有 reaction + trace；
- 每个实体 drop 目标在物品注册表内。

---

## 6. 开放问题（已解决，2026-12-14）

1. 生物转换质量账 → **不做**（B11）。
2. `entity_trace` 命名 → **改中性 `trace`**（B12）。
3. 环境推导 → **category + 维度为主，`mobs/<id>.json` 只覆盖例外**（B13）。

同轮新增：`backbone` 数量按体量派生（B14）；每物品恰好一个器官（B15）；明显生物来源的掉落都进 biology（B16）；痕迹不分物种（B17）；农作物归 biology、加工食物归 food（B18）。
