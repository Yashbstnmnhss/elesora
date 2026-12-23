# 流体系统 v1 · S21 旧链重复基线 GameTest 退场（2026-12-23）

状态：**已清理第一批失效旧链 GameTest：从 S20 基线 80 个失败中移除 8 个已被 finite v1 GameTest 覆盖的旧链重复用例，GameTest 基线失败降为 72（总测试 342→334），新增/既有 finite v1 批次全部通过。** 剩余 72 个失败仍属旧链/旧子系统（储量热账、旧场扩散/相变润湿面积/反应锚点、旧桶槽位、旧 UI 等），需后续逐批迁移或删除旧链；不是本轮宣称整体通过。

基线 `HEAD 6a0d404`。

## 1. 失败清单归属确认

S20 `fluid-v1-s20-gametest.log` 中 80 个失败全部来自 20+ 个旧链/旧子系统测试文件，按归属大致分为：

- 旧 `Reservoir*` / `ReservoirHeat` 储量热账与抽提（`oversizedbodyusesstablepartitionkey`、`reservoirstoragekeepseveryspeciesandvariant`、`reservoirgravityconservesheatandmoles` 等）；
- 旧 `ContentField`/`LiquidFieldManager` 扩散、下落与水合块（`ledgerspreadstoneighbour`、`fallingcellmovesdownwithoutfloatingneighbours`、`waterloggedcellholdsliquid` 等）；
- 旧相变/润湿面积/反应锚点（`phasechangeneedsheatandlowpressure`、`dryuppersurfacecontributesnowettedarea` 等）；
- 旧桶/容器槽位（`bucketinteractionfillsanddrainsledger`、`bucketrecoverycheckseveryslotbeforechangingeither` 等）；
- 旧 Debug/UI/工具/发现（`nodatagaugescurrentlyformatzeroinsteadofunknown`、`previewdoesnotmutateandconfirmdoes` 等）；
- 旧海绵边界（`breakingwetspongetransferscelltoliquidblock`）。

这些失败在默认 finite 世界下出现，原因是旧链 mixin/世界逻辑被 `FluidServerRuntime.deferOldChain` 短路，而测试仍断言旧链行为。

## 2. 本轮退场的 8 个旧链重复用例

仅删除已有明确 finite v1 等价覆盖的旧链用例，不删除任何 finite v1 测试：

| 旧链用例 | 文件 | finite v1 等价覆盖 |
|---|---|---|
| `waterloggedCellHoldsLiquid` | `LiquidGameTests.java` | `FluidV1IntegrationGameTests` / `FluidV1CauldronGameTests` / `FluidV1SpongeGameTests`（水合空腔容量/受水/投影） |
| `waterloggedStairsDoNotSpill` | `LiquidGameTests.java` | `FluidV1IntegrationGameTests.freeWaterFillsAdjacentWaterloggedStairsAndEqualizesByHead`（按水头守恒、不越容量） |
| `bucketInteractionFillsAndDrainsLedger` | `LiquidGameTests.java` | `FluidV1BucketGameTests`（桶倒/取守恒）、`FluidV1CauldronGameTests`（炼药锅桶/瓶）、S15-S17 客户端 POV 水桶实机 |
| `ledgerSpreadsToNeighbour` | `LiquidGameTests.java` | `LiquidFlowSystemTest` / `FluidV1IntegrationGameTests`（v1 横向流动/投影） |
| `spreadHandoffConservesLedger` | `LiquidGameTests.java` | `LiquidWorldTickerTest` / `FluidV1IntegrationGameTests`（v1 journal 守恒提交） |
| `fallingCellMovesDownWithoutFloatingNeighbours` | `LiquidPlaceBreakGameTests.java` | `LiquidFlowSystemTest.gravityMovesFullCellDownBeforeLateralSpread` / `unsupportedWaterFallsCardinallyWithoutDiagonalUmbrella`、S13 连续瀑布修复 |
| `finiteCellsJoinAndDrain` | `LiquidPlaceBreakGameTests.java` | `LiquidFlowSystemTest` / `FluidV1IntegrationGameTests`（下落/汇合/排水守恒） |
| `breakingWetSpongeTransfersCellToLiquidBlock` | `H1WbSpongeBoundaryGameTests.java` | `FluidV1SpongeGameTests.spongeAbsorbsFiniteCellsAndConservesOnBreak`（湿海绵破坏后 cell 释回世界守恒） |

同时清理 `H1WbSpongeBoundaryGameTests.java` 中因删除用例而不再使用的 3 个 import。

## 3. 验证结果

- `.\gradlew.bat compileTestJava --offline --console=plain` 通过。
- GameTest：`334 GAME TESTS COMPLETE IN 21.29 s`（由 342 减 8 个退场用例）；
  - `serial_fluidV1Farmland:0 (2)`、`serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1ServerRuntime:0 (2)`、`serial_fluidV1Sponge:0 (2)` 全部通过；
  - `72 required tests failed`（由 80 降至 72，剩余全部为旧链/旧子系统基线失败，未新增失败）。日志 `run/logs/fluid-v1-s21-gametest.log`。

## 4. 后续清理方向

1. 旧桶槽位/`ContentCarrier` 用例：待旧链桶交互删除后随旧链一并移除，或用 `FluidV1BucketGameTests`/炼药锅测试替代；
2. 旧相变/润湿/反应锚点用例：先迁移到 v1 `LiquidFlowSystem`/`LiquidLevelProjection`/旧链退场方案，再删除旧断言；
3. 旧 `Reservoir*` 热账用例：finite 气体/热账持久化迁移完成后再清理；
4. 旧 Debug/UI/工具/发现用例：与液体系统无关但受默认 finite 世界影响，需单独定位是否应使用显式 legacy fixture 或从默认基线移出。

## 5. 未完成

自然世界生成河流/瀑布实机巡检、真实鼠标/键盘 GUI 事件、熔岩/实体等剩余适配器、finite 气体/热账持久化、客户端性能、`smoke-server.ps1` 脚本化、旧链生产代码退场与剩余 72 个基线失败仍未完成。
