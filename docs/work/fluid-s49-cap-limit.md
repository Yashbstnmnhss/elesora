# 流体系统 v1 · S49 容量受限双源 v1 单测与旧链退场（2026-12-23）

- 新增 `LiquidFlowSystemTest.dualSourceIntoCapacityLimitedTargetEqualizesHeadWithoutOverfill`：左右各 `1.0` 源格夹 `0.5` 容量接收格，600 tick 后按水头均衡为 `0.8 / 0.4 / 0.8`，总水量 `2.0` 守恒，接收格不超过容量 `0.5` 且不再振荡。
- 退场旧链 `H1WbDualSourceGameTests.sameChunkTwoSourcesInsufficientCapacity`，清理未用 import。
- 验证：`LiquidFlowSystemTest` 通过；GameTest `328 GAME TESTS COMPLETE IN 24.96 s`，`55 failures` 中 2 个为旧偶发（`ambientRelaxConservesLedger`、`x15_16EmptySideRealUnloadReload`），基线应由 54 降至 53；日志 `run/logs/fluid-v1-s49-gametest.log`。
