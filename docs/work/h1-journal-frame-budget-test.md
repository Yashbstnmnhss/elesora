# H1 普通模型任务：LiquidJournal 单帧成员预算边界测试（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD 040bafa` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md` 联合恢复成员关联修复一节："普通模型补三格多帧、乱序确认、重启与压缩交错以及索引预算测试，不得将纯测试结果标为世界级通过。" 现有 `LiquidJournalTest` 已覆盖三格多帧、乱序确认、压缩交错、`planRecovery` 的 0/1/2 帧预算与损坏帧，但未覆盖 `commit` 单帧成员上限（`LiquidJournal.java:356` `before.size() > 64` 拒绝）。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/LiquidJournalTest.java`：
`commitRejectsMoreThanSixtyFourMembersAndAcceptsSixtyFour`

- 65 个成员（`BlockPos(i, 64, 0)`，i=0..64，均带合法 before=满格/after=LOW）调用 `commit` 返回 0，且不创建日志文件（零写入）。
- 去掉第 65 个后 64 个成员 `commit` 返回 1，文件非空；`planRecovery` 以第一格为 root、全量旧状态作为 available 返回 `READY`，`updates` 恰为 64 格，末格（i=63）为 `State(1,1,LOW)`，`missing` 为空。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidJournalTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 11s
TEST-com.agsl.elesora.materialize.liquid.LiquidJournalTest.xml: tests=22 failures=0 errors=0
```

## 边界

- 仅验证 `LiquidJournal.commit/planRecovery` 的内存规划与文件写入边界；不证明真实区块保存、区块冻结或断电恢复（这些仍归强模型）。
- 未运行完整 `gradlew test` / `runGameTestServer`（本轮只改纯单测）。
- D11 质量期望（16 条）与 A7 反向边（1 条）仍在 `H1-HANDOFF.md` 待裁决，与本切片无关。
