# 流体系统 v1 · S26 默认规则自然分层支撑（2026-12-23）

状态：**把 `fluid.json` 的 `v1.interaction.critical_chi` 从 `2.0` 调整为 `0.01`，使默认元素表生成的元素间 χ（实际范围约 `0.01–0.02`）能够自然超过阈值并分相；移除了 GameTest 的分相 override，并在默认新世界探针中自然找到 χ=0.0136 的 `I1/Dt1` 物质对（`override=false`），渲染日志确认 2 层（`0.5/0.5`，tint `#ac7492`/`#9a4984`）与截图归档。** 探针仍保留极端世界无自然对时的 override fallback（当前日志 `override=false` 未触发）。剩余 66 个旧链基线失败、熔岩/实体等适配器、finite 气体/热账持久化与旧链退场未完成。

基线 `HEAD 54e5726`。

## 1. 规则调整

- `src/main/resources/data/elesora/rules/fluid.json`：`v1.interaction.critical_chi` `2.0 → 0.01`。
- 原因：`InteractionModel.chi = molarVolume * Δdelta² / (R*T)`，默认 `molarVolume=100`、`R*T≈2494`，而生成的元素 `delta = sqrt(cohesion*energy/(10+2*cohesion))` 范围约 `0.46..1.17`，最大 χ 约 `0.02`；原阈值 `2.0` 永远无法达到，导致 v1 分层在默认世界不可能自然发生。
- 新阈值下高对比元素对自然分相，接近的元素对仍互溶（χ 聚合逻辑不变）。

## 2. 测试与实机证据

- `FluidV1LayeringGameTests` 改为不再临时设置 `FluidRules` override，直接断言默认规则 + 世界元素表存在 `χ > critical*1.05` 的密度对比元素对，并验证自然分相下的 view layers、field payload 多层、`LiquidWorld.save/load` 后重建多层、液块投影；GameTest `serial_fluidV1Layering:0` 通过。
- 既有单测 `LiquidViewPayloadTest`、`LiquidViewBuilderTest`、`LiquidTransferLayerTest`、`LiquidFlowSystemTest`、`LiquidWorldTickerTest` 通过。
- GameTest 汇总（`run/logs/fluid-v1-s26-gametest.log`）：

```text
========= 333 GAME TESTS COMPLETE IN 20.68 s ======================
66 required tests failed :(
```

66 个失败集合与 S25 完全一致（无新增失败）。

- 客户端实机（`run/logs/fluid-v1-s26-client.log`，`BUILD SUCCESSFUL in 51s`）：

```text
fluid v1 scene: layers setup pair=I1/Dt1 chi=0.01357772655603833 densityGap=217.0 override=false phases=2
fluid v1 scene: layers capture pos=BlockPos{x=-287, y=67, z=-28} volume=1.0 phases=2 layers=2
fluid v1 scene: layer volume=0.5 tint=#ac7492
fluid v1 scene: layer volume=0.5 tint=#9a4984
```

`run/screenshots/fluid_v1_layers.png` 已更新归档（默认规则下自然分相，无探针 override）；同轮含水楼梯真实客户端放置/破坏日志（`oak_stairs[waterlogged=true] cellVol=0.25` → `water[level=6] cellVol=0.25`）仍通过。

## 3. 边界 / 未完成

1. 调整 `critical_chi` 只保证默认规则下存在自然可分层物质对；实际世界生成中是否出现多物种混合液体仍取决于玩法/适配器产生多物种 cell，原版水/熔岩单物种场景不会自发出现分层。
2. 分层仍是平衡派生视图，无扩散动力学/乳化/按层反应；`critical_chi=0.01` 的物理标定是经验阈值，未做全元素表跨种子统计。
3. 剩余 66 个旧链基线失败、默认世界多物种来源（熔岩/实体/容器适配器）、finite 气体/热账持久化、客户端性能、OS 级输入事件与旧链退场仍未完成。
