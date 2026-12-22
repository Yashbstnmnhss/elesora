# 普通模型静态审计：NEXT/N02 原版兼容入口清单与低风险修补核查（2026-12-22）

状态：只读静态审计；按 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 与当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端，也未修改生产代码。基线 `HEAD 9da2246`。原版依据为本地目标版本 1.21.1 NeoForge 源码 jar（`sourcesAndCompiledWithNeoForge_e2822c63fdbd15673220cb8e815e2d607a359326_output.jar`），未使用相邻版本猜测；项目侧结论为代码阅读。仅静态核实与编译不能称为“船/游泳/桶/发射器等已兼容”，所有运行验证仍待用户授权。

## 1. 项目混入配置与目标签名核对

`elesora.mixins.json`（通用 6 条，package `materialize.liquid.mixin`）与 `elesora.client.mixins.json`（客户端 4 条，package `presentation.client.mixin`）所列全部源文件存在；逐项对照本地 1.21.1 源码：

| 项目 Mixin | 目标类/方法（1.21.1 源码位置） | 注入/签名核对 | 备注 |
|---|---|---|---|
| `EntityLiquidMixin`（通用） | `Entity.updateFluidHeightAndDoFluidPushing()V`（`Entity.java:3319`）、`updateFluidOnEyes()V`（`:1304`）、`updateSwimming()V`（`:1264`）；shadow `forgeFluidTypeHeight`/`forgeFluidTypeOnEyes`（`:3751-3752`） | 签名/shadow 类型匹配；`RETURN`/`TAIL` 注入 | 仅 `ServerLevel` 生效；实现见 §2.1。 |
| `EntityLiquidClientMixin`（客户端） | 同上 | 匹配 | 仅 `ClientLevel` 生效；与服务端逻辑镜像，见 §2.1。 |
| `BoatLiquidMixin`（通用） | `Boat.checkInWater()Z`（`Boat.java:563`）、`getWaterLevelAbove()F`（`:487`）、`isUnderwater()Boat$Status`（`:593`）；shadow `waterLevel`（`:80`） | 匹配 | `RETURN` cancellable；可 null status；见 §2.2。 |
| `BoatLiquidClientMixin`（客户端） | 同上 | 匹配 | 镜像客户端逻辑。 |
| `LevelLiquidProjectionMixin`（通用） | `Level.getFluidState(BlockPos)FluidState`（`Level.java:416`）、`setBlock(BlockPos,BlockState,int,int)Z`（`:233`） | 匹配；3 参 `setBlock` 委托 4 参 | 服务端 `nativeOwned` 投影与写保护；见 §2.3。 |
| `LevelLiquidClientProjectionMixin`（客户端） | `Level.getFluidState` | 匹配 | 客户端按 `LiquidFieldState.cellAt` 投影；见 §2.3。 |
| `WaterloggedFluidMixin`（通用） | `FlowingFluid.tick(Level,BlockPos,FluidState)V`（`FlowingFluid.java:449`）、`spreadTo(LevelAccessor,BlockPos,BlockState,Direction,FluidState)V`（`:253`） | 匹配 | 见 §2.4。 |
| `NativeLiquidPickupMixin`（通用） | `LiquidBlock.pickupBlock(Player,LevelAccessor,BlockPos,BlockState)ItemStack`（`LiquidBlock.java:204`） | 匹配 | `nativeOwned` 返回 `ItemStack.EMPTY`；子类 `SubstanceLiquidBlock` 覆写不走此方法。 |
| `LiquidPlacementMixin`（通用） | `@WrapOperation` `ItemStack.useOn(UseOnContext)` 内 `CommonHooks.onPlaceItemIntoWorld(UseOnContext)`（`ItemStack.java:363-367`；`CommonHooks.java:594`） | 匹配；`remap=false`，server-only 分支 | 仅包住 `ItemStack.useOn` 放置，不覆盖发射器等其它放置入口；见 §2.8。 |
| `LiquidBlockRendererMixin`（客户端） | `LiquidBlockRenderer.tesselate(BlockAndTintGetter,BlockPos,VertexConsumer,BlockState,FluidState)V`（`LiquidBlockRenderer.java:87`） | 匹配；`HEAD` cancellable | 依据 `LiquidFieldState.skipVanillaWater` 跳过原版水渲染。 |

未发现需要立即修复的 mixin 目标名/描述符错误；所有 10 条均已静态对到 1.21.1 源码方法。`LiquidPlacementMixin` 的 `@WrapOperation` 能否实际命中仍属运行期 Mixin 验证范围，不能由编译断言。

## 2. 原版兼容入口逐项清单

### 2.1 玩家游泳与眼部液体

**原版调用链**：`Entity.updateFluidOnEyes`（`Entity.java:1304`）每 tick 先重置 `forgeFluidTypeOnEyes=EMPTY`，扫描眼睛所在方块流体状态并写 FluidType；`updateFluidHeightAndDoFluidPushing()`（`:3319`）收集 `forgeFluidTypeHeight`；`updateSwimming()`（`:1264`）依据流体/冲刺等状态切换 `setSwimming`；NeoForge `forgeFluidTypeHeight`/`forgeFluidTypeOnEyes` 是客户端与服务端共享的判据字段。

**项目实现**：
- `LiquidEntitySupport.surface`（`LiquidEntitySupport.java:23-35`）：仅接受空气格、或 `field.nativeOwned(pos)` 且原版 `LiquidBlock`（非 `SubstanceLiquidBlock`）的格；返回 `pos.y + cell.volume`；无 cell 为 `-inf`。`waterSurface`（`:60-74`）额外要求 `anchoredWater`：cell 单一组分且匹配 `FluidRules.anchor("neutral").item()` 经 `ReservoirHeat.compositionOf` 得到的组成，并缓存到当前 gameTime。`depth`（`:76-89`）按 AABB 每格取最大覆盖深度；`coversEye`（`:91-93`）判断眼睛所在格液面是否高过 `eye.y`。
- `EntityLiquidMixin`（通用）：`updateFluidHeightAndDoFluidPushing` RETURN 后把 field depth 写入 `ModFluids.SUBSTANCE_TYPE`；若 `waterSurface` 也覆盖，则同步写入 `NeoForgeMod.WATER_TYPE` 的较大值。`updateFluidOnEyes` RETURN 后仅当原版 `forgeFluidTypeOnEyes.isAir()` 且非“船内未水下且船体包住眼睛高度”时，按 `surface`/`waterSurface` 设置 `WATER_TYPE` 或 `SUBSTANCE_TYPE`。`updateSwimming` TAIL 后，在未游泳、冲刺、非乘客且 `FluidRules.canSwim()` 时，若 eyes 是 `WATER_TYPE`/`SUBSTANCE_TYPE` 且 `SUBSTANCE_TYPE` 高度 >0 且 `surface` 覆盖眼高则 `setSwimming(true)`。
- `EntityLiquidClientMixin`（客户端）镜像同一逻辑，改用 `ClientLiquidEntitySupport.surface/waterSurface`（`LiquidFieldState.cellAt` + `cell.water()`）；客户端 `surface` 不检查 `hasChunkAt`（仅 cell 存在且 volume>0）。
- `SubstanceLiquidBlock` 路径不依赖这两个 helper：它的 `FluidState` 是 `ModFluids.SUBSTANCE`，由 `SubstanceFluidType` 提供 `motionScale`（按 `LiquidProbe.properties` 动态）、`getFallDistanceModifier`、`canSwim(entity)`/`supportsBoating(boat)`（全局 `FluidRules.canSwim()`）、`canDrownIn`（全局 `FluidRules.canDrown()`）（`SubstanceFluidType.java:19-115`）。`SubstanceFlowing.tick`（`SubstanceFlowing.java:34-38` 附近）处理自身方块流动。

**静态边界/风险**：
- “含液体游泳/眼液”只覆盖 field 液格（空气或 nativeOwned 原版水）与 `SubstanceLiquidBlock`；普通未迁移的原版水/熔岩由原版 FluidState 处理。`SubstanceLiquidBlock` 自有方块被 helper 排除（`state.getBlock() instanceof SubstanceLiquidBlock`）以避免重复。
- `waterSurface` 只把单一中性 anchor 组成当水；其他组成/混合物只走 `SUBSTANCE_TYPE`（不冒充纯水）。但 `EntityLiquidMixin` 的水下/游泳判定使用 `FluidRules.canSwim()` 全局开关，且 `surface` 对任何 field 液格有效，因此**任意 field 液体在 `can_swim=true` 时都能触发 `setSwimming`**，不区分组分/黏度/温度；`SubstanceFluidType.canSwim/supportsBoating/canDrownIn` 同样是全局规则，不按 `LiquidProperties` 区分。是否应按液体种类区分属 H-G1/玩法设计，未擅自改。
- 船内眼部判断用船 bbox 高度与 `isUnderWater`，仅跳过该次眼液设置；`forgeFluidTypeOnEyes` 是私有 shadow，注入在 vanilla 重置之后，原版非空优先。
- 静态已知耦合（L11/L12 审计已列）：`canSwim=false` 同时关闭 field 船表面/游泳；`EntityLiquidMixin` 只对服务端真实 `ServerLevel`/客户端 `ClientLevel` 生效；未验证真实客户端帧、载具和多人同步。

### 2.2 船只水位/接触/浸没

**原版**：`Boat.checkInWater()`（`Boat.java:563-591`）用 `FluidState`+`canBoatInFluid` 扫描包围盒并重算 `waterLevel`；`getWaterLevelAbove()`（`:487-560` 范围）扫描 `floor(maxY)` 到 `ceil(maxY-lastYd)` 多行；`isUnderwater()`（`:593`）区分 `UNDER_FLOWING_WATER`/`UNDER_WATER`；`getStatus` 调三者决定状态。

**项目实现**：`LiquidBoatSupport.surface/surfaceAtHeight`（`LiquidBoatSupport.java:12-34`）以 `FluidRules.canSwim()` 为总开关（false 返回 `-inf`），只采样 `y=Mth.floor(height)` 一行的 x/z 包围盒，调用 `LiquidEntitySupport.surface` 取最大；`BoatLiquidMixin` 在 `checkInWater` RETURN 若 `surface > bbox.minY` 提高 `waterLevel` 并返回 true；`getWaterLevelAbove` RETURN 覆盖为 `(float)max(waterLevel,surface)`；`isUnderwater` 仅在原版返回 null 时以 `height = bbox.maxY+0.001` 调用 `surfaceAtHeight` 判断并返回 `UNDER_WATER`。客户端 `BoatLiquidClientMixin` 用 `ClientLiquidBoatSupport` 镜像。

**静态边界/风险**：`SubstanceFluidType.supportsBoating` 同样依赖 `FluidRules.canSwim()`；field 液体没有 source/flowing 标记，`isUnderwater` 只返回 `UNDER_WATER`；单行采样/浅水面/混合液判据与静态审计 L12 记录一致；运行级船体/窄水面/浅液面/多人未验证。未改代码。

### 2.3 液体投影（服务端/客户端）与方块状态保护

**原版**：`Level.getFluidState(BlockPos)`（`Level.java:416-423`）返回区块 `FluidState`；`Level.setBlock(BlockPos,BlockState,int,int)`（`:228-233`）是放置/替换入口；`LiquidBlock` 的 blockstate `LEVEL=0..8` 映射到 `stateCache`（`LiquidBlock.java:69-77,113-116`）：`LEVEL=0` source，`LEVEL=1..7` 对应 `getFlowing(8-i)`，`LEVEL=8` falling；`FlowingFluid.getFlowing(level)` 的 `level` 是流体量（越大越高；`getOwnHeight=amount/9`，`FlowingFluid.java:231-238,481-484`）。

**项目实现**：
- `LevelLiquidProjectionMixin`（服务端）`getFluidState` HEAD：仅 `ServerLevel`、`ContentField.active(level) != null`、`field.nativeOwned(pos)` 且 `level.hasChunkAt(pos)`；要求方块是原版 `LiquidBlock` 且不是 `SubstanceLiquidBlock`。cell 空→`Fluids.EMPTY`；volume≥全格→`SUBSTANCE.getSource(false)`；否则 `amount = clamp(ceil(volume*8),1,7)`→`getFlowing(amount,false)`（`LevelLiquidProjectionMixin.java:28-44`）。`setBlock` HEAD：若 `field.nativeOwned(pos)` 且试图用未允许的原版 LiquidBlock 覆盖则返回 false；否则调用 `NativeLiquidBridge.recordProjectionChange`；`allowNativeProjection` 在 `NativeLiquidBridge` 中决定允许投影（`:47-59`）。
- `LevelLiquidClientProjectionMixin`（客户端）`getFluidState` HEAD：仅 `ClientLevel`，从 `LiquidFieldState.cellAt(pos)` 取当前同步单元（非空且 `volume>0`），同样按原方块需为原版 `LiquidBlock` 非 `SubstanceLiquidBlock` 投影 `SUBSTANCE` source/flowing（`:24-39`）。
- `LiquidFieldState.accept`（`LiquidFieldState.java:22-50`）：按 `LiquidFieldPayload` 更新 `cells/positions/indexed`，只对**位置集合发生增删**的 section 调 `setSectionDirtyWithNeighbors`；位置不变但 `volume/tint/layers/water` 变化时不会标记 dirty（自定义 `LiquidFieldRenderer` 是 `RenderLevelStageEvent.AFTER_TRANSLUCENT_BLOCKS` 每帧直接遍历 `LiquidFieldState.cells()` 绘制，但原版投影/水浸方块重建依赖 chunk dirty；这是静态显示/同步缺口，见 §3）。
- `LiquidBlockRendererMixin`（客户端）：`tesselate` HEAD 用 `LiquidFieldState.skipVanillaWater(has(pos), NaturalWaterlogged.has(pos), ownLiquidBlock)` 取消原版水渲染；`LiquidFieldState.skipVanillaWater` 返回 `(ledgerCell || naturalContained) && !ownLiquidBlock`。
- 静态注意：投影只针对 `nativeOwned`（服务端）或 payload 单元（客户端）的原版 LiquidBlock 位置；普通空气 field 单元由自定义渲染器绘制，不走原版 fluid state；投影 `getFlowing(amount)` 的 `amount=1..7` 与 vanilla `LEVEL`/`getAmount` 语义对应（小体积低量、大体积高量；`ceil` 使近满格略低一档），符合 `LiquidVolume` 8 档近似；`setBlock` 保护不覆盖 air field cell 的普通 setBlock（依赖其它放置/事件层），不是统一所有原版写入的总闸（相关放置/事务在 N01/L01 等）。

### 2.4 含水方块与原生流 tick

**原版**：`FlowingFluid.tick`（`FlowingFluid.java:449-466`）对非 source 计算 `getNewLiquid`、必要时 setBlock/调度 tick，然后 `spread`；`spreadTo`（`:253-263`）对 `LiquidBlockContainer` 调 `placeLiquid`，否则销毁可替换方块并 `setBlock(fluidState.createLegacyBlock(),3)`；`SimpleWaterloggedBlock` 等通过 `LiquidBlockContainer` 保持含水状态。

**项目实现**（`WaterloggedFluidMixin`）：
- `tick` HEAD：`ServerLevel` 下 `NativeLiquidBridge.tick(server,pos)` 为 true 则取消；`Reservoir.tickLegacy(server,pos,state)` 为 true 则取消；若当前方块 `BlockStateProperties.WATERLOGGED` 为 true 则无条件取消 vanilla `FlowingFluid.tick`（`:26-42`）。
- `spreadTo` HEAD：若 `ContentField.get(server).cell(pos)` 非空则取消（保护 field 库存）；否则 `InfiniteWaterSupply.interceptNativeCreation(server,pos,fluid)` 为 true 则取消（`InfiniteWaterSupply.java:87-105` 仅对匹配 anchor 水且目标 air/vanilla LiquidBlock 的非 source 生成路径处理）。客户端不处理（vanilla `FlowingFluid.tick` 在客户端本身一般不执行？保留原版）。
- 静态注意：`WATERLOGGED==true` 的无条件取消覆盖了 vanilla 水浸方块自身的 fluid tick；是否需要在某些水浸方块中让原版 fluid 变化（如 flowed refill/排出）未运行验证；`InfiniteWaterSupply.interceptNativeCreation` 与 `NativeLiquidBridge.convert` 的所有权/回执逻辑相关（L04/L09 审计范围，本切片不改）。签名已核对匹配。

### 2.5 桶（玩家右击/取放液）

**原版调用点**：`BucketItem.use(Level,Player,InteractionHand)`（`BucketItem.java:43-93）：空桶用 `getPlayerPOVHitResult(level,player,ClipContext.Fluid.SOURCE_ONLY)`（`:45-47`）寻找 `BucketPickup` 并 `pickupBlock`（`:60-62`）；满桶用 `canBlockContainFluid ? pos : pos.relative(direction)`（`:78`）并 `emptyContents`（`:79`，实现 `:108-180` 处理 `LiquidBlockContainer.placeLiquid`、超热维度蒸发、可替换方块销毁、`setBlock(...,createLegacyBlock(),11)`）；`BucketItem` 实现 `DispensibleContainerItem`（`:31`），`pickupBlock` 结果为空则 `fail`（`:75`）；`BucketPickup` 由 `LiquidBlock`/`SimpleWaterloggedBlock` 等实现。`DispensibleContainerItem.emptyContents`（`DispensibleContainerItem.java:9-14`）是发射器共用的无 player 入口。

**项目实现**：
- `Elesora` 注册 `LiquidBucketInteraction::useItem` 到 `PlayerInteractEvent.RightClickItem`（`Elesora.java:163`），并在 `PlayerInteractEvent.RightClickBlock` lambda（`:201-223`）中先尝试 `SpongeContent.squeeze`，再调用 `LiquidBucketInteraction.use(level,pos,entity,hand,face)`；返回非 PASS 即取消事件并设置结果。
- `LiquidBucketInteraction.useItem`（`LiquidBucketInteraction.java:39-72`）：仅 `ServerLevel` 且手持 `BucketItem`；空桶（`bucket.content==Fluids.EMPTY` 且无/空 `CONTENT_CELL`）用 `ClipContext.Fluid.ANY` 射线，并额外 `fieldHit` 对 air + 非空 `ContentField.cell(pos)` 生成按 cell 体积高度裁剪的 `Shapes.box(0,0,0,1,min(1,volume),1)` 命中；若 fieldHit 比原版 hit 更近则替换；命中 block 后校验 `mayInteract`/`mayUseItemAt`，调用 `use`，非 PASS 则取消事件。满桶/自定义 content 也进入 `use`。
- `use`（`:93-156`）：查询 `ContainerView.of(heldId)`、`heldId` 的 `ContainerView.shellOf`、`itemsForShell(heldId,"fluid")`、`ElesoraComponents.CONTENT_CELL`/`INGREDIENT_INVENTORY`；对“空壳”用 `itemsForShell` 进入 `fill`，对满桶/流体壳进入 `pour`；`contained` 检查包括 `SubstanceLiquidBlockEntity`、field cell、`Reservoir.entryAt`、方块 `WATERLOGGED` 属性；目标不允许时尝试 `pos.relative(face)`；非单件或未加载 chunk 直接 FAIL；通过 `PlayerFluidExchange.execute` 执行事务。
- `pour`（`:158-211`）：`NativeLiquidBridge.prepareInteraction`；目标必须 `Reservoir.entryAt` 或 `LiquidFieldManager.canHold`；优先用 `CONTENT_CELL` 实际内容，否则按 `ReservoirHeat.compositionOf(heldId)`/reservoir 规则生成温度与 `ContentCell.fromVolume(...FULL)`；经 `Reservoir.inject` 或 `LiquidFieldManager.insert` 注入；整桶空则替换为 `shell` 物品，否则把剩余写回 `CONTENT_CELL`；播放 `bucket_empty` 音效并 `CONSUME`。
- `fill`（`:213-250`）：优先从 `SubstanceLiquidBlockEntity.cell` 或 `LiquidFieldManager.cell` 取及取层；空 cell 时尝试 `Reservoir.previewMixture`/commit；按 `ContainerView.itemsForShell(shellId,"fluid")` 匹配单一组分（多组分/无匹配退回 shellId）；结果物品写入 `CONTENT_CELL`（`record` 中处理单件/多件堆叠的槽位与创造模式），播放 `bucket_fill` 音效并 `CONSUME`。
- `NativeLiquidPickupMixin`（通用）拦截 `LiquidBlock.pickupBlock`，若 `field.nativeOwned(pos)` 返回 `ItemStack.EMPTY`（保护已迁入原版格库存）；`SubstanceLiquidBlock.pickupBlock` 覆写（`SubstanceLiquidBlock.java:89-100`）：仅 `LEVEL==0`、bucket 非 AIR、有实体且不 recovering、cell 满格时返回带 `COMPOSITION`/`CONTENT_CELL` 的桶并由 `removeForPickup()` 扣减；不满格/恢复中返回 EMPTY。`ContainerView` 依据 `binding/container_view/*.json`（water/lava/milk/powder_snow/entity_bucket）与谓词匹配读取内容。

**静态边界/风险（不改动）**：
- 玩家桶路径有独立 `CONTENT_CELL`/Component 与绑定壳匹配逻辑；与 vanilla `BucketItem.use` 的 `ClipContext`（空桶 `SOURCE_ONLY` vs 本项目 `ANY` + fieldHit）、目标选择（本项目还会检查 `WATERLOGGED`/reservoir 并可能向 face 邻格寻找 `canHold`）和非满格液体处理不同，需授权后实测与 cauldron/waterlogged/field 的优先级。
- `RightClickBlock` lambda 在默认事件优先级同时处理海绵挤压与桶交互，然后取消事件；其相对原版方块 `useItemOn`（例如炼药锅/堆肥桶等）的实际顺序在 1.21.1 事件阶段下需运行确认（静态无法断言谁先消费）。不放宽权限/不改库存所有权。
- 满桶倒水对 vanilla 水桶（通过 `ContainerView` 绑定读取 fluid、`ReservoirHeat.compositionOf` 取 anchor/规则组成）会走 field/reservoir 语义，而不是直接 vanilla `BucketItem.emptyContents`；空桶在 field/waterlogged/SubstanceLiquidBlock 的取液也走项目 `fill`；这部分是本项目既有桥接，非本次修改，涉及“混合液是否被视作纯水/生成桶内容”的语义需按 UNIFIED-MATTER-PLAN 玩家决策/H-G1 验证，不在 N02 中改。
- `SubstanceLiquidBlock.pickupBlock` 只在 `LEVEL==0` 且满格时返回带组件的桶；空手/未满格/恢复中返回 EMPTY，可能导致原版 `BucketPickup` 路径（如发射器，见 §2.6）行为不一致。

### 2.6 发射器（Dispenser）

**原版调用点**：`DispenserBlock.dispenseFrom`（`DispenserBlock.java:93-107`）取行为并调用 `dispense`；`DispenseItemBehavior` 静态注册（`:226-265`）为 `WATER_BUCKET` 等满桶注册 `DispensibleContainerItem.emptyContents(null, level, blockpos, null, stack)`（`:231-236`），为空 `BUCKET` 注册 `BucketPickup.pickupBlock(null, levelaccessor, blockpos, blockstate)`，非空时 `new ItemStack(itemstack.getItem())` 作为返还（`:251-264`）；`DefaultDispenseItemBehavior.execute`（`DefaultDispenseItemBehavior.java:21-27`）默认喷出物品，`consumeWithRemainder`（`:65-73`）处理剩余。

**项目实现/缺口**：
- 全仓无 `DispenserBlock`/`DispenseItemBehavior`/`BucketPickup` 发射器 mixin 或事件监听（`src/main/java` 搜索无 Dispenser 相关代码）；`LiquidPlacementMixin` 仅包 `ItemStack.useOn`，不覆盖 `DispenserBlock` 直接调用 `DispenseItemBehavior`。因此：
  1. 发射器喷满水桶/熔岩桶会直接走 vanilla `BucketItem.emptyContents`（无 player、无 `ContainerView`/`CONTENT_CELL`、无 `LiquidPlacement` 作用域），若目标为空气且位置已有 field 单元，`LevelLiquidProjectionMixin.setBlock` 只保护 `nativeOwned` 位置，普通 field 单元不会被该保护拦截，可能被 `LiquidBlock`/`emptyContents` 覆盖或产生原版水/熔岩来源；若目标为 `LiquidBlockContainer`（含水方块）则 vanilla `placeLiquid` 写入原版流体状态，绕过项目桶/场语义。可能的新增库存/覆盖语义属于 N02 要求“停下升级”的范围。
  2. 发射器空桶对 `SubstanceLiquidBlock` 调用 `pickupBlock` 得到的带 `CONTENT_CELL`/`COMPOSITION` 的 `ItemStack` 会被 vanilla `DispenseItemBehavior` 仅取 `getItem()` 后 `new ItemStack(item)` 丢弃组件（`:263-264`），方块实体库存已 `removeForPickup`，造成内容/热账不可回溯或变回普通桶；对 `nativeOwned` 位置 `NativeLiquidPickupMixin` 返回 EMPTY 时安全回退默认喷桶；对空气 field 格因不是 `BucketPickup` 方块不会被收集。
  3. 以上均未运行证实；仅依据源码调用链与项目缺失入口，**不得声称发射器兼容**；建议强模型/后续任务决定是否为 `DispenseItemBehavior`/`BucketPickup` 接入组件化取放与事务，当前 N02 不改（涉及跨存储扣减/新增库存）。

### 2.7 炼药锅（Cauldron）

**原版调用点**：`AbstractCauldronBlock.useItemOn`（`AbstractCauldronBlock.java:58-63`）按 `CauldronInteraction.InteractionMap` 分发物品交互；`CauldronBlock.handlePrecipitation`/`receiveStalactiteDrip`（`CauldronBlock.java:42-72`）处理降雨/滴石填充空锅→水锅/细雪锅；`LayeredCauldronBlock`（`LayeredCauldronBlock.java:20-118`）用 `LEVEL=1..3`、`isFull`、`lowerFillLevel`、`receiveStalactiteDrip` 管理水/细雪层。

**项目实现/缺口**：
- 全仓无 `CauldronBlock`/`CauldronInteraction` 注册或 Mixin/事件；`binding/container/{cauldron,water_cauldron,lava_cauldron}.json` 只是 `kind: "CAULDRON"` 的通用容器规则数据（由 `ContainerRules`/`ContainerResolver` 读取，用于通用容器能力，不等同于拦截 vanilla `AbstractCauldronBlock.useItemOn`）。因此我们的 field 液体/自定义组分不会进出炼药锅库存；原版炼药锅仍只读写其 vanilla 水/熔岩/细雪 blockstate 与 `CauldronInteraction`。
- `LiquidBucketInteraction.use` 在 `RightClickBlock` 中可能对满桶/空桶先行消费（例如手持水桶/自定义流体壳点击炼药锅上方或侧面时），按 `canPour` 尝试把液体放到 `pos`/`relative(face)`；是否与 vanilla 炼药锅交互冲突取决于事件顺序/命中面（静态需运行确认）。`SubstanceFluidType` 虽对 `SoundActions.CAULDRON_DRIP` 解析了 `cauldron_drip` 音效，但 `AbstractCauldronBlock.tick`/滴石路径仍只处理 `Fluid`/`Fluids.WATER`/`LAVA`，不会把 `SUBSTANCE` 流体写入炼药锅；`mix`/桶/锅相互转换不存在。
- 按 N02 约束（新增库存/跨存储扣减/混合物视作纯水）停下，仅记录；不改 vanilla 交互映射。

### 2.8 海绵（Sponge）与放置/破坏入口

**原版调用点**：`SpongeBlock.tryAbsorbWater`（`SpongeBlock.java:44-49`）调用 `removeWaterBreadthFirstSearch`（`:51-97`）：BFS 半径 6、65 节点上限，`spongeState.canBeHydrated(level,pos,fluidstate,pos)` 过滤，命中 `BucketPickup.pickupBlock(null,...)` 或 `LiquidBlock` 则移除并继续，最终把海绵设成 `WET_SPONGE`。`canBeHydrated` 由 NeoForge `IBlockExtension` 默认实现（检查流体 water 标签等，源码 `IBlockExtension.java:945`、`IBlockStateExtension.java:731`）。

**项目实现**：
- 放置/事件：`Elesora` `EntityPlaceEvent`（`Elesora.java:245-274`）对 `event.getPlacedBlock()` 查 `AbsorbentSpec.Holder.match`；若命中 `binding/absorbent/sponge.json`（blocks `minecraft:sponge`/`wet_sponge`，capacity 1, radius 6, wet/dry），在 `LiquidPlacement` 作用域内登记 `LiquidPlacement.absorb(placed,pos,block,spec)`（`:273`）；`LiquidPlacement.close` 在 `accepted` 时才对仍为对应方块的 absorbents 调 `SpongeContent.absorb`，取消/失败不吸收（`:185-210`）。若作用域不存在（非 `ItemStack.useOn` 路径，如命令/发射器/其它 mod），`absorb` 立即调用 `SpongeContent.absorb`。
- `SpongeContent.absorb`（`SpongeContent.java:26-83`）：读取 `field.cell(pos)` 作为海绵自身存量，容量 `min(FULL, spec.capacity())`；若已满直接湿海绵；否则遍历 `LiquidFieldManager.reachable(level,pos,radius)`（BFS 半径，`passable` 含 `SubstanceLiquidBlock`、free 格、`WATERLOGGED==true`、absorbent），跳过自身和空 cell；对 `SubstanceLiquidBlockEntity` 调 `holder.drain(volume)`，否则 `LiquidFieldManager.remove`；按层 `sponge.addAtTemperature` 接收，剩余 `rejectedVolume` 通过 `LiquidFieldManager.restore` 回原格；最后存回 field、设湿海绵、播放 `SPONGE_ABSORB`。`squeeze`（`:84-108`）在玩家右击（`Elesora.java:201-215`）时把海绵 field cell 写入手持 `ContentCarrier` 物品的 `COMPOSITION`/`CONTENT_CELL` 组件并清空 field/恢复干海绵，若手持已有组件/`INGREDIENT_INVENTORY` 则 PASS。
- 与 vanilla 关系：`SpongeBlock.onPlace`/`neighborChanged` 仍会在放置时执行 vanilla `tryAbsorbWater`；但因为 `LevelLiquidProjectionMixin` 将 nativeOwned 原版水投影为 `SUBSTANCE`（非 `FluidTags.WATER`）、普通空气 field 单元无原版 fluid state，vanilla BFS 对 field 库存大多 `canBeHydrated` 为 false；项目 `SpongeContent.absorb` 只扫描 `ContentField`/`SubstanceLiquidBlockEntity`（不扫描未迁移的 vanilla 水液体方块，除非其已进入 field/nativeOwned），所以“未迁移原版大水体”与“自定义液场”的吸附由两套各自处理，可能同时触发或遗漏。`LiquidPlacement.absorb` 仅在 `EntityPlaceEvent` 放置路径登记，发射器放置海绵或 `/setblock` 是否会触发事件/作用域需运行验证。
- 静态风险：`SpongeContent.absorb` 通过 `LiquidFieldManager.reachable` 只按体积接收（不按组分限制），`sponge.addAtTemperature` 可能接受混合层；`absorb` 未检查 `spec` 是否匹配当前方块状态（调用侧由 `AbsorbentSpec.Holder.match` 查入，`squeeze` 同）；`LiquidPlacement.close` 正常提交后调用吸收会再写 field；未改库存/半径/规则。

### 2.9 耕地（Farmland）

**原版调用点**：`FarmBlock.randomTick`（`FarmBlock.java:95-106`）每随机刻通过 `isNearWater(level,pos)` 或 `level.isRainingAt(pos.above())` 判断湿润并保持/降低 `MOISTURE`；`isNearWater`（`:128-137`）遍历 `pos±(4,1,4)` 的 `level.getFluidState(blockpos)` 调用 `state.canBeHydrated(...)`，最后检查 `FarmlandWaterManager.hasBlockWaterTicket(level,pos)`（NeoForge）。`tick`（`:85-89`）处理上方支撑消失变泥土。

**项目实现**：
- `ContentField.refreshIrrigation`（`ContentField.java:84-118`）由 `LiquidFieldTicker.tick` 每 tick 在末尾调用（`LiquidFieldTicker.java:87`）：遍历 `ReservoirRules` 中 `irrigationRadius>0` 且 `ReservoirHeat.compositionOf(rule).counts()` 非空的条目；扫描 `ContentField.cells`（已加载 chunk）和 `LiquidCellIndex.forEachLoaded` 中 `irrigates(cell, source)` 的格；`irrigates`（`:119-132`）要求 cell 非空、`temperature < FluidRules.phase.hotTemperature`（`fluid.json` 为 800）、其中 counts 等于 reservoir source counts 的组分摩尔数之和 ≥ `totalMoles * ExtractionRules.Holder.get().mediumFraction()`（混合液按介质占比阈值可满足，不是纯水要求）；对每个满足格以 `radius=rule.irrigationRadius()` 创建 AABB `inflate(radius,0,radius).expandTowards(0,-1,0)`，调用 `FarmlandWaterManager.addAABBTicket(level,bounds)`，并以 `Irrigation(radius,ticket)` 缓存；每 tick 失效/移除不再满足或半径变化的 ticket（`:104-118`），`ContentField` 清空时统一 invalidate（`:319-320`）。
- 由于 `LevelLiquidProjectionMixin` 把 nativeOwned 水投影为 `SUBSTANCE`（不在 vanilla `FluidTags.WATER`）且普通空气 field 格无 block/fluid state，`FarmBlock.isNearWater` 的直接 fluid 循环通常不会命中 field；实际湿润应依赖 `FarmlandWaterManager.hasBlockWaterTicket` 的 AABB ticket（需运行确认 ticket 注册/移除与 `isNearWater` 调用时序）。未迁移 vanilla 水仍由 vanilla 循环处理；reservoir field/SubstanceLiquidBlock 由 ticket 处理。
- 静态缺口：`refreshIrrigation` 不计入/消耗介质库存，属于规则性环境供给 ticket（不是守恒库存）；`irrigates` 用 `counts` 相等而非完整 `SpeciesIdentity`（同式异结构均可作为“水”组分；与 G-E03 身份口径相关）；`mediumFraction` 阈值、`hotTemperature`、`irrigationRadius` 来自数据规则；`LiquidCellIndex` 未加载区块不创建 ticket（`forEachLoaded`），刷新频率每 tick。均只记录，未改数据/代码。

### 2.10 其它相关入口（放置/破坏/取放）

- `LiquidPlacementMixin` 包 `ItemStack.useOn` 的 `CommonHooks.onPlaceItemIntoWorld`：服务端建 `LiquidPlacement` 作用域，`result.consumesAction()` 时 `accept()`；`EntityPlaceEvent` 的 `LiquidPlacement.fits` 在放置前取消放不下的方块（`Elesora.java:245-274`），`SubstanceLiquidBlock.onRemove` 在非恢复/非活塞时记录 receipt 并把被替换液体 `displaceDetached`（`SubstanceLiquidBlock.java:65-82`）；这些涉及持有者/事务（N01/L/P43+），本 N02 仅记录调用点与签名，不改。
- `SubstanceLiquidBlock.neighborChanged`（`:32-42`）只在下方支撑变化且原非碰撞满方块时 `LiquidCellIndex.supportChanged`；`ticker`（`:46-58`）每 20 tick 按 `pos.asLong()%20` 调 `holder.diffuse`；`NativeLiquidPickupMixin` 仅保护 nativeOwned 原版 `LiquidBlock` 的 `pickupBlock`。

## 3. 低风险修补候选与本轮决定

| 候选 | 证据 | 本轮决定/理由 |
|---|---|---|
| Mixin 方法签名/配置修正 | §1 全表核对 1.21.1 源码均匹配，配置条目均解析到源文件 | 无需修改；仍需获准后启动验证 Mixin 实际应用与 `@WrapOperation` 命中。 |
| 客户端 `LiquidFieldState.accept` 对同位置 volume/tint/layers/water 变化未标 section dirty | `LiquidFieldState.java:22-50` 只比较 `positions` 集合增删；自定义 `LiquidFieldRenderer` 每帧直接绘制，但原版投影/水浸方块重建可能依赖 chunk dirty | 静态记录为显示/同步候选；本轮不修改，因为外观/投影实际影响需客户端观察，且与 N03/L14 渲染切片更相关。 |
| 发射器桶/空桶入口缺失 | §2.6：项目无 `DispenserBlock`/`DispenseItemBehavior`/`BucketPickup` 钩子；vanilla 满桶直接 `emptyContents`、空桶丢组件（`new ItemStack(item)`） | **不改**：涉及新增/覆盖库存与跨存储扣减，按 N02“停下并升级强模型”处理；准备待执行场景。 |
| 炼药锅无自定义液体交互 | §2.7：无 `CauldronInteraction`/事件钩子；仅 `binding/container` 数据 kind 与 `CAULDRON_DRIP` 音效 | **不改**：新增容器库存/跨存储语义，交强模型/后续任务；记录数据与真实交互的差距。 |
| 桶交互事件与 vanilla 方块交互顺序 | `Elesora.java:201-223` 默认优先级 RightClickBlock，在客户端/服务端取消事件；`LiquidBucketInteraction.use` 可把液体放到 face 邻格 | **不改**：需运行验证炼药锅/海绵/农田/水浸方块点击顺序，静态无法确定事件与方块 use 的优先级路径。 |
| `Entity`/`Boat` 全局 `canSwim` 与任意 field 液体 | §2.1/§2.2：`LiquidEntitySupport.surface` 接受任意 field 液体，`canSwim=true` 时游泳/船/`SubstanceFluidType` 均开启；`waterSurface` 才限定单一中性 anchor 水 | **不改**：属 H-G1/UNIFIED-MATTER-PLAN 对混合液、熔岩、黏度表现的设计裁决；记录为非纯水也可能进入同一游泳/船路径。 |
| `ContentField.irrigation` 用 counts 匹配而非完整 identity、不扣环境库存 | §2.9 | **不改**：规则/身份语义（G-E03/UNIFIED-MATTER-PLAN）和守恒模型决定。 |
| 海绵/含水/原版水双路径覆盖 | §2.4/§2.8/§2.9 | **不改**：需运行确认双触发/遗漏，且涉及库存处理归属；不扩大恢复/吸收语义。 |

## 4. 待用户授权执行的验收场景（仅准备，未运行）

1. **窄水面与浅液面**：在禁区/复制世界用方块围出一格/半格/1/8 格 field 水与 `SubstanceLiquidBlock`，分别观察玩家头部/脚部浸没、`forgeFluidTypeHeight`、眼液类型、`isSwimming`、空气条与客户端水下 overlay；在船 bbox 恰跨浅液面/窄 1 格通道时观察 `checkInWater`/`waterLevel`/`getWaterLevelAbove`/`isUnderwater`，记录 server 与 client 是否一致。
2. **含水楼梯/台阶**：放置含 `waterlogged=true` 的 stairs/slab（空腔有 field 液体 vs 仅原版水浸），用空/满桶取放、游泳、船、海绵、耕地、发射器分别操作；记录 `Level.getFluidState`（服务端/客户端投影）、`LiquidBlockRendererMixin` 是否跳过渲染、方块状态/库存是否变化。
3. **不同组分**：纯 anchor 水、混合液（含 anchor 水低于/达到 `mediumFraction`）、hot/lava 规则、synthetic 调试液体，分别测试游泳/眼液（是否 `waterSurface` 分类为 WATER 或 SUBSTANCE）、船、桶内容/组件、耕地 ticket、海绵吸收；确认混合液不被标成纯水，记录实际行为与 UNIFIED-MATTER-PLAN 的待裁决问题。
4. **桶/发射器/炼药锅/海绵/农田**：玩家空桶取 field/substance/waterlogged 格、满桶倒 air/waterlogged/已有 field/reservoir；发射器满桶与空桶对准上述位置（重点检查组件丢失、vanilla 水覆盖、是否绕过 `LiquidPlacement`）；炼药锅空/水锅用桶/瓶交互；海绵放置/取消/湿海绵挤压/发射器放置；耕地旁纯/混合/热 field 与 `FarmlandWaterManager` ticket 有效期/移除。
5. **多人客户端**：专用服务器或局域网 2+ 客户端，观察 `LiquidFieldPayload` 更新后投影/水浸方块刷新（包括同位置体积变化但不增删位置）、游泳/船与粒子；验证客户端不写回库存，记录 tick/延迟/日志异常；跨区块/未加载边界与重连后再测。每个场景记录世界种子/版本/坐标/持有者/组件与前后库存、截图/日志路径；本轮均未执行。
