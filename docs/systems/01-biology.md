# 01 · 生物系统（brainstorm）

生物物种、器官、实际个体和掉落物的来源与库存边界，以及烈焰棒和旋风棒的核查任务见 [统一物质与全相态物化计划](../UNIFIED-MATTER-PLAN.md)。相同形态或标签不证明完整组成等价。

> 植物品系、遗传信息与材料/库存的边界补充见 [作物育种设计](18-crop-breeding.md)。作物的有限可追溯库存是待实现的特定适配，不表示动物已拥有化学库存或覆盖本页 B11。


<a id="play-01"></a>

## 原版玩法实验 · 剪下来的东西从哪里来（设计提案）

标记沿用[接入与验收说明](../MC_INTEGRATION.md#play-guide)。下列均为待验证目标，原版动作与新增效果分别说明。

### 沿用 · 剪羊毛做纤维对照

**玩家操作**。剪取两组羊毛，分别留一份原样，另一份用同一浴液染色、洗脱。比较纤维吸附和浴液残色。

**接入与结算**。从 Sheep.readyForShearing 与 shear 的成功路径追踪实际产物。按 B2/B11 只处理掉落栈，不为每只羊建立化学库存。羊身上的颜色无法证明可洗染料数量，给羊染一次色不能在以后每次长毛时复制原染料。

**画面与反馈**。保留剪毛前后原模型。样品详情按 B10 只显示器官与环境；浴液变化由真实转移量驱动。用并列晾放样品观察色差。

**对照验收**。未达到剪毛条件、重复交互、多人同时剪同一只羊只认原版成功输出。两组纤维性质相同则允许结果相同。

### 沿用 · 营火与蜂巢

**玩家操作**。在相邻蜂巢下分别布置有效与无效的烟源，等待可采集状态，用瓶和剪刀分别采集，蜂蜜送厨房，蜂巢材料送表面处理。

**接入与结算**。沿用 BeehiveBlock 对 CampfireBlock.isSmokeyPos 的判断和原版采收路径。读取成功产物及其数量；烟粒子不提供物料，也不据此推定蜂蜜含有烟熏成分。

**画面与反馈**。保留烟柱、蜂群反应和巢的原版外观。可接原版比较器观察采收前后的信号。加工后才显示新样品信息。

**对照验收**。移开营火、遮断烟路、未成熟采集均与原版对照。只在实际采出后派生物料，蜂巢与瓶不同时记一份。

**稳定与变化**。操作资格和产出语义稳定。种子可改变纤维性质与加工响应，不能仅按羊的颜色或玩家身份重抽物种。

---

## 生物材料的可追溯边界 · L22（实施提案）

以实际掉落和可证实组织为输入。个体差异、组织分配与生长环境分别参与约束；同一个体的可回收部分合计不能超过已知来源。死亡掉落和后续加工不能再次从同一躯体取量。

**验收场景**。组织样品可切分、提取、加热，按剩余成分进入烹饪。痕量无机掉落不直接解释为可食肌肉。

**视觉**。查看样品时分开显示可辨部位、已知成分与未知来源。血色、纹理和粒子不决定可食性。

[原版接入与回退](../MC_INTEGRATION.md) · [任务分工](../SYSTEM_REVIEW.md)

---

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
