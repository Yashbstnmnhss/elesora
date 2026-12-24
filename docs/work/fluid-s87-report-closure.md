# 流体报告闭环：流出逐 tick 证据、水柱运动与玻璃板近景（2026-12-24）

## 不完整方块向空气邻格流出的逐 tick 证据
- 客户端探针新增 3 个孤立 5x5 高台（不可见屏障围边），分别放置满水含水 `oak_fence`、`oak_stairs`、`oak_slab`（`capacity` 分别为 `0.9375`、`0.25`、`0.5`），并逐 tick 记录账本与客户端 payload。
- 服务端账本（`build/s87-client2.log` / `run/logs/fluid-v1-s87-playtest-scene.log`）：
  - `tick=0`：`fence center=0.9375 neighbors=0`，`stairs center=0.25 neighbors=0`，`slab center=0.5 neighbors=0`
  - `tick=1`：`fence center=0.46875 neighbors=0.46875 cells=4`，`stairs center=0.125 neighbors=0.125 cells=3`，`slab center=0.25 neighbors=0.25 cells=4`
  - `tick=8`：`fence center=0.184 neighbors=0.753`，`stairs center=0.0239 neighbors=0.226`，`slab center=0.0627 neighbors=0.437`
  - `tick=24`：`fence center=0.178 neighbors=0.759`，`stairs center=0.0192 neighbors=0.231`，`slab center=0.0556 neighbors=0.444`
- 客户端 payload 与账本一致：`lateClient stage314 outflow=[center=0.46875,neighbors=0.46875,cells=4 ...]`；`stage334` 为 `fence center=0.178 neighbors=0.759`、`stairs center=0.0192 neighbors=0.231`、`slab center=0.0556 neighbors=0.444`。
- 截图：`fluid_playtest_outflow_early.png`（注水后 4 tick，中心高液面 + 四向初流）与 `fluid_playtest_outflow_late.png`（24 tick 后中心降低、邻格铺开）；证明“高液面不流出”已可在客户端观察并核对账本。

## 水柱运动与仰视渲染
- 修复 `LiquidFlowSystem.step` 重力优先级：下方存在开放容量时，即使下方当前满格也优先走重力边并 `continue`，不再让上层满格向四周横向飞溅。
- 新增单测 `stackedColumnFallsWithoutSplashingSideways`：两格叠水下落时无侧向溢出，底部残膜与下落量守恒。
- 探针新增 5 格叠水柱下落夹具，逐 tick 记录竖向各偏移体积：
  - `tick=0`：`total=5.0, lowestOffset=4`，levels `[1,1,1,1,1,...]`
  - `tick=8`：`total=5.0, lowestOffset=8`
  - `tick=16`：`total=5.0, lowestOffset=14`
  - 水柱整体以约 1 格/tick 下落且竖向总量守恒，不再出现顶部横向摊开的“宽帽”。
- 截图：`fluid_playtest_column_side_early.png`（干净竖直水柱，无横向飞溅）、`fluid_playtest_column_side_late.png`、`fluid_playtest_column_underside.png`（仰视柱体底面，纹理为局部 0..1 映射，无向中心收拢）。

## 玻璃板邻水近景
- 探针新增正视/俯视近景夹具：3x1 连续玻璃板墙，后方 3x2 水格，其余不可见屏障围边。
- 截图：`fluid_playtest_pane_front.png`、`fluid_playtest_pane_top.png`。玻璃板本身在原版为可含水形状（`IronBarsBlock` 带 `WATERLOGGED`），画面中水面连续、无账本泄漏缝隙；此前矩阵俯视图里的斜线来自斜视角下“玻璃板位于水后”的遮挡关系，并非水面裂缝。
- 客户端 payload：`lateClient stage366 paneWater=vol=0.696... paneFront=vol=0.592...`，`stage381 paneWater=vol=0.687... paneFront=0.601...`。

## 回归
- 完整 GameTest：`284 GAME TESTS COMPLETE IN 1.364 min`，`serial_fluidV1Compat:0 (21 tests)` 全部通过；仅剩主树并行 binding 基线失败 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`（随机失败 `wheatPlantingGrowthAndHarvestMatchVanillaWithoutBreeding` 本轮已通过）。
- 单测：`FluidTextureRenderTest`、`H1WbRemainderPartsTest`、`LiquidFlowSystemTest` 通过。
- 客户端探针：`runClient exit=0`，全部 `fluid_playtest_*.png` 已归档到 `run/screenshots`；日志归档 `run/logs/fluid-v1-s87-playtest-scene.log`、`run/logs/fluid-v1-s87-gametest.log`。
