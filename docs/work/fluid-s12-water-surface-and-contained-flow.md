# 流体系统 v1 · S12 水面高度对齐、含水方块受水与自然海洋场景（2026-12-23）

状态：**已在真实客户端补充受控含水楼梯受水、平坦地面找平、瀑布下落、跨区块水池与自然海洋区块场景；修正 v1 自由水面高度与原版 `amount/9` 高度不一致造成的 1/9 格台阶/接缝。** 仍未覆盖玩家实时水桶交互全流程、长距离自然河流/瀑布、其余原版适配器、有限模式气体/热账持久化、旧链退场与 smoke。

基线 `HEAD aae5a6f`。

## 1. 本轮修复

### 1.1 自由水面高度与原版对齐 `LiquidFieldRenderer`

- 水格自由水面高度改为 `volume * WATER_SURFACE`，顶面最高 `WATER_SURFACE = 8/9`；非水物质仍按 `volume * 1.0` 绘制。
- 原因：原版源水 `amount=8` 的渲染高度为 `8/9`，流动水 `amount=a` 为 `a/9`；此前 v1 把 `1.0` 画到 `1.003` 格高，导致与未转换原版水（8/9）交界出现 1/9 格台阶/竖边，且 v1 内部 partial `.5` 画成半格而非原版 level 4 的 `4/9`。
- 邻居水顶高度同样按水格 `volume * WATER_SURFACE` 计算，未转换原版水邻格使用 `FluidState.getOwnHeight()`；同高相邻水格不再画侧面，消除接缝。
- 新测试断言锁定 `block/water_still`、`double scale = cell.water() ? WATER_SURFACE : 1.0;`、`double ceiling = cell.water() ? WATER_SURFACE : 1.0;`。

### 1.2 含水楼梯受水场景（探针 + GameTest）

- 探针平台新增受控一对：自由水源 `1.0` 与相邻干燥 `OAK_STAIRS`（`WATERLOGGED=false`）仅共享一面、其余五面用不可见 `BARRIER` 封闭。
- 实际服务器 tick 后日志验证：
  - 源格剩余 `0.75`；
  - 楼梯格 `0.25`（恰好等于空腔容量）；
  - 楼梯相邻其余空气/下方格泄漏 `0.0`；
  - 楼梯投影方块 `oak_stairs[...waterlogged=true]`；
  - 客户端收到两格 cell `0.75 / 0.25`。
- 新增真实 `ServerLevel` GameTest `freeWaterFillsAdjacentWaterloggedStairsWithoutSpill`，位于 `serial_fluidV1ServerRuntime:0`（该批次 2 tests 通过）。

### 1.3 自然海洋区块场景

- 探针新增 `prepareOcean/syncOcean`：在已加载区块中按海面源水样本数选出一个自然海洋区块，调用 `WorldgenWaterInitializer.scanChunk` 转成 v1 cell 并提交，然后传送玩家到该区块上方抓取 `fluid_v1_ocean.png`。
- 结果：`ocean setup chunk=-20,-5 samples=256 cells=3385 totalVol=3385.0 pos=BlockPos{x=-312, y=62, z=-72} state=water[level=0]`；等待 18+ tick 后 `ocean sync cells=3385 vol=3385.0 delta=0.0`（体积不下降）；客户端在海洋相机位置收到 `3239` 个 cell（含其它水面/水下格）。
- 截图 `run/screenshots/fluid_v1_ocean.png` 目视：海面连续，v1 水体与周围原版水面观感/高度一致，未见格线、阶梯或半透明叠层。

### 1.4 其它场景复核（沿用 S11 并更新截图）

- 平坦石面单格源水：收敛为连续 `3x3`、每格 `1/9` 浅水层；`lateral cells=15 totalVol=4.75 sourceVol=0.1111111115 near=water[level=7]`。
- 静态 full/partial/waterlogged：`full=1.0` 现在按原版 8/9 高度渲染，`partial=0.5` 按 4/9 高度渲染，waterlogged 楼梯按空腔显示。
- 真实 tick 瀑布下落：`flow topEmpty=true topVol=0.0 bottomVol=1.0 bottomState=water[level=0] topState=air`。
- 跨区块水池：`phase1 cells=162 totalVol=162.0 boundaryVol=1.0 nextCellEmpty=true`；`phase2 cells=324 totalVol=324.0 nextCellEmpty=false`。

## 2. 实机证据

运行命令：

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

结果：`exit=0`，`BUILD SUCCESSFUL in 48s`。日志归档 `run/logs/fluid-v1-s12-client.log`；截图归档 `run/screenshots/fluid_v1_top.png`、`fluid_v1_side.png`、`fluid_v1_waterbody.png`、`fluid_v1_ocean.png`。

关键日志：

```text
fluid v1 scene: lateral cells=15 totalVol=4.75 sourceVol=0.11111111152252313 extentX=-293..-287 extentZ=-29..-23 near=Block{minecraft:water}[level=7] stairsVol=0.25 stairsLeak=0.0 fillSourceVol=0.75 fillStairsVol=0.25 fillStairsLeak=0.0 fillStairsState=Block{minecraft:oak_stairs}[facing=north,half=bottom,shape=straight,waterlogged=true] worldCells=854
fluid v1 scene: waterbody phase1 cells=162 totalVol=162.0 boundaryVol=1.0 nextCellEmpty=true
fluid v1 scene: waterbody phase2 cells=324 totalVol=324.0 boundaryVol=1.0 nextCellEmpty=false
fluid v1 scene: ocean setup chunk=-20,-5 samples=256 cells=3385 totalVol=3385.0 pos=BlockPos{x=-312, y=62, z=-72} state=Block{minecraft:water}[level=0] above=Block{minecraft:air}
fluid v1 scene: ocean sync chunk=-20,-5 cellsBefore=3385 cells=3385 volBefore=3385.0 vol=3385.0 delta=0.0 state=Block{minecraft:water}[level=0] belowState=Block{minecraft:water}[level=0]
fluid v1 scene: client ocean cells=3239 stateCells= -312, 62, -72v=1.0 water=true ...
```

## 3. 自动化测试

- 单元测试通过：`LiquidFlowSystemTest`、`LiquidWorldTickerTest`、`LiquidFieldRendererSourceTest`、`LiquidFieldComplementsTest`。
- GameTest：`.\gradlew.bat runGameTestServer --offline --console=plain` 输出 `334 GAME TESTS COMPLETE IN 22.89 s`；`serial_fluidV1Bucket:0 (2 tests)`、`serial_fluidV1Worldgen:0 (1 tests)`、`serial_fluidV1ServerRuntime:0 (2 tests)` 均执行通过；总计仍有 `80 required tests failed`，与 S7 基线持平，均为既有旧链/基线失败，未作为新增通过。日志归档 `run/logs/fluid-v1-s12-gametest.log`。

## 4. 已知边界 / 未完成

1. 仍未用真实玩家输入自动执行“手持水桶右键地面/含水方块→等待流动→空桶回收”的完整客户端操作序列；现有证据是 `FluidBucketCompat` GameTest + 运行时 commit/flow 探针 + 客户端画面。
2. 自然海洋只验证了一个区块的体积稳定与上方窗体截图，未验证自然河流、瀑布、海底洞穴/含水方块的大范围世界生成；自然世界长距离流动和客户端性能尚未测量。
3. 其余原版适配器（炼药锅/瓶子/农田/实体/船/溺水/混凝土/海绵/灭火/熔岩/滴水石/气泡柱/钓鱼/超压破裂）、有限模式旧气体/热账持久化、旧链删除与 `smoke-server.ps1` 仍未完成。
