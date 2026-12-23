# 流体系统 v1 · S19 阶梯河道/瀑布长距离客户端场景（2026-12-23）

状态：**已新增客户端实机长距离河道+多级跌水+集水潭场景并截图验证：4 格满水源沿三段阶梯河道流过 3 次跌水进入砾石集水潭，40 个服务器 tick 内稳定推进 14 格、总水量 `4.0` 全程守恒。** 该场景是探针构建的受控阶梯河道，不是自然世界生成的河流；自然河流/瀑布世界生成场景、其余适配器、持久化、smoke、旧链退场仍未完成。

基线 `HEAD 612fa3c`。

## 1. 场景设计（`FluidV1SceneProbe.prepareRiver`）

- 位置 `riverOrigin = center + (-22, 6, 10)` → 实际 `BlockPos{x=-313, y=73, z=-15}`，与平台/水池/海洋场景分离。
- 地形：
  - 沿 X 方向 3 段阶梯河床：`ix 0..3` 床高 `y0+3`、`ix 4..7` 床高 `y0+2`、`ix 8..11` 床高 `y0+1`，每段宽 1 格（`iz=0`），河岸 `iz!=0` 比河床高 1 格形成 1 格高石/草河岸；
  - `ix 12..17, iz -2..2` 为床高 `y0` 的砾石集水潭，四周有 1 格高岸壁；
  - 河床/潭底用 `GRAVEL`，河岸地表用 `GRASS_BLOCK`/`DIRT`，下层 `STONE`，向 `y0-8` 填实基础；上方与相机前景树冠区域清空；
  - 上游 `ix 0..3, iz=0, y=y0+4`（床高 +1）放置 4 个 `1.0` 满水源 v1 cell（`WorldgenWaterBaseline.sourceCell` 后 `FluidServerRuntime.commit`，初始 `totalVol=4.0`）。
- 相机：位于 `(-304.5, 85, -25)` 俯视 42°，视野覆盖整段阶梯河道、跌水与集水潭。

## 2. 实机流动日志

```text
fluid v1 scene: river setup origin=BlockPos{x=-313, y=73, z=-15} sourceCells=4 totalVol=4.0 sourceState=Block{minecraft:water}[level=0]
fluid v1 scene: river sync before=4.0 cells=9 totalVol=4.0 extentX=-313..-305 seg0=2.5390625/4 seg1=1.390625/4 seg2=0.0703125/1 basin=0.0/0
fluid v1 scene: river capture before=4.0 cells=19 totalVol=4.0 extentX=-313..-300 seg0=0.5536122671401245/4 seg1=1.242020175595826/4 seg2=1.4608318861064618/5 basin=0.7435356711575878/6
```

解读：

- `river sync`（约 8 tick）：水已从上段推进到第二、第三段跌水口；
- `river capture`（约 40 tick）：水分布到全部三段河道与集水潭，覆盖 `x=-313..-300`（延伸 14 格），`totalVol` 始终 `4.0 = before`，无泄漏/消失；
- 分布 `seg0 0.55 / seg1 1.24 / seg2 1.46 / basin 0.74` 符合上游逐渐泄流、中下游与集水潭蓄水的推进过程。

## 3. 截图

`run/screenshots/fluid_v1_river.png`（已归档主运行目录）：俯视阶梯草岸河道，可见上/中/下三级河槽中的蓝色流水、阶梯跌水与砾石集水潭中的局部积水；无全黑/网格/悬空薄片。

## 4. 测试与回归

- 客户端实机：`exit=0`，`BUILD SUCCESSFUL in 47s`；日志 `run/logs/fluid-v1-s19-client.log`；既有 `fluid_v1_bucket.png`、`fluid_v1_top.png`、`fluid_v1_side.png`、`fluid_v1_waterbody.png`、`fluid_v1_ocean.png` 全部重新抓取并归档。
- GameTest：`340 GAME TESTS COMPLETE IN 23.06 s`；`serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1ServerRuntime:0 (2)`、`serial_fluidV1Sponge:0 (2)` 通过；`80 required tests failed` 既有基线失败未变。日志 `run/logs/fluid-v1-s19-gametest.log`。
- 本轮仅扩展客户端探针，未改流动/投影/适配器核心。

## 5. 已知边界 / 未完成

1. 河道是探针用石/土/草/砾石方块构建的受控阶梯河床，不是自然世界生成河流/瀑布；真正自然生成河流、瀑布、海洋边界仍需实机自然世界巡检。
2. 河道场景用于验证长距离流动与阶梯跌水渲染；没有自动逐像素对比或客户端性能测量。
3. 真实鼠标/键盘 GUI 事件、其余原版适配器（熔岩/农田/实体等）、finite 气体/热账持久化、客户端性能、`smoke-server.ps1`、旧链退场与 80 个既有 GameTest 失败仍未完成。
