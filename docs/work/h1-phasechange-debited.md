# H1 普通模型任务：LiquidPhaseChange.debited 实际扣量核对测试（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD c23a08d` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:202,253`：格内反应、边界汽化、液场蒸发和方块实体蒸发必须经 `LiquidPhaseChange.debited` 核对实际扣量；调用者须以实收量入账并拒绝不匹配或无效数量。现有测试通过 `split` / transfer 等间接覆盖正常路径，但 `debited` 的拒绝分支没有直接测试。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/LiquidPhaseChangeTest.java`：
`debitedAcceptsExactRemovalAndRejectsMismatchOrInvalidAmounts`

- 正常路径：`SOLUTE=2.0`、`VOLATILE=3.0`，按 `VOLATILE=1.5` 扣除体积 0.2 后 `debited(cell, remaining, {VOLATILE:1.5})` 返回 true。
- 拒绝 `remaining == source`（未实际扣减）。
- 拒绝 `remaining` 体积为 0 但仍含 moles 的非法空终态。
- 拒绝 vapor 数量为 `0`、负数、`NaN`、`+Infinity`（逐项 false）。
- 拒绝 vapor 数量与源/剩余差值不一致（请求 1.5、实际扣 1.5 但传 1.49）。
- 拒绝 vapor 引用了源中不存在的物种（差值为 0 而请求 1.0）。
- 未修改生产代码，未声称真实世界或存储提交。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidPhaseChangeTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 13s
TEST-com.agsl.elesora.materialize.liquid.LiquidPhaseChangeTest.xml: tests=8 failures=0 errors=0
```

## 边界

- 仅验证 `LiquidPhaseChange.debited` 纯静态核对函数；不证明真实 `GasGrid` 存入、热账、区块冻结或断电恢复。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
