# H1 普通模型任务：HeatLedger / ContentLedger 符号往返与 Audit 边界测试（2026-12-22）

状态：只补纯 NBT/计算单测，未改生产代码。基线 `HEAD 18ca9f2` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:76,254`：旧档迁移须保留潜热与环境量（环境账可为负，代表释放/去向），`ContentLedger.Audit` 须按字段计算总摩尔并给出平衡判定。现有 `FluidCheckpointTest` 间接覆盖正环境量与部分 `RefactorAuditBalanceTest` 场景，但 `HeatLedger`/`ContentLedger` 的直接 `load`/`save` 负值往返与 `Audit` 边界无独立单测。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/LedgerPersistenceTest.java` 新增 2 个测试：

1. `heatLedgerRoundTripsSignedLatentAndEnvironment`
   - `HeatLedger.load` 读取 `latent=-12.5`、`environment=-33.5` 后 `save` 原样写出两值；
   - 空 `CompoundTag` 载入再保存得到 `0.0/0.0`。
2. `contentLedgerRoundTripsSignedEnvironmentAndAuditTotals`
   - `ContentLedger.load` 读取 `environment_moles=-2.5`、`environment_volume=-0.75` 后 `save` 原样写出；
   - 空标签得到 `0.0/0.0`；
   - `Audit(field=1, block=2, gas=3, env=-4)`：`liquidMoles=3.0`、`totalMoles=2.0`，`balanced(2.0,0.0)` 为 true，`balanced(2.1,0.05)` 为 false，负容差 `balanced(2.0,-1.0)` 为 false。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LedgerPersistenceTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 12s
TEST-com.agsl.elesora.materialize.liquid.LedgerPersistenceTest.xml: tests=2 failures=0 errors=0
```

## 边界

- 仅验证内存 NBT 往返与 `Audit` 纯计算，不证明真实液场/储层/气体/环境账的并发提交、重复计数核对或服务端落盘。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
