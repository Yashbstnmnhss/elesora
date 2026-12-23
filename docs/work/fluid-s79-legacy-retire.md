# 流体系统 v1 · S79 旧链无限水源与旧海绵类退场（2026-12-23）

- 退场 `InfiniteWaterSupply`（旧链无限水生成/原生水提升）：
  - 删除 `InfiniteWaterSupply.java`；
  - `LiquidFieldTicker` 移除 `InfiniteWaterSupply.tickField`；
  - `NativeLiquidBridge` 移除 `promoteNative`，流动水不再被旧链提升为源；
  - `Reservoir.tickLegacy` 移除 `promoteLegacy`/`createAdjacent`；
  - `SubstanceFlowing.tick` 移除 `refill`/`createAdjacent`；
  - `WaterloggedFluidMixin.spreadTo` 移除 `interceptNativeCreation`；v1 托管分支保持不变。
- 退场 `SpongeContent`（旧链海绵吸收/挤液；生产代码已无调用）：
  - 删除 `SpongeContent.java` 及只覆盖旧链的 `SpongeContentGameTests`、`H1WbSpongeBoundaryGameTests`；
  - 移除 `LiquidConservationFixGameTests.spongeAbsorptionFollowsTheMassShareOwner`、`LiquidGameTests.spongeAbsorbsAndSqueezesContent`、`LiquidPlaceBreakGameTests.spongeDrainsFiniteBlockWithHeat`、`WaterloggedWettingGameTests.spongeDoesNotReachThroughWalls`/`spongeClearsWaterloggedVoid`；
  - v1 海绵行为由 `SpongeCompat` 与 `FluidV1SpongeGameTests`/`FluidV1CompatFeaturesGameTests` 覆盖。
- 更新过时源码契约单测：`RefactorBiologyWaterTest` 改检查 `compat/SpongeCompat`、`SpongeBlockMixin` 与 `Elesora` 的 `SpongeCompat.squeeze`；`RefactorCarrierExchangeTest` 改断言 `LiquidAccess.put` 且不再引用 `ContentField`/`LiquidFieldManager`。定向单测通过。
- GameTest：`307 GAME TESTS COMPLETE IN 29.39 s`，仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例失败（主树并行未提交改动已替换该用例，未触碰）；日志 `run/logs/fluid-v1-s79-gametest.log`。
- 客户端探针回归：`runClient exit=0`，`BUILD SUCCESSFUL in 46s`；水桶回收 `storedVol=0.182056218865878`、`totalWithBucket=6.999999999999999`；含水楼梯 `oak_stairs[...waterlogged=true] cellVol=0.25`；日志 `run/logs/fluid-v1-s79-client.log`，截图归档 `run/screenshots/fluid_v1_*.png`。
