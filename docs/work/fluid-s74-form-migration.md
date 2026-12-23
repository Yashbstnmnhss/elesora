# 流体系统 v1 · S74 Form 物化与容器状态接入 v1 液态账本（2026-12-23）

- 新增 `LiquidAccess`（`materialize.liquid`）：统一旧链与 v1 液态存储的薄门面，`FluidServerRuntime.active(level)` 时直接读写 v1 `LiquidWorld` cell（转换 `FluidContent` ↔ `ContentCell`），否则回退旧链 `LiquidFieldManager`/`ContentField`：
  - `ambient/cell/capacity/canHold/snapshot/put`
  - `add`：按 v1 cell 容量经 `ContentCell.addAtTemperature` 混合并提交；溢出部分记入 `ContentLedger` 环境账；
  - `dissolve`：按物种浓度换算体积、v1 容量与 `Solubility.accepts` 相态溶解度校验后提交；
  - `insertExact`：v1 容量/混合校验与 `BooleanSupplier` 消费回调成功后才提交，带浮点容差避免 0.75+0.25 舍入拒绝。
- 迁移依赖到 v1 账本：
  - `FormItem.useOn` 的 `ambient` / `dissolve` 改用 `LiquidAccess`；
  - `FormThermal` 的 `add`、`insertExact`、`snapshot`、`put(empty)`、`solidifyLiquid` 改用 `LiquidAccess`，并在 v1 模式允许投影液态块（`LiquidBlock`）参与固化判定；
  - `FormReaction` 的 `releaseLiquid`、`reactLiquidNeighbour` 改用 `LiquidAccess` 读写 v1 cell；
  - `ContainerStateBlockEntity` 的容器状态恢复/清空/写入改用 `LiquidAccess.put`。
- 新增 `FluidV1CompatFeaturesGameTests.liquidAccessRoutesToV1Runtime`：验证 v1 激活时 `LiquidAccess.cell/snapshot/capacity/canHold/add/insertExact/put` 全部作用于 `FluidServerRuntime` cell，且旧 `ContentField` 保持空（不再写双账本）；通过。
- GameTest：`320 GAME TESTS COMPLETE IN 3.604 min`，`serial_fluidV1Compat:0 (8 tests)` 全通过，仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例（已被主树并行未提交 binding 改动重命名替换）。日志 `run/logs/fluid-v1-s74-gametest.log`。
