# 流体系统 v1 · S41 退场旧链转换方块用例（2026-12-23）

- 退场旧链 `LiquidPlaceBreakGameTests.convertedFluidBlockKeepsItsBlockEntityAndMoles` 与 `convertedBlockOutflowTransfersTheActualCell`（旧 `SubstanceLiquidBlockEntity` 转换方块/方块实体语义），由 v1 的 `FluidV1IntegrationGameTests.brokenWaterloggedStairsReleasesProjectedWater`（原地投影回原版液块并守恒）、`FluidServerRuntime` 直接 cell 账本与 `FluidV1BucketGameTests` 覆盖；清理未用 `FluidState` import。
- GameTest：`330 GAME TESTS COMPLETE IN 24.44 s`，`61 required tests failed`（62 → 61，无新增）。日志 `run/logs/fluid-v1-s41-gametest.log`。
