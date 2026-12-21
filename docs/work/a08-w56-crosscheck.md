# A08 · 复核 BUGS W56（液相反应计量与变体保留）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD 843e236` 干净 worktree（不含主目录未提交液体改动）。

## W56 原文（`docs/BUGS.md:308`）

液相合成耗尽限制反应物时跳过反应，同种反应物可能只扣一份，按式子回读气体会丢变体。现在按带符号系数求进度并核对元素与变体，汽化直接传组成。证据：`LiquidReaction.java:167`、`GasSubstance.canonical`、`ContentCellTest`。

## 本次证据

- 带符号系数与元素/变体核对：`LiquidReaction.java:272-293` 遍历 `channel.coefficients()`（正产物/负反应物），反应物用 `moles / -coefficient` 取最小 `limit`，产物按可用空间 `capacity` 限制，以 `ElementVariantKey.of(atom)` 按 `(elementIndex, variantId)` 累加 `count * coefficient`，任何非 0 即返回 0（`:286-292`）；同种反应物通过 `coefficients.merge(second.getKey(), -1, Integer::sum)` 合并（`:207-210`），不会只扣一份。
- 汽化/释放直接传组成：`release`（`:395-421`）以 `CompositionData key` 为键逐物种 `taken`/`removeFraction`/`LiquidPhaseChange.debited`/`deposit`，不经 `formula` 文本回读；`GasSubstance.canonical` 保留变体（`GasSubstance.java:53,103`）。
- 窄单测（`w56-test.log`、`w56-cell-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidReactionTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 10s
LiquidReactionTest.xml: tests=1 failures=0 errors=0

.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.ContentCellTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 1s
ContentCellTest.xml: tests=15 failures=0 errors=0
```

（`LiquidReactionProgressGameTests` 为 GameTest，本轮未运行。）

## 结论

W56 修复结论仍成立且可复验（带符号系数、逐元素变体平衡、物种级释放路径均在；单测 16/16 通过），**未发现新缺陷**。原行号 `LiquidReaction.java:167` 已漂移到相关守卫 `:272-293`/`:395-421`（属代码增长）。

## 覆盖

scope `a08-w56`：W56 行、`LiquidReaction.java`、`GasSubstance.java`、`LiquidReactionTest.java`、`ContentCellTest.java`、`LiquidReactionProgressGameTests.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
