# 同种液体自由液面统一斜坡衔接（2026-12-25）

- `LiquidFieldRenderer` 新增同种液体判定 `sameLiquid`：水与水、热液体与热液体、其他液体仅当 tint 相同才视为同种。此前只有水格做角点高度插值，而相邻非水网液体格（如熔岩）只要 `water/hot` 相同就直接隐藏共享侧面，导致不同体积/液面高度的熔岩格之间出现方形接缝与高度断差。
- 现在所有自由液体的最上层统一使用 `corners` 角点插值，邻居高度由 `liquidTop` 按同种液体读取（含 `coveredAbove`）；相邻同种液体的共享侧面继续隐藏，不同种液体之间保留侧面裁剪，不再把不同非水溶液误判为同种而隐藏边界面。
- 删除未使用的 `neighborTop` 死代码；更新源码约束测试中对已删除路径的断言，新增 `onlySameLiquidCellsShareAndSmoothSurfaces` 覆盖水/熔岩/牛奶/不同 tint 溶液的判定。
- 客户端探针实测 `run/logs/fluid-v1-s117-playtest-scene.log`：
  - 熔岩慢流数据与上一切片一致：`tick=0 front=0`、`tick=4 front=2`、`tick=12 front=4`、`tick=20 front=5`、`tick=26 front=5 total=0.97823`。
  - `runClient exit=0`，`BUILD SUCCESSFUL in 1m 11s`，`exit requested stage=843 chunksReady=true`，80 张 `fluid_playtest_*.png` 全部正常写入（无小于 1KB 空图）。
  - 对比图 `run/screenshots/fluid_playtest_lava_slow_compare.png`（左侧 s116 修复前、右侧 s117 修复后，从上到下为 early/late/end）：修复后方块状接缝消失，熔岩相邻格由连续斜坡衔接；地面倒水、接缝、高空落水与溶液分层截图复查无回归。
- 单测：`com.agsl.elesora.presentation.client.*` 与 `LiquidFlowSystemTest` 通过。
- 完整 GameTest：`292 GAME TESTS COMPLETE IN 25.08 s`，全部通过，`gametest_exit=0`；日志 `run/logs/fluid-v1-s117-gametest.log`。
- 说明：探针与对比图证明熔岩液面连续性与接缝改善，真实实机观感（熔岩慢流手感、图 11 整体熔岩、地面倒水与动态频闪）仍需用户实机复测确认。
