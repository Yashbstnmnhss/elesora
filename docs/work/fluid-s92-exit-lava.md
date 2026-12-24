# 熔岩/水侧面瀑布式多余面修复与退出行为说明（2026-12-24）

- **水池内不必要侧面**：`LiquidFieldRenderer` 新增 `CLIFF_EPSILON = 0.12`。相邻液体格高差小于 0.12 格时一律视为同一水面并隐藏共享侧面；只有真实台阶/落差（>0.12 格）才绘制从邻格液面到自身液面的侧壁。此前阈值 0.002 会把流动过程中微小体积差渲染成大量内部竖侧面。
- **邻居液面容错**：`cellSurfaceHeight` 对投影后的 vanilla 液体方块（`LiquidBlock` 且非 `SubstanceLiquidBlock`）容量固定按 1.0 计算，并沿用客户端平滑体积 `displayVolume`，避免 `ContentCapacity` 返回异常值导致把相邻水格误判为更高或更低而隐藏/多画侧面。
- **熔岩侧面**：保留 S91 修复（热液体/非水也按 `ratio * WATER_SURFACE` 计算可见液面高度；`coveredAbove` 满格分支覆盖所有流体）。S92 新增专项客户端夹具：
  - 相邻近满熔岩 0.95/0.75（`fluid_playtest_lava_side_pair.png`），payload `stage442 pairA=0.849 pairB=0.475`，侧壁高度差可见；
  - 3 格下落熔岩柱（`fluid_playtest_lava_fall.png`），`stage449 fall=[0.997,0.063,0.998,0.062,0.873,0,0]`，柱体侧面连续。
  - 先前用 legacy 侧高逻辑重放（`build/s92-client2-before.log`）复现了“水+熔岩侧面全坏/多余侧面”的反馈，随后恢复修复版本重新运行并归档当前截图（`run/screenshots/fluid_playtest_lava_side_pair.png`、`fluid_playtest_lava_fall.png`、`fluid_playtest_lava_stairs.png`）。

## 退出/黑窗说明
- 探针继续在截图完成后调用 `Runtime.getRuntime().halt(0)` 立即销毁测试 JVM：窗口自动关闭、无残留 java 进程，不再需要任务管理器。
- 实测 `minecraft.stop()` 与 `minecraft.destroy()` 在集成服务端退出时停在 `Saving worlds`（或 `disconnect()` 等待 `IntegratedServer.isShutdown`）形成黑窗；`System.exit(0)` 与 `halt(0)` 被 Windows 记为进程非零退出 `-1073740791`（JVM fail-fast 状态），因此 Gradle `runClient` 可能显示 BUILD FAILED/非零退出，但游戏窗口和进程已自动结束。
- 归档日志：`run/logs/fluid-v1-s92-playtest-scene.log`（修复后夹具运行，含 side/fall payload）与 `run/logs/fluid-v1-s92-playtest-before.log`（legacy 侧高重放）。

## 回归
- 渲染为客户端只读改动，`compileJava compileTestJava` 通过；服务端 GameTest 基线仍为 S91 的 `291 GAME TESTS COMPLETE`，仅主树并行 binding 基线 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 失败。
- 未闭环：图 11 熔岩整体观感仍建议实机确认；图 13a/b 凹槽/点击凸起的逐帧探针尚未补拍。
