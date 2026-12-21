# D12 修复：H1R7GasFormulaDisplayTest 源码断言更新（2026-12-21）

状态：仅改测试断言，未改生产代码。基线 `HEAD 1e45567`（不含主目录未提交液体改动）。

## 问题

`docs/BUGS.md:49` D12：`src/test/java/com/agsl/elesora/refactor/H1R7GasFormulaDisplayTest.java:111` 断言 `FormThermal` 源码含 `FieldManager.absorbGas(level, pos,`。`add: plasma`（374fe43）后 `FormThermal.depositGas` 改用身份路径 `FieldManager.state(level).absorbGasIdentityExact(pos.getX() + 0.5, ..., material.identity(), requested)`（`FormThermal.java:363-364`），旧文本不再存在，测试失败（全量单测基线 `1318/26failed` 中 1 条）。

## 修复

`H1R7GasFormulaDisplayTest.java:111-112`：

```java
assertTrue(formThermal.contains("absorbGasIdentityExact(pos.getX() + 0.5"),
        "FormThermal must debit deposited gas by identity instead of formula text");
```

其余断言经逐项文本核对仍与当前源码一致（`GasGrid`、`FieldState`、`LiquidVapour`、`FormReaction`、`SubstanceLiquidBlockEntity`、`Elesora`）。未删除测试、未放宽断言。

## 证据

命令：`.\gradlew.bat test --tests "com.agsl.elesora.refactor.H1R7GasFormulaDisplayTest" --console=plain`（输出 `C:\Users\yang\AppData\Local\Temp\opencode\d12-test.log`）

```
EXIT=0
BUILD SUCCESSFUL in 13s
TEST-com.agsl.elesora.refactor.H1R7GasFormulaDisplayTest.xml: tests=4 failures=0 errors=0
```

预计剩余单测失败 18 → 17（D11×14、A7×1 未动；D12 已清）。未重跑全量单测；未运行 GameTest / smoke。
