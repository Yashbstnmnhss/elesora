# 06 · 植物与作物（brainstorm）

> 新增设计入口：[自然授粉、人工授粉、遗传与守恒](18-crop-breeding.md)。本页早期将“物种只由器官/环境/王国表达”的说法仅适用于当时的材料分类视图，不能作为生物物种或品系身份；新设计区分遗传状态、作物行为锚点与化学身份。新方案为设计提案，非实现状态。


<a id="play-06"></a>

## 原版玩法实验 · 两畦地和一个堆肥桶（设计提案）

标记沿用[接入与验收说明](../MC_INTEGRATION.md#play-guide)。下列均为待验证目标，原版动作与新增效果分别说明。

### 组合 · 用相邻地块分辨浸润与生长

**玩家操作**。并排开两畦同龄作物，分别接原版水渠和隔离的有限液槽。先等土色变化，再各选一株施骨粉，留另一株自然生长。

**接入与结算**。先保留耕地对原版水和雨的判断。扩展仅在原版未满足时查询可达水相的可供水量。土壤无库存接口时只做观测。接入后按实际缺口移交水，溶质留在原处或进入明确的土壤库存。骨粉只沿用原版适用目标与成功判定，水下催生另走原版路径。

**画面与反馈**。湿土沿用原版深色和纹理。有限槽水线下降，只有真的析出固相才在槽边出现颗粒。作物保留原版年龄模型，近查分别显示湿度与最近一次供水来源，未知留空。

**对照验收**。断渠、下雨、隔墙、干槽分别复测。雨天不能重复抽槽。一次催生不能同时触发额外收获，生长快慢用多株多轮比较。

### 沿用 · 让漏斗和堆肥桶检验副产物

**玩家操作**。用漏斗投放原版可堆肥的剩料，一路观察桶面，一路用比较器接灯，成熟后收取骨粉再施到田里。

**接入与结算**。以实际消耗、填充变化、成熟和取出为四个独立事实。未升层也可能消耗输入。没有可追溯的物料库存时仅记录原版行为，禁止由桶层数反推元素或生成第二份肥料。

**画面与反馈**。桶面与灯随原版状态变化。近查只呈现已观测的投入数与升层数，卸载后无记录标未知。

**对照验收**。手投和自动投放分别覆盖未升层、成熟等待、出口堵塞与取空。未登记剩料不可被新逻辑吞掉。

**稳定与变化**。原版生长与堆肥保留自身随机过程。世界快照固定的是材料吸水响应与投影约束。改变槽中可用水或暴露时间可以改变结果，重看地块不能重抽性质。

---

## 生长与可采部分 · L22、L23（实施提案）

耕地湿润是环境条件。若要分配水和养分，先定义有限来源或注明开放输入，再按根系可接触范围和实际需求计算。多个作物争用同一格时一次汇总。

**验收场景**。播种、成熟、收获与堆肥分别结算。催熟改变转化机会，不能直接复制一整株的可提取物。收获后根、叶和果实不能各自带走整株总量。

**视觉**。生长阶段沿用原版形态；水分不足、养分不足和环境未知有不同提示。雨天对照单独测。

[原版接入与回退](../MC_INTEGRATION.md) · [任务分工](../SYSTEM_REVIEW.md)

---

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

历史近似：同器官和环境可提供相似的材料生成先验，但不能直接推出相同化学式，也不能决定生物物种或遗传品系。C7 已按 [作物育种设计](18-crop-breeding.md) 修订；现有实现若仍按旧近似处理，须单独审计并迁移，不能将设计修订当作代码已修复。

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
