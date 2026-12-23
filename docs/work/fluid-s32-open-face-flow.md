# 流体系统 v1 · S32 按形状开口面过滤流向（2026-12-23）

- `LiquidFlowSystem.Geometry` 新增 `openFraction(from,to)`（默认 1.0，旧单测不受影响）。
- `LiquidGeometry.openFraction(state, level, pos, direction)`：对 waterlogged 方块按 shape 在 4x4 面采样，返回该面开口比例；非含水方块为 1.0。
- `FluidServerRuntime` v1 geometry 实现 `openFraction(from,to)`：仅相邻面时计算 `min(from 面开口, to 反向面开口)`；斜向返回 1.0。
- `LiquidFlowSystem.step`：
  - 向下流动需 `openFraction(pos, below) > 0`；
  - 横向/斜向候选需 `openFraction(pos, next) > 0`；
  - 含水（contained）源不产生斜向流（仅真实开口的 cardinal 面）。
- 新增断言：`FluidV1WaterloggedGameTests.openWaterloggedStairsFlowsOutAllOpenSides` 额外验证默认朝北楼梯的实心北面不流出（`closedFace <= 1e-6`），同时开口侧仍流出且总量守恒 `.25`。
- 验证：`LiquidFlowSystemTest`、`LiquidWorldTickerTest` 通过；GameTest `336 GAME TESTS COMPLETE IN 20.01 s`，`66 required tests failed`（无新增）。
