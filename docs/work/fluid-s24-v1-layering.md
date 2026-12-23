# 流体系统 v1 · S24 互溶/分层最小闭环（2026-12-23）

状态：**已把 `LiquidEquilibrium` 的相分离结果接入 v1 视图/网络/渲染，并让 `LiquidTransfer.split` 对多相 cell 按层取液（优先取最轻的上层）。分层不是第二份持久化真相：NBT 仍保存 `FluidContent` 的物种/摩尔数，层由组成 + 温度 + `v1.interaction` 规则确定性重算。** 真实新世界默认元素表下绝大多数 cell 仍为单相；分层渲染截图使用探针临时 `chi` override（已标注）。剩余 69 个旧链基线失败与其它未完成项未变。

基线 `HEAD b18fe5d`。

## 1. 分层数据流

- `LiquidView.Cell` 新增 `List<Layer> layers`（`Layer(volume, tint)`，带 JSON codec 与兼容旧 11 参构造器）；`LiquidViewPayload` 网络流写入每层 volume/tint。
- `LiquidViewBuilder`：
  - 调 `LiquidEquilibriumCache.solve` 后，若 `evaluated()` 且相非空，按 equilibrium 的密度降序相序列生成 layers（每个 phase 单独构 `FluidContent` 后经 `AqueousView` 取该相 tint）；相体积和等于 cell 体积；
  - 未评估（>64 物种）退化为单层 `projection.volume + 整格 tint`；
  - `phaseCount` 仍为相数。
- `LiquidViewPayload.fieldPayload()`：
  - 不再强制 1 层；按 cell 体积上限 1.0 等比缩放各层 volume 作为 `LiquidFieldPayload.Layer.height`；
  - 无 layers 的旧 cell 仍退化单层。
- 渲染器 `LiquidFieldRenderer` 已按 `cell.layers()` 自底向上叠加（S23 之前就支持多层，本轮补上真实数据源）：自由水按各层高度着色，含水 void box 按各层体积/容量比例填充，顶层 rim 使用多层 tint。
- `LiquidTransfer.split`：
  - 当 source 包含多种物种且 equilibrium 给出 >1 相时，按 `splitLayers` 从**最轻的上层相**开始切分，取完上层再取下一层；
  - 单相/可互溶组成保持原来的按比例切分；
  - 影响所有调用方：水流 `LiquidFlow.settle`、水桶 `FluidBucketCompat`、炼药锅 `CauldronCompat`/`LayeredCauldronBlockMixin`、海绵 `SpongeCompat`、`FluidContainer`、`PressureModel`——多相 cell 被取液时优先取上层。
- NBT：`FluidWorldSavedData`/`LiquidWorld` 仍保存总组成；GameTest 验证 `LiquidWorld.save/load` 后两物种和体积不丢，重建视图仍得 2 层（层是派生视图）。

## 2. 测试证据

新增/更新单测：

- `LiquidViewPayloadTest`：3 层 `LiquidView` codec 往返保留各层 volume/tint；`fieldPayloadKeepsPhaseLayersAndScalesThemToClampedVolume` 验证 2 层 volume 1.2/0.8 在 cell 体积 2.0 下映射为 0.6/0.4 高度与各自 tint。
- `LiquidViewBuilderTest.immiscibleSpeciesExposeDensityOrderedLayersOnTheViewCell`：强 χ 对比元素表下 `phaseCount=2`、layers=2、层体积和=cell 体积、payload 保留 2 层。
- `LiquidTransferLayerTest`：
  - `splitSkimsLeastDensePhaseBeforeUnderLayer`：半量取液只取上层相，下层相留在 cell，总量守恒；
  - `splitDrainsWholeTopPhaseThenPartOfBottomPhase`：取完上层相后继续取部分下层，剩余只有下层相。
- 既有 `LiquidFlowSystemTest`、`LiquidWorldTickerTest` 通过。

新增 GameTest `FluidV1LayeringGameTests`（batch `serial_fluidV1Layering:0`，1 test 通过）：

- `immiscibleCellExposesLayersToViewPayloadAndPersistence`：
  - 从世界元素表选密度不同的元素对，临时把 interaction override χ=5.0，提交两物种满格混合 cell；
  - 断言 `LiquidViewBuilder` 输出 `phaseCount>=2`、`layers.size()>=2`、层体积和=cell 体积；
  - `LiquidViewPayload.fieldPayload()` 对应 cell 仍为 >=2 层；
  - `LiquidWorld.save()/load()` 后恢复两物种且体积守恒，重建视图仍 >=2 层；
  - 原位置投影为 `LiquidBlock`；finally 恢复 `FluidRules`。

GameTest 汇总（`run/logs/fluid-v1-s24-gametest.log`）：

```text
========= 336 GAME TESTS COMPLETE IN 21.50 s ======================
69 required tests failed :(
```

相对 S23：总测试 335→336（新增 1 个分层 GameTest），69 个失败集合与 S23 完全一致（无新增失败）。`serial_fluidV1Layering:0`、`Waterlogged/Farmland/Bucket/Worldgen/Cauldron/ServerRuntime/Sponge` 全部通过。

## 3. 客户端实机截图

`FluidV1SceneProbe` 新增分层样品场景：在平台 `center.offset(4, 0, -3)` 与南侧一格放两格混合 cell（石底 + 三面屏障），从前方俯视截图 `fluid_v1_layers.png`。

关键日志（`run/logs/fluid-v1-s24-client.log`，`runClient BUILD SUCCESSFUL in 51s`）：

```text
fluid v1 scene: layers setup pair=I1/Be1 chi=5.0 densityGap=271.0 override=true phases=2
  pos=BlockPos{x=-287, y=67, z=-28} state=water[level=0] nextState=water[level=0]
fluid v1 scene: layers capture pos=BlockPos{x=-287, y=67, z=-28} volume=1.0 phases=2 layers=2
fluid v1 scene: layer volume=0.5 tint=#7cb061
fluid v1 scene: layer volume=0.5 tint=#9a4984
fluid v1 scene: screenshot fluid_v1_layers.png ...
```

截图 `run/screenshots/fluid_v1_layers.png` 可见前景石台上的两格水体呈现明显的上下两层颜色（底部绿色 `#7cb061` / 上部紫色 `#9a4984`），两层各占 `0.5` 高度（满格）；既有 top/side/bucket/river/natural river 场景同轮重新抓取归档。

**重要说明**：GameTest 与探针都发现默认新世界元素表在默认 `critical_chi=2.0` 下没有自然 `chi>2.5` 的密度对比元素对，所以探针分层场景是**临时对探针进程施加 `chi=5.0` override**（`override=true`，cleanup 恢复）来演示分层渲染/网络链路；不是默认世界自然产生的分层现象。正常默认世界当前多为单相混合，若要自然出现分层，需要在数据/规则层提供满足 χ 阈值或 interaction override 的物质对。

## 4. 未完成 / 边界

1. 分层是热力学平衡派生视图：没有实现层间扩散动力学、乳化、反应只在某一层发生、按层独立温度、或把层作为显式账本持久化（有意保持单一组成真相）。
2. `LiquidEquilibrium` 仍是 χ 分组 + 密度排序的简化模型；没有真正的 binodal/组成依赖 χ 与体积分数求解。
3. 多相 cell 流动仍按整体水头/体积驱动，只是取液时优先取上层；没有按层粘度/密度的分层流动阻力。
4. 默认世界自然分层物质对缺失；未调整数据/规则去制造分层物质。
5. 其余：69 个旧链基线失败、熔岩/实体等适配器、finite 气体/热账持久化、客户端性能、旧链退场、自然瀑布/用户亲自实机确认仍未完成。
