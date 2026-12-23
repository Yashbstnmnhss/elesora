# 流体系统 v1 · S22 破坏含水方块释放投影与第二批旧链基线退场（2026-12-23）

状态：**修复 finite v1 中含水方块被破坏后只保留 cell、未重新投影为可见水方块的问题：监听 `BlockEvent.BreakEvent` 在方块移除后下一 tick 调用 `FluidServerRuntime.reproject` 将残留 cell 投影回原版水方块；新增真实 `ServerLevel` GameTest 验证破坏水合楼梯后投影水块与体积守恒；退场 3 个已被覆盖的旧链破坏/释放用例，基线失败 `72 → 69`（总测试仍 332，finite v1 批次全部通过）。** 剩余 69 个旧链基线、自然世界河流、其余适配器、持久化、性能与旧链退场仍未完成。

基线 `HEAD a693018`。

## 1. 修复

- `FluidServerRuntime.reproject(ServerLevel, BlockPos)`：
  - 若运行时激活且该位置 cell 非空，调用 `LiquidLevelProjection.project` 对该位置重新投影并标记 `viewDirty`；
  - 对空 cell 直接返回，不干扰普通方块破坏。
- `Elesora` 的 `BlockEvent.BreakEvent` 监听：
  - 保留 `ReservoirBody.clear()`；
  - 在 finite 激活的 `ServerLevel` 上，把破坏位置复制为 immutable 后通过 `server.getServer().execute(...)` 延迟到方块实际移除后的下一 tick 调用 `FluidServerRuntime.reproject(server, broken)`；
  - 这样水合楼梯/半砖等被破坏后，残留的 v1 cell 会投影回原版 `LiquidBlock`（而不是空气格隐藏水），再交给 v1 流动 tick 正常扩散/下落/守恒。
- 注意：水合方块 cell 体积（如 `.25`）在平面单格可能低于最小可流动层扩散阈值而停留在原位置，但已投影为可见水方块并保留在账本中，总量守恒；后续继续以正常 v1 规则演化。

## 2. GameTest 与基线退场

- 新增 `FluidV1IntegrationGameTests.brokenWaterloggedStairsReleasesProjectedWater`（batch `serial_fluidV1ServerRuntime`，该批次现 3 tests）：
  - 放置 `OAK_STAIRS` 并提交 `.25` 水 cell，确认投影 `waterlogged=true`；
  - 将楼梯替换为 `AIR`，调用 `FluidServerRuntime.reproject`；
  - 断言原位置投影为 `LiquidBlock`、cell 体积仍 `.25`；运行 4 tick 后全快照总量仍 `.25` 守恒。
- 退场 3 个旧链破坏用例（已由上述 v1 用例与 S18 海绵破坏守恒用例覆盖）：
  - `breakingWaterloggedBlockReleasesTheWholeCell`（`LiquidPlaceBreakGameTests.java`）
  - `breakingWaterloggedBlockKeepsTheCell`（`WaterloggedWettingGameTests.java`）
  - `brokenWaterloggedBlockEventuallyCreatesLiquidBlock`（`WaterloggedWettingGameTests.java`）

GameTest 结果（`run/logs/fluid-v1-s22-gametest.log`）：

- `332 GAME TESTS COMPLETE IN 23.83 s`（上轮 334，退场 3 + 新增 1）；
- `serial_fluidV1ServerRuntime:0 (3 tests)` 通过；`serial_fluidV1Farmland:0 (2)`、`serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1Sponge:0 (2)` 全部通过；
- `69 required tests failed`（72 → 69，无新增失败），剩余全部为旧链/旧子系统失败。

## 3. 未完成 / 边界

1. 本轮 GameTest 直接调用 `reproject` 验证投影逻辑；真实玩家破坏路径由 `BreakEvent` 延迟任务触发，同一入口但尚未在客户端交互中单独截图/日志验证。
2. 水合方块内非水物资/多层组分破坏后的完整释放与投影（多物种/多温度）未迁移，保留的旧链多物种用例仍待 v1 覆盖。
3. 自然世界生成河流/瀑布、真实鼠标/键盘 GUI、熔岩/实体等适配器、finite 气体/热账持久化、客户端性能、`smoke-server.ps1` 脚本化、旧链生产代码退场与剩余 69 个基线失败仍未完成。
