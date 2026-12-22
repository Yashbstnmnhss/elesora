# H1 普通模型任务：PlayerFluidExchange.plan 历史边界测试（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD f9934cc` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:33` D8 普通模型任务："继续扩展历史列表类型损坏、非正编号、空历史、编号上限及 chunk receipt 的真实交互测试。" 本切片覆盖其中可在隔离环境纯测的前四类；chunk receipt 真实交互仍归世界级测试，未声称覆盖。

## 既有覆盖与新增

`src/test/java/com/agsl/elesora/materialize/H1DropExchangePlanTest.java` 原有 6 个测试，已覆盖末条 id 缺失/字符串/整型、重放行 id 缺失/类型错误/重复槽位、前向/回退交错、失败保留预置计划。

新增 3 个测试（共 9 个）：

1. `emptyHistoryIsAValidBoundaryAndPlansBothDirections`
   - 空 `CompoundTag` 与仅含空 `entries` 列表的历史都作为合法边界；
   - 空历史↔首笔（id=1）分别前向规划到 generation 1、回退到 generation 0，并保留预置槽位；
   - 两侧都空时 `plan` 返回 false 且不读取任何槽位、不修改预置；
   - 从两种空历史 `append` 得到首条 `id=1`。
2. `nonPositiveIdsAreRejectedAndMaxLongBoundaryIsReadOnly`
   - 末条 id 为 `0`、`-1`、`Long.MIN_VALUE` 时作为 world 或 local 均拒绝，预置计划不变；
   - 中间行 id 为 `-7` 时拒绝；
   - 末条 id 为 `Long.MAX_VALUE` 且前一条为 `MAX_VALUE - 1` 时，前向/回退各一步仍可基于有效 journal 规划；
   - 对 MAX_VALUE 历史调用 `append` 抛 `ArithmeticException`，历史保持 2 行且末条 id 仍为 `Long.MAX_VALUE`（只读，不允许开启无法记录的新交换）。
3. `malformedHistoryListElementTypesAreRejectedWithoutStaging`
   - `entries` 为非空字符串 `ListTag`（错误元素类型）时作为 world/local 均拒绝，预置保持不变；
   - `slots` 为字符串或空列表时前向/回退均拒绝，预置保持不变。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.H1DropExchangePlanTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 15s
TEST-com.agsl.elesora.materialize.H1DropExchangePlanTest.xml: tests=9 failures=0 errors=0
```

## 边界

- 以上只验证 `PlayerFluidExchange.plan/append` 纯函数与 NBT 边界；不证明真实登录、区块发送（chunk receipt）、玩家存档落盘或跨维度顺序。
- 未运行完整 `gradlew test` / `runGameTestServer`（本轮只改纯单测）。
- 主目录未提交改动仍存在；合并基线快照失败与 GameTestServer NPE 证据见 `docs/work/merged-baseline-verify-2.md`，D11/A7 待裁决项仍在 `docs/H1-HANDOFF.md`。
