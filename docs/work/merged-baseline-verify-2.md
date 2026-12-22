# 合并基线快照验证 2（主目录未提交改动，2026-12-22）

状态：只读复制验证，未修改主目录任何文件、未替用户提交。基线：`HEAD 7a61918` + 主目录未提交改动（复制时 `git status --short`：`M60 D2 ??27`；`--ignore-cr-at-eol` 差分 51 files, +3350 -876）。初版快照在 `efa3120`/`b72fdb1` 之前，因 `LiquidImmersion` 引用编译失败（见 `docs/work/merged-baseline-snapshot-verification.md`）；本次快照在其之后，已能编译并运行。

## 命令与结果

在隔离 worktree `merged-verify-2` 中复制主目录 `src`（并删除主目录已删的 `LiquidImmersion.java`、`WaterloggedFluidMixin.java`），运行：

### 1. 全量单测

```
.\gradlew.bat test --console=plain
TEST_EXIT=1
suites=279 tests=1322 failures=28 skipped=3
```

对比干净 HEAD `02d01a5` 基线（`1318 tests / 17 failed / 1 skipped`）：测试数 +4，失败 +11，跳过 +2。

已归类的 17 条为既有待裁决项（D11 质量期望 16 条 + A7 反向边 1 条），新增 11 条失败如下：

```
DropBiologyBindingTest.inorganicDropUsesTraceWithoutFabricatingAnOrgan
H1WbMaterialIdentityTest.shippedMaterialDataRelationsDecode
FieldRulesTest.containersAreNotHeatContributions
GasExperimentTest.throttlingThroughOrificeFlowsAndCools
ElesoraLiquidHandlersTest.bothPlaceHandlersAgreeOnWaterloggableTargets
ElesoraLiquidHandlersTest.breakReleaseClearsTheFocusAndSyncsOnce
LiquidBatchTest.fourWayFlowDoesNotEmptyOrOverfillTheCenter
RefactorPortionMathTest.splitMatchesGoldenPortionAndResidual
ReservoirHeatTest.rechargeExchangesOnlyBoundMediumEvenWhenItIsNotDominant
RefactorBiologyWaterTest.spongeLedgerIsWiredThroughPlaceAndRightClick
RefactorVisualTextTest.sampleEmptyAndLayerChangeLeaveNoStaleCells
```

### 2. GameTestServer

```
.\gradlew.bat runGameTestServer --console=plain
GAMETEST_EXIT=1
[15:40:30] [Server thread/ERROR] [minecraft/MinecraftServer]: Encountered an unexpected exception
[15:40:30] [Server thread/ERROR] [minecraft/GameTestServer]: Game test server crashed
```

崩溃堆栈（`merged2-gametest.log`）：

```
java.lang.NullPointerException: Cannot invoke "net.minecraft.server.network.ServerGamePacketListenerImpl.send(net.minecraft.network.protocol.Packet)" because "player.connection" is null
  at ne.ne.ne.co.Neoforge.network.PacketDistributor.sendToPlayer(PacketDistributor.java:51)
  at com.agsl.elesora.materialize.liquid.LiquidFieldManager.sendPlayerSnapshot(LiquidFieldManager.java:785)
  at com.agsl.elesora.materialize.liquid.LiquidFieldManager.flushSync(LiquidFieldManager.java:740)
  at com.agsl.elesora.materialize.liquid.LiquidFieldTicker.tick(LiquidFieldTicker.java:89)
  at com.agsl.elesora.Elesora.lambda$new$4(Elesora.java:188)
```

崩溃前已有 14 个 GameTest 失败（`LogTestReporter failed at` 去重）：

```
asymmetricslopewithfullcellconservespercell
breakingawetblockkeepsitsvolumeasalevel
breakingwaterloggedblockreleasesthewholecell
breakingwetcellkeepseveryspeciesandvariant
liquidreservoirconductionmovesheat
nodatagaugescurrentlyformatzeroinsteadofunknown
openingbelowaftersettlementfallssametick
openliquidsreactaftermixing
oversizedbodyusesstablepartitionkey
phasefilteredextractiononlytouchesphase
placedgaugesreadaimedserverfieldandformatvalues
reservoirselectionfollowssolubility
samechunktwosourcesinsufficientcapacity
spreadhandoffconservesledger
```

## 结论

主目录当前未提交改动（相对 `HEAD 7a61918`）合并基线**仍未通过**：

- 全量单测 28 failed（17 条既有 + 11 条新失败），3 skipped；
- GameTestServer 未跑完即因 `LiquidFieldManager.sendPlayerSnapshot` 对 `connection == null` 的玩家发群包（`PacketDistributor.sendToPlayer`）触发 NPE 崩溃；`sendPlayerSnapshot` 只应处理连接非空的真实玩家，或跳过无连接玩家。
- 该崩溃与 11 条新失败均来自主目录未提交/未跟踪的工作，普通模型未修改主目录源码，也未提交用户工作；需用户完成其改动后重跑。检验基线（干净 HEAD）：GameTest 329/329 两次（此前记录）、单测 1318/17failed。

## 覆盖

scope `merged-baseline-verify-2`：本记录 + 崩溃关键文件 + `H1-HANDOFF.md` 追加段，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
