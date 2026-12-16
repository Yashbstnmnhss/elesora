# 06 · 植物与作物（brainstorm）

> 状态：设计草案；决策见 `DECISIONS.md`（B7–B9、C1–C5）。
> 一句话：植物复用生物物质的三因子，只是器官轴不同；作物是一条**生长关系**，不是一组物品。
> 实现状态（2026-12-16，v1/A 层纯描述）：`rules/biology.json` 声明器官轴/环境/王国；`binding/conversion/` 下 `growth_wheat.json`、`growth_oak.json`（树共用生长关系）、`growth_bone_meal.json`（`catalyst`+`consumed`，组成不变）、`decompose_bone_meal.json`（`layers=7`+`mineral` 介质）已数据化，生长/堆肥概率走 `binding/value/`；`binding.growth.PlantRelations` 提供确定性支撑/守恒与堆肥成员合并求值，`PlantForm` 是器官/环境/王国的只读视图。`binding/container/composter.json` 保留为原版反应容器描述；C9（改原版堆肥桶行为）押后，未加 mixin/事件。`growth/`、`decompose/` 顶层目录未新增。证据：`PlantRelationsTest`、`PlantDataShapeTest`。

---

## 1. 植物物质

| 因子 | 植物对应 |
|---|---|
| backbone | 纤维素/木质素式链（`valence` 最大） |
| environment | aquatic / arid / cold / temperate / nether / end |
| **organ（器官）** | 根/茎/叶/果/种/花/木（内部 tag 选元素） |

**器官即官能团**：不再有独立 functional 轴；器官内部 tag 只用于选元素，不对外展示。

| 器官 | 例子 | 官能 tag | backbone |
|---|---|---|---|
| `root` | carrot, potato, beetroot | `energy` | 1 |
| `stem` | sugar_cane, bamboo, cactus | `hard` | 2 |
| `wood` | oak/spruce/birch log, crimson_stem | `hard` | 3 |
| `leaf` | oak_leaves, kelp, seagrass | `catalytic` | 1 |
| `fruit` | apple, melon_slice, sweet_berries | `energy` | 1 |
| `seed` | wheat_seeds, beetroot_seeds | `catalytic` | 1 |
| `flower` | dandelion, poppy | `luminescent` | 1 |

真菌：`kingdom=fungus`，器官仍用 `stem/fruit`，环境多为 `nether`/`damp`。

相似度：同器官同环境 → 同式；物种只由“器官/环境/王国”表达。

---

## 2. 作物 = 生长关系

```
seed + soil + medium → produce + byproduct
```

| 层 | 数据 |
|---|---|
| 生长关系 | `growth/`：from(seed) → to(produce)，soil、medium、yield |
| 环境要求 | `crops/`：soil tag、light、water、dimension、environment |
| 产量 | `counts/` number provider |
| 阶段 | blockstate 属性（不参与组成） |

守恒（关键）：介质算输入，因此

```
support(produce) ⊆ support(seed) ∪ support(soil) ∪ support(medium)
count(produce) ≤ 介质可供给量（yield）
```

树场同一条关系：sapling → log + leaves（苹果作为 byproduct）。

---

## 3. 催熟（骨粉）

```json
// growth/catalysts.json
{ "id": "elesora:bone_meal", "target": "#elesora:crops",
  "item": "minecraft:bone_meal", "effect": "advance_stage", "consumed": true }
```

- 纯催化剂：组成不变、骨粉被消耗；
- 不把 skeletal 并入作物，否则“施过肥的土豆”变成另一式。

---

## 4. 堆肥

```
7×organic + mineral_medium → 1×bone_meal
```

```json
// decompose/bone_meal.json
{ "id": "elesora:compost", "items": "#elesora:compostable", "layers": 7,
  "result": "minecraft:bone_meal", "medium": "elesora:mineral", "kind": "decompose" }
```

- 必须显式 `mineral` 介质，否则植物 → 骨粉会凭空造 skeletal 元素；
- 堆肥桶方块组成 = 配方 7 台阶（`COMPOSITE`）；level 是 blockstate；
- 概率（30/50/65/85/100%）属于层数/次数，不是组成。

---

## 5. 分层（已定，2026-12-14）

- A 纯描述：只写关系，不改原版、不加物品（当前，先做）；
- B 最小内容：只加载体物品（compost/humus），不动方块逻辑；
- C 行为层：改 farmland/composter/crop（事件/BlockEntity/mixin），默认关闭。

堆肥桶属原版反应容器：改行为单独立项讨论（C9）。

---

## 6. 审计目标

```
growth: N crops, N catalysts
decompose: N compostables, medium=mineral
binding audit: unsourced=0 mismatch=0
```
