# 流体系统 v1 · S55 蒸发与热账接入（2026-12-23）

- 新增 `LiquidEvaporation.tick(level, table, data)`：按 `FluidRules.evaporation().fraction() * 0.0025` 逐 tick 蒸发（等效旧链每 20 tick `fraction * 0.05`），要求上方 `gasPassage`；对每个物种用 `CompoundGenerator + PhaseResolver` 按当前 cell 温度与上方气压判断 `GAS/PLASMA` 相后按比例分流；按旧 `LiquidPhaseChange.vaporize` 同一公式扣除 `LatentHeat.energy(atomMoles)` 并按剩余液相热容 + 蒸汽热容计算温度；通过 `GasGrid.tryDeposit` 在 consume 回调中提交扣减后的 v1 cell，并向 `HeatLedger.addLatent` 记入相变潜热；变化 cell 返回给 `FluidServerRuntime` 重新投影。
- `FluidServerRuntime.tick` 在流动/投影之后、反应锚点之前执行蒸发并重投影。
- `HeatCapacity` 新增 `of(ElementTable, FluidContent)` 重载；`HeatLedger.report` 的 `cells` 账纳入 v1 `FluidServerRuntime.snapshot` 的 `FluidContent` 焓，使有限 v1 世界热账完整。
- 新增 `FluidV1EvaporationGameTests`（batch `serial_fluidV1Evaporation`，2 tests 全过）：
  - `hotCellEvaporatesIntoGasFieldWithLatentLedger`：高于沸点 +2000K 的满格水 cell，20 tick 后液相减少、上方气体增加且增量等于液相减量、`latent` 增加、`HeatLedger` 总焓守恒；
  - `coldCellDoesNotEvaporate`：250K 水 cell 20 tick 不蒸发、无气体注入。
- 退场旧链 `LiquidGameTests.evaporationConservesEnthalpyLedger`（由 hot v1 蒸发测试的 `HeatLedger` 总焓守恒覆盖）；旧 `hotCellEvaporatesIntoTheGasField` 与 `evaporationDeductsLatentHeat` 仍要求温度下降，当前潜热尺度对合成重元素物种不足以压过气相热容下降，暂留基线。
- GameTest：`329 GAME TESTS COMPLETE IN 1.178 min`，`47 required tests failed`（S54 稳定基线 48 → 47；无新增失败，`serial_fluidV1*` 全部通过）。日志 `run/logs/fluid-v1-s55-gametest.log`。
