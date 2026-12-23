# 流体系统 v1 · S62 相变探针读取系统热场（2026-12-23）

- 修复 `SubstanceLiquidBlockEntity.probe` 的相判定温度：从仅使用 cell 固定温度改为 `max(cell.temperature(), FieldManager.temperatureAt(level, worldPosition))`，使 `FieldManager.pushSystemHeat` 写入的系统热场能被 `canEvaporate`/`evolve` 的相平衡判断读取（不再因外部加热后 cell 温度未同步而始终为液相）。
- 结果：旧链相变用例恢复通过：
  - `LiquidGameTests.phaseChangeNeedsHeatAndLowPressure`：低温不蒸发、系统加热后 `canEvaporate` 为 true；
  - `LiquidGameTests.phaseChangeRecomputesProperties`：高温蒸发减少摩尔数且保留分子组成，重算 `LiquidProperties` 与温度一致。
- GameTest：`321 GAME TESTS COMPLETE IN 1.137 min`，`33 required tests failed`（S61 稳定基线 35 → 33，固定恢复 2 个用例，无新增失败；首跑出现的 `ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload` 为既有偶发）。日志 `run/logs/fluid-v1-s62-gametest.log`。
