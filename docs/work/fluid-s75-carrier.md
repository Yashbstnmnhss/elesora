# 流体系统 v1 · S75 载体/样本/桶命令迁移与旧链边界收紧（2026-12-23）

- `LiquidAccess` 新增 v1 实现：
  - `insert(level, pos, ContentCell)`：v1 激活时按目标格容量经 `LiquidTransfer.plan` 写入并返回未容纳余量，否则回退旧 `LiquidFieldManager.insert`；
  - `takeLayer(level, pos, localY, volume, allowNextLayer)`：v1 激活时按 `PhaseDistribution` 与 `LiquidFieldManager.planLayerAccess` 取层并写回剩余 cell，否则回退旧实现。
- `LiquidCarrier`：
  - `fill` 在 v1 激活时跳过 `NativeLiquidBridge`，经 `LiquidAccess.cell/takeLayer` 从 v1 cell 取液并写入样本组件；空 cell 不再尝试旧 `Reservoir.extractMixture`；
  - `pour` 在 v1 激活时经 `LiquidAccess.canHold/insert` 写入 v1 cell，旧 `Reservoir` 注入路径仅在非 v1 模式保留。
- `CompoundSampleItem` 在 v1 激活时跳过 `NativeLiquidBridge`，取样改走 `LiquidAccess.takeLayer(localY, FULL, false)`。
- `LiquidBucketInteraction.use` 收紧 v1 边界：`deferOldChain` 时只允许 `BucketItem` 走 `FluidBucketCompat`，其他物品返回 `PASS`，不再落入旧 `ContentField` 分支；旧分支中 cell 读写改经 `LiquidAccess`，`Reservoir`/`NativeLiquidBridge` 仅保留在 LEGACY 显式分支中。
- `Elesora` 命令：`liquid fillcell`、`liquid layers`、`debug scene` 清理旧链 cell 操作改经 `LiquidAccess`（snapshot/put/add/cell/capacity/ambient），在 v1 世界中直接操作 v1 账本。
- 新增 `FluidV1CompatFeaturesGameTests.liquidCarrierFillsAndPoursOnV1Ledger`：v1 满格水 cell 经 `LiquidCarrier.fill` 取样并清空源 cell，再经 `pour` 完整写回目标 v1 cell（体积/摩尔守恒，旧 `ContentField` 保持空）；通过。
- GameTest：`321 GAME TESTS COMPLETE IN 20.53 s`，`serial_fluidV1Compat:0 (9 tests)` 全通过；仅既有偶发旧用例 `ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload`/`wheatPlantingGrowthAndHarvestMatchVanillaWithoutBreeding` 与主树未提交 binding 改动涉及的 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 失败。日志 `run/logs/fluid-v1-s75-gametest.log`。
