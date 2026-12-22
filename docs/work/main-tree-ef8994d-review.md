# 主树提交 ef8994d 盘点与静态遗留修复（2026-12-22）

状态：只读核对 + 静态路径/文档同步；按 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 的当前约束未运行测试、GameTest 或游戏。主树基线 `HEAD ef8994d`（工作区干净），本切片未改生产逻辑。

## 主树新增已知内容

`ef8994d fix: bugs`（94 files, +6718 -879）把此前主目录未提交的液体系统与交接文档全部提交：

- 新交接文档：`docs/ORDINARY-MODEL-NEXT-HANDOFF.md`（N01–N10、NEXT 队列 L01–L14/B01–B08/V01–V05/S01–S10、P01–P61）、`docs/GAS-EMERGENCE-HANDOFF.md`（G-E01–G-E23、H-G1–H-G6、待授权实验规格）、`docs/ORDINARY-MODEL-DETAILS.md`、`docs/ORDINARY-MODEL-WORKBOOK.md`、`docs/UNIFIED-MATTER-PLAN.md`（U0–U8 与 5 项待玩家决策），以及 `docs/systems/01-biology.md`、`02-food.md`、`03-brewing.md`、`07-materialize.md`、`10-vanilla-integration.md`、`17-dropped-material-analysis.md` 的同步更新。
- 新交接明确要求：用户近期暂不运行测试或游戏，未获明确许可前只做静态审计/文档/允许的编译；不能把编译通过写成 mixin/玩法验证。
- 新液体实现：`InfiniteWaterSupply`、`NativeLiquidBridge`、`NativeLiquidReceipts`、`LiquidGravity`、`LiquidDisplacement`、`LiquidPlacement`、`LiquidCreationReceipts`、`LiquidRemovalReceipts`、`LiquidTransportCommit`、`LiquidDiffusion`、`LiquidEntitySupport`、`LiquidBoatSupport`、`ClientLiquidBoatSupport`、`ClientLiquidEntitySupport` 等；`ContentField`/`FluidCheckpoint`/`LiquidJournal`/`Reservoir`/`ReservoirHeat`/`LiquidFieldManager`/`LiquidFieldTicker`/`SubstanceFlowing`/`SubstanceLiquidBlockEntity`/`GasGrid`/`FieldState`/`EnclosureThermal`/仪表面板等也有大量修改。
- 完整 mixin 集合现已提交：通用 `materialize/liquid/mixin/{LiquidPlacementMixin,WaterloggedFluidMixin,BoatLiquidMixin,EntityLiquidMixin,LevelLiquidProjectionMixin,NativeLiquidPickupMixin}.java`，客户端 `presentation/client/mixin/{LiquidBlockRendererMixin,BoatLiquidClientMixin,EntityLiquidClientMixin,LevelLiquidClientProjectionMixin}.java`；`elesora.mixins.json`/`elesora.client.mixins.json` 条目与文件现已匹配，D14 的缺失类阻断已由该提交解决。

## 本次静态发现与修复

1. `RefactorBiologyWaterTest.WATERLOGGED_MIXIN` 仍指向 `presentation/client/mixin/WaterloggedFluidMixin.java`，该文件已在 `ef8994d` 删除；静态核对目标不存在，用户恢复测试许可后会因读取源文件失败。修复为 `materialize/liquid/mixin/WaterloggedFluidMixin.java`。
2. `docs/BUGS.md` D14 仍标“未修复”、`docs/H1-HANDOFF.md` 仍要求用户提交迁移；追加 `docs/BUGS.md` D15 与交接说明记录 `ef8994d` 已提交完整 mixin，D14 不再阻塞。
3. 旧分支 `fix-mixin-layout-2026-12-22`（`e85b39f`）是 D14 的替代最小修复，现已被 `ef8994d` 的完整实现取代，不再合并。

## 未执行/未验证

- 本次严格按新交接文档的“暂不运行测试或游戏”要求，未执行任何单测、GameTest、smoke 或客户端验证。
- 仅做静态文件/路径核对；`RefactorBiologyWaterTest` 的路径修复未通过运行测试确认，待用户允许测试后执行。
- 主树其余新液体/气体/仪表功能缺运行级证据；详见新增交接文档的边界与待执行清单。
