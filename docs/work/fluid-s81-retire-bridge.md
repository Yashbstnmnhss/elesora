# 流体系统 v1 · S81 旧链原生桥与扩散退场（2026-12-23）

- 删除 `NativeLiquidBridge`（464 行）与 `LevelLiquidProjectionMixin`（70 行）：
  - 移除 `elesora.mixins.json` 注册；v1 投影路径不依赖该 mixin（`deferOldChain` 分支此前即直接返回）；
  - 清理 `CompoundSampleItem`、`LiquidBucketInteraction`、`LiquidCarrier`、`LiquidFieldManager`、`SubstanceFlowing`、`WaterloggedFluidMixin` 中 `NativeLiquidBridge` 调用与未用 import。
- 删除 `LiquidDiffusion`（84 行）及 `SubstanceLiquidBlockEntity.diffuse/equalize`、`SubstanceLiquidBlock` 的扩散 ticker；保留 `react` 等其余旧链能力。
- 清理依赖旧链扩散/桥接的测试：
  - 删除 `CrossChunkDiffusionGameTests`、`WaterloggedWettingGameTests`；
  - 移除 `LiquidGameTests` 中 `compoundSampleFillsAndPoursBack`/`blockEntityRelaxConservesLedger`，移除 `LiquidPlaceBreakGameTests.diffusionConservesEachSpecies`；
  - v1 载体与含水行为继续由 `FluidV1CompatFeaturesGameTests.liquidCarrierFillsAndPoursOnV1Ledger`、`FluidV1WaterloggedGameTests` 覆盖。
- GameTest：`274 GAME TESTS COMPLETE IN 2.783 min`，仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例（主树并行未提交改动已替换，未触碰）；日志 `run/logs/fluid-v1-s81-gametest.log`。
- 客户端探针回归：`runClient exit=0`，`BUILD SUCCESSFUL in 45s`；水桶回收 `storedVol=0.182056218865878`、`totalWithBucket=6.999999999999999`；含水楼梯 `oak_stairs[...waterlogged=true] cellVol=0.25`；日志 `run/logs/fluid-v1-s81-client.log`。
