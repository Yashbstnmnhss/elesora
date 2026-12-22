# H1 普通模型任务：ReservoirHeat.State 归一化/守卫与 backfill 非法键测试（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD ca4f80e` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:76,229` 的储层热/组成边界：`ReservoirHeat.State` 对物种分数做总量归一化并丢弃零值项，`inject`/`extract` 对空输入和无请求量返回原状态，`backfill` 对旧档无代表位键做解析。现有 `ReservoirHeatTest` 覆盖正常提取/回充/组成保留，但未覆盖归一化、无效注入/提取守卫与畸形 backfill 键。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/ReservoirHeatTest.java` 新增 2 个测试（共 10 个）：

1. `stateNormalizesFractionsAndRejectsNoOpInjectionsAndExtractions`
   - `species` 输入 2.0/6.0/0.0 归一化为 0.25/0.75，零值项被剔除，总和为 1，`dominant()` 返回第二项；
   - `inject(null / EMPTY / volume=0 / volume<0)` 均返回同一状态对象（`assertSame`）；
   - `extract(0.0/-1.0)` 返回原状态、零体积/零热量/`CompositionData.EMPTY`；
   - `extract(0.5)` 从 800 热/4.0 体积中取出 0.5 体积与 100 热，剩余 3.5 体积/700 热；
   - 体积为 0 或物种为空的状态拒绝提取并返回原状态。
2. `backfillRejectsNullEmptyTailAndNonNumericCoordinates`
   - `backfill(null)`、`"elesora:water|"`、`"elesora:water|body:a,b,c"`、`"elesora:water|not-a-long"` 均返回 null。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.ReservoirHeatTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 12s
TEST-com.agsl.elesora.materialize.liquid.ReservoirHeatTest.xml: tests=10 failures=0 errors=0
```

## 边界

- 仅验证纯状态/键解析行为，不证明真实储层方块/区块加载、prune、热账落盘或服务端重启。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
