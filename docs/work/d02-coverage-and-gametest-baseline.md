# D02 覆盖核查 + GameTest 基线（2026-12-21）

状态：只读核查与测试运行，未改生产代码。基线为干净 worktree `HEAD 07453d1`（含 O03 证据文档，不含主目录 `D:\AGSLGame\workspace\mc\elesora` 中未提交的液体修复）。

## D02：已覆盖，不重复实现

`docs/ORDINARY-MODEL-DETAILS.md` D02 要求的场景在 `H1WbDroppedLifecycleGameTests.java` 中均有 GameTest，且断言与 O03 的 1.21.1 事实一致：

| 场景 | 测试与证据位置 |
|---|---|
| 创建 / 往返 / 空栈丢弃 | `H1WbDroppedLifecycleGameTests.java:253` `creationRoundTripAndEmptyDiscard` |
| 合堆：相同组件合并、不同组件拒收、超容量拒收 | `:303` `mergeMergeableAndRejectDifferentOrOverflow`，断言见 `:337-358`；对应 `ItemEntity.java:238-240`（`isSameItemSameComponents` + 容量） |
| 拆分 / 整数件数与组件分裂缺口 | `:367` `splitConservesCountAndExposesContinuousComponentGap`，连续拆分缺口记录于 `:407-427` |
| 拾取：成功、延迟、目标、满背包、部分 | `:435` `playerPickupSuccessDelayTargetFullAndPartial`；对应 `ItemEntity.java:339-355` |
| 漏斗：禁用、满、部分、整份 | `:531` `hopperDisabledFullPartialAndWhole` |
| 寿命：6000 tick 消失与 `unlimited` 失败路径 | `:653` `lifespanExpiryAndUnlimitedFailurePath`，断言 `:673-679`（`age == -32768`） |
| 区块卸载 / 重载保留实体字段 | `:689` `chunkUnloadReloadPreservesEntityFields` |
| 压力板信号不受只读观察影响（D06 前置） | `H1DropLifecycleGameTests.java:39` `vanillaSignalInvariantUnderReadOnlyObservation` |

结论：**D02 已由既有测试覆盖，本次不新增重复夹具**。未覆盖的只有“右键拾取 / 近距离自动拾取”原版事实——O03 已确认 `ItemEntity` 只有 `playerTouch` 接触拾取，没有右键或自动拾取路径；这项属于待玩家决定，不由普通模型发明。

## GameTestServer 运行基线（本次实际输出）

命令：`.\gradlew.bat runGameTestServer --console=plain`（cwd = 本 worktree）
退出码：**1**（`Process ... finished with non-zero exit value 30`）
结果行：`========= 329 GAME TESTS COMPLETE IN 29.38 s ==========` / `30 required tests failed :(`
底部：`BUILD FAILED in 57s`。

掉落物相关运行日志（均符合预期，且失败清单中无掉落物测试）：
- `H1DROPPERF_RELOAD signalBefore=1 signalAfter=1 inventoryBefore=97 inventoryAfter=97 entities=3`
- `H1DROPPERF_PICKUP signalBefore=6 signalAfter=4 expectedBefore=6 expectedAfter=4 pickedIntoInventory=2 remainingEntities=4`
- `H1DROPPERF_SIGNAL label=light/heavy/heavy_cap/one_stack_64`：每行 `expected=` 与 `vanilla=`、`displayOff=`、`displayOn=` 一致（如 `heavy entities=16 expected=2 vanilla=2 displayOff=2 displayOn=2`）
- `H1DROPPERF_SCALE ... signalsSame=true`（12 组）

30 个失败项（原文清单）：

```
crossconfluenceconservesvolumespeciesandheat
blocktoblockfulltargetmatrix
overheatgasbudgetfullrejectsthenretrycreditsonce
reverseformreactionmergeablenodeacceptsatfullbudget
overheatgasbudgetmergeablenodeacceptsatfullbudget
overheatgasbudgetonenewslotacceptsexactlyonce
fieldtofieldemptytargetmatrix
asymmetricslopewithfullcellconservespercell
identityunitsandtwosemantics
solidificationusesfixedreactionmoles
meltingusesfixedreactionmoles
dissolutionusesvolumetimesreactionmoles
conversionidentityandunits
fieldtofieldfulltargetmatrix
gasbudgetfullrejectsoverheatwithoutconsumingsource
actualgasitementityrejectsatfullbudgetthenretries
actualplayerinventoryliquidrejectthenretry
actualitementityliquidrejectthenretry
protectedstacksrejectoverheatandstillexchangeheat
multistackandfulltargetliquidoverheat
openingbelowaftersettlementfallssametick
blocktoblockemptytargetmatrix
fieldtoblockfulltargetmatrix
sametickarrivalisnotforwardedagain
jointreservoirsettlementfromeachsidematchespercell
fieldtoblockeighthtargetmatrix
rejectedcomponentdoesnotaffectdistantcomponent
blocktoblockeighthtargetmatrix
fieldtoblockemptytargetmatrix
fieldtofieldeighthtargetmatrix
```

失败全部集中在液体预算、拒收重试、跨格/跨区块矩阵、Form 相变与身份单位；与 `git status` 中主目录正在进行的 `materialize/liquid` 改动高度重合。本切片**不改生产代码、不把失败归因为已修复**，也不把这 30 项登记为新缺陷（它们属于其它 scope 的进行中工作）。合并后必须在含新改动的基线上重跑，才能判断真实状态。

## 覆盖

- scope `d02-coverage`：上述两个 GameTest 源文件 + `docs/work/o03-vanilla-evidence.md`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
- 未运行 smoke / 客户端（A06/D8 记录其破坏范围；本切片不需要）。
