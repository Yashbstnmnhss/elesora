# A08 · 复核 BUGS X27（Porosity 缓存分区）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD e01f2aa` 干净 worktree（不含主目录未提交液体改动）。

## X27 原文要点（`docs/BUGS.md:294`）

已修复 2026-12-16：`Porosity` 缓存 key 只有 `Block`，而结果依赖可变的组合/元素表/结构规则/孔隙规则。为 `CompositionStore`、`ElementTableHolder`、`StructureSpec.Holder`、`PorosityRules.Holder` 各加单调 `REVISION`；key 改为 `block + 四个 revision`；无 L3→L4 反向依赖。

## 本次证据

- `Porosity.of` 缓存 key（`binding/query/Porosity.java:39-44`）：`blockId + ":view=" + view.version() + ":elements=" + ElementTableHolder.revision() + ":structure=" + StructureSpec.Holder.revision() + ":rules=" + PorosityRules.Holder.revision()`；`view` 由 `activeView()` 在 `CompositionStore.revision()` 变化时重新 `BindingView.capture(revision)`（`:58-71`），即 `view.version()` 代表组合快照代数。
- 四个 revision 持有者存在且在 `put`/`clear`/`set` 递增：
  - `CompositionStore.java:15,23,27-28,37`
  - `ElementTableHolder.java:7,18,21-22`
  - `StructureSpec.java:26,33,36-37`
  - `PorosityRules.java:34,45,48-49`
- 无 L3→L4 反向依赖：`Porosity.java` 仅调用 `BindingView.capture`/`CompositionStore`（同层/向下），与 X27 描述一致。
- 验证点：`src/test/java/com/agsl/elesora/binding/query/PorosityCacheGameTests.java`（GameTest，本轮未跑）；窄单测（`x27-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.binding.query.CompositionStoreRevisionTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 9s
TEST-...CompositionStoreRevisionTest.xml: tests=1 failures=0 errors=0
```

## 结论

X27 修复结论仍成立且可复验：Porosity key 分区覆盖组合快照 + 元素表/结构规则/孔隙规则 revision，四个 revision 均单调递增。**未发现新缺陷**。

## 覆盖

scope `a08-x27`：X27 行、`Porosity.java`、`CompositionStore.java`、`ElementTableHolder.java`、`StructureSpec.java`、`PorosityRules.java`、`CompositionStoreRevisionTest.java`、`PorosityCacheGameTests.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
