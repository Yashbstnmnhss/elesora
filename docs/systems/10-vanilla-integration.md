# 10 · 原版集成：mixin / 替换 / 事件拦截

> 2026-12-22 最新主线：液体/原版水相关的桥接、`WATERLOGGED`、无限水、`SubstanceFlowing`、旧 `WaterloggedFluidMixin` 等过渡方案由 [流体系统 v1 实施计划](../work/fluid-system-v1-plan.md) 取代（S2–S3 接入 compat，S5 退场旧链）；新世界托管水与原版投影边界按该计划执行。本文涉及旧液体桥接的登记与代码快照仅作历史证据；其他原版集成（气体、Form、GUI、事件）仍有效，新增登记前先对照 v1 计划确认是否属于新 compat 层。

补充的过渡服务端接入：`materialize.liquid.mixin.WaterloggedFluidMixin` 在已能唯一定位旧储层的原版流体 tick 时转交有限库存求解，并阻止原版流动覆盖已有液场；其他原版流体保持原路径。水体邻格仍可能观察原版状态，迁移和跨文件恢复未完成，需在允许验证时核对 1.21.1 客户端、服务端和模组兼容。

原版水与熔岩统一、含水空腔、自然海洋和 source/flowing 的后续目标见 [统一物质与全相态物化计划](../UNIFIED-MATTER-PLAN.md)。无限水及容量不足时的行为仍待玩家决定；本页历史桥接决策不能证明其已实现。

> 状态：板块立项（2026-12-16）。§0 的总原则与桥接方向已定；规则状态见 §5；§4 是当前代码快照；§6 是问答记录（已答的保留结论，未答的仍待定）；§9 为第二套规则审计；§10 为下一批。
> 目的：把所有“改原版”的落点集中登记、分类、约束和验收，避免它们散落在事件处理器、子类和 mixin 里变成隐式的第二真相。
> 相关：`DESIGN.md` §13.5（mixin 冲突防护）、`ARCHITECTURE.md` §1/§3、`AGENTS.md` §1/§8、`docs/ONTOLOGY.md`、`BUGS.md`、`visual_bugs.md`。
> 这不是“所有用到了原版类的地方”：只登记**改变原版行为或表现**的落点；纯新增注册与只读查询见 §7。

---

> [逐场景接入、行为差异与视觉验收](../MC_INTEGRATION.md)为候选方案，落地后按本文登记。


<a id="play-10"></a>

## 原版玩法实验 · 红石投料台（设计提案）

标记沿用[接入与验收说明](../MC_INTEGRATION.md#play-guide)。下列均为待验证目标，原版动作与新增效果分别说明。

### 组合 · 侦测器驱动发射器

**玩家操作**。侦测原版方块变化，先向空地发射，再换成适配接收端。

**接入与结算**。按实际分发动作尝试一次。未接管走原版，拒绝保留物品，提交后禁止再弹出。无可靠取消点时关闭扩展。

**画面与反馈**。保留机械声，入槽才更新液面，客户端粒子不触发侦测。

**对照验收**。连续更新、中途拆除按真实分发次数核账，不能假定每次变化都投料。

### 沿用 · 比较器锁斗

**玩家操作**。缓存箱接比较器和锁斗电路，补满再取样，换相同占槽量不同浓度的样品。

**接入与结算**。保留原版信号。部分移入只分出对应份额，信号不能换算 mol。

**画面与反馈**。灯带显示库存信号，近查样品显示浓度。堵塞不重复播放成功动画。

**对照验收**。相同堆叠上限和数量下比较信号。锁斗、解锁、重载后逐槽核对。

**稳定与变化**。保留原版随机选槽与调度，记录实际输入和提交顺序后复测结算。

---

## 0. 总原则：原版行为是硬约束，物质按自身属性接入并反馈

> **原版行为作为硬约束；涌现出的新物质按自身属性接入，并反过来影响原版系统；最终让交互结果自然一致，而不是把原版的每条规则机械复制成第二套。**

三层含义：

1. **硬约束（constraint）**：原版系统的语义是边界条件。默认不去改写它：waterlogged 方块仍是 waterlogged，桶仍是桶，红石仍是红石，原版水仍是水。为了我们自己的方便而 cancel/替换原版逻辑，是需要单独批准的例外。
2. **接入（interface）**：新物质用原版/NeoForge 已有的接口表达自己：`FluidType`/`FluidState`、`BlockState` 属性、tag、`DataComponents`、capability、事件。接口能表达的，不用 mixin/子类重写同一规则。
3. **反馈（feedback）**：新物质的属性（组成、温度、压力、相态、密度、粘度、极性…）通过接口反过来影响原版系统（流动、浸没、相变、红石、活塞、爆炸、配方、生物…）。反馈必须由**派生属性**驱动，不能写“看到 X 就判 Y”的特判。

每个落点先判语义，再判机制（§2）：

| 语义 | 判据 | 处理 |
|---|---|---|
| **遵从** | 不改原版结果，只读取或表现 | 正常，登记即可 |
| **接入** | 用原版接口表达我们的属性，原版逻辑自己得出结论 | 首选 |
| **反馈** | 我们的派生属性改变原版结果，但通过原版接口/事件进入 | 允许；必须写明属性来源 |
| **覆盖** | 绕过原版接口，直接 cancel/替换原版逻辑 | 需要 `DECISIONS.md` 批准 + parity 测试 |
| **复制** | 在旁路重写一套原版规则（第二套真相） | 禁止；并回接口，或证明接口不足后立项扩展 |

“自然一致”的验收不是逐条对照原版源码，而是：**同一场景下，把我们的物质换成原版物质（或反过来），交互结果应当能用同一套原版规则解释**；解释不了的地方就是我们要补的接口或要批准的例外。

---

## 1. 什么算“改原版”

| 算 | 例子 | 为什么 |
|---|---|---|
| 向原版方法注入 | `@Mixin(FlowingFluid.class)` | 直接改原版字节码 |
| 继承并覆盖原版类型的行为 | `SubstanceFlowing extends BaseFlowingFluid`、`SubstanceLiquidBlock extends LiquidBlock`、`FormBlocks.Door extends DoorBlock` | 原版逻辑被我们的实现替换 |
| 监听原版事件并取消/改写 | `NeighborNotifyEvent` 转液体、`RightClickBlock` 接桶、`EntityPlaceEvent` 挤液 | 在原版流程中间改变结果 |
| 覆盖 vanilla 命名空间的数据 | `data/minecraft/...`、`assets/minecraft/...` | 原版内容被替换（当前为 0，见 §4.5） |
| 替换原版渲染/UI 挂钩 | `LiquidBlockRendererMixin`、`RenderLevelStageEvent`、`ViewportEvent`、tooltip 注入 | 改变玩家看到/读到的原版表现 |

| 不算（§7 另记） | 例子 |
|---|---|
| 新增自己的注册 | `ModBlocks`/`ModItems`/`ModFluids`/`ModBlockEntities`/`ModParticles`/`ModRecipes` |
| 只读查询原版注册表 | `BuiltInRegistries`、`ItemTags`、配方图读取 |
| 自己的 SavedData / 网络包 | `ContentField`、`GasGrid`、`LiquidCellArchive`、`BindingSnapshotPayload` |
| 生命周期回调 | `ServerStartedEvent`、`ServerStoppingEvent`、`ServerStoppedEvent` |
| 只继承、不覆盖行为 | `ContentDisplayBlock extends TransparentBlock`（无 `@Override`） |

判定口径：**如果去掉这段代码，原版行为会不同**，就是“改原版”。如果只是新增内容或读取原版，就不算。

---

## 2. 分类码

| 码 | 类型 | 说明 | 能否关 |
|---|---|---|---|
| `M` | Mixin 注入 | 直接改原版字节码；必须逐条登记 | 需 config（见 VI7） |
| `S` | 类型替换 | 继承原版/NeoForge 类型并覆盖方法 | 由方块/物品存在与否决定，通常无开关 |
| `E` | 事件拦截 | 监听事件并 cancel 或改状态 | 可读 config |
| `R` | 表现挂钩 | 渲染、雾、颜色、tooltip、粒子、客户端 tick；只读世界状态 | 可读 config |
| `D` | 数据覆盖 | 覆盖 `minecraft` 命名空间资源 | 由数据包决定 |
| `L` | 生命周期 | 启动/停止/保存，不改原版行为 | 不需要 |

同一个落点可能同时属于两类（例如 `SubstanceLiquidBlock` 既是 `S`，它的 ticker 又参与 `E8`）。登记时以**主要机制**为主类，交叉引用其它条。

---

## 3. 记录契约

每条至少要有：

| 字段 | 要求 |
|---|---|
| ID | `VI-M1`、`VI-S1`、`VI-E1`、`VI-R1`、`VI-D1`；稳定不复用 |
| 类型 | §2 的分类码 |
| 语义 | §0 的 遵从 / 接入 / 反馈 / 覆盖 / 复制；判为覆盖或复制时必须写理由与待办 |
| 目标 | 原版类 + 方法签名 / 事件类型；mixin 还要写 `at` 和 `cancellable` |
| 行为变化 | 原版本来做什么、我们改成什么；一句话能说清 |
| 作用域 | 全局 / 仅我们的 cell / 仅我们的方块 / 仅客户端 / 仅玩家附近 |
| 开关 | config key；没有就写“无”并给理由 |
| 不变量 | 触碰 R1–R6、AGENTS §3 或 ONTOLOGY 的哪条 |
| 证据 | `file:line`；客户端视觉给截图路径 |
| 测试 | 单测 / GameTest / smoke / 视觉矩阵 |
| 状态 | 已实现 / 提案 / 待定 / 已弃用 |

**ID 不复用**：条目删掉后保留号，不把号给新条目，避免旧日志/截图/测试引用错位。

---

## 4. 清单（2026-12-16 代码快照）

### 4.0 语义总览（按 §0 判定）

| ID | 机制 | 语义 | 依据 | 待办 |
|---|---|---|---|---|
| VI-M1 | mixin cancel `FlowingFluid.tick` | **覆盖**（全局；过渡期已批准） | 对任意 `waterlogged=true` 都 cancel，不只我们的格 | 桥接完成后删除（VI18） |
| VI-M2 | mixin cancel `LiquidBlockRenderer.tesselate` | **覆盖**（表现；已批准） | 对 `ledgerCell` 与 `naturalContained` 都隐藏原版水 | 保留：Q9 已定 B（自然含水也隐藏） |
| VI-S1 | `SubstanceFlowing` | **接入 + 覆盖** | `getSlopeFindDistance/getDropOff/getTickDelay` 是原版钩子（接入）；`tick` 绕过原版（覆盖，为保 BE cell） | 说明 `tick` 覆盖的必要性（Q5） |
| VI-S2 | `SubstanceLiquidBlock` | **接入** | 用 `LiquidBlock` + BE；`pickupBlock` 是扩展 | 保持；确认桶组件路径 |
| VI-S3 | `SubstanceFluidType` | **接入** | 用 `FluidType` 属性表达密度/粘度/温度/浸没/音效 | 保持 |
| VI-S4 | Form 方块族 | **接入** | 用原版方块基类，属性由组成投影 | 逐属性确认没有另一套硬度/爆炸/红石 |
| VI-S5 | Form 物品族 | **接入** | 用原版 `Item`/`BlockItem` | 保持 |
| VI-E1–E10 | 事件 | **接入 / 反馈** | 通过 NeoForge 事件；E3/E4 改世界状态 | 逐条确认 cancel 的是原版结果还是只做补充 |
| VI-R1–R9 | 渲染/UI | **反馈**（只读） | 不改世界状态 | 保持只读；R1/R2 的视觉替换算表现覆盖 |
| VI-D1 | 数据覆盖 | **覆盖** | 当前 0 | 保持 |

### 4.1 `M` Mixin

#### VI-M1 `WaterloggedFluidMixin`

| 字段 | 内容 |
|---|---|
| 目标 | `net.minecraft.world.level.material.FlowingFluid#tick(Level, BlockPos, FluidState)` |
| 注入 | `@Inject(at = @At("HEAD"), cancellable = true)`（`WaterloggedFluidMixin.java:16-18`） |
| 行为变化 | 若当前位置方块有 `WATERLOGGED` 且值为 `true`，直接 `callback.cancel()`，原版流体 tick 不执行 |
| 作用域 | **全局**：所有 `waterlogged=true` 的方块，包括原版水、自然含水方块、其它 mod 的含水方块；不只我们的 cell 或 `SubstanceLiquidBlock` |
| 开关 | 过渡开关，默认开（VI25）；具体 config key 待实现 |
| 不变量 | 原版 waterlogged 语义被改写；与 R4（密封容器受饱和蒸气压约束）不同层，属于“外部行为兼容”问题 |
| 证据 | `WaterloggedFluidMixin.java:14-24`；`elesora.mixins.json:9-11`（注册在公共 `mixins`，不是 `client`）；`docs/systems/07-materialize.md:302`；`docs/ARCHITECTURE.md:4`（写“mixin 仅保留客户端”） |
| 测试 | 无专门测试；矩阵里 water 对照在 waterlogged 场景同样无蓝色像素，说明它也压掉了对照的原版水 |
| 状态 | 已实现；全局保留到桥接完成（VI18）；过渡开关默认开（VI25） |

注意：类放在 `presentation/client/mixin/`，但注册在公共 `mixins` 列表。这是包位置与分发端的漂移，登记为 Q4。

#### VI-M2 `LiquidBlockRendererMixin`

| 字段 | 内容 |
|---|---|
| 目标 | `net.minecraft.client.renderer.block.LiquidBlockRenderer#tesselate(BlockAndTintGetter, BlockPos, VertexConsumer, BlockState, FluidState)` |
| 注入 | `@Inject(at = @At("HEAD"), cancellable = true)`（`LiquidBlockRendererMixin.java:19-22`） |
| 行为变化 | `LiquidFieldState.skipVanillaWater(ledgerCell, naturalContained, ownLiquidBlock)` 为真时跳过原版流体渲染；判据是 `(ledgerCell \| naturalContained) && !ownLiquidBlock`（`LiquidFieldState.java:30-33`） |
| 作用域 | 仅客户端渲染；对“有我们账本 cell 的格”和“自然含水的空腔方块”都生效；`SubstanceLiquidBlock` 自己除外 |
| 开关 | 无 |
| 不变量 | 只读渲染，不改世界状态；但会隐藏原版水，影响玩家对“这里有没有水”的判断 |
| 证据 | `LiquidBlockRendererMixin.java:17-28`；`LiquidFieldState.java:30-33`；`NaturalWaterlogged.java:27-56` |
| 测试 | 视觉矩阵 `waterlogged` 场景；`content_display`/`natural` 截图 |
| 状态 | 已实现 |

### 4.2 `S` 类型替换

| ID | 目标 | 覆盖的行为 | 作用域 | 证据 | 状态 |
|---|---|---|---|---|---|
| VI-S1 | `SubstanceFlowing extends BaseFlowingFluid`（NeoForge；再上 `FlowingFluid`） | `tick`：非源且 BE cell 非空时只 `spread`，绕过原版 tick；`spreadTo`：先 `super.spreadTo` 再 `drain`→目标 BE `setCell`；`getSlopeFindDistance`/`getDropOff`/`getTickDelay` 由 `FluidRules` × 粘度；`Source` 恒 8/源；`Flowing` 带 `LEVEL`、`getAmount=LEVEL`、非源 | 我们自己的流体 | `SubstanceFlowing.java:23-137` | 已实现 |
| VI-S2 | `SubstanceLiquidBlock extends LiquidBlock implements EntityBlock` | `newBlockEntity`；`getTicker`（每 20 tick、按 `pos.asLong()%20` 错峰 `diffuse`）；`onRemove`（方块变化时 `LiquidCellArchive.remove`）；`pickupBlock`（仅 `LEVEL=0` 且桶非 AIR；写入 `COMPOSITION`/`CONTENT_CELL`；`setBlock(AIR, 11)`） | 我们自己的液体方块 | `SubstanceLiquidBlock.java:18-71` | 已实现 |
| VI-S3 | `SubstanceFluidType extends FluidType`（NeoForge） | 类型属性 `canConvertToSource(false)`、`canSwim(false)`、`supportsBoating(false)`；逐位置覆盖 `density/viscosity/temperature/light`（`LiquidProbe`）、`motionScale`、`fallDistanceModifier`、`canSwim(entity)`、`canDrownIn`、`getSound`；参数来自 `FluidRules` | 我们自己的流体 | `SubstanceFluidType.java:17-120` | 已实现 |
| VI-S4 | Form 方块族：`Cube(Block)`、`Slab`、`Stairs`、`Wall`、`Fence`、`FenceGate`、`Door(DoorBlock)`、`Trapdoor`、`Pane`、`Pillar`、`Carpet`、`Cluster` | 每类共享一组投影：`getDestroyProgress`、`getExplosionResistance`、`getFriction`、`getSoundType`、`hasDynamicLightEmission`、`getLightEmission`、`onRemove`、`isSignalSource`、`getSignal`、`neighborChanged`、`playerDestroy`，门另有 `setPlacedBy`；全部委托 `FormBlockBehavior`/`FormDrops` | Form 方块 | `FormBlocks.java`（`@Override` 全表）；`FormBlockBehavior`；`FormDrops.java` | 已实现 |
| VI-S5 | Form 物品族：`FormItem extends Item`、`FormBlockItem extends BlockItem`、`GaugeBlockItem extends BlockItem`、`CompoundSampleItem extends Item` | 主要是 `getName`/`getDescriptionId`/`appendHoverText`；只有 `CompoundSampleItem.useOn` 改变交互（通用载体取样/倾倒） | Form 物品、样本载体 | `FormItem.java`、`FormBlockItem.java`、`GaugeBlockItem.java:16-22`、`CompoundSampleItem.java:14-19` | 已实现 |

### 4.3 `E` 事件拦截

> 全部在 `Elesora.java` 注册；行号为 2026-12-16 快照。

| ID | 事件 | 处理 | 行为变化 | 开关 | 证据 | 状态 |
|---|---|---|---|---|---|---|
| VI-E1 | `BlockEvent.BreakEvent` | `ReservoirBody.clear()` | 清空储层几何缓存 | 无 | `Elesora.java:162-164` | 已实现 |
| VI-E2 | `BlockEvent.NeighborNotifyEvent` | `ReservoirBody.invalidate(level,pos)` | 邻居变化时失效该位置储层 | 无 | `Elesora.java:165-171` | 已实现 |
| VI-E3 | `BlockEvent.NeighborNotifyEvent` | 焦点有 cell 且不是 `SubstanceLiquidBlock`：必要时清原版流体；空气格转 `SubstanceLiquidBlock` + BE `setCell`，否则 `spill`；末尾 `sync` | 破坏/更新时释放或转移液体 | 无 | `Elesora.java:172-221` | 已实现（W42 修复后的路径） |
| VI-E4 | `BlockEvent.EntityPlaceEvent` | `ReservoirBody.clear()`；`SourceBlocks` 维度；放置到不可容位置时 `spill` 被挤开液体；吸收体 `SpongeContent.absorb` | 放置方块挤液/吸液 | 无 | `Elesora.java:223-258` | 已实现（W30 仍开） |
| VI-E5 | `PlayerInteractEvent.RightClickBlock` | 吸收体先 `SpongeContent.squeeze`，再 `LiquidBucketInteraction.use`；`consumesAction` 时 cancel 并设结果 | 右键方块时接管海绵挤水/桶交互 | 无 | `Elesora.java:132-155` | 已实现 |
| VI-E6 | `EntityTickEvent.Post` | `LiquidImmersion.tick(living)` | 浸没减速/掉氧/上浮/音效 | `rules/fluid.json → immersion` | `Elesora.java:127-131`；`LiquidImmersion.java` | 已实现 |
| VI-E7 | `PlayerEvent.ItemCraftedEvent` | `CraftingComposition.onCrafted` | 合成产物写组成 | 无 | `Elesora.java:108`；`CraftingComposition.java:26` | 已实现 |
| VI-E8 | `ServerTickEvent.Post` | `LiquidFieldTicker.tick`、`FormItemHeat.tick`、`FormThermal.tickWorld`、每 200 tick `FormBlockArchive.reconcile` | 每 tick 驱动液体场/物品热/固相动力学 | 无 | `Elesora.java:112-126` | 已实现 |
| VI-E9 | `AddReloadListenerEvent` | `RulesReloadListener.INSTANCE` | `/reload` 重载规则 | 无 | `Elesora.java:109` | 已实现 |
| VI-E10 | `RegisterCommandsEvent` | `registerCommands` | 新增 `/elesora` 命令（纯新增） | 无 | `Elesora.java:110` | 已实现（§7 非变更） |

### 4.4 `R` 表现挂钩（客户端只读）

| ID | 事件 | 类 | 作用 | 证据 | 状态 |
|---|---|---|---|---|---|
| VI-R1 | `RenderLevelStageEvent`（`AFTER_TRANSLUCENT_BLOCKS`） | `LiquidFieldRenderer`、`GasVolumeRenderer` | 画账本液体层/气体体积 | `LiquidFieldRenderer.java:58-60`；`GasVolumeRenderer.java:32-34` | 已实现 |
| VI-R2 | `ViewportEvent.ComputeFogColor` / `RenderFog` | `GasFog` | 气体浓度改雾色/雾距 | `GasFog.java:29-30,40-41` | 已实现 |
| VI-R3 | `RegisterColorHandlersEvent.Item/Block` | `FormTint` | Form 物品/方块 tint | `FormTint.java:26-27,32-33` | 已实现 |
| VI-R4 | `ItemTooltipEvent`、`RenderTooltipEvent.GatherComponents`、`RegisterClientTooltipComponentFactoriesEvent`、`RenderTooltipEvent.Pre`、`ScreenEvent.MouseButtonPressed.Pre`、`RenderGuiEvent.Post` | `BindingTooltip`、`TooltipComponents`、`TooltipClickHandler`、`GaugeHover` | tooltip 组成条/详情、点击展开、仪表读数 | `BindingTooltip.java:74-75,167-168`；`TooltipComponents.java:19-31`；`TooltipClickHandler.java:18-45`；`GaugeHover.java:31-45` | 已实现 |
| VI-R5 | `RegisterClientExtensionsEvent` | `LiquidClientExtensions` | 流体客户端扩展 | `LiquidClientExtensions.java:36-37` | 已实现 |
| VI-R6 | `RegisterParticleProvidersEvent` | `GasParticleClient` | 气体粒子 provider | `GasParticleClient.java:15-16` | 已实现 |
| VI-R7 | `ClientTickEvent.Post` | `NaturalWaterlogged`、`LiquidParticles`、探针类 | 自然含水扫描、粒子、调试探针 | `NaturalWaterlogged.java:27-28`；`LiquidParticles.java:35-36`；`LiquidSceneProbe.java:68-69` 等 | 已实现（探针仅环境变量开启时执行） |
| VI-R8 | `FMLClientSetupEvent` | `PonderCompat` | Ponder 存在时注册插件（软依赖） | `PonderCompat.java:17-26` | 已实现 |
| VI-R9 | `ClientPlayerNetworkEvent.LoggingOut` | `TooltipComponents` | 清客户端缓存 | `TooltipComponents.java:27-32` | 已实现 |

### 4.5 `D` 数据覆盖

当前为 **0**：`src/main/resources/data/` 与 `assets/` 下只有 `elesora` 命名空间，没有 `minecraft` 目录（2026-12-16 核对）。新增覆盖时必须登记到本表。

| ID | 文件 | 被覆盖的原版内容 | 目的 | 状态 |
|---|---|---|---|---|
| — | — | — | — | — |

---

## 5. 规则

| ID | 规则 | 来源 | 状态 |
|---|---|---|---|
| VI1 | 能用 NeoForge 事件/数据扩展解决，就不写 mixin；mixin 是最后手段 | `DESIGN.md` §13.5 | 已定 |
| VI2 | 必须 mixin 的原版容器（熔炉、炼药台等）要有独立 config 开关；关闭后退化为“只读”，核心循环仍可用炼药锅/铁砧跑通 | `DESIGN.md` §13.5 | 已定 |
| VI3 | mixin 使用低优先级、避让常见方法名 | `DESIGN.md` §13.5 | 已定 |
| VI4 | 所有注入必须在本文登记；`elesora.mixins.json` 的 `mixins`+`client` 条目集合 = §4.1 的 M 表；删条目保留 ID | 本文 | 提案 |
| VI5 | 禁止 `@Overwrite`；`@Redirect`/`@ModifyArg` 只允许改参数、不改返回值/控制流；核心不变量方法（tick/流动/放置/破坏/账本）只允许 `@Inject(HEAD/RETURN, cancellable)` 并写回退 | 本文 | 提案 |
| VI6 | 客户端 mixin 只能进 `client` 列表；公共 mixin 不得 import 客户端类；公共 mixin 不放 `presentation/client` 包（当前 VI-M1 违例） | 本文 | 提案 |
| VI7 | 行为型 mixin 读 config；关闭时 handler 不 `cancel`（或恢复原版渲染） | 本文 | 提案 |
| VI8 | mixin 默认只作用于我们的 cell / 我们的方块；要影响原版方块（自然含水等）必须在 `DECISIONS.md` 明确批准，并有 vanilla parity 测试 | 本文 | 提案 |
| VI9 | 覆盖 `minecraft` 命名空间数据必须在 §4.5 登记；不允许静默覆盖 | 本文 | 提案 |
| VI10 | 每个 `S`/`E` 条目必须有 `file:line` 与测试证据；客户端视觉用视觉矩阵截图，服务端用 GameTest/smoke | 本文 | 提案 |
| VI11 | **总原则**：原版行为是硬约束；涌现的新物质按自身属性接入，并反过来影响原版系统；目标是交互结果自然一致，不是把原版规则机械复制成第二套 | 本次讨论 | 已定 |
| VI12 | 接入面优先用原版/NeoForge 接口（`FluidType`/`FluidState`/`BlockState` 属性/tag/`DataComponent`/capability/事件）；同一规则不得在旁路重写 | 本次讨论 | 已定 |
| VI13 | 反馈必须由派生属性（组成/温度/压力/相态/密度/粘度/极性…）驱动，禁止“看到 X 就判 Y”的特判 | 本次讨论 + `AGENTS.md` §11.3 | 已定 |
| VI14 | 标为“覆盖”的条目必须有 `DECISIONS.md` 批准与 vanilla parity 测试；标为“复制”的条目必须修掉，或证明原版接口不足并先扩展接口 | 本文 | 提案 |
| VI15 | ~~硬约束清单按系统逐项确认~~ **被 VI16 取代**：原版是 anchor，不是不可改的教条 | 本次讨论 | 已改 |
| VI16 | **原版是 anchor**：默认遵从原版物质机制；当原版与我们的公理矛盾/冲突时，允许适当更改（如给物品加固相温度这样的 mix），但必须登记、给出公理依据、说明作用域并留回退 | 本次讨论 | 已定 |
| VI17 | **原版流体并入新系统**：原版水、岩浆（溶液即熔液）、牛奶等最终按我们推导出的液体系统（溶解/互溶/分层/反应）适配，原版流体不是永久外部边界 | 本次讨论 | 已定（方向） |
| VI18 | **桥接范围与过渡**：全部并入（水/岩浆/牛奶等）；桥接完成前保留全局 `WaterloggedFluidMixin`，桥接完成后删除 | 本次讨论 | 已定 |
| VI19 | **FluidState 暴露**：`ContentCell`/BE 为唯一真相；`FluidState` 只带 `LEVEL` 与流体类型；组成/温度/压力走 capability/组件，不写进 blockstate | 本次讨论 | 已定 |
| VI20 | **原版 tag**：不给 `elesora:substance` 打 `#minecraft:water`（会把所有组成标成水）；JEI 用插件/物品层，水语义用数据映射（如 `elesora:water_like`） | 本次讨论 | 已定 |
| VI21 | **例外流程**：改原版行为必须带 登记（§4 + DECISIONS）+ 公理依据 + vanilla parity 测试或说明 + config 开关/回退 | 本次讨论 | 已定 |
| VI22 | **waterlogged owner**：我们 cell 是唯一 owner；容量=空腔；进入时清掉原版水；渲染层隐藏原版水（Q9） | 本次讨论 | 已定 |
| VI23 | **浸没分工**：`FluidType` 管有 `FluidState` 的路径，`LiquidImmersion` 只管账本格；两侧读同一份规则，不各写常数 | 本次讨论 | 已定 |
| VI24 | **桶/容器**：原版桶交原版；`LiquidBucketInteraction` 只处理原版不处理的容器（数据驱动 `ContainerView`），不为原版桶抢先 cancel | 本次讨论 | 已定 |
| VI25 | **过渡 mixin 开关**：默认开；桥接完成后删除整个 mixin（VI18） | 本次讨论 | 已定 |
| VI26 | **mixin priority**：显式 `priority = 1000`（默认），不抢优先级；调整需查 Mixin 文档并记录理由 | 本次讨论 | 已定 |
| VI27 | **mixin 包位置**：`WaterloggedFluidMixin` 移到 `materialize/liquid/mixin`（公共）；`LiquidBlockRendererMixin` 留在 `presentation/client/mixin` | 本次讨论 | 已定 |
| VI28 | **Form 方块族粒度**：保留 VI-S4 一条，另以 `@Override` 全表审计代替逐类 12 条 | 本次讨论 | 已定 |
| VI29 | **R 类归属**：留在 §4.4 同一文档；超过 20 条再拆 `presentation` 文档并保留 ID | 本次讨论 | 已定 |
| VI30 | **温度是通用属性**：所有物态物质都有当前温度并吸放热；给原版 `ItemStack` 增加温度是 VI16 的一个例外候选，实现方式待定 | 本次讨论 | 已定（概念） |
| VI31 | **`SubstanceFlowing.tick`**：保留对原版 tick 的覆盖，登记为必要过渡（BE 才是内容真相）；桥接后复核能否并回 | 本次讨论 | 已定 |
| VI32 | **原版容器 mixin**：默认不做；先用事件/能力；真要做时按 VI2 的开关流程 | 本次讨论 | 已定 |

---

## 6. 待定问题

| # | 问题 | 现状 / 选项 |
|---|---|---|
| Q1 | `WaterloggedFluidMixin` 的作用域？ | A 全局（现状）；B 仅“有我们 cell 的格”；C 仅 `SubstanceLiquidBlock`；D 仅我们的 cell + 自然含水由渲染层处理。**2026-12-16 已定：桥接完成前保留全局，桥接后删除（VI18）**。 |
| Q2 | 行为型 mixin 的开关默认值？ | 默认开（保留现有表现）还是默认关（保原版）？**2026-12-16 已定：默认开**（VI25）；桥接完成后整个过渡 mixin 删除。 |
| Q3 | mixin priority 的数值约定？ | **2026-12-16 已定：显式 `priority = 1000`（默认），不抢优先级；需要调整时先查 Mixin 文档并把理由记在 M 表（VI26）。** |
| Q4 | `WaterloggedFluidMixin` 的包位置与分发端？ | **2026-12-16 已定：移到 `com.agsl.elesora.materialize.liquid.mixin`（公共包），`mixins.json` 的 `package` 同步；`LiquidBlockRendererMixin` 留在 `presentation/client/mixin`（VI27）。** |
| Q5 | `SubstanceFlowing.tick` 绕过原版 tick 是否算必须的“替换”？ | 原版 `FlowingFluid.tick` 会删无源流体（W24）；我们只想保留 BE cell。**2026-12-16 已定：保留覆盖，登记为必要过渡；桥接后复核（VI31）。** |
| Q6 | Form 方块族的覆盖算 1 条还是逐类 12 条？ | **2026-12-16 已定：保留 1 条（VI-S4），另用 `@Override` 全表审计代替 12 条（VI28）。** |
| Q7 | 是否允许 mixin 进原版容器 BlockEntity（熔炉/炼药台）？ | **2026-12-16 已定：暂不允许；先走事件/能力；真要做时按 VI2 的开关流程（VI32）。** |
| Q8 | `R` 表现挂钩是否与 `M/S/E` 同表？ | **2026-12-16 已定：留在 §4.4，不拆；超过 20 条再拆 `presentation` 文档并保留 ID（VI29）。** |
| Q9 | 渲染层隐藏原版水（VI-M2，含自然含水方块）算不算违反“原版行为硬约束”？ | A 只对我们的账本格隐藏；B 对自然含水也隐藏（现状）；C 不隐藏，靠叠加画法。**2026-12-16 已定：B**——自然含水的原版水也由我们的空腔渲染接管。 |
| Q10 | `LiquidImmersion` 与 `SubstanceFluidType` 的 `motionScale`/`canSwim`/`canDrownIn`/`getSound` 重复，保留哪一个？ | 原版接口已经表达浸没；`LiquidImmersion` 又用 `EntityTickEvent` 自己算阻力/掉氧/伤害。**2026-12-16 已定：分工并共享同一份规则**（VI23）——`FluidType` 管有 `FluidState` 的路径，`LiquidImmersion` 只管账本格，数值同源。 |
| Q11 | `LiquidBucketInteraction` + `SubstanceLiquidBlock.pickupBlock` 与 vanilla 桶逻辑重复，如何并入接口？ | 原版 `BucketItem`/`LiquidBlock.pickupBlock` 已处理装/倒；我们用 `RightClickBlock` 拦截并 cancel。**2026-12-16 已定：原版桶交原版，我们只处理非原版容器**（VI24）。 |
| Q12 | 多组分、带温度的液体如何表达给原版 `FluidState`（只有 `LEVEL`）？ | 目前靠 BE cell + `LEVEL` 视图；原版只知道 level。**2026-12-16 已定**：`ContentCell`/BE 是唯一真相；`FluidState` 只带 `LEVEL` 与流体类型；组成、温度、压力通过 capability/组件查询；不把组成写进 blockstate（VI19）。 |
| Q13 | waterlogged 格的原版水与我们的 cell：容量是否扣除、是否并存、谁拥有该格？ | `ContentCapacity` 只算 void，不减原版水（`ContentCapacity.java:27-29`）；`LiquidFieldManager.add` 又置 `WATERLOGGED=true`。**2026-12-16 已定：我们 cell 是唯一 owner**（VI22）——容量=空腔，进入时清掉原版水，渲染层隐藏原版水（Q9）。 |
| Q14 | ~~“硬约束清单”逐项确认？~~ **2026-12-16 讨论后改问** | 用户：原版物质机制是 anchors，我们的系统从 bindings 开始；所有机制实现后，与原版矛盾/冲突/不符合公理的地方要适当更改（例如给物品加固相温度这样的 mix）。没有“一律不可改”的清单；例外必须有公理依据并登记。见 VI16。 |
| Q15 | `WaterloggedFluidMixin` 是否直接删除，改用原版 waterlogged 语义 + 数据驱动渲染？ | 若原版 waterlogged 本来就是封闭的，这个 mixin 可能不必要；需要对照 1.21.1 行为（`ANCHORS.md`）确认。**2026-12-16 已定：同 Q1，桥接前保留、桥接后删除（VI18）。** |
| Q16 | 我们自己的液体要不要打原版 tag（如 `minecraft:water`）让原版系统识别它？ | 打了就是“假装是水”，不打则原版生物/桶/水logged 不认。**2026-12-16 已定**：不打 `#minecraft:water`。我们只有一个 `elesora:substance` 流体类型，打 tag 会把**所有组成**都标成水；JEI 用插件/物品层做，水语义走数据映射（如 `elesora:water_like`）（VI20）。 |
| Q17 | 原版流体的桥接范围与顺序？ | **2026-12-16 已定：全部并入**（水、岩浆、牛奶等）；过渡期保留 `WaterloggedFluidMixin`，桥接后删除（VI18）。 |

---

## 7. 非变更登记

| 项 | 为什么不算 |
|---|---|
| `ContentDisplayBlock extends TransparentBlock` | 无 `@Override`，只是用原版基类承载新方块 |
| `ServerStartedEvent` / `ServerStoppingEvent` / `ServerStoppedEvent` | 生命周期与存档，不改原版行为（`Elesora.java:156-161,260+`） |
| `RegisterCommandsEvent` | 纯新增命令，不替换原版命令 |
| 自有注册、SavedData、网络包 | 只属于 `elesora` 命名空间 |
| 只读的原版数据查询（配方图、标签、注册表） | 不写原版状态 |

---

## 8. 验收

每次改 mixin/事件/子类后跑：

```powershell
# 1. 清单一致：M 表 == mixins.json == 代码
git grep -n "@Mixin" -- src/main/java
Get-Content src/main/resources/elesora.mixins.json

# 2. 禁止的注入类型
git grep -n "@Overwrite\|@Redirect\|@ModifyArg\|@ModifyVariable\|@Accessor\|@Invoker" -- src/main/java

# 3. 事件清单
git grep -n "EVENT_BUS.addListener" -- src/main/java/com/agsl/elesora/Elesora.java

# 4. 数据覆盖
Get-ChildItem src/main/resources/data/minecraft, src/main/resources/assets/minecraft -ErrorAction SilentlyContinue
```

验收标准：

- [ ] M 表条目数 = `@Mixin` 命中数 = `mixins.json` 条目数（当前 2/2/2）。
- [ ] 每个 `@Inject` 的 target/method/at 在 M 表可查。
- [ ] 无未登记的 `@Overwrite`/`@Redirect`（当前 0）。
- [ ] 客户端 mixin 只在 `client` 列表；公共 mixin 无客户端 import。
- [ ] 每个行为型 mixin 有开关或“无开关”的明确理由。
- [ ] 每个 `E` 条目有 `file:line` 与触发它的测试/场景。
- [ ] `D` 表 = 实际 `minecraft` 命名空间文件（当前 0）。
- [ ] 每个条目有 §0 语义标签；标为“复制”的必须在 §9 有审计行并已修或已批准扩展接口。
- [ ] 新增原版行为改写时，PR 同时更新本文与 `DECISIONS.md`（如果需要新决策）。

---

## 9. 第二套规则审计（疑似复制原版）

> 判据见 §0：“复制”= 在旁路重写一套原版规则。本表是**候选**，需要逐条确认；不是已判定的违规。
> 确认后进 `docs/BUGS.md` 编号，本表只保留指针与结论，不重复计数。

| # | 我们的实现 | 被重写的原版规则 | 原版接口 / 应接入面 | 初步判定 | 待办 |
|---|---|---|---|---|---|
| A1 | `ContentCapacity` | waterlogged/自由方块的持液容量 | `FluidState`/`BlockState`（原版 waterlogged 是二值的） | 扩展；owner 已定（VI22） | 按 VI22 实现：进入时清掉原版水 |
| A2 | `LiquidVolume` | 原版 8 级 `LEVEL` | `LiquidBlock.LEVEL`/`FluidState.getAmount` | 映射视图，可接受 | 保持；确保 `toLevel/ofLevel` 是唯一换算 |
| A3 | `LiquidFieldRenderer` | `LiquidBlockRenderer` 的液面高度、面剔除、光照、tint | 原版渲染器 + 只读叠加 | 复制（表现） | Q9 已定 B；逐处记录偏离原版渲染的理由 |
| A4 | `NaturalWaterlogged` + 渲染 | 原版 waterlogged 方块的水面表现 | 原版渲染器；我们的 overlay 只画空腔 | 复制（表现，且对象是纯原版数据） | Q9 已定 B：保留对自然含水的替换 |
| A5 | `LiquidImmersion` | `FluidType` 的 `motionScale`/`canSwim`/`canDrownIn`/`getSound` + 原版溺水 | `FluidType`、实体空气/伤害 | 重复；已定分工（VI23） | 按 VI23 实现：两侧共享同一份规则 |
| A6 | `LiquidBucketInteraction` + `SubstanceLiquidBlock.pickupBlock` | 原版桶装/倒（`BucketItem`、`LiquidBlock.pickupBlock`） | 桶物品、`DataComponents`、`FluidType` | 重复；已定只处理非原版容器（VI24） | 按 VI24 实现：原版桶不抢先 |
| A7 | `SubstanceFlowing.tick` | `FlowingFluid.tick` 的无源流体处理 | `FlowingFluid` 钩子/事件 | 覆盖（为保 BE cell） | Q5：证明必要，或改为事件/邻居逻辑 |
| A8 | `WaterloggedFluidMixin` | `FlowingFluid.tick` 在 waterlogged 格的执行 | 原版 waterlogged 语义 | 覆盖（全局，过渡期已批准） | 桥接完成后删除（VI18） |
| A9 | `SubstanceFlowing.getSlopeFindDistance/getDropOff/getTickDelay` | 原版流动参数 | 原版钩子（本来就为子类设计） | 接入，不算复制 | 保持 |
| A10 | `FormBlocks.*` 的属性投影 | 方块硬度/爆炸/摩擦/音效/红石/光照 | 原版方块 getter | 接入 | 保持；逐属性确认没有平行的静态属性表 |

优先处理的四组：**A8（全局覆盖）、A5/A6（与 `FluidType`/桶重复）、A3/A4（表现复制）、A1（waterlogged 所有权）**。这四组正好对应 §6 的 Q1/Q13、Q9、Q10、Q11。

---

## 10. 下一批

| 顺序 | 切片 | 内容 | 验收 |
|---|---|---|---|
| 1 | 桥接原版流体（VI17/18） | 把水/岩浆/牛奶等映射进 `ContentCell`/`Bundle`；统一 `FluidState` 视图；桥接完成后删 M1 | 同一场景下水与我们的液体走同一套分层/反应；删 M1 后 waterlogged 行为不变 |
| 2 | waterlogged owner（VI22） | 容量=空腔；进入时清原版水 | 一格只有一份水；账本与 `FluidState` 对账 |
| 3 | 浸没/桶分工（VI23/24） | `FluidType` 与 `LiquidImmersion` 同源；原版桶不抢先 | 同一场景两种路径结果相同 |
| 4 | 物品温度（VI30） | `ItemStack` 温度组件/读取点 | 物品吸放热可追踪，不破坏原版路径 |
