# 倒水流体逻辑修复：满格溢出、可替换方块与单格坑（2026-12-24）

针对图 3（1 格坑 1 桶水出现两格柱）、图 5（按钮处十字水柱）与图 13a（凹槽加满不溢出）：

- **满格含水/受限方块溢出**：`FluidServerRuntime.place` 的 `spill` 条件新增“目标当前已满”分支；目标为空气（容量 1.0）仍按原逻辑，目标为已满的含水楼梯/半砖等受限方块时，剩余水会继续尝试 `SPILL_ORDER` 邻格（下方→四向→上方），不再整桶退回手中。
  - 测试 `fullWaterloggedStairsOverflowsToAirNeighbour`：满水含水楼梯再倒 1 桶，总账本 = 原容量 + 1.0，手中变为空桶。
- **可替换非液体方块（按钮/植物等）**：`LiquidLevelProjection.project` 在液体占据 `canBeReplaced()` 非液体方块前调用 `level.destroyBlock(pos, true)`，按原版水桶行为掉落方块后再投影水方块，不再静默替换按钮成水源方块。
  - 测试 `buttonPourFallsToGroundAroundButton`：石按钮处倒水后总账本守恒 1.0，按钮被移除掉落，上层无残留水，全部水落在按钮周围地面层（约 1.0）。
- **1 格坑倒 1 桶**：测试 `holeBucketPourRemainsSingleCell` 验证倒水并运行 20 tick 后总账本 1.0、仅坑内单格有水、上方格为空，不再出现两格水柱。

## 验证
- 完整 GameTest：`287 GAME TESTS COMPLETE`，`serial_fluidV1Compat:0 (24 tests)` 全部通过（含上述 3 个新测试）。
- 剩余失败：主树并行 binding 基线 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`；以及长跑后随机失败的 `overheatedItemTransitionsAndConservesLedger`（非流体范围，前轮通过）。
- 日志归档：`run/logs/fluid-v1-s89-gametest.log`；总结本文档。

## 尚未闭环
- 水+熔岩冷却直接替换方块与账本守恒语义（图 10）。
- 熔岩渲染与沿石英楼梯泄漏（图 11/12）。
- 图 13b 点击楼梯凸起处的目标格选择（应落在上方空气格再平衡）。
- 图 16 大高差平衡模型。
