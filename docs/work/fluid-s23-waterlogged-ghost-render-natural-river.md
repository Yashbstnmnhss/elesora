# 流体系统 v1 · S23 含水系统 P0 修复、渲染面剔除与自然河流实机截图（2026-12-23）

状态：**修复含水/非 void 方块被实心块替换后 v1 cell 变成幽灵水的问题（放置/邻居变化后清理非 void 位置 cell，桶/海绵拒绝从 capacity<=0 的幽灵格取水）；重写含水渲染的逐盒高度映射、邻居面剔除与湿壳；新增 3 个含水 GameTest；并在真实新世界自然生成河流上完成客户端扫描与 `fluid_v1_natural_river.png` 截图。** 剩余 69 个旧链基线失败、互溶/分层 v1 实现、其余适配器、持久化与旧链退场仍未完成。

基线 `HEAD bb5683d`。

## 1. 含水系统 P0 修复（服务端）

审计确认的 P0：普通实心方块替换 v1 水格（或含水块被替换为实心块）时，`LiquidLevelProjection` 对 `capacity <= 0` 直接 `continue`，旧 cell 留在账本成为“幽灵水”，渲染器可能把它画进实心块，空桶/海绵还能从石头里取水/吸水。

- `FluidServerRuntime.onBlockChanged(ServerLevel, BlockPos)`：
  - cell 为空：若该位置在 `managed` 中则移除管理标记（不覆盖玩家/原版自行设置的 `waterlogged`）；
  - `LiquidGeometry.capacity(state, level, pos) <= 0` 且 cell 非空：提交 `FluidContent.EMPTY` 清除该 cell（实心块替换水格，等价原版放块挤掉水），移除 `managed` 并标脏视图；
  - 其余 `capacity > 0` 且 cell 非空：重新调用 `LiquidLevelProjection.project` 投影（含水方块替换/形状变化后同步 `waterlogged`）。
- `Elesora` 入口：
  - `BlockEvent.EntityPlaceEvent`：finite 激活时下一 tick 对放置位置调用 `onBlockChanged`；
  - `BlockEvent.NeighborNotifyEvent`：仅当 finite 激活且该位置存在 v1 cell 或受 `managed` 管理时，下一 tick 调用 `onBlockChanged`（覆盖活塞/`/setblock`/`/fill`/爆炸等不经过 `EntityPlaceEvent` 的路径）。
- `FluidBucketCompat.fill` 与 `SpongeCompat.absorbable` 增加 `LiquidGeometry.capacity(...) > 0.0` 校验，从消费端拒绝幽灵 cell。

## 2. 含水渲染修复（客户端 `LiquidFieldRenderer`）

审计确认的 P1：

- `contained` 判定改为 `block has WATERLOGGED && capacity < FULL`（不再把所有 partial shape 一律当含水；`farmland`/`cauldron` 等走独立分支）；
- 含水 void 高度从“整格全局 Y 跨度”改为**逐 void box 按 `volume/capacity` 比例映射**（旋转楼梯/栅栏/玻璃板/箱子/活板门/多 void box 形状的局部水位与截面积成比例）；顶面按 `WATER_SURFACE` 封顶；
- 新增 `hiddenByNeighbor`：含水水面/侧面在以下情况不再绘制：
  - 邻格形状在该面采样点内（石头/泥土/台阶等实体面）→ 不贴石头 z-fighting；
  - 邻格存在 v1 cell（相邻含水格/自由水格）→ 不双面叠画内部接缝；
  - 邻格为原版 `waterlogged` 含水洞 → 同样视为相连水体；
- `drawNatural` 改走同一 `waterBox` 路径，自然生成的含水楼梯/栅栏等也获得内部与邻格面剔除；
- 炼药锅水（`CauldronBlock` 子类）与吸收体（海绵）渲染容量按满格处理（不改 `ContentCapacity` 旧链语义，避免破坏旧链测试）；
- 湿壳不再强制 `contained ? 0.6` 下限，改为真实 `Wetting.of(state, capacity, volume)`，且水格湿壳颜色使用 `waterTint`（生物群系水色）。

## 3. 新增含水 GameTest

`src/test/java/com/agsl/elesora/materialize/liquid/compat/FluidV1WaterloggedGameTests.java`（batch `serial_fluidV1Waterlogged:0`，3 tests 通过）：

1. `solidPlacementClearsGhostCell`：
   - 空气格提交 `1.0` 水 cell 后被 `STONE` 替换 → `onBlockChanged` 后 cell 清空；
   - 水合楼梯被 `STONE` 替换 → 同样清空；
   - 在石头位置人为提交幽灵 cell 后，邻格海绵 `SpongeCompat.absorb` 返回 `false`，海绵保持干燥无 cell。
2. `allWaterloggableShapesStoreAndProjectByVoid`：默认楼梯、`OUTER_LEFT/EAST` 旋转楼梯、上半砖、栅栏、铁栏杆、箱子、上半活板门、圆石墙：
   - 容量 `0 < capacity < 1`；
   - 提交容量体积后投影 `waterlogged=true` 且体积不丢；
   - 清空后投影 `waterlogged=false`。
3. `adjacentWaterloggedCellsHoldSeparateCellsWithoutLeak`：相邻含水楼梯（`.25`）+ 半砖（`.5`）四周/上下用石头围住，20 tick 后两格仍按各自容量保持 `waterlogged=true`、体积不变、不向任何围挡泄漏。

GameTest 结果（`run/logs/fluid-v1-s23-gametest.log`）：

```text
serial_fluidV1Waterlogged:0 (3 tests)
serial_fluidV1Farmland:0 (2 tests)
serial_fluidV1Bucket:0 (3 tests)
serial_fluidV1Worldgen:0 (1 tests)
serial_fluidV1Cauldron:0 (3 tests)
serial_fluidV1ServerRuntime:0 (3 tests)
serial_fluidV1Sponge:0 (2 tests)
========= 335 GAME TESTS COMPLETE IN 19.34 s ======================
69 required tests failed :(
```

基线失败保持 69（`fluid-v1-s22-gametest.log` 的 69 个失败集合完全一致，无新增）。首次运行因临时改动 `ContentCapacity` 导致旧链 3 个测试失败，已回退为仅在渲染器内部处理炼药锅/海绵容量。

## 4. 自然生成河流实机场景

`FluidV1SceneProbe.prepareNaturalRiver` 在已加载的 `17x17` chunk 范围内扫描非 source 水格（`y 40..115`），选流动水最多的 chunk 初始化 v1 cell、寻找跌水候选点并截图；`fluid_v1_natural_river.png` 已归档。

实机日志（`run/logs/fluid-v1-s23-client.log`，`runClient exit=0`，`BUILD SUCCESSFUL in 48s`）：

```text
fluid v1 scene: natural river setup chunk=-19,-2 scannedChunks=289 flowing=339 bestCount=252
  sample=BlockPos{x=-296, y=63, z=-24} state=water[level=3] fluid=flowing_water[falling=false,level=5]
  cells=1209 totalVol=1061.0283203125 camera=(-295.5, 71.0, -32.0) rot=47.01525/0.0
fluid v1 scene: natural river capture chunk=-19,-2 pos=BlockPos{x=-296, y=63, z=-24}
  state=water[level=2] fluid=flowing_water[falling=false,level=6] cells=1277 totalVol=1068.0259832615263
```

说明：真实新世界自然生成地形中找到含流动水的河流 chunk（扫描 289 个已加载 chunk，共 339 个非 source 水格；选中 chunk 252 个），初始化后 24 tick 捕获到水面/水流等级变化（`water[level=3] → water[level=2]`），截图可见自然石/土河岸、水流与雪地/草方块交界，无全黑或幽灵面。该截图仍是探针自动挑选的局部视角，不等于用户实机漫游全部河流/瀑布的视觉验收。

## 5. 未完成 / 边界

1. **互溶/分层**：审计确认 v1 仍是单格均相 `FluidContent`（`ThermalModel.mix`/`LiquidTransfer` 无条件合并物种）；`LiquidEquilibrium.solve` 的相结果只用于 `phaseCount`，`LiquidViewPayload.fieldPayload()` 永远只发 1 个 layer。尚未在 v1 流动/取液/网络/渲染/持久化中实现分层。
2. 放置实心块清理幽灵 cell 目前采取“删除该格水”（类似原版放块挤掉水），未做向邻格排开。
3. 活塞/爆炸/命令路径已挂 `NeighborNotifyEvent` 但未单独 GameTest/客户端验证。
4. 水合门/活板门状态、含水方块替换的形状变化测试只覆盖 8 种代表形状；未覆盖全部 345 个 waterloggable 方块。
5. 其余适配器、finite 气体/热账持久化、客户端性能、旧链退场与 69 个基线失败仍未完成。
