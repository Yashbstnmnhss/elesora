# A08 · 复核 BUGS X19（全限定名）2026-12-21

状态：只读源码扫描，未改任何代码。基线为合并后干净 worktree `HEAD 2981e76`（不含主目录未提交液体改动）。

## X19 原文（`docs/BUGS.md:166`）

> 非 java 类型全限定名 247 行：`Elesora.java` 120、`LiquidGameTests.java` 60、`BindingDump.java` 7、`ReservoirHeat.java` 6、`LiquidPlaceBreakGameTests.java` 5、`SubstanceLiquidBlock.java` 4、`BindingSanity.java` 4、`RulesReloadListener.java` 4 等；`java.*` 全限定名 3 行：`Elesora.java:1417`、`LiquidPlaceBreakGameTests.java:356,364`。证据：2026-12-15 重扫 `src/main/java`（排除 import/package 行）。

## 本次扫描方法与输出

脚本 `C:\Users\yang\AppData\Local\Temp\opencode\scan_fqcn.py`：遍历 `*.java`，跳过 `import`/`package` 行，正则匹配 `(net|com|org|javax?)\.[A-Za-z0-9_.]*\.[A-Z]\w*`；按行计数，`java.*` 单独分类。

```
src/main/java:  files scanned: 563
non-java FQCN lines: 13
     6  src/main/java/com/agsl/elesora/Elesora.java
     3  src/main/java/com/agsl/elesora/container/FieldState.java
     1  src/main/java/com/agsl/elesora/binding/FieldSpec.java
     1  src/main/java/com/agsl/elesora/binding/GeneratedSources.java
     1  src/main/java/com/agsl/elesora/materialize/liquid/LiquidFieldManager.java
     1  src/main/java/com/agsl/elesora/presentation/client/LiquidVisualMatrixProbe.java
java.* FQCN lines: 0

src/test/java:  files scanned: 343
non-java FQCN lines: 178   java.* lines: 66
top: LiquidGameTests.java 76、MechanismReportTest.java 11、ReservoirHeatTest.java 7、
     SolubilityTest.java 6、RefactorPresentationIsolationTest.java 6、
     ContentCellTest.java 5、LiquidPlaceBreakGameTests.java 5、RefactorRuleSourceSwitch3Test.java 5
```

## 结论

- X19 的绝对数字（247 / 3）**已不适用于 `src/main/java`**：当前主源码仅 13 行非 java 全限定名、`java.*` 为 0；原条目提到的 `LiquidGameTests.java` 等 GameTest 文件已迁到 `src/test/java`（现 76 行）。
- 风格债务**总体未消失而是随测试迁移**：`src/test/java` 仍有 178 行非 java + 66 行 `java.*` 全限定名。
- `Elesora.java` 仍有 6 行（事件 lambda 参数类型 `:198,203,236,239,247,298`），`FieldState.java` 3 行（`:429,437,477`），属可直接加 import 的主源码残留。
- 不改 X19 原行（append-only），新增 X35 记录当前扫描范围与数字；不把条目改成"已修复"，因为测试侧债务仍在。

## 覆盖

scope `a08-x19`：BUGS X19 行 + 两个扫描脚本输出 + 主源码残留文件，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
