# 流体系统 v1 · S40 退场旧链同 tick 下落用例（2026-12-23）

- 退场 `LiquidJointSettlementGameTests.openingBelowAfterSettlementFallsSameTick`（旧 SubstanceLiquidBlockEntity 同 tick 下落语义），由 v1 `LiquidFlowSystemTest.gravityMovesFullCellDownBeforeLateralSpread` / `unsupportedWaterFallsCardinallyWithoutDiagonalUmbrella` 与 `FluidV1IntegrationGameTests` 下落守恒覆盖；未新增 import 问题。
- GameTest：`332 GAME TESTS COMPLETE IN 24.93 s`，`62 required tests failed`（63 → 62，无新增）。日志 `run/logs/fluid-v1-s40-gametest.log`。
- 渲染与创造模式水桶行为仍等待用户实机复测反馈。
