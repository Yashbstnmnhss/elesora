# Binding × Mechanics（总纲）

> 状态：Binding 核心已实现（`compile/query/domain`、审计、快照）；本文件的机制页多为草案。
> 注意：机制页里的 `verify`、容差 `values/*_tolerance.json`、`burn_time` 等是设计目标；当前已落地的是 generated contribution 与 `binding/contribution` 覆盖，未落地的数据文件不应被当作已存在。
> 目标：把 `Mechanics` 的每个词条转成 binding 的**约束/推理/数值/涌现**，而不是抄 wiki 表。
> 数据来源：`tools/wiki.ps1` + `tools/.wiki/*.txt`（curl `?action=raw` 本地缓存）。

---

## 0. Binding 的四个目标

1. **复杂约束求解**：基础件（basics）+ 配方推导 + anchors + 原语（SUBSTANCE/EXTRACT/FORM/COMPOSITE/CONTENT/ANCHOR/VARIANT/STATE/UNSOURCED）。
2. **合理性反推**：什么元素组合会产生什么**涌现效果**——类似"官能团"。
3. **数值映射**：观测值 ↔ 元素轴 ↔ number provider（确定性）。
4. **深入游戏融合但不硬编码**：深度来自"原语组合 + 数据"，代码不出现具体物品名。

---

## 1. 统一判据

每个机制只回答：

| 问题 | 产物 |
|---|---|
| 观测到什么行为？ | 机制页的数值/表 |
| 约束哪个元素轴？ | `cohesion/energy/reactivity/affinity/valence` + `density/opacity/lubricity/resilience/adhesion/acoustic/porosity` |
| 以什么方式参与 binding？ | `seed` / `verify` / `state` / `identity` |
| 落在哪个 registry？ | `contribution/<type>/`、`properties/blocks/`、`variants/`、`atmospheres/`、`values/`、`counts/` |

---

## 2. Binding 官能团（反推的核心）

"官能团"= **元素轴的区间模式**，不是物品名。机制观测到效果后，反推组成应落在哪个模式：

| 官能团原语 | 轴模式（概念） | 产生的效果 |
|---|---|---|
| `LUMINOPHORE` | `energy` 高、`cohesion` 中低 | 发光（Light） |
| `LATTICE` | `cohesion` 高、`density` 中高 | 硬、抗爆（Breaking/Explosion） |
| `VALENT_METAL` | `valence` 高、`affinity` 中 | 工具等级/导电（Tiers/Redstone） |
| `ENERGETIC` | `energy` 高、`reactivity` 高 | 易燃/易爆（Explosion/Fire） |
| `ACOUSTIC` | `acoustic` 高、`porosity` 高 | 隔音（Sound/Amethyst） |
| `LUBRICANT` | `lubricity` 高、`cohesion` 低 | 低摩擦（Ice/Soul sand） |
| `GRANULAR` | `density` 高、`cohesion` 低 | 受重力（Sand/Gravel） |
| `POROUS` | `porosity` 高 | 可注水/吸附（Waterlogging） |
| `OXIDIZABLE` | `affinity` 对氧高、`valence` 中 | 风化/氧化（Oxidation） |
| `RESILIENT` | `resilience` 高 | 弹跳（Slime） |
| `ADHESIVE` | `adhesion` 高 | 粘滞（Slime/Honey） |

> 反推链：**观测效果 → 官能团 → 轴区间 → 元素组合**。同一效果可由不同组合实现（有效退化性），只要轴区间满足。

---

## 3. 数据来源模式（重要，适用于所有机制）

- **生成（base）**：原版已有的数据（光、硬度、抗爆、摩擦、食物组件…）由内部原语从 `BlockState` / `DataComponents` 生成，**不手写 JSON**。
- **JSON（override / special）**：只用于 **replace** 生成项，或 **新增特例**（binding 特有、原版没有的关系）。
- **合并优先级**：JSON 覆盖生成；生成只填充未被覆盖的目标（例如某方块已有 JSON light，就不再生成它的 light）。
- **声明式入口**：`data/elesora/binding/generated/<id>.json`，形如 `{ "version": 1, "source": "block/light", "type": "elesora:light" }`（类似 `item/generated`）。
- **生成源原语**：`block/light`、`block/properties`、`block/acoustic`、`block/electrical`、`item/components/food` … 代码实现 source，JSON 只引用。
- **关系原语**：`conversion/<id>.json`（一对象一文件，不再接受数组）记录 from→to + method + kind（氧化/刮除/涂蜡/物理/相变/水合/侵染…）；`from` 可为 `#tag`，`to` 必须是具体方块；`reaction/` 只写组成增量。

> 记住：**能由游戏属性/组件直接得到的，一律生成；JSON 只写差异与特例。** 不光是 light。

---

## 4. 机制索引

| Mechanics 分区 | 文档 |
|---|---|
| Light | `01-light.md` |
| Breaking / Materials / Tiers / Durability | `02-breaking-materials-tiers.md` |
| Explosions / Redstone | `03-explosion-redstone.md` |
| Sound / Friction / Gravity / Waterlogging | `04-sound-friction-gravity-waterlogging.md` |
| Oxidation / Weather / Biome / Altitude / Daylight | `05-oxidation-weather-atmosphere.md` |
| Crafting / Smelting / Brewing / Anvil | `06-crafting-smelting-brewing-anvil.md` |
| Block conversion（页面外但关键） | `08-block-conversion.md` |
| Movement / Player status / Attributes / Rarity / Tint / Unintended | `07-non-binding.md` |
| 子系统专项（生物/食物/酿造/烟花/装备合金） | `../systems/README.md` |

---

## 5. 参与方式与硬律

| 方式 | 含义 |
|---|---|
| `seed` | 无配方/无来源 → 由观测属性分配元素 |
| `verify` | 有配方/有来源 → 断言 `predicted(组成) ≈ observed` |
| `state` | 改变组成（化学/状态，开系统加大气） |
| `identity` | 只影响分组/身份，不改组成 |

```
守恒：support(o) ⊆ support(inputs) ∪ atmosphere；计数不超；质量受限
行为：predicted(组成) ≈ observed(机制)（容差内）
```

违反先 `flag`（审计/`DefectView`），稳定后再 `reject`（重新分配元素）。随机项用 `hash(itemId+salt+providerId)`。

---

## 6. 工作流

```
tools/wiki.ps1 -Page <Title>      # curl ?action=raw → tools/.wiki/<Title>.txt
读本地缓存 → 抽表 → 映射到轴/官能团 → 生成 JSON → build + smoke → 审计
```

禁止：代码里写具体物品名；数据写进 config；把多个对象塞进一个数组。
