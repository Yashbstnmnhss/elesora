# 架构：系统分层与包结构

> 状态：分层与边界已定；§3 是**目标包结构**，不是当前代码的逐字快照。
> 迁移阶段 P1–P4 已执行（见 §6），但 `registration/` 与根 `ElesoraComponents` 仍有 `DeferredRegister`，新增了 `mixin/`（见 `docs/BUGS.md` A2）。
> 本文取代 `DESIGN.md` §8 的包结构部分；玩法与数据规格仍以 `DESIGN.md` 为准。
> 始终生效的工程约束见根目录 `AGENTS.md`；已确认偏差见 `docs/BUGS.md`。

---

## 1. 横向分层

| 层 | 系统 | 职责 | 不做什么 |
|---|---|---|---|
| L0 | 热力学 / 动力学 | G = H − TS、熵、相态、Ea/速率、守恒；公理级 | 不认识物品、方块、容器 |
| L1 | 物质表达 | 元素、组成、化合物图（含单质）、混合物（Bundle）、描述符、命名标签 | 不读世界，不做反应 |
| L2 | 转化 Reaction | 由 L1 枚举通道、算 ΔG/Ea、机理与催化 | 不持有 T/P/V，不认识原版容器 |
| L2.5 | 执行环境 Container | 提供 T、P、V、边界、壁材、催化表面；工作站适配 + 自由 enclosure | 不定义反应规则 |
| L3 | 融合 Bindings | 原版物品/方块/实体/配方 → 物质；世界编译 + 运行期只读 + 领域视图 | 不在运行期改绑定 |
| L4 | 物化 Materialize | 相态在世界的体现、Form、相变后新物质进入世界 | 不做化学求解 |
| L5 | 发现与命名 | 发现状态机、定律卡、图鉴 | 不改物质身份 |
| — | 平台 | 注册、配置、网络、命令、客户端入口 | — |

依赖只能向下：`L5 → L4 → L3 → L2.5 → L2 → L1 → L0`。

---

## 2. 已定决策

### 2.1 Gas 属于 L4 物化

- 气体是“物质气态相在世界中的体现”，归 `materialize`。
- 内部拆两半，互不越界：
  - `materialize/gas/engine`：节点、n/v、T、V_free、守恒、通量（当前 `GasGrid`）。
  - `materialize/gas/presentation`：粒子、体积 billboard、云/方块形态、payload。
- 相变未启用；`phaseOf` 接口保留。气体身份仍是 binding 解出的物质。

### 2.2 Container 是接口 + 适配器

```
ReactionEnvironment { T, P, V, contents, boundary, wallMaterial, catalystSurface }
```

- 原版工作站（熔炉、炼药锅、炼药台…）是适配器；
- 自由 enclosure 是扫描出的几何（`V_free/A/leaks`）喂给同一接口；
- `ThermoSystem` 是状态实现，归 `container`；G/相态仍归 `thermo`；
- `reaction` 只依赖接口，不 import 具体方块。

### 2.3 Bindings 三层

| 子层 | 内容 | 时机 |
|---|---|---|
| `binding/compile` | 种子 → 元素表 → 候选组成 → 约束求解 → 快照 | 世界初始化 / reload |
| `binding/query` | 运行期只读：`binding(id)`、质量、相态、视图数据 | 每 tick |
| `binding/domain` | 领域投影 + 视图 + 薄适配器 | 运行期只读 |

领域（你说的 subsystems）是 `binding/domain/*`，不是并列引擎：

```
flora 动植物 · food 食物饮品 · potion 药水/箭 · tool 装备工具
alloy 合金锻造 · enchant 附魔/缺陷 · firework 烟花
```

统一形状：`projection(datapack) + view(read-only) + adapter(mechanics) + 可选 Formulation 曲线`。
新增领域 = 新目录 + JSON，不改引擎。

### 2.4 原语 vs 视图

| 原语 | 视图（可缓存，非身份） |
|---|---|
| `Element` | 符号/名称/颜色 |
| `ElementCount`（组成） | 式子、composition key、family |
| `MoleculeGraph / Compound` | 质量、密度、熔沸点、稳定性、极性 |
| `Bundle`（混合物/多相） | 溶液、熔液、合金、食物、药水（Formulation） |
| `Phase`、`T`、`P`、`V`、`n_i` | Assembly、缺陷/附魔容量、命名 |

---

## 3. 目标包结构

```
com.agsl.elesora
├─ platform/        Elesora, ElesoraClient, Config, network/, command/
├─ rules/           RulesReloadListener, 版本校验
├─ thermo/          FreeEnergy, Phase, Therm*, Kinetics 参数（L0）
├─ substance/       element/, compound/, bundle/, descriptor/, name/（L1）
├─ reaction/        engine, channel, mechanism, kinetics（L2）
├─ container/       environment/, enclosure/, kind/, ThermoSystem（L2.5）
├─ binding/         compile/, query/, domain/{flora,food,potion,tool,alloy,enchant,firework}（L3）
├─ materialize/     form/, phase/, gas/{engine,presentation}, device/（L4）
├─ content/         DeferredRegister、粒子类型等注册入口
├─ discovery/       state/, handbook/（L5）
└─ presentation/    client/, text/, lang/（只读）
```

与现状的差异：

| 现在 | 目标 |
|---|---|
| `element/RulesReloadListener` | `rules/` |
| `compound`、`thermo` 平级 | `substance/compound`、`thermo` 保留 |
| `binding` 99 文件混在一起 | `compile` / `query` / `domain/*` |
| `container` 里混 `FieldState`/`HeatField` | 场归 `materialize`（与 gas 同层）或 `field/`（见 §5-Q1） |
| `materialize/gas` | 拆 `engine` / `presentation` |
| `machine/` | `materialize/device/` |
| `client`/`text`/`lang` | `presentation/` |
| 根目录 `ElesoraComponents` | `content/` |

---

## 4. 领域 × 层

| 领域 | Bindings | Reaction / 机制 | Materialize / Form | Container |
|---|---|---|---|---|
| 动植物 | 实体/掉落 profile | 生长、腐烂、堆肥 | 种子/器官形态 | 堆肥箱、耕地 |
| 食物饮品 | `food` 组件 | 消化、发酵 | 碗/瓶形态 | 炼药锅、营火 |
| 药水/箭 | `potion_contents` | 酿造链、效果 | 瓶/滞留云 | 炼药台 |
| 装备工具 | 工具组件 | 磨损、修复 | 锭/头/柄 | 铁砧、砂轮 |
| 合金锻造 | Bundle/合金 | 混合 ΔG、共晶 | 锭/块 | 熔炉、高炉、窑 |
| 附魔 | 缺陷视图 | 附魔/祛魔 | — | 附魔台 |
| 烟花 | 组成 | 燃烧 | 火箭形态 | 合成台 |

---

## 5. 仍需确认（影响包名，不影响分层）

1. **热场归属**：热场与气场一起进 `materialize/`，还是独立 `field/`（`field/heat`、`field/gas`）？倾向：气体按你的决定进 materialize，热场暂留 `container/` 直到有独立需求。
2. **顶层物质包名**：`substance/` 统一，还是保留 `element/` + `compound/` 两个顶层？倾向 `substance/`，与“物质表达”一层对齐。
3. **设备**：温度计/压力表放 `materialize/device` 还是 `content/device`？倾向 `materialize/device`（它们体现测量）。
4. **发现与命名**：命名是标签（L1，`substance/name`），发现是知识状态（L5，`discovery`）。是否拆开？倾向拆开。

---

## 6. 迁移阶段

| 阶段 | 内容 | 状态 |
|---|---|---|
| P1 | `RulesReloadListener` → `rules/`；`BindingSnapshotPayload` → `platform/network/`；`FieldCells/FieldDebug*` → `field/debug/` | ✅ build 204/0 + smoke |
| P2 | `binding` 拆 `compile/query/domain`；只动包与 import | ✅ `compile`（BindingSolver/Conservation/MassLedger/MassAudit）、`query`（Binding/CompositionStore）、`domain/food`（FoodSystem）、`view`（6 视图，显式 import）；build 204/0 + smoke |
| P3 | `materialize/gas` 拆 `engine/presentation`；`GasParticles` 归 `content`；`machine` → `materialize/device` | ✅ `engine`（Grid/Substance/Rules/Holder/SavedData/Parcel/Formula/CompartmentGraph）、`presentation`（Haze/Render payload）、`content`（GasParticles + Options）；build 203/0 + smoke |
| P4 | `substance/` 收拢 `element/compound`；`presentation` 收拢 `client/text/lang` | ✅ `element`+`compound` → `substance/`（30 文件）；`text`+`lang`+`client` → `presentation/`（26 文件）；build 204/0 + smoke |

每阶段独立提交；搬迁提交不改行为；`git grep` 校验依赖方向（无服务端 import client；`DeferredRegister` 只在 content）。
