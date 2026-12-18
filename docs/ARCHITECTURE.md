# 架构：系统分层与包结构

掉落物、称重和漏斗的目标边界及分工见 [掉落物反应、测重与原版搬运](systems/17-dropped-material-analysis.md)。binding 提供只读世界快照与可验证的质量投影，materialize 负责持有者、接触、Form 和库存转移，reaction 只接收环境与物种库存，platform 负责原版事件与网络，presentation 只消费服务端观察结果。具体包路径和类名须与现有重构边界核对。跨实体、区块、玩家及第三方容器的持久化原子性目前不是已实现保证。

按[重构实施手册](REFACTOR.md)逐项落地。R20–R29 处理依赖与绑定查询，R30–R40 处理计量和执行，R41–R49 处理领域接入、表现和回归。

参见[玩法与实现审查](PLAYABILITY.md#code)。其中区分当前类、缺失的表达能力与建议的调用顺序。提案不改变既有包依赖方向。

> 状态：分层与边界已定；§3 是**目标包结构**，不是当前代码的逐字快照。
> 迁移阶段 P1–P4 已执行（见 §6）；`registration/` 已移除，注册入口与 `ElesoraComponents` 统一在 `content/`；mixin 仅保留客户端 `presentation/client/mixin/`。
> 本文取代 `DESIGN.md` §8 的包结构部分；玩法与数据规格仍以 `DESIGN.md` 为准。
> 始终生效的工程约束见根目录 `AGENTS.md`；已确认偏差见 `docs/BUGS.md`。

---

## 跨系统调用边界（实施提案）

<a id="partition"></a>
### 分区依据与源码审计 · 2026-12-17

建议维持单个模组和现有顶层包。用**谁拥有状态、何时计算、允许依赖谁**决定分区。生物、厨房、合金等沿用领域目录。只有输入、输出、失败语义都一致的计算才共享。先用包依赖测试维护边界，暂不拆 Gradle 子项目。

当前 main 源码下 binding 有 178 个 Java 文件，materialize 有 108 个，presentation 有 84 个，含同目录测试。rules 只有一个 1151 行的 RulesReloadListener。规模只提示检查位置。下表根据非测试源文件的 import 和全限定引用复核，包之间相互引用不等于运行时递归。

| 当前连接 | 风险 | 建议切口与不变行为 |
|---|---|---|
| substance/element 的 ElementTable、ElementTableGenerator 引用 binding/isotope/IsotopeVariants，WorldTableFactory 直接问 FieldSpec.Holder | 构造世界底层输入反过来依赖上层绑定 | 同位素值类型与纯生成函数归 substance，字段规则解码留上层。初始化入口传入已解析的偏置，核对同种子元素表与变体顺序 |
| thermo 的 FreeEnergy、TermContext 等接收 Compound，substance 也引用 thermo | 名义上的 L0 和 L1 形成环 | 先提取只用数值、计数向量和参数的 L0 函数。遍历 Compound、查元素表的部分留在 L1 适配器。保留单位、边界值及求和顺序 |
| binding/query/Porosity 调用 BindingSolver.resolve，BindingSavedData 直接读取 RulesReloadListener.contentHash | 查询可能重新走阶段选择，存档与具体加载器耦合 | 先跟踪编译期与运行期调用。编译时允许使用求解上下文，运行时提供快照查询。版本由初始化入口传入，缺项返回明确的未知及原因，不隐式补抽 |
| container 的 ContainerBlock、ContainerCarrierTransfer 直接使用 ContentField、ContentCell，物化也依赖 container | 容器作为环境接口和具体世界执行者的职责混合 | L2.5 保留 ReactionEnvironment、容量与边界描述。接触世界液格的搬运逻辑归 L4，具体方块只转交操作。用满槽、半接收和拆方块测返还 |
| LiquidProperties 引用 SubstanceTint，FormItem 等引用 FormNames，BindingAudit 和 BindingDump 引用网络载荷 | 属性、展示与传输格式一起变化 | 先保留现有 codec 和显示结果。抽出与网络无关的只读摘要，平台编码，presentation 负责着色与命名。公共文本引用不等于服务端加载了客户端类 |

### 目标职责与公开入口

| 分区 | 拥有的事实 | 允许暴露的操作 | 禁止承担 |
|---|---|---|---|
| thermo、substance | 规律函数、元素表、组成、结构与带单位的量 | 计算性质、换算、验证身份与归一化 | 查方块、全局选槽、提交库存 |
| reaction、container 的环境接口 | 反应通道、计量与本次可见的边界条件 | 给出可行进度、各物种和热量的变化 | 持有具体锅、炉或 ItemStack。reaction 只见环境契约 |
| rules、binding/compile | 前者拥有加载过程，后者拥有世界求解过程 | 验证规则集、生成绑定和可解释的证据 | 在客户端、tooltip 或每次 tick 解析 JSON |
| binding/query、binding/domain | 前者读世界快照，后者将材料投影到领域 | 查询每件基准与部件关系，计算营养、工具响应等视图 | 保存第二份动态余量，反向写求解结果 |
| materialize、具体容器和平台交互适配 | 已存在的栈、槽、液格、气场等各自拥有自身库存 | 建立接触、试算、按实际接受量提交、发出变化 | 由渲染反推材料，跨持有者重复扣量 |
| discovery、notation、presentation | 已发现事实、符记语法、可丢弃的展示缓存分别管理 | 按权限生成可见摘要、解析、排版和绘制 | 根据显示名授予发现或创建物质 |
| content、platform | 前者集中注册，后者负责生命周期、命令和网络 | 将已构造的输入交给对应层，传输版本化结果 | 在事件、命令或网络包中再写一套领域规则 |

层级是编译依赖约束。运行时由外层把输入传给内层，再接回结果。若两个子系统都需要一段代码，放到两者都允许访问且理解其参数的最低层。不要给所有层增加一个全局服务定位器。

### 六类共同逻辑及复用限度

下列名称为职责描述，伪签名用于界定测试边界，不要求逐个创建接口。

| 共同逻辑 | 建议输入 → 输出 | 复用场景与边界 |
|---|---|---|
| 约束求解 | 目标、规则版本、世界上下文 → 绑定、证据、冲突 | 矿物、植物、装备共享 Relation / Constraint / Preference + Priority。保留现有 BindingSolver 阶段和提前返回的优先关系，先录制基线 |
| 身份、部件和计量 | 已知结构、角色、载体实际量 → 可分离份额 | 碗与汤、柄与刃、矿物与脉石共用分摊和余数校验。装配按部件拆，混合按可达相取，化合物需要有效转化。不能为三者提供无条件拆分 |
| 接触与边界 | 位置或槽、表面、相层、容量、权限 → 可达输入 | 刷洗、浸润、吸附、取样共享可达性与接收上限。原版判定由适配器提供，底层不识别具体方块 |
| 过程计算 | 有单位的输入、环境、持续时间 → 候选差量 | 炖煮与熔炼共享热交换，染色与洗脱共享双向交换。反应按计量进度，纯搬运逐物种对账。保留独立算子，不把所有过程塞进反应引擎 |
| 校验与提交 | 来源和目标版本、候选差量 → 成功、拒绝或未接管 | 桶、漏斗、手动操作共用拒收、余量和唯一提交语义。具体持有者实现写入，跨区块恢复不能靠普通对象复制承诺 |
| 派生与通知 | 已提交版本、观察权限、展示尺度 → 差量摘要 | 颜色、名称、声音、发现提示、命令共用事实。一次性事件与持续状态分开，重连补状态不重播产出 |

**最小验证链**。先用洗脱和分汤两个调用者验证分份与余量，只有洗脱需要亲和计算。以冷却合金作为反例，它可复用热量计算和提交，不应被迫实现盛汤、可食或染色接口。只有一个调用者的私有细节先留在原类。

### 如何逐步迁移

1. 普通模型先建立非测试源文件包依赖基线，检查 import 与全限定引用。已有例外逐条列出，只阻止新增逆向边。独立检查服务端到 client 的引用。
2. 先解开规则读取与世界求解，按[数据加载方案](DATAPACK.md#rule-pipeline)隔离版本输入。记录当前阶段命中、未知项和绑定摘要，迁移前后同世界逐项比较。
3. 先改一个查询入口，再改一个载体操作。查询侧验证重复读不触发求解，操作侧验证部分接收、失败零变更及重复触发。包移动与行为修正分开提交。
4. 最后拆属性与表现的引用。比较序列化、已知样品名称和着色，启动独立服务端查客户端类泄漏。强模型只接有反例的身份迁移、提交冲突和耦合数值问题。

绑定编译提供只读材料与规则快照。由物化或平台适配器读取实际栈、容器与世界输入，投影为底层能够接收的组成、量和环境。反应只见环境接口，不识别锅、熔炉、武器或方块。执行端负责验证库存、提交和返还；表现端只读取结果。厨房、合金、武器可复用同一组计算，不能在低层引入具体领域依赖。

测试先给出不可变输入和预期变化，再接一次真实操作。多端转移或保存失败按 [H2](SYSTEM_REVIEW.md) 处理。具体入口见 [MC 接入](MC_INTEGRATION.md)。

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

与现状的差异（2026-12-15 复核：P1–P4 后多数已完成；仍存留的见各行）：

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

1. **热场归属**（未定）：热场与气场一起进 `materialize/`，还是独立 `field/`？现状：`FieldState`/`FieldManager` 仍在 `container/`。
2. **顶层物质包名**（已定）：采用 `substance/`（`substance/element`、`substance/compound`）。
3. **设备**（已定）：温度计/压力表在 `materialize/device/`。
4. **发现与命名**（部分）：命名由 `substance/element` 生成、`presentation/lang` 显示；发现系统尚未实现（无 `discovery/` 包）。

---

## 6. 迁移阶段

| 阶段 | 内容 | 状态 |
|---|---|---|
| P1 | `RulesReloadListener` → `rules/`；`BindingSnapshotPayload` → `platform/network/`；`FieldCells/FieldDebug*` → `field/debug/` | ✅ build 204/0 + smoke |
| P2 | `binding` 拆 `compile/query/domain`；只动包与 import | ✅ `compile`（BindingSolver/Conservation/MassLedger/MassAudit）、`query`（Binding/CompositionStore）、`domain/food`（FoodSystem）、`view`（6 视图，显式 import）；build 204/0 + smoke |
| P3 | `materialize/gas` 拆 `engine/presentation`；`GasParticles` 归 `content`；`machine` → `materialize/device` | ✅ `engine`（Grid/Substance/Rules/Holder/SavedData/Parcel/Formula/CompartmentGraph）、`presentation`（Haze/Render payload）、`content`（GasParticles + Options）；build 203/0 + smoke |
| P4 | `substance/` 收拢 `element/compound`；`presentation` 收拢 `client/text/lang` | ✅ `element`+`compound` → `substance/`（30 文件）；`text`+`lang`+`client` → `presentation/`（26 文件）；build 204/0 + smoke |

每阶段独立提交；搬迁提交不改行为；`git grep` 校验依赖方向（无服务端 import client；`DeferredRegister` 只在 content）。
