# 流体系统 v1 · S43 双源汇入空接收格 v1 单测与旧链退场（2026-12-23）

- 新增 `LiquidFlowSystemTest.twoSourcesSettleIntoEmptyReceiverWithoutOscillation`：两个左右各 `1.0` 源格夹一个空接收格，经 v1 `LiquidFlowSystem.step` 收敛到三格各 `2/3`、总量 `2.0` 守恒、再 step 不振荡（覆盖旧 `sameChunkTwoSourcesEmptyReceiverSameTick` 与 `crossChunkTwoSourcesEmptyReceiver` 的语义；v1 流动无区块边界差异）。
- 退场旧链 `H1WbDualSourceGameTests.sameChunkTwoSourcesEmptyReceiverSameTick` 与 `crossChunkTwoSourcesEmptyReceiver`，清理未用 import（`ArrayList`、`LinkedHashMap`）。
- 验证：`LiquidFlowSystemTest` 通过；完整 GameTest `326 GAME TESTS COMPLETE IN 25.04 s`，`56 required tests failed`（59 → 56 中 2 个为退场项，1 个旧偶发项本轮通过；无新增）。日志 `run/logs/fluid-v1-s43-gametest.log`。
