# 流体系统 v1 · S60 气体预算满时蒸发拒绝与重试（2026-12-23）

- 新增 `FluidV1EvaporationGameTests.evaporationRejectsAtFullGasBudgetThenRetriesOnce`（batch `serial_fluidV1Evaporation`，现 3 tests 全过）：
  - 通过 `FluidServerRuntime.commit` 提交高温满格水 cell 并完成投影（热液投影为熔岩块），在 `GasGrid` 放满预算（`setBudget(1)` 且已有一个 carrier 节点，carrier 节点位于远处）；
  - 第一次 `FluidServerRuntime.tick`：蒸发 deposit 因 gas budget 满被 `tryDeposit` 拒绝，v1 cell 组合物/温度、投影方块、carrier 节点、`HeatLedger` 总焓全部保持不变，释放位置无气体节点；
  - `setBudget(2)` 后第二次 tick：蒸发成功，液相减少量 = 上方释放节点气体增加量、cell 温度下降、carrier 节点不变、grid 节点数 2、热账总焓守恒。
- 退场旧链用例：删除 `H1DropLiquidGasRejectGameTests`（`liquidFieldEvaporationRejectsAtFullGasBudgetThenRetriesOnce`、`blockEntityEvaporationRejectsAtFullGasBudgetThenRetriesOnce`），由上述 v1 气体预算拒绝/重试测试覆盖。
- GameTest：`322 GAME TESTS COMPLETE IN 1.232 min`，`37 required tests failed`（S59 稳定基线 39 → 37，固定退场 2 个旧失败，无新增失败）。日志 `run/logs/fluid-v1-s60-gametest.log`。
