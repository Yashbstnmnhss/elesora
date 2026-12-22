# H1 普通模型任务：FluidCheckpoint 版本 2 内部损坏边界测试（2026-12-22）

状态：只补纯 NBT 测试，未改生产代码。基线 `HEAD 4a7f4c5` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:23`：版本 1 与版本 2 的液场、储层、气体列表均须校验类型，内部条目的损坏不能静默变空或被误读。现有 `innerInventoryEntryCorruptionRejectsOrIsRecordedAsDefect` 只覆盖 `migrateVersionOne`，未覆盖 `FluidCheckpoint.load` 对当前版本（version=2）同类内部损坏及 `exchanges` 非复合标签的拒绝。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/FluidCheckpointTest.java`：
`currentCheckpointRejectsInnerEntryCorruptionAndMalformedExchanges`

- 版本 2 存档的 field 单元格 species counts `variant=-1` → `load` 抛 `IllegalArgumentException`；
- field species `structure_hash="not-a-long"` → `IllegalArgumentException`；
- reservoirs states 内 composition species counts `variant=-1` → `IllegalArgumentException`；
- gas nodes parts 内 species counts `variant=-1` → `IllegalArgumentException`；
- `exchanges` 为字符串 `"invalid"` → `IllegalStateException`。
- 未修改生产代码，不声称真实重启或落盘。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.FluidCheckpointTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 13s
TEST-com.agsl.elesora.materialize.FluidCheckpointTest.xml: tests=12 failures=0 errors=0
```

## 边界

- 仅验证内存 NBT `load` 校验；不证明真实服务端重启、断电恢复、跨维度/区块落盘顺序或隔离世界迁移。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
