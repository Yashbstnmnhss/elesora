# A08 · 复核 BUGS X17（组成求解缓存 key 含 revision）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD 82a9aa7` 干净 worktree（不含主目录未提交液体改动）。

## X17 原文要点（`docs/BUGS.md:168`）

标记"已修复 2026-12-15"：`AxisMapHolder`/`ContinuityHolder`/`NumberProviders` 各增 `REVISION`（`AtomicLong`，`set`/`clear` 递增，暴露 `revision()`）；`CompositionSolver.solve` 缓存 key 追加 `:ax{rev}:co{rev}:np{rev}`；`CompositionCacheTest.axisContinuityAndProvidersPartitionTheSolveCache` 验证 axis/continuity/provider 变更分别使缓存条目增加，未变更命中。

## 本次证据

- 三个 holder 仍有 `REVISION` 与 `revision()`：`AxisMapHolder.java:7,18,21-22`、`ContinuityHolder.java:7,18,21-22`、`NumberProviders.java:11,20,23-24,53`（`clear` 也递增）。
- `CompositionSolver.solve`（`CompositionSolver.java:58-82`）的 key：`table.seed():RULES_STAMP:familyKey:targets.hashCode:phase:envelope.min/max:bias.hashCode:ax{rev}:co{rev}:np{rev}`；`OVERRIDES`/`CACHE` 使用同一 key。
- 窄单测（`x17-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.binding.CompositionCacheTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 9s
TEST-...CompositionCacheTest.xml: tests=2 failures=0 errors=0
```

## 结论

X17 修复结论仍成立且可复验：三个 revision 在 key 中，缓存分区单测 2/2 通过。**未发现新缺陷**；未改任何文件（仅文档与覆盖记录）。

## 覆盖

scope `a08-x17`：X17 行、`CompositionSolver.java`、`AxisMapHolder.java`、`ContinuityHolder.java`、`NumberProviders.java`、`CompositionCacheTest.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
