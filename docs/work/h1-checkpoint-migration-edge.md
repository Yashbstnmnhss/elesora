# H1 普通模型任务：FluidCheckpoint 迁移与损坏边界补充（2026-12-22）

状态：只补纯 NBT 测试，未改生产代码。基线 `HEAD 5cf4550` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:23,33`：旧档迁移须校验版本、液场/储层/气体列表类型与缺失字段；`PlayerFluidExchange` 的历史条目类型错误不得退化成空历史。现有 `FluidCheckpointTest` 已覆盖列表元素类型损坏、无 `exchanges` 兼容和分段缺失，但未覆盖错误版本号、整段/列表键缺失，以及 `exchanges` 内非法 owner 值在迁移/重载后的保留与有效性判定。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/FluidCheckpointTest.java` 新增 2 个测试（共 11 个）：

1. `checkpointRejectsWrongVersionAndMissingSections`
   - `version=2` 的旧档调用 `migrateVersionOne` 抛出 `IllegalStateException`；
   - `version=0/1/3` 的当前档调用 `FluidCheckpoint.load` 均抛出 `IllegalStateException`；
   - 旧档与当前档分别删除 `field` / `reservoirs` / `gas` 整段，以及删除 `field.cells` / `reservoirs.states` / `gas.nodes` 列表键，均被拒绝。
2. `malformedOwnerHistoryIsPreservedAndNeverTreatedAsEmpty`
   - 版本 1 的 `exchanges` 为合法复合标签，但 `player` 键值为字符串 `"corrupt"`；
   - `migrateVersionOne` 后 `historyValid("player")` 为 false，其他不存在的 owner 仍为 true；
   - 保存、`FluidCheckpoint.load` 重载后 `historyValid("player")` 仍为 false，且 `exchanges.player` 原始字符串未被清空或改写；
   - 未修改生产代码，不把损坏 owner 当作空历史。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.FluidCheckpointTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 13s
TEST-com.agsl.elesora.materialize.FluidCheckpointTest.xml: tests=11 failures=0 errors=0
```

## 边界

- 仅验证内存 NBT 迁移/加载/保存与 `historyValid` 守卫，不证明真实服务端重启、断电恢复、跨区块/跨维度落盘顺序或隔离世界迁移。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
