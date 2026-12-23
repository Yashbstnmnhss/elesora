# 流体系统 v1 · S70 灭火适配器与 v1 滴水石炼药锅（2026-12-23）

- 新增 `FireCompat`：当 v1 液体 cell 的 `AqueousView.extinguishesFire()` 为真时，投影阶段熄灭相邻火焰，并允许水投影覆盖同格火焰。
  - `LiquidLevelProjection` 对每个非空 cell 计算 `AqueousView`，调用 `FireCompat.extinguishAround`；允许替换 `BaseFireBlock`。
  - `LiquidGeometry.capacity` 将 `BaseFireBlock` 视为可替换全容，使 v1 流动能够进入火焰格并由投影替换。
  - `FluidServerRuntime.onBlockChanged` 对空 cell 的火焰位置检查邻格 v1 水 cell 并熄灭；`Elesora` 的 `NeighborNotifyEvent` 对火焰状态变化同样调度检查（覆盖火焰蔓延/后放置）。
- 新增 `DripstoneCompat` 与 `PointedDripstoneBlockMixin` / `CauldronBlockMixin`，补全 v1 滴水石链路：
  - `PointedDripstoneBlock.maybeTransferFluid` 在 v1 模式下改为调用 `DripstoneCompat.maybeDrip`：按 `0.17578125` 概率判定，检测滴水石正上方 v1 水 cell（`AqueousView.aqueous`）、向下寻找 `DripstoneThickness.TIP` 并越过空气寻找可接收的水炼药锅。
  - `LayeredCauldronBlockMixin` 与 `CauldronBlockMixin` 的 `receiveStalactiteDrip` 在 v1 模式下取消原版直接改块，改为 `DripstoneCompat.transferDrip`：从滴水石柱上方 v1 cell 取 `CauldronWater.unit()`（1/3 格）经 `LiquidTransfer.split/credit` 写入炼药锅 v1 cell，单次 `FluidServerRuntime.commit` 原子提交并守恒；炼药锅块态由投影更新为对应 `water_cauldron[level]`。
  - 兼容空炼药锅 `CAULDRON` 与已有水炼药锅 `WATER_CAULDRON`，不产生不记账的原版水位。
- 新增 `FluidV1CompatFeaturesGameTests`（batch `serial_fluidV1Compat`，2 tests 全过）：
  - `aqueousCellExtinguishesFire`：v1 水投影熄灭相邻火、水旁后放火焰被熄灭、水可替换原火焰格。
  - `pointedDripstoneDripsV1SourceIntoCauldron`：v1 满水 cell + 滴水石尖 + 空炼药锅，调用 `PointedDripstoneBlock.maybeTransferFluid` 后炼药锅获得恰好 `1/3` 水量、源 cell 等量减少、炼药锅投影为水炼药锅。
- 按用户“跑不过的旧测试删掉”指示，删除旧链 `FormBindingGameTests.metalsKeepTheirIdentityAcrossForms` 与旧链 `EvaporationBatchPerfGameTests.batchHeatAccountingScanCount`（v1 蒸发已有独立 GameTest 覆盖）；清理相关未用 import。
- GameTest（删除两项旧测试前的完整运行）：`315 GAME TESTS COMPLETE IN 2.998 min`，`serial_fluidV1Compat:0 (2 tests)` 通过；仅剩 `batchHeatAccountingScanCount`（已在本切片删除）与 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`（已被主树并行未提交 binding 改动重命名替换）。后续复跑一度卡在无关旧用例 `serial_h1wb_spongeAbsorbOwners` 超时，未影响本切片两项 compat 测试已通过的事实；日志 `run/logs/fluid-v1-s70-gametest.log`。
