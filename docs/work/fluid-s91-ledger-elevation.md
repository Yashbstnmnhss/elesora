# 冷却账本守恒、绝对液面高程平衡与熔岩侧面修复（2026-12-24）

- **水+熔岩冷却纳入账本**：`LavaCompat.recordConsumed` 将 `coolHot`（熔岩自身与下方水格）及 `coolVanillaLava`（有账本内容的熔岩邻格）实际消耗的各物种摩尔数与体积写入 `ContentLedger.addEnvironment`，不再无记录消失；新增 `coolingConversionRecordsConsumedSpeciesInLedger` 校验环境账本增量等于消耗熔岩物种摩尔数且热格清空、生成实心块。
- **大高差流动改为绝对液面高程**：
  - `LiquidFlowSystem.Geometry` 新增默认 `surfaceElevation(pos, volume, capacity, content, table)`（默认仍为 `pos.y + volume/capacity`，保持既有单测）。
  - `FluidServerRuntime` 流动几何改用 `LiquidGeometry.surfaceElevation(...)`：可含水形状按实体全底面 AABB 求最低空腔底高（如底半砖/楼梯 0.5），液面 = 底高 + 填充比例 × `(1 - 底高)`，自由液体按比例；流向与请求量按两者绝对液面高差计算。
  - 新增 `bottomSlabWaterDrainsIntoLowerFreeCellByElevation` 验证含水底半砖 0.25 体积会向自由水格（0.2）排空，最终半砖近似空、自由水 ≈0.45、总量守恒；原楼梯等水头测试改为校验绝对液面相等与总量守恒。
- **熔岩侧面一致性**：
  - `cellSurfaceHeight` 对非水/热液体也使用渲染用的 `ratio * WATER_SURFACE`（此前返回 `ratio` 导致近满相邻熔岩误判邻格更高而隐藏侧面）。
  - `coveredAbove` 满格分支从仅水扩展到所有流体（含热熔岩）并按 `hot` 选择 `HOT_COLOR`，修复熔岩柱/叠层每格侧面高度不足和缺面。
- **客户端探针新增熔岩夹具并归档**：
  - 石英楼梯环围堵熔岩、楼梯顶面放熔岩、满格水+熔岩冷却三夹具，截图 `run/screenshots/fluid_playtest_lava_stairs.png`。
  - 日志实测：`ringCenter=0.993 ringLeak=0.0 ringWaterlogged=false stairInside=0.0 stairAbove=0.021`、`coolState=obsidian coolHot=0.0 coolWater=0.171`；归档 `run/logs/fluid-v1-s91-playtest-scene.log`。
- **黑屏挂死窗口原因与处理**：探针原调用 `minecraft.stop()` 仅让客户端循环退出，随后 `destroy()` 停在集成服务端 `Saving worlds`（黑窗无响应）。所有仓库内 scene probe 改为退出时在守护线程延迟 300ms 调用 `Runtime.getRuntime().halt(0)`，窗口与进程自动结束、无需任务管理器；Gradle 可能因强制终止把 `runClient` 记为异常退出，但不再残留 java 进程/黑窗。

## 验证
- 完整 GameTest：`291 GAME TESTS COMPLETE`，`serial_fluidV1Compat:0 (29 tests)` 全部通过；仅剩主树并行 binding 基线失败 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`。
- 客户端探针 `runClient` 截图 28 张全部写出并退出，无残留客户端进程；日志 `build/s91-client3.log` / 归档 `run/logs/fluid-v1-s91-playtest-scene.log`。
- GameTest 日志归档：`run/logs/fluid-v1-s91-gametest.log`。

## 尚未闭环
- 图 11 熔岩特殊观感（本轮修复侧面缺失/高度一致，仍需实机观感复测）。
- 图 13a/b 等更复杂凹槽溢流与点击凸起场景的客户端逐帧视觉验证。
