# 多层液体界面加宽可读性（2026-12-25）

- `LiquidFieldRenderer.RIM` 从 0.05 提到 0.12，仅作用于多层液体顶部界面环（单层 rims 为空不受影响）；分层夹具顶面可清楚看到下层蓝灰相在紫色上层周围的界面环，提升薄层分层可读性。
- 验证：`runClient exit=0`，`BUILD SUCCESSFUL in 1m 20s`，67 张探针截图写入并归档；`run/screenshots/fluid_playtest_layers_front.png`、`fluid_playtest_layers_top.png`；日志 `run/logs/fluid-v1-s113-playtest-scene.log`；`LiquidSurfaceColorsTest`、`LiquidFieldRendererSourceTest` 通过。
