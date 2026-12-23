# 流体系统 v1 · S50 退场旧链队列/节流用例（2026-12-23）

- 退场旧 `ContentField` 队列语义用例 `LiquidFlowContinuityGameTests.spreadProgressesEveryTickWhileCapacityRemains`（删除仅剩 helper 的整个文件）与 `LiquidJointSettlementGameTests.sameTickArrivalIsNotForwardedAgain`；v1 流动为每 tick 同步 `LiquidFlowSystem.step` + `LiquidWorldTicker.step` 提交，无旧 field 到达队列/转发语义，由 `LiquidFlowSystemTest`（双源收敛/无振荡、容量受限均衡）与 `LiquidWorldTickerTest` 覆盖。
- 验证：`compileTestJava` 通过；GameTest `326 GAME TESTS COMPLETE IN 23.38 s`，`53 required tests failed`，其中 2 个为此前反复出现的旧偶发（`ambientRelaxConservesLedger`、`x15_16EmptySideRealUnloadReload`），相较 S48 稳定基线 54 退场 2 个后预计稳定基线 51（另 1 个为 S49 已退场容量受限旧用例）。日志 `run/logs/fluid-v1-s50-gametest.log`。
