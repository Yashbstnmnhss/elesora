# A08 · 复核 BUGS X15（谓词确定性 RNG / 失败解析不缓存）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD 83febbf` 干净 worktree（不含主目录未提交液体改动）。

## X15 原文要点（`docs/BUGS.md:166`）

已修复 2026-12-15：`Predicates.context` 使用按 target 确定性种子的独立 `RandomSource.create(seed)`，不读 `serverLevel.getRandom()`；`parse` 失败只打 WARN 不写入 `cache`；新增 `cachedPredicates()`/`cachedParsed(JsonElement)` 包内查询；新增 GameTest `PredicateGameTests.failedPredicateParseIsNotCached`、`randomChanceUsesDeterministicContextRng`。

## 本次证据

- `Predicates.parse`（`Predicates.java:150-167`）：命中缓存才返回；解析失败 `Elesora.LOGGER.warn("predicate rejected: {}", key)` 后直接 `return null`，不执行 `cache.put`（`Optional.empty` 不入缓存，后续可重试）。
- `Predicates.context`（`Predicates.java:178-190`）：`long seed = target.toString().hashCode() * 0x9E3779B97F4A7C15L;`，`LootContext.Builder(...).withOptionalRandomSource(RandomSource.create(seed))`，与 `serverLevel.getRandom()` 无关；每次同 target 得到同一确定性流。
- `cachedPredicates()`/`cachedParsed(JsonElement)` 存在（`:169-176`）。
- GameTest 验证点仍在：`PredicateGameTests.java:79 failedPredicateParseIsNotCached`、`:201 randomChanceUsesDeterministicContextRng`（本轮未运行 GameTest，需 `runGameTestServer`）。
- 窄单测（`x15-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.binding.H1WbPredicateCodecTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 9s
TEST-...H1WbPredicateCodecTest.xml: tests=10 failures=0 errors=0
```

## 结论

X15 修复结论仍成立且可复验：确定性上下文 RNG 与失败不缓存逻辑仍在源码中，相关单测 10/10 通过；两个 GameTest 名称在当前 `PredicateGameTests` 中存在。**未发现新缺陷**。

## 覆盖

scope `a08-x15`：X15 行、`Predicates.java`、`H1WbPredicateCodecTest.java`、`PredicateGameTests.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
