# A08 · 复核 BUGS X22（debugscene 数据驱动）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD a643948` 干净 worktree（不含主目录未提交液体改动）。

## X22 原文要点（`docs/BUGS.md:168`）

标记"已修复 2026-12-15"：`debugscene` 不再硬编码 `Blocks.STONE/AIR/OAK_STAIRS`；新增 `rules/debug_scene.json` + `DebugSceneRules`，由 `RulesReloadListener` 经 `ViewSpecs` 加载并设 Holder；`Elesora.debugScene` 按规则解析 `BuiltInRegistries.BLOCK`；容器偏移也由数据给出；保留 preview/`confirm` 门禁；`DebugSceneRulesTest` + `DebugSceneGateGameTests`。

## 本次证据

- `Elesora.debugScene`（当前 `Elesora.java:1601-1668`）：`confirm` 门禁在 `:1603-1608`；floor/wall/air/container 均来自 `DebugSceneRules.Holder.get()`（`:1610-1615`），经 `resolveBlock`（`:1670-1673`）用 `BuiltInRegistries.BLOCK` 解析；`waterlogged`/`interiorHeight`/`wallHeight`/`containers` 偏移均读规则（`:1631-1663`）。`debugScene` 方法体内无 `Blocks.*` 硬编码（`Elesora.java:274` 的 `Blocks.AIR` 在事件处理器中，不属 debugscene）。
- `rules/debug_scene.json` 存在，字段 `floor/wall/air/container/waterlogged/interior_height/wall_height/containers`，与 `DebugSceneRules.CODEC` 对应。
- 窄单测：

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.DebugSceneRulesTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 10s
TEST-...DebugSceneRulesTest.xml: tests=1 failures=0 errors=0
```

GameTest `DebugSceneGateGameTests.previewDoesNotMutateAndConfirmDoes` 未单独运行（需 `runGameTestServer`；包含在 2026-12-21 两次 329/329 全过基线 `262743a` 之前/左右的运行中，不在本轮）。

## 结论

X22 修复结论仍成立且可复验；仅原证据行号 `Elesora.java:1277-1330` 已漂移到 `:1601-1668`（属正常代码增长，按规则不改旧行，本记录留证）。未发现新缺陷。

## 覆盖

scope `a08-x22`：X22 行、`Elesora.java`、`DebugSceneRules`、`rules/debug_scene.json`、`DebugSceneRulesTest`、`DebugSceneGateGameTests`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
