# 流体系统 v1 · S59 气体凝结与热账平衡（2026-12-23）

- 新增 `LiquidCondensation.tick(level, table, data)`：
  - 仅对体积未满的 v1 cell 运行；用 `GasGrid.neutralPressuresBySpecies(半径 = FluidRules.condensation.radius)` 获取周围分压，按 `identity.key()` 确定顺序遍历，使用 `CompoundGenerator + LiquidVapour.saturationPressure` 和 `LiquidVapour.condensationMoles` 选过饱和分压最高的气体物种；
  - 按 `(fullVolume - cell.volume) / molarVolume` 限容向 `GasGrid.absorbIdentity` 请求吸收，收集实际吸收的各物种并合并进 cell 组成；
  - 按吸收的气体原子摩尔数用 `LatentHeat.delta(atomMoles, HeatCapacity.of(table, merged))` 提高 cell 温度，提交 v1 账本后调用 `HeatLedger.balanceSensible(level, before)` 将显热变化记入 latent 账，保证总焓守恒。
- 接入 `FluidServerRuntime.tick`：v1 runtime 状态每 40 tick 执行一次凝结并重新投影变化 cell，避免每 tick 把蒸发/反应刚生成的蒸汽立即完全回吸；测试直接调用 `LiquidCondensation.tick` 以隔离凝结语义。
- 新增 `FluidV1CondensationGameTests`（batch `serial_fluidV1Condensation`，3 tests 全过）：
  - `condensationAbsorbsGasAndConservesAcrossCalls`：部分填充 cell + 上方水蒸汽连续 4 次凝结，吸收总量 = cell 相应物种增量 = 总摩尔增量；
  - `condensationPrefersHigherPartialPressure`：注入高分压 rich 与低分压 lean 两种气体，仅 rich 被凝结吸收，lean 不变；
  - `condensationConservesEnthalpyLedger`：凝结后 cell 摩尔增加且 `HeatLedger` 总焓守恒。
- 退场旧链用例（旧 `SubstanceLiquidBlockEntity.condense` 直接语义）：`LiquidGameTests` 的 `condensationAbsorbsGas`、`condensationPrefersHigherPartialPressure`、`condensationConservesAcrossCalls`、`condensationConservesEnthalpyLedger`；均由上述 v1 凝结测试覆盖。
- GameTest：`323 GAME TESTS COMPLETE IN 1.171 min`，`39 required tests failed`（S58 稳定基线 39 保持不变，无新增失败；`serial_fluidV1*` 全部通过；旧链总用例数因退场 4 个通过项从 324 降至 323）。日志 `run/logs/fluid-v1-s59-gametest.log`。
