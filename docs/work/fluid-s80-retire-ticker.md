# 流体系统 v1 · S80 旧链 ticker 退场（2026-12-23）

- 删除旧链运行时调度器 `LiquidFieldTicker`（495 行）：旧链接触/传导/松弛/蒸发/扩散/水平铺展 tick 循环全部退场。
  - `SHARE`、`requestHorizontal` 重载与 `placedComposition` 迁到 `LiquidBatch`（纯旧链辅助，供 `SubstanceFlowing`、`SubstanceLiquidBlockEntity`、`Reservoir` 继续编译/运行）；
  - `Reservoir`、`SubstanceFlowing`、`SubstanceLiquidBlockEntity` 更新引用。
- 清理依赖 `LiquidFieldTicker` 的旧链测试：
  - 删除 `LiquidFieldTickerSyncTest` 与已无 GameTest 用例的 `H1DropChunkLifecycleGameTests`；
  - 移除 `LiquidGameTests`、`LiquidConservationFixGameTests`、`LiquidPlaceBreakGameTests`、`WaterloggedWettingGameTests` 中调用旧 ticker 的测试方法/矩阵；
  - `ContentCellTest.spilledMixtureKeepsEverySpeciesElement` 改调用 `LiquidBatch.placedComposition`；
  - `RefactorStageDeltaTest` 更新历史说明字符串，不再引用已删除类。
- 定向单测（`ContentCellTest`、`RefactorStageDeltaTest`）通过。
- GameTest：`289 GAME TESTS COMPLETE IN 20.08 s`，仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例失败（主树并行未提交改动已替换，未触碰）；日志 `run/logs/fluid-v1-s80-gametest.log`。
- 客户端探针回归：`runClient exit=0`，`BUILD SUCCESSFUL in 45s`；水桶回收 `storedVol=0.182056218865878`、`totalWithBucket=6.999999999999999`；含水楼梯 `oak_stairs[...waterlogged=true] cellVol=0.25`；日志 `run/logs/fluid-v1-s80-client.log`。
