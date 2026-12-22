# 普通模型静态审计：L11/L12 实体游泳与船只 mixin 调用链（2026-12-22）

状态：只读静态审计；按 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏，未运行游戏或测试。基线 `HEAD 7a7b851`。验证来源为本地 NeoForge/MC 1.21.1 源码 jar：`C:\Users\yang\.gradle\caches\neoformruntime\intermediate_results\sourcesAndCompiledWithNeoForge_e2822c63fdbd15673220cb8e815e2d607a359326_output.jar`。

## 1. 原版目标方法证据（Entity / Boat）

| 目标类/方法 | 1.21.1 源码位置 | 本项目注入 |
|---|---|---|
| `Entity.updateFluidHeightAndDoFluidPushing()V`（另有 `(TagKey<Fluid>, double)Z` 重载） | `Entity.java:3319`；字段 `forgeFluidTypeHeight` `:3751`、`forgeFluidTypeOnEyes` `:3752` | `EntityLiquidMixin` 服务端、`EntityLiquidClientMixin` 客户端 `@Inject(RETURN)` |
| `Entity.updateFluidOnEyes()V`（private） | `Entity.java:1304` | 同上 `@Inject(RETURN)` |
| `Entity.updateSwimming()V` | `Entity.java:1264` | 同上 `@Inject(TAIL)` |
| `Boat.waterLevel`（private double） | `Boat.java:80` | `BoatLiquidMixin` / `BoatLiquidClientMixin` `@Shadow` |
| `Boat.checkInWater()Z`（private） | `Boat.java:563` | server/client 两个 mixin `@Inject(RETURN, cancellable)` |
| `Boat.getWaterLevelAbove()F` | `Boat.java:487` | server/client 两个 mixin `@Inject(RETURN, cancellable)` |
| `Boat.isUnderwater()Lnet/minecraft/world/entity/vehicle/Boat$Status;`（private，可返回 null） | `Boat.java:593-623` | server/client 两个 mixin `@Inject(RETURN, cancellable)`，仅当原返回值 null 时改写 |

静态核对结论：上述方法名、参数列表与返回类型/影子字段类型均与目标 1.21.1 源码匹配；未发现签名/描述符漂移。`Boat.checkInWater()` 返回值在源码中是 `boolean`，`isUnderwater()` 的 `@Nullable` 语义与 mixin 用 `result.getReturnValue() == null` 判断一致。

## 2. 调用链与责任边界

### 实体（L11）

- 通用：`Entity.updateFluidHeightAndDoFluidPushing` 在 `RETURN` 后调用 `EntityLiquidMixin.elesora$includeLiquidDepth` → `LiquidEntitySupport.depth` 扫描实体包围盒（deflate 0.001）内的 `BlockPos`，用 `LiquidEntitySupport.surface` 计算 field 液体液面，把深度写入 `forgeFluidTypeHeight`（`ModFluids.SUBSTANCE_TYPE`）；同样扫描 `waterSurface` 补充 vanilla `NeoForgeMod.WATER_TYPE`。
- 眼部：`Entity.updateFluidOnEyes` 在 `RETURN` 后，若 `forgeFluidTypeOnEyes.isAir()`，用 `LiquidEntitySupport.coversEye` 判断液面是否盖过眼睛；若 `waterSurface` 覆盖则设为 `WATER_TYPE`，否则设为 `SUBSTANCE_TYPE`。若 vanilla 已设置非空气 fluid type 则直接返回（不覆盖原版水）。
- 游泳：`Entity.updateSwimming` 在 `TAIL` 后，仅服务端/客户端真实 level、未游泳、sprinting、无载具、`FluidRules.get().canSwim()` 为 true，且眼睛与深度命中时 `setSwimming(true)`。
- 服务端 `LiquidEntitySupport.surface` 只接受：
  1. `state.isAir()` 的 `ContentField.cell(pos)` 液格；或
  2. `ContentField.nativeOwned(pos)` 且 `state.getBlock() instanceof LiquidBlock` 且不是 `SubstanceLiquidBlock`（原版水桥接投影）；
  其他方块返回 `-inf`。`waterSurface` 额外要求 `anchoredWater`：cell 单物种且物种等于 `FluidRules.anchor("neutral").item()` 经 `ReservoirHeat.compositionOf(ResourceLocation)` 得到的组分（按 gameTime 缓存在 `WeakHashMap`）。
- `SubstanceLiquidBlock` 自身走原版 `FluidState` + NeoForge `SubstanceFluidType`（`motionScale/canSwim/canDrownIn/getSound`），不经 field helper 重复计入；`SubstanceLiquidBlockEntity.cell` 不被 `LiquidEntitySupport.surface` 直接读取。
- 客户端对应链：`LiquidFieldManager.sendPlayerSnapshot` 把 field cell 发包，`LiquidFieldPayload.Cell.water` 由服务端 `LiquidEntitySupport.anchoredWater` 决定；客户端 `EntityLiquidClientMixin` 用 `ClientLiquidEntitySupport.surface/waterSurface`，从 `LiquidFieldState.cellAt(pos)` 读取（无 chunk 显式 guard，cell 不存在返回 -inf）。服务端/客户端在同一 `ClientLevel`/`ServerLevel` 分支互斥，避免双端重复注入。
- 地块来源区分：`LevelLiquidProjectionMixin`（服务端）与 `LevelLiquidClientProjectionMixin`（客户端）把 native-owned/field 液体投影为 `ModFluids.SUBSTANCE` 或空流体；这使实体还能通过 FluidType 路径识别，但 mixin 用 `state.getBlock() instanceof SubstanceLiquidBlock` 排除自有方块，避免重复计算。含水方块空腔由 `waterlogged` / projection 与 field cell 控制，不是单独的第三套库存。

### 船只（L12）

- `BoatLiquidMixin`/`BoatLiquidClientMixin` 分别在 `Boat.checkInWater` RETURN 调用 `LiquidBoatSupport.surface(level, bbox)` / `ClientLiquidBoatSupport.surface`：
  - 若 `FluidRules.get().canSwim()` 为 false，helper 直接返回 `-inf`；
  - 采样 `y = Mth.floor(height)`（`surface` 用 `bounds.minY`，`isUnderwater` 用 `maxY + 0.001`），对包围盒 x/z 范围每格取 `LiquidEntitySupport.surface`/`ClientLiquidEntitySupport.surface` 最大值；
  - 若液面高于 `bounds.minY`，写高 `waterLevel` 并令 `checkInWater` 返回 true；
  - `getWaterLevelAbove` 用同一 field surface 覆盖返回值；
  - `isUnderwater` 仅在 vanilla 返回 null 时，若 `surfaceAtHeight` 高于 `maxY+0.001`，返回 `Boat.Status.UNDER_WATER`。
- 与 1.21.1 原版对比：`Boat.checkInWater` 原代码使用 `FluidState` + `canBoatInFluid` 并重算 `waterLevel`；`getWaterLevelAbove` 原代码扫描 `[floor(maxY), ceil(maxY - lastYd))` 的 y 范围；`isUnderwater` 原代码区分 `UNDER_FLOWING_WATER` 与 `UNDER_WATER`（source）。

## 3. 静态风险/待裁决项（未改生产代码）

1. **水上/船只语义耦合**：`LiquidBoatSupport.surfaceAtHeight` 用 `FluidRules.canSwim()` 作为总开关，因此 `canSwim=false` 会同时关闭 field 液体对船的浮力支持；`SubstanceFluidType` 的属性 `supportsBoating(false)` 又使自有 `SubstanceLiquidBlock` 的原版 `FluidState` 路径不支撑船。需要强模型/设计确认“船支持”是否应与 `canSwim` 共用规则，或新增独立、带数据的规则字段。
2. **状态枚举精度**：field 液体没有原版 source/flowing 标记，`BoatLiquidMixin.isUnderwater` 一律写 `UNDER_WATER`，不会区分 `UNDER_FLOWING_WATER`；只依据 volume 的 field 液体是否应映射为 flowing 需设计裁决。
3. **采样高度范围**：`BoatLiquidSupport` 只采样 `floor(bounds.minY)`（或 `floor(maxY + 0.001)` 对应高度）一层 x/z；原版 `getWaterLevelAbove` 会扫描 `floor(maxY)` 到 `ceil(maxY - lastYd)` 的多行。对船体跨多块高度/动量穿透的情况，静态审计不能证明与 vanilla 等价；需实机船只对照（待授权）。
4. **眼部优先级**：`EntityLiquidMixin.updateFluidOnEyes` 在 vanilla 已设置非空 fluid type 时直接返回；field liquid 与 vanilla water/native projection 重叠时的优先级以 vanilla 为先，可能造成原生视觉液体优先于 field 组分。此行为未在文档中明确，建议实机场景记录后再决定。
5. **混合液 `waterSurface` 为 false**：`anchoredWater` 只有单一组成且等于 neutral anchor 时才把 field 细胞视为水，混合液/多组分仅进 `SUBSTANCE_TYPE` 路径；这与“混合液不冒充纯水”一致，但客户端 payload 的 `water` 字段必须与服务端同快照，避免同种液体两端分类不一致（当前代码仍由服务端计算 payload；需实机验证同步时序）。
6. **客户端无 chunk guard**：`ClientLiquidEntitySupport.surface` 直接 `level.getBlockState` + `LiquidFieldState.cellAt`，未像服务端 `LiquidEntitySupport.surface` 显式检查 `hasChunkAt`；依赖客户端 level 查询的空块语义，未验证卸载边界与网络延迟。

## 4. 待执行验收（需用户解除测试/游戏暂停后）

- 浅液面/半格液面 vs 眼高/足高：验证 `forgeFluidTypeHeight`、`getEyeInFluidType`、air supply、`isSwimming` 在 server/client 两端一致；
- 含水楼梯/半砖空腔、混合液、native-owned 水与 `SubstanceLiquidBlock` 方块实体各自一行，核对不重复计液；
- 船只浅水/满格/流动面/下落实测，检查 `waterLevel`、`getWaterLevelAbove`、`UNDER_FLOWING_WATER`/`UNDER_WATER` 与原版差异；
- 多人客户端、区块卸载/重载、`LiquidFieldPayload` 同步延迟与不同维度同坐标隔离。

本次未运行任何单测、GameTest、smoke 或客户端，也没有修改生产逻辑；上述“风险”均基于静态源码，不是已复现缺陷。
