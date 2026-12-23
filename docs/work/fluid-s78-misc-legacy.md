# 流体系统 v1 · S78 客户端探针迁移与旧链放置/收据类退场（2026-12-23）

- `LiquidProbe.properties` 改经 `LiquidAccess.cell` 读取液态内容，v1 客户端粒子/颜色/状态探针（`LiquidClientExtensions`/`LiquidParticles`）可直接看到 v1 cell 的物性（温度/密度/黏度/颜色）而不再回退默认或旧 `ContentField`。
- `CarrierExchange.put/clear` 改经 `LiquidAccess.put`，容器载体交换在 v1 世界直接写 v1 账本。
- 退场旧链类：
  - 删除 `LiquidPlacement` 与 `LiquidPlacementMixin`（旧 `ItemStack.useOn` 放置挂接，v1 始终 bypass），`elesora.mixins.json` 移除注册；
  - 删除 `LiquidRemovalReceipts` 与 `NativeLiquidReceipts`，并清理 `SubstanceLiquidBlock`、`NativeLiquidBridge` 中的旧收据恢复调用；
  - `NativeLiquidBridge.recordProjectionChange` 去除旧 native 收据记录，只保留已有的 native owner 范围保护。
- 新增 `FluidV1CompatFeaturesGameTests.liquidProbeAndCarrierExchangeUseV1Ledger`：验证 v1 cell 的 `LiquidProbe.properties` 返回与 `LiquidProperties.of` 一致的温度/tint，且 `CarrierExchange.put/clear` 直接读写 v1 cell；通过。
- GameTest：`320 GAME TESTS COMPLETE IN 30.49 s`，`serial_fluidV1Compat:0 (11 tests)` 全通过；仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例（已被主树并行未提交改动重命名替换）。日志 `run/logs/fluid-v1-s78-gametest.log`。
- 客户端探针回归：`runClient exit=0`，`BUILD SUCCESSFUL in 46s`；POV 水桶回收 `storedVol=0.182056218865878`、`platformRemaining=6.8179437811341215`、`totalWithBucket=6.999999999999999`；含水楼梯 `oak_stairs[...waterlogged=true] cellVol=0.25`；截图归档 `run/screenshots/fluid_v1_*.png`；日志 `run/logs/fluid-v1-s78-client.log`。
