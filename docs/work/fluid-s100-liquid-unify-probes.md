# 液体渲染统一、熔岩慢流与图 13 逐帧探针（2026-12-24）

- **含水方块统一液面高度**：`LiquidGeometry.containedVoidBounds` 用 16 格体素采样求形状空腔的上下界，修复顶半砖、倒置楼梯等 `base > 0` 或 `voidTop < 1` 的形状被按整格高度计算的问题；`surfaceElevation` 使用 `base + fill * (voidTop - base)`。`LiquidFieldRenderer` 的 `waterBox`/`cellSurfaceHeight` 同样按空腔上下界和统一 `WATER_SURFACE` 缩放计算，使含水方块与相邻自由水格的渲染液面与流动高程一致，闭合孤立水块/含水方块接缝。`coveredAbove` 对所有流体统一处理，修复熔岩叠层被误判为 0.888 高度导致的内部侧壁/裂缝；`freeBox` 的覆盖格侧壁封顶到 1.0 不再探入上方格。删除未使用的角点插值死代码，`CLIFF_EPSILON` 收到 0.001（真实高差绘制闭合侧壁，只隐藏数值噪声）。
- **接缝专项夹具**：`fluid_playtest_seam_front.png`、`fluid_playtest_seam_top.png` 展示两排等液面衔接：
  - 0.70 排：自由水 `0.700` / 下半砖 `0.200` / 楼梯 `0.100` / 栅栏 `0.656`，服务端高程均 `0.700`，客户端 payload 一致；
  - 0.35 排：自由水 `0.350` / 上半砖 `0.350` / 栅栏 `0.295` / 倒置楼梯 `0.175`，高程均 `0.350`，客户端 payload 一致。
- **熔岩高温高粘滞慢流夹具**：`fluid_playtest_lava_slow_early.png` / `_late.png` / `_end.png`；日志 `lavaSlow tick=0 front=0 total=1.0` → `tick=4 front=2` → `tick=12 front=3` → `tick=20 front=4` → `tick=26 front=4`，前沿逐步推进且铺展变慢（液体总量小幅下降来自热相蒸发进入气体账本）。
- **图 13a 凹槽缺口逐帧**：`fluid_playtest_trench_01/03/05/07/11/17/27/41.png`（非含水木板凹槽以隔离缺口溢出路径；楼梯含水壁吸收/渗漏路径另由 `fullWaterloggedStairsOverflowsToAirNeighbour` 等 GameTest 覆盖）。日志：`tick=0 center=1.0 gap=0.0 front=0.0 total=1.0` → `tick=4 center=0.5 gap=0.5` → `tick=8 center=0.375 gap=0.3125 front=0.3125 total=1.0` → `tick=22` 三格约各 `1/3`，`tick=42 total=1.00038`，缺口连续溢出。
- **图 13b 楼梯凸起点击逐帧**：`fluid_playtest_stair_click_before.png` 及 `_02/04/08/14/26/43.png`；以 `hitY=stairY+0.95` 点击楼梯顶面，`stairClick tick=0 inside=0.0 above=1.0 total=1.0`，水先落在上方空气格，随后回落进入楼梯/邻格再平衡，`tick=24` 时 `above=0.0 total=1.0 cells=3`。
- **验证**：
  - `gradlew test` 指定 `LiquidFlowSystemTest`、`LiquidGeometryTest`、`LiquidFieldRendererSourceTest`、`FluidTextureRenderTest` 全部通过。
  - 客户端探针连续多次 `runClient` 均 `exit=0`；最终夹具运行 `BUILD SUCCESSFUL in 1m 5s`，`exit waiting for chunks stage=596 unready=299` → `exit requested stage=679 chunksReady=true`，50 张 `fluid_playtest_*.png` 全部写入。
  - 完整 GameTest：`291 GAME TESTS COMPLETE IN 23.83 s`，`serial_fluidV1Compat:0 (29 tests)` 通过；唯一失败仍为主树并行 binding 基线 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`。
  - 归档：`run/logs/fluid-v1-s100-playtest-scene.log`、`run/logs/fluid-v1-s100-gametest.log`、`run/screenshots/fluid_playtest_*.png`。
- **未闭环**：真实交互下的观感（熔岩慢流、接缝动态视角、图 11 整体熔岩）仍需用户实机复测确认；图 13a 若要复现楼梯壁渗漏原场景需另拍专用含水楼梯槽探针。
