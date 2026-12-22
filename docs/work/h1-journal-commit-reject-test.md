# H1 普通模型任务：LiquidJournal.commit 非法输入拒绝测试（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD 7a61918` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md` 跨格 WAL 相关普通模型任务：验证失败输入零写入、保留日志文件与恢复语义，不将纯日志单测标为世界级落盘/断电验证。现有测试覆盖 stale writer、无效 cell、损坏帧与预算上限，但未覆盖 `commit` 的空输入、键集不匹配、空终态、未来 revision 四类守卫（`LiquidJournal.java:356,363`）。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/LiquidJournalTest.java`：
`commitRejectsEmptyMismatchedEmptyAfterAndFutureRevisionInputs`

- `commit(Map.of(), Map.of())` → 0；
- `commit(before, after)` 键集少一格（`after` 仅 LEFT）→ 0；
- `after` 中 `RIGHT = ContentCell.EMPTY`（空终态）→ 0；
- `before` 中 `LEFT.revision = 5` 超过当前 `sequence = 0` → 0；
- 四类拒绝后断言日志文件**不存在**（零写入）；
- 随后合法 `commit(before, after)` 返回 1、文件创建，`recover(LEFT, L)` 得到 `State(1,1,MID)`。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidJournalTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 24s
TEST-com.agsl.elesora.materialize.liquid.LiquidJournalTest.xml: tests=23 failures=0 errors=0
```

## 边界

- 只验证 `LiquidJournal.commit/recover` 内存日志行为；不证明区块保存顺序、冻结或断电恢复（强模型负责）。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11 质量期望（16 条）、A7 反向边（1 条）仍在 `H1-HANDOFF.md` 待裁决。
