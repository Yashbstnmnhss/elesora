# 流体系统 v1 · S16 不完整方块流出逻辑与真实 POV 射线水桶验证（2026-12-23）

状态：**按用户“流动效果不赖了，但不完整方块流出逻辑还是没有”的反馈，补上含水/受限方块按水头向外流出与找平；水桶探针改为客户端真实 POV 射线追踪（`Item.getPlayerPOVHitResult`）后再发包，倒水与回收均命中正确方块面并由服务器守恒处理。** 自然河流/瀑布长距离场景、其余适配器、持久化、smoke、旧链退场仍未完成。

基线 `HEAD 2084dc4`。

## 1. 本轮修复

### 1.1 不完整方块流出（`LiquidFlowSystem`）

- 之前 `contained` 格被整体跳过，导致 `WATERLOGGED` 楼梯/半砖等容量小于满格的格子只会存水/受水、不会流出。
- 现在只在 `sealed`（炼药锅）时跳过；受限格与自由格一样参与横向/向下流动，并按**水头 `volume / capacity`** 比较：
  - 满水楼梯（容量 `0.25`，水头 `1.0`）邻接空自由格（容量 `1.0`，水头 `0`）会向外流出；
  - 总水量守恒，最终按容量加权水头相等：总 `1.0` 在容量 `1.0 + 0.25` 两格间收敛为自由格 `0.8`、楼梯 `0.2`；
  - 只含水 `0.25`、邻接空自由格时收敛为楼梯 `0.05`、自由格 `0.2`，不再永久锁死；
  - 受限格向下流动同样可用（下方有空间时按水头/容量转移）；
  - `sealed` 炼药锅仍然完全不参与相邻流动。

### 1.2 单元测试与 GameTest 更新

- `LiquidFlowSystemTest`：
  - `containedWaterloggedCellFillsEqualizesByHeadAndFlowsOut`：自由水 `1.0` 填满楼梯 `0.25` 后按水头收敛 `0.8 / 0.2`；满楼梯单独邻接自由格收敛 `0.05 / 0.2`；
  - `partialContainedCellAtHigherHeadFlowsOutToLowerFreeFilm`：楼梯 `0.15`（水头 `.6`）与自由水膜 `0.2`（水头 `.2`）收敛到 `0.07 / 0.28`。
- `FluidV1IntegrationGameTests.freeWaterFillsAdjacentWaterloggedStairsAndEqualizesByHead`（原 `...WithoutSpill`）：
  - 真实 `ServerLevel` 循环 100 tick 后 source/stairs 按容量加权水头收敛到 `0.8 / 0.2`（误差 `1e-6`），楼梯不超容量、保持 `waterlogged=true`、其它面不泄漏。

### 1.3 客户端 POV 射线水桶链路（`FluidV1SceneProbe`）

- 取消手工构造 `BlockHitResult`，改为：
  - 客户端把玩家临时放到可达站位并计算朝向目标点的 yaw/pitch，设置 `XRot/YRot/YHeadRot/xRotO/yRotO`；
  - 调用真实 `Item.getPlayerPOVHitResult(clientLevel, clientPlayer, pour ? ClipContext.Fluid.NONE : ClipContext.Fluid.ANY)` 获取准星射线命中；
  - 命中 `BLOCK` 时再调用 `MultiPlayerGameMode.useItemOn` 发出 `ServerboundUseItemOnPacket`，服务端经 `RightClickBlock` → `FluidBucketCompat` 处理；
  - 服务端玩家在发包前通过同一站位/朝向 `teleportTo` 同步，保证距离/朝向校验。
- 修复测试中发现的 POV 细节：
  - 倒水瞄准石梁**顶面**：站位 `center + (5.5, 3, 0)`，射线命中 `(-287,69,-22) face=up`；
  - 回收瞄准地面水格的**流体表面**而不是方块几何中心（客户端水格投影的流体形状高度是 `amount/9`，低于方块中心）；瞄准 `y+0.05` 后射线命中 `(-286,67,-23) face=up`，客户端日志同时打印目标 `state=water[level=7] fluid=flowing_water[level=1] cellVol≈0.18`；
  - 移除近侧不可见屏障挡射线（水流因此同时沿石梁近侧与末端下落）。
- 探针新增不完整方块流出对照样品：
  - `outflowStairsPos`：单独的 `OAK_STAIRS` 满水 `.25`，邻接一个被屏障围住的空气格 `outflowFreePos`；
  - 日志输出 `outflowStairsVol / outflowFreeVol / outflowLeak / outflowFreeState`。
  - 原静态 `stairsPos` 样品重新加屏障围住保持 `.25` 供截图对比。

## 2. 实机证据

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

结果：`exit=0`，`BUILD SUCCESSFUL in 43s`；日志 `run/logs/fluid-v1-s16-client.log`。

关键日志：

```text
fluid v1 scene: lateral cells=18 totalVol=6.0 sourceVol=0.11111111152252313 ... stairsVol=0.25 stairsLeak=0.0 fillSourceVol=0.7999999998487848 fillStairsVol=0.20000000015121516 fillStairsLeak=0.0 fillStairsState=oak_stairs[waterlogged=true] outflowStairsVol=0.050000000085058526 outflowFreeVol=0.19999999991494144 outflowLeak=0.0 outflowFreeState=water[level=6] worldCells=1139
fluid v1 scene: bucket client pour pov type=BLOCK pos=MutableBlockPos{x=-287, y=69, z=-22} face=up ...
fluid v1 scene: bucket input server pos={x=-286, y=69, z=-25} hand=minecraft:bucket sourceVol=0.33333333333333326
fluid v1 scene: bucket pour platformBefore=6.0 platformAfter=7.0 delta=1.0 topVol=0.025403572453392875 ...
fluid v1 scene: bucket client pickup pov type=BLOCK pos=MutableBlockPos{x=-286, y=67, z=-23} face=up eye=(-283.5, 68.62, -26.0) ... state=water[level=7] fluid=flowing_water[level=1] cellVol=0.18120357394218445
fluid v1 scene: bucket pickup server hand=minecraft:water_bucket storedVol=0.18205621886587786 cellEmpty=false state=water[level=7] platformRemaining=6.8179437811341215 totalWithBucket=6.999999999999999
```

解读：

- `fillSourceVol=0.8 / fillStairsVol=0.2`：自由水与含水楼梯按容量加权水头找平，守恒 `1.0`；
- `outflowStairsVol=0.05 / outflowFreeVol=0.2 / outflowLeak=0.0`：单独的满水楼梯成功向相邻自由格流出并按水头收敛，其它面不泄漏；
- 客户端 POV 倒水命中石梁顶面，服务器水桶变空桶、平台增加 `1.0`；
- 客户端 POV 回收命中地面水格，服务器获得带 `CONTENT_CELL` 的水桶 `0.182056`，`platformRemaining 6.817944 + stored 0.182056 = 7.0` 与倒水后总水量精确守恒。

截图 `run/screenshots/fluid_v1_bucket.png` 已归档（石梁水流沿侧边与末端落下、地面聚水；另含含水楼梯流出对照与炼药锅投影在 `fluid_v1_top.png`）。

## 3. 测试汇总

- 单元测试：`LiquidFlowSystemTest`、`LiquidWorldTickerTest`、`LiquidFieldRendererSourceTest` 通过。
- GameTest：`338 GAME TESTS COMPLETE IN 22.42 s`；`serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1ServerRuntime:0 (2)` 通过；80 个既有基线失败未变。日志 `run/logs/fluid-v1-s16-gametest.log`。

## 4. 稳健性边界 / 未完成

1. 整体稳健性仍需更多场景覆盖：自然河流/瀑布长距离场景、真实鼠标/键盘 GUI 事件、创造/旁观模式、多人网络延迟与重连、区块卸载/重载、存档重启恢复均未自动化验证。
2. 本轮发现客户端水格流体形状高度与视觉高度存在偏差（投影 `ModFluids.SUBSTANCE` amount/9 与渲染 `volume*8/9` 不同），后续应统一客户端流体容量/射线形状契约。
3. 其余原版适配器（海绵/熔岩/农田/实体等）、finite 气体/热账持久化、客户端性能、`smoke-server.ps1`、旧链退场与 80 个既有 GameTest 失败仍未完成。
