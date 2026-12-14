# 08 · Block conversion（方块转化）

> 来源：`tools/.wiki/Block_conversion.txt`。
> 重要性：这是 **variant / state / coating / phase** 关系的权威表，比单看配方更完整。
> Binding 目标：把"从 → 到 + 方法"作为关系原语，决定组成是等价（物理）、改变（化学/相变）还是涂层。

---

## 1. 页面给出的转换类别

| 类别 | 例子 | Binding 处理 |
|---|---|---|
| 氧化（time passing） | copper → exposed → weathered → oxidized | **STATE**（开系统，+oxidizer/solvent/inert） |
| 刮除（axe） | oxidized → weathered → exposed → copper | STATE 的反向关系（证据；组成仍按正向派生） |
| 涂蜡（honeycomb） | copper → waxed copper | **coating**（COMPOSITE，+coating） |
| 物理损伤（use/fall） | anvil → chipped → damaged → air | **VARIANT**（同一组成） |
| 相变 | ice ⇄ water / frosted ice | **STATE/phase**（同物质，相态变） |
| 水合 | concrete_powder → concrete | STATE（+water） |
| 去皮（axe） | log → stripped log | **VARIANT**（物理，同组成） |
| 土/草/菌丝 | dirt ⇄ grass/mycelium/podzol | STATE（覆盖层） |
| 浸染 | stone → infested stone | STATE（+entity 痕迹） |
| 吸收 | sponge ⇄ wet_sponge | STATE（+water） |
| 岩浆/水 | lava+water → obsidian/cobblestone/basalt | STATE（相变/冷却） |

---

## 2. 数据格式

`binding/conversion/<id>.json` 是一条**关系**，一个文件一个对象（`AGENTS.md` §10「一对象一文件」；当前 loader 仍接受数组，见 `BUGS.md` X11）：

```json
{
  "id": "elesora:strip_wood",
  "from": ["minecraft:oak_log", "minecraft:oak_wood", "minecraft:crimson_stem"],
  "to": ["minecraft:stripped_oak_log", "minecraft:stripped_oak_wood", "minecraft:stripped_crimson_stem"],
  "method": "axe",
  "kind": "physical"
}
```

- `from`：字符串或数组；每项是方块 id 或 `#tag`（标签表示一组来源）。
- `to`：字符串或与 `from` 等长的数组（逐位对应）；长度为 1 时广播到全部来源。目标必须是具体方块，不能是标签。
- `method`：`time` / `axe` / `honeycomb` / `use_or_fall` / `water` / `hoe` / `shovel` / `bone_meal` / `frost_walker` / `silverfish` …
- `kind`：`oxidation` / `scrape` / `coating` / `physical` / `phase` / `hydration` / `drying` / `coverage` / `cooling` / `infection` / `growth` …
- `kind` 决定 binding 原语：
  - `physical` → VARIANT（= 基体，**由 conversions 自动生成**，不再手写 variants）；
  - `oxidation` / `coverage` / `hydration` / `phase` → STATE（+ medium）；
  - `coating` → COMPOSITE（+ coating）。

文件按**机制**分组（铜氧化/刮除/涂蜡各一个文件、去皮一个文件、侵染一个文件、耕地一个文件…），而不是每个方块一个文件。

---

## 3. 已编码（38 组 / 178 条关系）

```
copper 氧化/刮除/涂蜡（block/cut/chiseled/grate/bulb/door/trapdoor/stairs/slab）  9 形 × 4 态
anvil → chipped → damaged → air                   (physical)
ice ⇄ water；water → frosted_ice                  (phase)
concrete_powder → concrete（16 色）               (hydration)
log/wood/stem/hyphae/bamboo → stripped（21 条）    (physical)
dirt ⇄ grass/mycelium/podzol；dirt → mud → clay   (coverage/hydration/drying)
farmland ← grass/dirt/path（hoe）；path ← grass/dirt（shovel）；farmland → dirt (physical)
nylium → netherrack                               (coverage)
sponge ⇄ wet_sponge                               (hydration/drying)
lava + water → obsidian/cobblestone/basalt；water → stone (cooling)
stone/cobblestone/*_stone_bricks/deepslate → infested (infection)
seagrass/short_grass/fern/small_dripleaf → tall（bone meal）(growth)
```

日志：`conversions: 38 entries` + `binding conversions: 178 relations ... missing=0`。

`missing=0` 是强校验：每条关系的 from/to（含铜 36 条、去皮 21 条、侵染 7 条、混凝土 16 条）
都必须在方块/物品注册表中存在；拼错 id 会在这里暴露。

---

## 4. 与 reactions / variants 的关系

- `conversions` 是**关系/证据层**：from→to、方法、kind；
- `reactions` 是**组成增量层**：base→product、add medium；
- `variants` 是**等价层**：physical（=基体）/ chemical（STATE 基体）。

三者互补：
```
conversion(kind=oxidation) → reaction(add medium) → STATE(product)
conversion(kind=physical)  → variant(physical，显式) → 同式
conversion(kind=coating)   → reaction(add coating) → COMPOSITE
```

`physical` 关系**不**自动生成 variants：转化不是等价关系的传递闭包
（`dirt→farmland`、`dirt→dirt_path`、`farmland→dirt` 会成环；`grass→farmland`
与 `grass→dirt` 的 STATE 会互相污染）。variants 仍显式声明，conversions 只做关系证据。

### 组合物 / 化合物 / 混合物

三者不是同一个概念，不能都塞进 `COMPOSITE`：

| 概念 | 判据 | binding 表达 |
|---|---|---|
| 组合物（assembly） | 部件可分离，身份保留 | `COMPOSITE`（+ `coating`/container）|
| 化合物（compound） | 新身份，固定配比，不可物理拆分 | `STATE` + reaction 固定增量 |
| 混合物（mixture） | 组分保留，配比可变 | `STATE` + reaction 可变增量（medium）|

因此 `source + coating` 是组合物；`copper → exposed` 是化合物/混合物层的 STATE；
`dirt → mud` 是混合物。组合物的原子预算不是固定槽位表：按**实际输入种类**取
`min(composite_budget_cap, composite_budget_scale × 输入种类数)`，支撑取输入并集。

---

## 5. 剩余 / 已知缺口

- 命令方块三态：presentation，不进 binding；
- copper bars/chain/chest/statue/lantern、brittle ice、tall dry grass、pale moss：
  仅 1.21.9+/1.21.4+，目标版本 1.21.1 不存在，不编码；
- 木头/菌丝体的 `stripped_wood`/`stripped_hyphae` 已是 physical variant，公式与 base 一致（`Do3Ur3Ar2`）；
- `white_concrete` 已由 hydration reaction 表达：`STATE EANOwAnInOnWEeSh` = powder `EANOwAnInOnWEe` + 角色元素 `Sh`；
  `normalise` 保证元素种类不被压掉（`limit >= counts.size()`），reaction 产物按 `kind` 判原语：
  `coating → COMPOSITE`、其余 → `STATE`（cap=0），不再被 `shape` 按 SUBSTANCE 压成 3 元素；
- `media → role → element` 已数据化：
  `roles/` 用 `tag`（`coating→insulating`、`inert→inert`、`entity_trace→skeletal`）或 `property+order`
  （`hydration→affinity max`、`solvent→cohesion min`、`oxidizer→reactivity max`）选元素；
  `media/` 只写 `{ "id", "role" }`；代码在 `binding.medium` 包；
- 7 种 `infested_*` 由 `reactions/infested.json` 表达：`base + entity_trace`，`STATE` 带骨骼痕迹元素；
- `farmland`/`dirt_path` 为 `dirt` 的 physical variant（`physical_tilled_dirt.json`），
  `expandGroups` 懒解析 base，公式与 `dirt` 一致（`E2Ow2On3`）。

---

## 6. 验收

- `conversions` 组数 + `binding conversions: N relations ... missing=M` 可查；
- `missing` 必须为 0：每条 from/to 都要在 `BuiltInRegistries.BLOCK/ITEM` 内；
- 目标是具体方块，标签只能出现在 `from`（校验在 decode）；
- 与 reactions/variants 不重复定义同一关系：conversions 做关系，组成由 reactions 推。
