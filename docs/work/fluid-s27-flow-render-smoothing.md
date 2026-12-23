# 流体系统 v1 · S27 流动渲染平滑（2026-12-23）

状态：**针对用户反馈“流动还是有点鬼畜”做渲染层平滑：客户端水位高度不再按 1/9 硬跳变，而是由 payload 体积经 `LiquidFieldState.displayVolume` 时间平滑后在 `0..8/9` 连续映射；客户端流体射线形状仍用 `shapeAmount = ceil(volume*8)`（高度始终 ≥ 视觉水面），避免 POV 回收瞄准视觉水面时落空。逻辑流动/守恒/投影未改。** 仍是视觉平滑，不改变服务端流动 tick 频率与网络同步频率（每 2 tick）。

基线 `HEAD 7f67dfc`。

## 1. 原因与修复

之前 `LiquidFieldRenderer` 的 `freeLiquid/neighborTop` 使用 `LiquidVolume.surfaceHeight`（`round(volume*8)/9`）离散水位；payload 每 2 tick 更新一次，客户端体积每次略变都会让水面在 `1/9` 档位之间硬跳，侧面高度也同步跳变，表现为流动时水面“跳格”。

- `LiquidVolume`：
  - 删除 `flowAmount/surfaceHeight`（旧离散渲染契约）；
  - 新增 `shapeAmount(volume)`：`ceil(volume*8)` 限幅 `0..8`，作为客户端 `getFluidState` 的 amount 投影，保证流体射线形状高度 ≥ 视觉水面；
  - 新增 `renderSurfaceHeight(volume)`：非空 cell 返回 `max(1/9, clamp(volume)*8/9)`，连续变化且保留原版最小 `1/9` 薄水膜，避免浅水几乎零厚度导致贴地闪烁。
- `LiquidFieldState.displayVolume(pos, target)`：按位置保存平滑值，渲染帧间用时间常数 `16/s` 指数逼近 payload 目标体积；payload 中移除的 cell 同步清理平滑状态；`clear()` 清空。
- `LiquidFieldRenderer`：
  - 自由水：`freeLiquid` 用 `renderSurfaceHeight(displayVolume)`，邻格裁剪 `neighborTop` 用同一平滑体积，水面/侧面连续变化；
  - 含水土层：`fill`/分层高度按 `displayVolume` 比例缩放，湿壳 `Wetting.of` 也用平滑体积。
- `LevelLiquidClientProjectionMixin`：客户端 v1 水格投影 `amount = LiquidVolume.shapeAmount(cell.volume())`。
- 开口不完整方块流出修复：`LiquidFlowSystem.step` 的 dry-neighbor 最小水膜门限只对自由格生效（`!geometry.contained(pos)`）；此前满水楼梯 `.25` 四周全空时每侧分得 `.03125 < 1/16`，被门限误判为 `sides=wet`（空集）而永不流出；现在有开口的含水楼梯/半砖/栅栏等会按水头向所有开口侧流出，与原版“有开口就流出”的直觉一致。新增 GameTest `FluidV1WaterloggedGameTests.openWaterloggedStairsFlowsOutAllOpenSides`：石底上的满水楼梯四周空气，30 tick 后楼梯体积下降、四侧获得水且总量守恒 `.25`。

## 2. 测试与实机证据

- 单测 `LiquidFlowSystemTest.shapeAmountCeilsAboveContinuousRenderSurface`：验证 `shapeAmount` 向上取整、`renderSurfaceHeight` 连续值，并对 `volume=0.01..1.00` 全部断言 `renderSurfaceHeight(volume) <= shapeAmount(volume)/9`。
- 更新 `LiquidFieldRendererSourceTest`：断言渲染器使用 `LiquidVolume.renderSurfaceHeight(displayVolume)`、邻格 `renderSurfaceHeight(display)` 与 `LiquidFieldState.displayVolume(pos, cell.volume())`。
- 通过：`LiquidFlowSystemTest`、`LiquidFieldRendererSourceTest`、`LiquidWorldTickerTest`。
- GameTest：`334 GAME TESTS COMPLETE IN 20.10 s`（S26 333 + 新增 1 个开口流出用例），`66 required tests failed`，失败集合与 S26 完全一致（无新增）；`serial_fluidV1Waterlogged:0 (4)` 及 `Farmland/Bucket/Layering/Worldgen/Cauldron/ServerRuntime/Sponge` 均通过。日志 `run/logs/fluid-v1-s27-gametest.log`。
- 客户端实机：`runClient` 场景日志复跑通过（日志 `run/logs/fluid-v1-s27-client.log`：`layers setup pair=I1/Dt1 override=false phases=2`、`interact server placed oak_stairs[waterlogged=true] cellVol=0.25`、`interact server broken water[level=6] cellVol=0.25`、`exit requested`）；进程在退出阶段被脚本结束，日志未包含 `BUILD SUCCESSFUL`。`fluid_v1_*.png` 截图已更新归档（静态图不能展示帧间平滑，需实机观察动态效果）。

## 3. 边界 / 未完成

1. 平滑只在客户端视觉层；服务端仍每 tick 流动、每 2 tick 发 `LiquidViewPayload`，高流量/多人延迟下可能有滞后感；未做客户端预测。
2. 高度连续后视觉水面可略低于原版离散流体形状（≤1/9 格），好处是 POV 射线不会因视觉高于形状而落空；若有碰撞/游泳判定依赖流体高度，仍按离散量。
3. 用户尚未亲自复测“鬼畜”是否消除；若主要问题是服务端流动频率/瀑布行为而非水位跳变，需要进一步调流动 tick/瀑布层流逻辑。
4. 剩余 66 个旧链基线失败、熔岩/实体适配器、finite 气体/热账持久化、OS 级输入和旧链生产代码退场仍未完成。
