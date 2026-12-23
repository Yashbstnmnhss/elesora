# 流体系统 v1 实施计划（2026-12-22）

状态：实施计划。基线 `HEAD 4db49f3`；前置分析见 `docs/work/fluid-system-rethink.md`。本计划依据用户在多轮问答中锁定的决策编写。旧世界不做迁移，新世界默认启用新液体系统；所有修改必须按切片在隔离 worktree 完成，每片提供单元测试、GameTest、客户端证据和对账报告。

> 实施进度（2026-12-22）：S0–S4 已按隔离切片合入 `main`（`39b8b35`、`9b05a16`、`88d9044`、`19b2295`、`ed4a283`），均完成纯模型/规则/单元测试；S5 已补世界 tick 提交、相平衡缓存与只读视图内核并通过 56 个定向测试，见 `docs/work/fluid-s5-finalize.md`。S6 已把 `FluidWorldSavedData`/`LiquidWorldTicker`/真实 `Level` 几何与投影以显式 opt-in 运行时接入 `Elesora`，并加入旧链隔离守卫与命令；S7 已实现无旧数据新世界默认 `FINITE_NEW` 激活、`ChunkEvent` 区块队列与 `WorldgenWaterInitializer` 有限水源初始化；S8 已接入 finite 模式水桶/空桶与 waterlogged 取放适配器；S9 已接入 `LiquidView` 网络 payload、客户端只读状态与现有 `LiquidFieldRenderer` 渲染连线；S10 已实际启动客户端抓取俯视/侧视截图验证 full/partial/waterlogged 渲染与真实服务器 tick 下落流动，见 `docs/work/fluid-s10-client-verify.md`；S11 修复自由水网格/叠画与水体贴图（水格改用原版 `water_still` 贴图/透明度）、横向扩散最小水层与 3x3 找平、含水/受限格不漏流、世界生成未转换原版水几何防漏守卫、跨区块受控水体体积守恒；S12 将自由水面高度对齐原版 `amount/9`（满格 8/9）消除原版/v1 水面台阶，新增含水楼梯受水不漏流探针与 GameTest、自然海洋区块体积守恒与截图验证；S13 逐 tick 排查并修复瀑布离散跳格、柱顶对角伞状扩散、不完整方块按填充率（水头）比较，新增真实玩家水桶倾倒/回收与通道+瀑布客户端截图、流域侧面 `water_flow` 贴图；S14 接入 finite 模式水炼药锅适配器（封存 cell、桶/瓶交互、`lowerFillLevel` 扣账本、`water_cauldron[level]` 投影）与 3 个 GameTest、客户端水炼药锅投影截图；S15 将水桶探针改为真实客户端 `useItemOn` 发包→服务端 `RightClickBlock`→`FluidBucketCompat` 链路；S16 按用户反馈补齐不完整方块流出（受限格按水头 `volume/capacity` 参与横向/向下流动，含水楼梯 `0.25` 邻接空气收敛 `0.05/0.2`，炼药锅仍 sealed），并把水桶探针改为客户端真实 POV 射线 `Item.getPlayerPOVHitResult` 后发包；S17 统一客户端流体射线形状与视觉高度契约（`LiquidVolume.flowAmount/surfaceHeight` 共享 `1/9` 水位量化，渲染顶面/邻格高度与客户端 `getFluidState` amount 完全一致）；S18 接入 finite 模式海绵适配器（`SpongeBlock.tryAbsorbWater` mixin、按规则容量/半径连续水格 BFS 吸收、湿海绵 cell 守恒存储与破坏释放、GameTest 2 项）；S19 新增客户端受控阶梯河道/多级跌水/集水潭长距离流动场景（4 水源推进 14 格、40 tick 总水量 `4.0` 守恒，截图 `fluid_v1_river.png`）；S20 验证 finite v1 自由水/含水楼梯投影可驱动原版农田 `randomTick` 补水（2 个 GameTest），并在隔离 worktree 干净新世界完成 `runServer` smoke（`FINITE_NEW`、绑定 100%、`Done`）；S21 退场 8 个已有 finite v1 等价覆盖的旧链重复 GameTest，基线失败 `80 → 72`（总测试 `342 → 334`，finite v1 批次全部通过）；S22 修复破坏含水方块后 cell 未重新投影问题（`BreakEvent` 延迟 `FluidServerRuntime.reproject` + 新 GameTest `brokenWaterloggedStairsReleasesProjectedWater`），并退场 3 个旧链破坏用例，基线失败 `72 → 69`（总测试 332）；S23 修复实心块替换含水/水格后幽灵 cell（`onBlockChanged`、桶/海绵 capacity 校验）、重写含水渲染逐盒高度/邻格面剔除/湿壳、补 3 个含水 GameTest（总测试 335，基线失败仍 69），并在真实新世界自然生成河流 chunk 完成 `fluid_v1_natural_river.png` 实机截图；S24 实现 v1 分层最小闭环（`LiquidView.Cell.layers` + payload 多层 + 渲染多层 + `LiquidTransfer.split` 多相按层取上层，NBT 仍存组成并派生层），补单测、GameTest（总测试 336，基线失败仍 69）与 `fluid_v1_layers.png` 实机截图（探针临时 χ override 演示）；S25 补客户端真实 `MultiPlayerGameMode` 放置/破坏含水楼梯链路（POV 射线 `useItemOn` → 服务端投影 `waterlogged=true`；创造 `startDestroyBlock` → `BreakEvent` 重建 `water[level=6]`，`fluid_v1_gui_interact.png`），并退场 3 个旧链重复 GameTest（基线失败 `69 → 66`，总测试 333）；S26 将 `fluid.json` `v1.interaction.critical_chi` 调整为 `0.01` 使默认元素表 χ 可自然超阈值，移除分层 GameTest 的 override 并在默认新世界探针自然分出 `I1/Dt1` 两层（`override=false`，`fluid_v1_layers.png`）；S27 按用户“流动鬼畜”反馈做渲染平滑（`LiquidFieldState.displayVolume` 时间插值 + `LiquidVolume.renderSurfaceHeight` 连续高度 + 客户端射线形状 `shapeAmount` 向上取整保证 ≥ 视觉水面），单测/GameTest/客户端回归通过，见 `docs/work/fluid-s11-lateral-flow-render.md`、`docs/work/fluid-s12-water-surface-and-contained-flow.md`、`docs/work/fluid-s13-bucket-waterfall-flow.md`、`docs/work/fluid-s14-cauldron-adapter.md`、`docs/work/fluid-s15-client-bucket-input.md`、`docs/work/fluid-s16-contained-outflow-pov.md`、`docs/work/fluid-s17-fluid-shape-height-contract.md`、`docs/work/fluid-s18-sponge-adapter.md`、`docs/work/fluid-s19-river-waterfall-scene.md`、`docs/work/fluid-s20-farmland-smoke.md`、`docs/work/fluid-s21-retire-baseline-tests.md`、`docs/work/fluid-s22-waterlogged-break-release.md`、`docs/work/fluid-s23-waterlogged-ghost-render-natural-river.md`、`docs/work/fluid-s24-v1-layering.md`、`docs/work/fluid-s25-client-place-break-baseline.md`、`docs/work/fluid-s26-natural-layering-rule.md`、`docs/work/fluid-s27-flow-render-smoothing.md`。新增真实 `ServerLevel` GameTest 通过但整套仍有 80 个旧链/基线失败；**自然世界长距离流动/移动中渲染/客户端性能、其余原版适配器、有限模式旧气体/热账持久化迁移、smoke 以及旧链退场仍未完成**；计划各片“单元测试 + GameTest + 客户端证据”尚需逐项闭环。

## 1. 已锁定决策

| 主题 | 决策 |
|---|---|
| 广义含水 | 由相组成派生能力；尽量迎合原版硬编码行为，迎合不了再改；不写死物品/元素名。所有 water-like 相按派生能力生效。 |
| 水的身份 | 主水也由绑定/世界求解器按元素性质原语选出；每世界至少一个主 water anchor；原版水、水桶、药水水底等映射到该主水物种；额外 water-like 物种数量由世界规则上限控制。 |
| 世界模式 | 所有新世界默认有限水模式；自然海洋按世界规则初始化有限库存；旧世界警告/拒绝，不迁移、不保证可玩；开发阶段不为旧流体账写迁移。 |
| 流动 | 托管后 source 有限，`source=满格`；flowing 是体积/水位投影，不重复记第二份量；每个位置最终都是可反应/互溶/分层的 cell；原版源/流水首次在有限世界载入时按连通体/世界规则有限化。 |
| 状态原语 | 权威状态只存逐物种量 `n_i` + 温度/焓；体积、密度、相、压力、颜色、层高全部派生；禁止整数化 `mixture()` 参与物理。 |
| 微量阈值 | 按物种绝对量与摩尔分数双阈值；冻结双低、解冻双高滞回；低阈值只冻结模拟/显示，不删除物种，守恒账保留。 |
| 相平衡 | 元素原语派生的通用模型覆盖全部物种，允许数据校准覆盖；统一求解互溶、分层、萃取、溶解/饱和/析出，废弃旧的 `polarity_gap`/`medium_fraction`/`equilibrium_ratio` 启发式并行链。 |
| 反应 | 方向为参数化反应族模板 + 世界编译期反应目录；当前主任务是液体逻辑，v1 只实现原版水交互必需的最小反应模板（水和熔岩/灭火/产汽），完整反应目录后置。 |
| 固体部分溶解 | 物品用 `ItemStack` 组件存精确余量；原版方块用坐标残余映射；自有方块/Form 用残余 BE；v1 两者都做。 |
| 压力/破裂 | `Enclosure` 判密封，`ContainerSpec` 给强度，无 ContainerSpec 的围壁取最弱材质/方块强度；超压使容器失效并释放内容，不做爆炸伤害。 |
| 持久化/事务 | 区块保存/attachment 为主；跨区块操作使用持久 journal + 单事务，启动/加载重放并幂等恢复；pending 是持有者不是环境损失。 |
| 原版验收 | v1 验收清单包含：水桶/空桶、炼药锅/瓶子、waterlogged、农田灌溉、游泳/溺水/船/实体、混凝土硬化、海绵、灭火/熔岩遇水、滴水石/气泡柱/钓鱼、密闭容器超压/破裂；加互溶/分层/溶解与部分固体残余。 |
| 验证 | 已允许单元测试 + GameTest + 客户端验证；每片必须有证据后才进入下一片。 |

## 2. 目标架构与边界

### 2.1 包布局（全部在现有 `materialize.liquid` 下，不新增注册表/物种表/顶层 datapack 目录）

```text
materialize/liquid/
  core/         FluidContent, VolumeModel, ThermalModel, TracePolicy, FluidProperties
  equilibrium/  InteractionModel, LiquidEquilibrium, PhaseAllocation, AqueousView,
                ReactionTemplate, ReactionCatalog
  world/        FluidWorldMode, LiquidWorld, ChunkLiquidStore, LiquidGeometry,
                LiquidTransaction, LiquidJournal, LiquidProjection, WorldgenWaterBaseline
  compat/       原版交互适配器（bucket/cauldron/waterlogged/farmland/entity/concrete/
                sponge/fire/dripstone/pressure 等）
  presentation/ 只读 LiquidView 载荷（服务端生成，客户端只读）
```

约束：

- `core`/`equilibrium` 是纯计算包，不依赖客户端/世界类；`world` 管持有者/事务/投影；`compat` 只做原版入口适配；`presentation` 只读。
- 复用 `CompositionData`、`ElementTable`、`ElementCount`、`HeatRules`、`FluidRules` 等已有原语；不新增注册表、物种表、物质身份表。
- 数据字段只放现有 `rules/`（`fluid.json` 及其校准/阈值字段）与已有 `binding/` 类型；不新增顶层目录；代码不写具体物品/方块/元素名，不写注释。
- 旧流体类在切片 5 清理；新世界不再调用 `ContentField`/`SubstanceLiquidBlockEntity`/`Reservoir`/`NativeLiquidBridge`/`InfiniteWaterSupply`/旧 `LiquidFieldManager` 的库存路径。

### 2.2 核心状态与事务契约

- `FluidContent`：`Map<SpeciesKey, Amount>` + 温度（或焓）。`SpeciesKey` 沿用 `CompositionData` 的身份语义（含元素变体/结构身份）。不存 `volume`。
- `VolumeModel.of(content)`：`V = Σ n_i·v_i(T) + 可校准过量项`，返回派生体积；容量是几何约束。`ThermalModel` 从内容/温度派生热容和焓；所有混合/反应/相变按焓收支。
- `TracePolicy`：每格每物种检查绝对量与摩尔分数双阈值；冻结集合是派生视图，读写/传输/反应/显示按冻结集合跳过，但守恒审计始终包含完整 `n_i`；冻结/解冻带滞回，阈值进 `rules/fluid.json`。
- `LiquidTransaction.plan(...)`：输入持有者快照、源/目的、几何、模型参数，输出逐物种 `Δn`、热量/焓变化、体积/容量校验、拒绝量、pending/外部源账；全部校验通过后 `commit` 一次应用。禁止“先改一方再补另一方”。
- 唯一空间 owner：新世界中 `MANAGED` 位置由 `ChunkLiquidStore` 唯一持有；`NATIVE` 仅作为有限世界初始化前的原版边界（新世界加载时按规则转换）；旧世界的 `LEGACY` 不进入新系统。方块、`FluidState`、`WATERLOGGED` 只是投影。
- `LiquidGeometry`：从方块形状/空腔/孔隙/吸收能力算容量与接触面；`WATERLOGGED` 布尔值不参与容量真值。`WATERLOGGED` 只在水样投影满足兼容条件时保持原版 `true`。
- `LiquidJournal`：记录跨区块事务参与格、前态/目标操作/事务号；提交先写 journal 再应用各区块 store；加载时校验区块/格身份并幂等重放；损坏/冲突日志保留并阻止部分发布，不静默回退。
- 世界模式与旧档守卫：新世界在创建时写入 `FluidWorldMode.FINITE` 元数据；若检测到旧流体数据/无新模式标记，启动/加载时明确 WARN/ERROR 并拒绝新流体初始化，不删除、不改写旧文件，不保证旧世界可玩。

### 2.3 主水角色、广义含水与相模型

- `WaterRoleResolver` 在世界初始化/绑定编译期运行：从元素性质原语与规则候选中选出**唯一主 water anchor 物种**，并将原版 `minecraft:water`、水桶、药水水底等原版水映射绑定到该物种；求解结果写入世界/绑定快照，重载确定性一致。规则允许额外 water-like 物种，数量上限在数据中；若主水候选为空必须有明确失败诊断（不得悄悄挑一个不满足规则的物种）。
- `AqueousView.of(phase)` 从相组成和模型派生：水物种/水活度/水摩尔分数、连续介质、密度、粘度、温度、颜色/透明度、可呼吸性/毒性/酸碱性等。具体阈值/规则放 `rules/fluid.json` 或校准数据；每个原版行为只查对应派生能力，不查名字/标签/颜色。
- `InteractionModel`：默认由元素轴（极性/内聚/能量/价态等已有原语）计算物种相互作用与活度，数据可声明校准覆盖；覆盖优先级在模型入口固定并记录来源，同一输入确定性。旧三套启发式不再参与新内核。
- `LiquidEquilibrium.solve(content, T, P, rules)`：统一输出 `List<PhaseAllocation>`，每相含物种量、相性质、密度；总 `Σphase = content`。支持纯/二元/三元及有界物种预算；解失败或超出支持范围返回 `Unevaluated` 并拒绝依赖该结果的分层/萃取收益，不退回旧启发式。密度只决定上下/取出顺序，不决定互溶。
- `ReactionTemplate`/`ReactionCatalog`：模板由数据声明反应族与元素原语匹配规则，世界编译期生成并验证目录；运行期按目录与条件执行配平反应，逐元素变体/焓对账。v1 只实现原版水循环需要的最小模板（例如水/熔岩/灭火/产汽），完整目录后续切片。
- 溶解/析出：固相持有者与液相在同一 `plan` 中按饱和平衡同时增减；不得先加液体再事后回滚。部分固体：物品组件 `FluidSolidContent`（精确余量、来源/基准、冻结策略）；原版方块用 `SolidResidualStore`（按位置/chunk 保存余量，破坏/掉落/活塞/爆炸/邻居更新拦截），自有 Form 用残余 BE；挖掉/破坏时按余量生成带组件堆叠或按规则保留。

### 2.4 原版投影、流动与压力

- 有限新世界初始化：区块生成/加载路径检测原版水方块；对完整可识别水体按世界规则把 source 转为 `1` 满格 `FluidContent`，flowing 不重复计量、作为同一份库存的液位投影；源格/流水格由 `LiquidWorld` 接管并投影，之后原版 `FlowingFluid` 不得再写 MANAGE 格。海洋使用按 section 的紧凑均匀表示或按需展开，不能为全球海逐格长期分配对象；未加载区块不加载/不模拟，加载时按同一世界规则初始化并记入 `WORLDGEN_INITIAL` 源账。
- 托管流动：重力优先、按几何/接触面/可用体积联合求解，水位由派生体积/几何求；横向找平与下落同一批初值、多源无超分配。放置方块先规划保留空腔容量，余量按邻居/pending 持有者；无空间按规则拒绝或留 pending，不删除。支撑移除唤醒和跨区块 journal 在写回前完成。
- 原版投影：`FluidState`/方块状态由 store 派生；满格且水样可表示时投影 source，部分体积投影 flowing level/高度；托管格注册到投影/客户端视图，原版渲染/流体 tick 跳过重复部分。具体经 `Level.getFluidState` 投影、自定义流体类型或方块适配实现，必须保持 `MANAGED` 格不被原版流动写回。
- 压力/破裂：只有 `Enclosure` 判定密封的容器/受管空间参与气压计算；强度取 `ContainerSpec`（有则用）或围壁最弱材料/方块强度；液体近似不可压缩，超压或反应/注入超容量超过强度时使容器失效并释放内容到邻格/接收者/pending，不做爆炸伤害、不删除未接收内容。强度/损失规则写数据，不写死方块名。

## 3. 分片实施计划

每个切片独立 worktree、独立审计/实施文档、独立提交并 ff-only 合入 `main`；每片结束必须有单元测试、GameTest、相关客户端截图/日志和逐物种/热量/owner 对账；不通过不进入下一片。

### S0 · 契约、纯模型与角色求解

任务：
- 更新 `docs/DESIGN.md`/`docs/systems/07-materialize.md`/`docs/systems/10-vanilla-integration.md`/`docs/UNIFIED-MATTER-PLAN.md` 的决策摘要（按“改设计先改文档”）；不修改旧实现语义，只登记新世界模式/旧世界拒绝。
- 新增 `core` 纯模型：`FluidContent`、`VolumeModel`、`ThermalModel`、`TracePolicy`、基础 `FluidProperties`（全部只读派生）；用现有 `CompositionData/ElementTable`。
- 新增 `equilibrium/WaterRoleResolver`（主水选择/额外 water-like 上限/原版水绑定映射，结果进世界快照）与 `InteractionModel` 骨架/校准入口；明确空候选失败。
- 在现有 `rules/fluid.json` 增加/整理新模型阈值与校准字段的 codec（不新增顶层目录）；旧字段暂时保留到旧链删除。
- 旧世界守卫骨架：新世界模式元数据、旧流体数据检测与 WARN/拒绝逻辑（不迁移/不删除）。
验收：
- 纯 Java 单测：体积派生守恒、焓混合守恒、双阈值冻结/滞回不丢物种、主水求解确定性（两个世界种子/重载/规则哈希）、数据校准优先级。
- 编译通过；不启动世界（S1 起接入）。

### S1 · 单 owner 空间账本、有限水世界与基础输运/投影

任务：
- `world`：`ChunkLiquidStore`（区块保存/attachment、稀疏 cell/海洋紧凑初始化）、`LiquidWorld`（维度协调、owner、事务入口）、`LiquidGeometry`（空腔/孔隙/接触/放置容量）、`LiquidJournal`（跨区块单事务/重放）、`WorldgenWaterBaseline`（有限世界 source 初始化、源账）。
- 投影：`LiquidProjection` 把 store 投影成原版水/方块状态/`WATERLOGGED`/flowing level；接管范围内取消/屏蔽原版流体写回；客户端只读 payload/基础 `LiquidFieldRenderer` 适配有限水高度和体积。
- 流动：重力、横向液位找平、下落唤醒、多源联合结算、放置挤占保留/溢出/pending；无体积重复账；区块边界走 journal。
验收（GameTest + 单元测试 + 客户端）：
- 有限新世界生成有限水池/海洋 chunk；`source=满格`，flowing 不重复计数，抽干/放置/保存重载后库存一致。
- 重力下落、两格/多格找平、多源竞争、放置方块保留空腔与余量转移/pending、方块支撑移除下落；跨区块事务中途崩溃模拟重放幂等。
- 客户端画面有限水与水位/光照/透明基本一致；无原版水叠画；客户端无写回。
- 旧世界被拒绝/警告，不产生半接管。

### S2 · 水接口核心原版适配与含水能力

任务：
- `AqueousView` 完整派生（水活度/水摩尔分数/介质属性/粘度/密度/可呼吸性等）；`WaterRoleResolver` 结果接入兼容层；所有 water-like 相按能力生效。
- 原版核心适配：水桶/空桶取放、炼药锅/瓶子、`waterlogged` 空腔挖掘/流动/投影、农田灌溉/耕地湿度/降雨交互；统一走 `LiquidTransaction`，源/目的容量与返还物对账。
- `compat` 薄适配器/事件；旧 `ContainerView`/物品组件接口只读接入，不新增特殊物品注册。
验收：
- 单元/GameTest：水桶/空桶/炼药锅/瓶子往返逐物种守恒；waterlogged 方块容量与挖掘/破坏/保存重载；农田在浅水/混合水样/高温/非水液体下按派生能力判断；主水/额外 water-like 各一例。
- 客户端：水桶/炼药锅/waterlogged 渲染、中文 tooltip/状态无重复/遮挡；截图与日志入 `docs/work`。
- 不修改食用/发射/制作跨存储账本；旧链不参与新世界。

### S3 · 实体、环境原版行为与压力破裂

任务：
- 实体/船/游泳/溺水/浮力由相物性派生；取消全局 `canSwim/canDrown` 单值；客户端/服务端共用只读派生接口。
- 混凝土粉末硬化、海绵吸收/挤干、灭火、熔岩遇水最小 `ReactionTemplate`（配平、产汽/固体产物与气体接收事务）、滴水石、气泡柱、钓鱼等原版入口按适配器接入；每项有 owner/未接收处理与规则数据。
- 压力/破裂：`Enclosure` 密封判定 + `ContainerSpec`/最弱围壁强度、气体压力规划、超压失效释放内容无爆炸伤害；与跨区块 journal 统一。
验收：
- GameTest/单测：水/盐水下游泳/溺水/船；混凝土、海绵、灭火、熔岩遇水产物的逐元素变体/热量/气体对账；滴水石/气泡柱/钓鱼调用受管库存而非原版标签；密闭房间/容器超压破裂内容不丢、邻域/ pending 守恒。
- 客户端验证实体/船/粒子/水色/压力反馈；`/reload` 后规则与快照确定性。

### S4 · 通用相平衡、互溶/分层/溶解与部分固体

任务：
- 完成 `InteractionModel`（元素原语 + 数据校准覆盖）和 `LiquidEquilibrium`（Gibbs/活度稳定性、相分裂、活度系数、统一饱和/析出）；替换旧 `LiquidLayers/PhaseDistribution/Solubility/Miscibility/LiquidReaction` 启发式；冻结/显示只在视图层使用；解失败返回 `Unevaluated`。
- 分层/萃取按平衡解；按点击高度取层、容器持有多层、界面/客户端只读视图与渲染层高一致；`budget` 不修改逻辑体积。
- 部分固体：物品 `FluidSolidContent` 组件 + 原版方块 `SolidResidualStore` + 自有 Form 残余 BE；接触溶解/饱和/析出同一事务；破坏/掉落/活塞/爆炸/重载按余量结算。
- 数据校准：在现有规则/绑定类型下支持校准覆盖；无写死物品名；用世界绑定按性质选可溶固体/非极性液体角色作为验收候选（如世界求解出的盐样/油样物质）。
验收：
- 纯计算单测：手算二元/三元互溶/分层/饱和；每种操作逐物种/元素变体/焓守恒；冻结阈值不删量；数据校准优先级确定性。
- GameTest：投入可溶固体到水相部分溶解→饱和→析出→按高度取上下层→瓶/桶转移→放置挤占→保存重载；物品/方块部分余量拦截破坏/活塞/爆炸正确；液体分层渲染与逻辑一致。
- 客户端视觉矩阵：分层高度/颜色/透明/水色/窄屏 tooltip；禁止以 UI 预算改变物理层体积。

### S5 · 旧链退场、性能与总验收

任务：
- 在新世界路径稳定后删除/替换旧流体库存链：`ContentField`（液体部分）、`Reservoir*`、`SubstanceLiquidBlockEntity` cell、`NativeLiquidBridge`、`InfiniteWaterSupply`、旧 `LiquidFieldManager/Ticker/Batch/Gravity/Displacement/Reaction/Layers/PhaseDistribution/Solubility` 等；保留必要气体/热账并明确迁移到新事务；按用户决定旧世界不支持迁移。
- 性能：大海洋紧凑初始化/按需展开、相平衡缓存按 tick/组成/规则哈希失效、同步预算、确定遍历顺序、无每帧大分配。
- 清理死代码/未用 import/旧测试预期；更新系统文档与本计划进度；运行完整单元/GameTest/客户端/ smoke（用户已授权）。
验收：
- 新世界默认有限模式全量原版清单通过；旧世界 WARN/拒绝不破坏旧文件；无两套 owner；逐物种/热量/owner 审计矩阵全绿。
- 客户端渲染/交互/窄屏/多人同步证据归档；性能预算与调参有日志。

## 4. 明确不纳入 v1（后续切片）

- 完整通用反应目录/反应动力学细节（v1 只做原版水循环必需最小模板）。
- 真实液体可压缩性、热膨胀、密闭爆炸伤害/方块破坏（v1 只做压力失效释放内容）。
- 旧世界流体迁移、旧 `Reservoir` 历史差额重分配。
- 药水/牛奶/食物/汤/碗瓶内容与食物系统的全闭环（后续按 U7 接入）；v1 只做原版水相关物品/容器入口。
- 通用第三方模组流体 capability 全覆盖；v1 先覆盖明确列出的原版机制与自有流体，未覆盖交互显式保持/拒绝而非半边耦合。
- 完整蒸发/凝结/气液平衡（v1 只接原版水循环与最小熔岩/灭火产汽所需气体事务）。

## 5. 每片证据模板与停止条件

每片 `docs/work/` 文档必须记录：

1. 改动文件、数据字段与设计文档同步情况；`git grep` 依赖方向检查。
2. 命令与结果：`gradlew test --tests ...`、`gradlew runGameTestServer`（或现有 GameTest 入口）、`tools/smoke-server.ps1`（如可用）、客户端 auto-demo/截图；实际输出/日志路径。
3. 守恒对账：每测试场景初始/终态逐物种、元素变体、体积派生值、焓/温度、owner 唯一性、pending/外部源账；不允许用环境账补差。
4. 原版对照：列明本片涉及的 vanilla 入口、适配位置、未覆盖项与 fallback；确认客户端只读。
5. 停止条件：任何守恒/事务/视觉对账失败、旧世界误启用、跨区块恢复不确定、未建模体系被静默给收益，均停止合入。

## 6. 风险与决策闸门

- **主水求解器**：元素性质轴和候选集必须可复现、可审计、每世界保底一个；若求解器找不到候选，必须有明确失败/回退策略而不是硬编码某物品。
- **通用相模型**：数值稳定性、相分裂唯一性、多物种组合性能、data calibration 优先级；先以有界物种预算和手算案例把关。
- **有限海洋性能**：新世界默认有限水，不能一加载就把全海洋变成密集对象；S1/S5 必须验证紧凑初始化和按需展开。
- **跨区块 journal 恢复**：需要故障注入/重放测试，不能只用内存回滚；不同保存交错必须保留日志并阻塞不确定发布。
- **原版投影/模组兼容**：新世界托管水与原版 `FluidState`/方块状态/`WATERLOGGED`/mod 查询的边界；不接受原版与新账本双 owner。
- **部分方块残余**：原版方块坐标映射的事件覆盖（活塞/爆炸/直接 setBlock/其他模组）和 ItemStack 组件合堆/分包/死亡掉落需逐项验证。
- **客户端**：分层高度、颜色/透明度、水群系色调、点击取层、窄屏 tooltip 与渲染只读必须与逻辑层同源。

## 7. 下一步

先执行 **S0**（纯模型/契约/角色求解/数据规则/旧世界守卫骨架），完成后才进入 S1；每个切片单独领取、单独提交。未完成 S0 前不改旧流动/原版桥接行为，不启动任何全量迁移。
