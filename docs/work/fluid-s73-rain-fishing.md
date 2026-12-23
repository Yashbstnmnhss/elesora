# 流体系统 v1 · S73 雨水炼药锅与钓鱼水面兼容（2026-12-23）

- 新增 `CauldronWeatherCompat.handleRain(level, pos, state, precipitation)`：
  - 仅接管 v1 运行时水炼药锅（`CAULDRON` / `WATER_CAULDRON`）的降雨；
  - 按原版 5% 雨滴概率触发，每次成功向炼药锅 cell 补充 `CauldronWater.unit()`（1/3 格）水物种，超出 `LiquidGeometry.fullVolume()` 或已满时不再增加；
  - 通过 `LiquidTransfer.credit` 提交 v1 cell，并把等量水和体积以负值记入 `ContentLedger` 环境账（环境输入），使总质量账保持可对账；炼药锅块态由投影更新为 `water_cauldron[level]`。
- `LayeredCauldronBlockMixin.handlePrecipitation` 与 `CauldronBlockMixin.handlePrecipitation` 在 v1 模式改为调用 `CauldronWeatherCompat.handleRain`，替代此前直接取消的行为，覆盖空炼药锅与已有水炼药锅。
- 新增 `FluidV1CompatFeaturesGameTests.v1WaterProjectsSourceFluidStateForFishing`：v1 满格水 cell 投影后 `level.getFluidState(pos)` 为 `FluidTags.WATER` 水源、`isSource()` 为真且 `getHeight(level, pos) > 0`，保证原版钓鱼钩/浮标读取到可钓鱼的水源方块流体状态。
- `FluidV1CompatFeaturesGameTests.rainFillsV1CauldronWithBalancedEnvironmentLedger`：初始 1/3 格水炼药锅经 200 次降雨调用补满到 1 格，炼药锅 cell 增量与 `ContentLedger` 环境负向增量相等，块态保持水炼药锅。
- GameTest：`319 GAME TESTS COMPLETE IN 2.712 min`，`serial_fluidV1Compat:0 (7 tests)` 全通过，仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例（已被主树并行未提交 binding 改动重命名替换）。日志 `run/logs/fluid-v1-s73-gametest.log`。
