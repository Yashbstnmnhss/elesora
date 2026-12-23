# 流体系统 v1 · S15 真实客户端输入包水桶链路验证（2026-12-23）

状态：**已把水桶探针从服务端直接调用 `FluidBucketCompat.use` 改为客户端真实 `MultiPlayerGameMode.useItemOn` → `ServerboundUseItemOnPacket` → 服务端 `RightClickBlock` → `FluidBucketCompat` 链路；倒水与回收均通过服务器权威状态与守恒日志验证。** 自然河流/瀑布长距离场景、其余原版适配器、持久化、smoke 与旧链退场仍未完成。

基线 `HEAD 6215cb3`。

## 1. 本轮改动

- `FluidV1SceneProbe`：
  - 水桶场景准备阶段不再直接调用 `FluidBucketCompat.use`，只构建石梁通道、切服务器玩家为生存模式并把主手设为水桶；
  - 客户端在 `bucketInputTime` 通过 `minecraft.gameMode.useItemOn(minecraft.player, MAIN_HAND, hit)` 发出真实右键方块输入包：
    - 倒水命中石梁顶面，服务端 `RightClickBlock` 监听按 face 选到上方空气格 `bucketPos`；
    - 回收命中瀑布落点积水格 `bucketPickupPos`；
    - 客户端同时调用 `setLocalMode(SURVIVAL)` 并在结束后恢复原模式；
  - 通过 `bucket reposition` 在发包前把服务器玩家定位到平台可达范围内，解决此前探针相机传送只在客户端生效、服务端玩家仍在海洋场景导致 `UseItemOnPacket` 距离校验不通过的问题；
  - 记录客户端输入返回、服务端玩家位置/手持物/渲染格体积、倒水后平台总水量、回收后桶内 `CONTENT_CELL` 体积与平台剩余。
- 石梁通道/瀑布场景保持：石梁 + 不可见导流屏障；水从石梁末端单列落下并在平台形成落点积水，截图 `fluid_v1_bucket.png` 更新为近视角。

## 2. 实机证据

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

结果：`exit=0`，`BUILD SUCCESSFUL in 44s`；日志 `run/logs/fluid-v1-s15-client.log`。

关键日志：

```text
fluid v1 scene: bucket reposition pos=BlockPos{x=-286, y=67, z=-25}
fluid v1 scene: bucket client pour input result=PASS hand=minecraft:water_bucket
fluid v1 scene: bucket input server pos=BlockPos{x=-286, y=67, z=-25} hand=minecraft:bucket sourceVol=0.375 pickupVol=0.0
fluid v1 scene: bucket pour platformBefore=5.75 platformAfter=6.75 delta=1.0 topVol=0.15354156494140622 topState=water[level=7] pickupVol=0.166656494140625 pickupState=water[level=7] floorCells=2 floorVol=0.2909698486328125
fluid v1 scene: bucket client pickup input result=PASS hand=minecraft:bucket
fluid v1 scene: bucket pickup server hand=minecraft:water_bucket storedVol=0.31614066497422755 cellEmpty=false state=water[level=7] platformRemaining=6.4338593350257725 totalWithBucket=6.75
```

说明：

- 客户端本地预测返回 `PASS` 是原版客户端对水桶方块交互的本地预测结果；服务端收到真实 `ServerboundUseItemOnPacket` 后由 `RightClickBlock` 监听消费：
  - 服务器玩家手中水桶变为空桶（`hand=minecraft:bucket`），`bucketPos` 出现水流并在逐 tick 日志中沿通道下落；
  - 平台总量 `5.75 -> 6.75`（`delta=1.0`）；
- 回收时服务器玩家主手从空桶变为带 `CONTENT_CELL` 的水桶：
  - 取出 `storedVol=0.316140665`；
  - 回收后平台剩余 `6.433859335`，加桶内水量 `totalWithBucket=6.75`，与倒水后总水量精确守恒；
  - `cellEmpty=false`/`state=water[level=7]` 是因为检查延迟 2 tick，相邻积水已重新流入该格，并非回收失败。
- 逐 tick 日志仍保留（`bucket tick=N source=... floor=... dy0..dy3`），显示通道横向流动、瀑布连续下落与地面聚水。

## 3. 截图

`run/screenshots/fluid_v1_bucket.png`（已归档主运行目录）：近视角可见石梁顶面连续水面、末端单列瀑布与地面落水；无悬空薄片或叠层。

## 4. 测试

- GameTest 基线复用 S14 结果：`338 GAME TESTS`，`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1ServerRuntime:0 (2)` 通过；80 个既有基线失败未变。
- 本轮只改探针，不触及流动/投影核心；客户端实机 `exit=0` 作为主要验证证据。

## 5. 已知边界 / 未完成

1. 本轮客户端输入直接调用 `MultiPlayerGameMode.useItemOn` 构造命中结果，未经过真实鼠标/键盘 GUI 事件；覆盖了客户端预测/发包/服务端监听/账本与投影链路，但未覆盖点击射线追踪（`Item.getPlayerPOVHitResult` 与真实屏幕准星）与创造模式物品栏同步细节。
2. 自然河流/瀑布等世界生成长距离场景仍未补充；当前长距离场景是受控石梁通道。
3. 其余原版适配器、finite 气体/热账持久化、客户端性能、`smoke-server.ps1`、旧链退场仍未完成。
