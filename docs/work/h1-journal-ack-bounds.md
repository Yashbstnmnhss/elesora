# H1 普通模型任务：LiquidJournal 确认边界测试（2026-12-22）

状态：只补纯单测，未改生产代码。基线 `HEAD 5c068e1` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:11,91`：已加载格确认（`acknowledgeLoaded`）只在确认版本不超前于启动前持久化序列且 generation 匹配时移除待恢复历史；乱序/无效确认不能提前释放同帧未确认对端。现有 `LiquidJournalTest` 覆盖正常确认后 `MISSING`/压缩行为，但未直接覆盖未来 revision、错误 generation、revision<=0 的忽略分支。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/LiquidJournalTest.java`：
`invalidAcknowledgementsDoNotReleaseHistoryOrUnconfirmedPeers`

- 两格（LEFT/RIGHT）写一帧 `id=1` 后重启；
- 对 LEFT 依次传入：
  - 未来 revision `State(1,2,MID)`；
  - 错误 generation `State(2,1,MID)`；
  - 非正 revision `State(1,0,MID)`；
  每次之后 `recover(LEFT, L)` 仍返回 `State(1,1,MID)`（历史未被提前移除）；
- 传入正确 `State(1,1,MID)` 后 `recover(LEFT, L)` 原样返回 L；
- 只确认 LEFT 时 `planRecovery(LEFT, {LEFT:done}, 10)` 仍为 `MISSING`，缺失 `[RIGHT]` 且 `updates` 为空；
- 再确认 RIGHT 后 `planRecovery` 才变为 `READY`，`updates={LEFT:done}`。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidJournalTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 13s
TEST-com.agsl.elesora.materialize.liquid.LiquidJournalTest.xml: tests=26 failures=0 errors=0
```

## 边界

- 仅验证内存索引/确认与文件重开后的规划语义，不证明真实区块加载顺序、冻结、断电恢复或全局事务。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
