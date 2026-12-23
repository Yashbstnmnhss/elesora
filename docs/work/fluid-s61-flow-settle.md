# 流体系统 v1 · S61 流动单步结算单测与 v1 溢出环境账（2026-12-23）

- 新增 `LiquidFlowSystemTest.asymmetricSlopeSettlesHalfwayTowardNeighbourHeadsPerStep`：四格链初始体积 `1.0 / 0.7 / 0.3 / 0`（总 `2.0`），v1 `LiquidFlowSystem.step` 单步后精确得到 `0.85 / 0.65 / 0.35 / 0.15`，总水量守恒；定向运行该单测 `BUILD SUCCESSFUL`。退场旧链 `LiquidJointSettlementGameTests.asymmetricSlopeWithFullCellConservesPerCell`。
- 新增 `FluidServerRuntime.spill(level, pos, content)`：
  - 清空源位置 v1 cell，按 `DOWN → NORTH → SOUTH → WEST → EAST → UP` 顺序尝试写入有容量且有空余的邻格（`LiquidTransfer.split/credit`），每个已写入位置同步投影；
  - 所有方向都无法接收的剩余物种逐物种调用 `ContentLedger.addEnvironment(level, species, moles, speciesVolume)` 记录环境损失，保持“开放边界逸失是唯一汇”的可追溯性，并返回是否处理。
- 新增 `FluidV1SpillGameTests.unrecoverableLossEntersContentLedger`（batch `serial_fluidV1Spill`）：封闭屏障盒中半格 v1 水 cell 调用 `spill` 后源 cell 清空，`ContentLedger.environmentVolume/Moles` 增量精确等于投出 cell 的体积和摩尔数；通过。
- 退场旧链 `LiquidSpillGameTests.unrecoverableLossEntersTheContentLedger`（删除仅含该用例的文件）。
- GameTest：`321 GAME TESTS COMPLETE IN 1.197 min`，`35 required tests failed`（S60 稳定基线 37 → 35，固定退场 2 个旧失败，无新增失败；首跑含 2 个既有偶发 `ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload`，重跑稳定 35）。日志 `run/logs/fluid-v1-s61-gametest.log`。
