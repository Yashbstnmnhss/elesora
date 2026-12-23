# 流体系统 v1 · S46 退场旧链放/破含水方块守恒用例（2026-12-23）

- 退场 `LiquidBehaviorConservationGameTests.placeThenBreakWaterloggedBlockConservesFieldBlockAndLedger`，并删除仅剩 helper 的该测试文件；v1 等价覆盖：`FluidV1WaterloggedGameTests.solidPlacementClearsGhostCell`、`allWaterloggableShapesStoreAndProjectByVoid`、`adjacentWaterloggedCellsHoldSeparateCellsWithoutLeak` 与 `FluidV1IntegrationGameTests.brokenWaterloggedStairsReleasesProjectedWater`。
- GameTest：首次运行 327 tests / 57 failures（3 个旧链偶发：`ambientRelaxConservesLedger`、`chunkUnloadReloadPreservesEntityFields`、`x15_16EmptySideRealUnloadReload`），重跑恢复为 `327 GAME TESTS COMPLETE IN 1.331 min`，`54 required tests failed`（55 → 54，无新增）。日志 `run/logs/fluid-v1-s46-gametest.log`。
