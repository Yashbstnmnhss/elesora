# 流体系统 v1 · S66 压力表格式化与恢复溢出环境账（2026-12-23）

- `PressureGaugeBlockEntity.value()` 统一按 `String.format(Locale.ROOT, "%.2f", reading)` 输出压力读数（含无数据时输出 `0.00` 而非 `elesora.gauge.unavailable` / `%.4g`），与 describe 和客户端刻度格式一致；修复 `H1WbGaugeObservationGameTests.placedGaugesReadAimedServerFieldAndFormatValues` 与 `noDataGaugesCurrentlyFormatZeroInsteadOfUnknown`。
- `LiquidFieldManager.restore` 在目标容量无法容纳剩余 cell 时改为 `ContentLedger.addEnvironment(level, remaining.totalMoles(), remaining.volume())` 记录环境损失（不再仅放入未计账 displaced 队列）；修复 `restoreNeverCreatesOvercapacityConcentration`，溢出物质量/体积可追溯。
- GameTest：`314 GAME TESTS COMPLETE IN 1.594 min`，`7 required tests failed`（S65 稳定基线 10 → 7，无新增失败；`serial_fluidV1*` 全部通过）。日志 `run/logs/fluid-v1-s66-gametest.log`。
