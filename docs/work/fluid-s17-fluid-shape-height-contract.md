# 流体系统 v1 · S17 客户端流体射线形状与视觉高度契约统一（2026-12-23）

状态：**已把 v1 自由水格的客户端 `getFluidState` 投影高度、渲染顶层/邻格高度与 POV 桶回收射线形状统一到同一套 `LiquidVolume.flowAmount/surfaceHeight` 契约，消除“瞄准可见水面却射线落空/命中高度不一致”的稳健性隐患。** 自然河流/瀑布长距离场景、其余原版适配器、持久化、smoke、旧链退场仍未完成。

基线 `HEAD 1b31f42`。

## 1. 问题

S16 的真实 POV 回收发现：

- 客户端 `LevelLiquidClientProjectionMixin.getFluidState` 用 `ceil(volume * 8)` 计算 `ModFluids.SUBSTANCE.getFlowing(amount)`，其流体形状高度为 `amount / 9`；
- `LiquidFieldRenderer` 此前用连续 `volume * 8/9` 绘制水面；
- 两者对同一格（例如 `volume≈0.18`）分别得到 `2/9≈0.222` 与 `0.16`；
- POV 射线按流体形状裁剪，视觉按渲染高度绘制，造成目标 `water[level=7]` 格瞄准表面中心时 MISS，只能临时瞄准 `y+0.05` 才命中，属于必须修掉的契约不一致。

## 2. 修复

- `LiquidVolume` 新增共享契约：
  - `flowAmount(volume)`：满格（`>=1-1e-9`）返回 `8`；空/极小返回 `0`；其余按 `round(volume * 8)` 限幅到 `1..7`；
  - `surfaceHeight(volume) = flowAmount(volume) / 9`。
- `LiquidFieldRenderer.freeLiquid`：
  - 水格自由水面高度改用 `LiquidVolume.surfaceHeight(cell.volume())`；
  - 多层自由水按 `scale = totalTop / volume` 缩放各层高度；
  - `neighborTop` 对水格邻格同样使用 `LiquidVolume.surfaceHeight`，侧面裁剪高度与顶面一致。
- `LevelLiquidClientProjectionMixin`：
  - 客户端 v1 水格投影 `amount = LiquidVolume.flowAmount(cell.volume())`；
  - `amount >= 8` 返回源流体，`1..7` 返回对应 `getFlowing(amount)`；
  - 流体形状高度 `amount/9` 与渲染高度完全一致。
- 服务端 `LiquidProjection.of` 的 `vanillaLevel` 映射与 `flowAmount` 对同一 rounding 规则（满格 source，其余 `round((1-f)*8)` 限幅 `1..7`）保持一致，原版方块状态 `water[level]` 与视觉/射线继续对齐。

## 3. 测试与实机证据

- 单元测试新增 `LiquidFlowSystemTest.surfaceHeightMatchesProjectedFluidAmountForRayShape`：
  - `1.0 -> 8/9`、`0.5 -> 4/9`、`0.18 -> 1/9`、`0.01 -> 1/9`、`0 -> 0`；
  - 对 `amount 1..7` 取对应体积回算 `flowAmount/surfaceHeight` 一致，满格 amount=8。
- `LiquidFieldRendererSourceTest` 更新为断言 `LiquidVolume.surfaceHeight(cell.volume())` 与 `LiquidVolume.surfaceHeight(neighbor.volume())`，并保留 `ceiling = WATER_SURFACE` 断言。
- 目标测试通过：`LiquidFlowSystemTest`、`LiquidWorldTickerTest`、`LiquidFieldRendererSourceTest`、`LiquidFieldComplementsTest`。
- 客户端实机（`run/logs/fluid-v1-s17-client.log`）：`exit=0`，`BUILD SUCCESSFUL in 45s`：
  - 含水楼梯流出：`fillSourceVol=0.8 fillStairsVol=0.2 outflowStairsVol=0.05 outflowFreeVol=0.2 outflowLeak=0.0`；
  - POV 倒水命中石梁顶面 `pos=(-287,69,-22) face=up`，服务器空桶 + `platformBefore=6.0 platformAfter=7.0 delta=1.0`；
  - POV 回收命中地面水格 `pos=(-286,67,-23) face=up`，目标 `state=water[level=7] fluid=flowing_water[level=1] cellVol≈0.18`，服务器水桶 `storedVol=0.182056`、`platformRemaining=6.817944`、`totalWithBucket=7.0` 守恒。
- GameTest：`338 GAME TESTS COMPLETE IN 29.72 s`；`serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1ServerRuntime:0 (2)` 通过；80 个既有基线失败未变。日志 `run/logs/fluid-v1-s17-gametest.log`。

## 4. 稳健性边界 / 未完成

1. 水面高度现在按原版 `1/9` 水位量化；极小体积格（`0.01`）视觉高度与流体射线形状同为 `1/9`，比此前连续薄层更稳但略厚。
2. 自然河流/瀑布长距离场景、真实鼠标/键盘 GUI 事件、多人延迟/重连、区块卸载重载、存档重启恢复仍未自动验证。
3. 其余原版适配器、finite 气体/热账持久化、客户端性能、`smoke-server.ps1`、旧链退场与 80 个既有 GameTest 失败仍未完成。
