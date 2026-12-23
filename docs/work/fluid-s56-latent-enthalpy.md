# 流体系统 v1 · S56 蒸发潜热焓修正与温度下降（2026-12-23）

- 修正 `LiquidEvaporation` 的潜热计算：在 `LatentHeat.energy(atomMoles)` 之外加入液→气热容差造成的高温显热项 `max(0, vaporizedLiquidCapacity - gasCapacity) * T`。由能量守恒可得蒸发后 `T_after = T0 - LatentHeat.energy / (C_remaining + C_gas)`，保证高温液体蒸发后温度下降且 `HeatLedger` 总焓守恒（`cells + gas + latent + ...` 前后一致）。
- `FluidV1EvaporationGameTests.hotCellEvaporatesIntoGasFieldAndCools` 新增断言蒸发后温度严格低于初始温度，同时保持液体减少量 = 气体增加量、`latent` 增加、热账守恒；`coldCellDoesNotEvaporate` 继续覆盖不蒸发。
- 退场旧链用例：
  - 删除 `LiquidEvaporationGameTests`（`hotCellEvaporatesIntoTheGasField`、`coldCellDoesNotEvaporate`），由 v1 蒸发测试 2 例完整覆盖；
  - 退场 `LiquidGameTests.evaporationDeductsLatentHeat`，由 v1 蒸发温度下降 + 热账守恒测试覆盖。
- GameTest：`326 GAME TESTS COMPLETE IN 1.113 min`，`45 required tests failed`（S55 稳定基线 47 → 45；首跑因 2 个旧链偶发项 `ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload` 为 47，重跑恢复 45；无新增失败）。日志 `run/logs/fluid-v1-s56-gametest.log`。
