# 流体系统 v1 · S13 逐 tick 流动排查、桶倒水瀑布与不完整方块水头（2026-12-23）

状态：**已按逐 tick 日志定位并修复瀑布离散跳格、对角伞状扩散与不完整方块水头比较问题；客户端实机新增真实水桶倾倒/回收、通道横向流动+瀑布场景并截图验证。** 仍未覆盖玩家实时鼠标输入全链路、自然河流/瀑布、其余原版适配器、持久化迁移、旧链退场与 smoke。

基线 `HEAD 5cf5472`。

## 1. 逐 tick 排查结论

探针新增 `bucket tick=N` 逐服务器 tick 日志（每 tick 一次，按 `gameTime` 去重，区域按 dy 统计）。

修复前：

- 倒水后水先在柱顶铺成 3x3/对角伞状薄片（8 邻域扩散到无支撑格）。
- 下落时整格体积一跳一跳下移，日志出现 `dy2=0` 的空档；渲染只看到孤立薄片/悬空方块，看不到连续瀑布。
- 捕获时刻依赖客户端 tick，集成服务器较慢时截图停在水刚离开顶部、尚未落地的阶段。

修复后（通道场景，`bucket tick` 抽样）：

```text
bucket tick=1  source=0.5       dy3=1.0/3
bucket tick=4  source=0.28125   dy2=0.0625/1  dy3=0.9375/5
bucket tick=8  source=0.22949   dy0=0.01171875/1 dy1=0.083984375/1 dy2=0.1181640625/1 dy3=0.7861328125/5
bucket tick=12 source=0.18768   dy0=0.162109375/1 dy1=0.083251953125/1 dy2=0.10919189453125/1 dy3=0.64544677734375/5
```

- `dy3` 为通道顶层水，`dy2→dy1→dy0` 同时保持非零，形成连续下落柱并在地面聚水；每 tick 总量保持 `1.0`（`platformAfter - platformBefore = 1.0`）。
- 逐 tick 日志保留在探针中，便于后续回归。

## 2. 本轮修复

### 2.1 流动 `LiquidFlowSystem`

- **对角扩散仅用于有支撑的目标格**：仅当目标格下方已被实心方块封住或已有满水时允许对角扩散；目标下方为开放空气时不扩散对角，水在无支撑边缘只沿 4 个正方向溢流并下落，消除柱顶 3x3 伞状薄片。
- **下落保持连续水柱**：若当前格上方存在水（处于连续下落流中），向下转移时保留 `fullVolume / (LEVELS * 2)`（`1/16`）的残余水层，其余继续向下；无上方来水时仍全部下落。结果下落路径逐 tick 连续有水，不再出现空格和孤立薄片；停水后残余逐层排空。
- **不完整方块按水头（填充率）而非原始体积比较**：横向流方向改为比较 `volume / capacity`。含水楼梯/半砖等容量 `0.25` 的受限格即使原始体积较小，只要填充率高于相邻自由水薄层，就不会被倒吸；自由水仍可把空/低填充受限格填到容量上限。受限格仍不主动外漏、不向下排液。

### 2.2 渲染 `LiquidFieldRenderer`

- 水格自由液体侧面改用原版 `minecraft:block/water_flow` 贴图（顶面仍用 `water_still`），侧面阴影 `0.92`，瀑布柱不再是纯色深蓝块。
- 下落/被上方水覆盖的水格绘制为整格高连续水柱（顶面隐藏），并与水平相邻下落水柱抑制内部侧面；上层水面仍按 `volume * 8/9` 绘制。
- 相邻水顶高度对下落水柱返回满高，避免相邻下落柱之间出现内部竖墙/网格。

### 2.3 客户端探针与真实水桶场景

- 新增 `fluid_v1_bucket.png` 场景：
  - 石梁通道（石梁高 2 格支撑、两侧与后端不可见 `BARRIER` 导流）从平台抬起；
  - 通过 `FluidBucketCompat.use` 给真实 `ServerPlayer` 水桶右键：日志 `bucket pour result=CONSUME hand=minecraft:bucket cellVol=1.0 state=water[level=0]`；
  - 水在通道横向流动并从末端单列落下到平台地面；
  - 等待按服务器 `gameTime` 计数（`bucketCaptureTime = pour + 12`，`bucketPickupTime = pour + 26`），保证捕获与回收不依赖客户端/服务器 tick 速率；
  - 空桶从落水点回收：`bucket pickup result=CONSUME hand=minecraft:water_bucket storedVol=0.2735034078359604 beforeVol=0.2735034078359604 cellEmpty=true`，平台剩余 `5.47649659216404`，与桶内水量相加守恒 `5.75`。
- 探针为水桶交互临时将服务器玩家切到 `SURVIVAL` 以走非创造模式桶替换逻辑，回收后恢复原游戏模式。
- 原有顶视/侧视/跨区块水池/自然海洋/含水楼梯受水场景继续保留并重抓截图。

## 3. 实机证据

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

结果：`exit=0`，`BUILD SUCCESSFUL in 42s`。日志 `run/logs/fluid-v1-s13-client.log`；截图 `run/screenshots/fluid_v1_bucket.png`、`fluid_v1_top.png`、`fluid_v1_side.png`、`fluid_v1_waterbody.png`、`fluid_v1_ocean.png`。

目视检查 `fluid_v1_bucket.png`：石梁上水面连续，水从末端以单列水柱落到地面并形成地面薄层积水；不再出现柱顶伞状薄片、悬空孤立水块或块状叠层。

其余场景复核：

- `lateral cells=15 totalVol=4.75 sourceVol=0.1111111115 near=water[level=7] stairsVol=0.25 stairsLeak=0.0 fillSourceVol=0.75 fillStairsVol=0.25 fillStairsLeak=0.0 fillStairsState=oak_stairs[waterlogged=true]`
- 垂直下落/跨区块水池/自然海洋日志与 S11/S12 一致。

## 4. 测试

- `LiquidFlowSystemTest` 新增：
  - `unsupportedWaterFallsCardinallyWithoutDiagonalUmbrella`：无支撑柱顶只向 4 正方向溢流，不下落对角伞状格；
  - `partialContainedCellAtHigherHeadDoesNotDrawFromLowerFreeFilm`：填充率高于自由水薄层的受限格不会向自由水倒吸。
  - 既有 3x3 找平、含水格受水/不漏、瀑布连续等用例全部通过。
- `LiquidWorldTickerTest`、`LiquidFieldRendererSourceTest` 通过。
- GameTest `.\gradlew.bat runGameTestServer --offline --console=plain`：`335 GAME TESTS COMPLETE IN 22.58 s`；`serial_fluidV1Bucket:0 (3 tests)`（新增 `bucketPourFlowsOffPillarAndConservesVolume`）、`serial_fluidV1Worldgen:0 (1 tests)`、`serial_fluidV1ServerRuntime:0 (2 tests)` 通过；仍有 `80 required tests failed` 既有基线失败，未算通过。日志 `run/logs/fluid-v1-s13-gametest.log`。

## 5. 未完成 / 边界

1. 本轮水桶交互通过 `FluidBucketCompat.use` 真实服务器 API 驱动，探针手动切换玩家模式并传送相机；尚缺真实鼠标射线输入/客户端预测动画全链路自动验证。
2. 自然河流/瀑布尚未在真实自然生成结构上截图验证；当前瀑布为受控石梁通道场景，自然海洋仅覆盖一个海洋区块。
3. 其余原版适配器、有限模式气体/热账持久化、旧链退场与 smoke-server 仍未完成。
