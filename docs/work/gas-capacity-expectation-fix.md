# 剩余 GameTest 失败定位：气体混温期望与热容 owner（2026-12-21）

状态：仅修改测试期望，未改生产代码。基线为干净 worktree `HEAD d774d7f`（不含主目录未提交的液体改动）。

## 结论

上一轮修复变体夹具后剩余 3 项。其中 2 项 gas 失败**不是预算未接受**，而是测试期望公式与单一 owner 冲突：

- `GasGrid.mergeInto`（`materialize/gas/engine/GasGrid.java:110-120`）按 `PlasmaEvolution.capacity(...)`（组分热容）加权混合温度；
- `docs/systems/07-materialize.md:223` 明确"气体混温现按组分热容加权"；
- 两个测试却用等热容的摩尔加权 `(T1·n1 + T2·n2)/(n1+n2)` 作为 `expectedTemperature`，因此数量、份额、预算、账本全对，只有温度断言失败。

修复：`H1DropGasRejectGameTests.java` 增加 `blendTemperature(...)`，用 `PlasmaEvolution.capacity(Map<GasSubstance,GasParcel>, table)` 按同一 owner 计算期望温度；两处 `expectedTemperature` 改为调用它。没有放宽 EPS、没有删断言、没有改生产实现。

## 修复前的精确反例（来自 `gametest-variant-fix2.log`）

| 测试 | 实际 | 旧期望（摩尔加权） | 其余断言 |
|---|---|---|---|
| `overheatGasBudgetMergeableNodeAcceptsAtFullBudget` | merged amount=1.5、parts `L=1.0`+`carrier=0.5`、T=**2959.452333433064** | T=**2110.866666666667** | count 2→1、grid.size=1、field 空、block air、heatConserved=true 全过 |
| `reverseFormReactionMergeableNodeAcceptsAtFullBudget` | merged amount=1.25、parts `U=1.0`+`carrier=0.25`、T=**448.6085714447915** | T=**422.0** | target 组成/进度/相变进度、catalyst 占用/完整度、grid.size=2、trigger 不变、账本闭合全过 |

第三项 `overheateditemtransitionsandconservesledger`（"overheated solid item survived phase transition"）**未被本次修改直接触及**；在修正 gas 期望后的两次完整复跑中都未复现，不能据此宣称它已被修复或已定位根因；保守解释是此前受同批 gas 失败留下的状态/顺序影响，需在合并后继续观察。

## 运行证据

命令：`.\gradlew.bat runGameTestServer --console=plain`（cwd = 本 worktree）
完整输出：`C:\Users\yang\AppData\Local\Temp\opencode\gametest-capacity-fix.log`、`gametest-capacity-fix2.log`

| 阶段 | 结果 |
|---|---|
| 上轮基线（`d774d7f`） | `329 GAME TESTS COMPLETE`，`3 required tests failed` |
| 本次修正后第 1 次 | `329 GAME TESTS COMPLETE IN 30.93 s` / **`All 329 required tests passed :)`** / `BUILD SUCCESSFUL in 1m 3s` |
| 本次修正后第 2 次 | `329 GAME TESTS COMPLETE IN 27.38 s` / **`All 329 required tests passed :)`** / `BUILD SUCCESSFUL in 44s` |

`git diff --stat` 仅一个测试文件改动。未运行 smoke / 客户端（D8 记录的破坏范围；本切片无渲染改动）。主目录的未提交液体改动未纳入这两次运行，合并后须重跑。

## 覆盖

- scope `gas-capacity-expectations`：修改的 `H1DropGasRejectGameTests.java` + `docs/systems/07-materialize.md:223` + `GasGrid.java:110-120`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
