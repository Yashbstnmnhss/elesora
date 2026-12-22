# H1 普通模型任务：LiquidJournal 损坏前缀 + 截断尾帧多格组合（2026-12-22）

状态：只补纯计算单测，未改生产代码。基线 `HEAD 53101e2` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:15`："普通模型应补充损坏前缀与截断的多格组合及对应 GameTest；强模型继续处理全局隔离。" 第 17 行亦要求扩展损坏位于第二帧、不同物种和不同格时的测试。现有 `LiquidJournalTest` 已分别覆盖完整文件第三帧损坏、完整文件第二帧损坏、仅截断第三帧，但未覆盖"第二帧完整但校验损坏 + 第三帧同时截断"的多格组合。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/LiquidJournalTest.java`：
`corruptPrefixWithTruncatedTailKeepsOriginalStatesAndBlocksAppend`

- 三格（WEST/CENTER/EAST，含不同物种混合与温度）写三帧，记录第一/第二帧末尾偏移与完整字节。
- 对第三帧截断保留长度 `extra` 取 `0, 1, 15, 16, thirdSize - 1`，同时翻转第二帧校验和字段字节（偏移 `firstEnd + 12`）。
- 每次重新打开：
  - `commit` 返回 0，文件字节与传入的 `combined` 完全一致（不覆盖日志、不追加）；
  - 三格无论传入 `s0`、`s1`、`s2` 旧状态，`recover` 均原样返回该输入对象（`assertSame`），不回放已读取的第一帧；
  - `planRecovery(WEST, s0, 10)` 返回 `UNAVAILABLE`，`updates` 与 `missing` 均为空。
- 断言未修改旧文件、未压缩、未清档；仅证明内存读取/规划行为。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidJournalTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 15s
TEST-com.agsl.elesora.materialize.liquid.LiquidJournalTest.xml: tests=24 failures=0 errors=0
```

## 边界

- 只验证 `LiquidJournal` 读取、`recover`、`planRecovery`、`commit` 的纯文件/内存行为；不证明真实区块保存顺序、冻结、断电持久性或全局事务（仍归强模型）。
- 对应 GameTest 未在本切片新增/运行；未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- 主目录未提交改动仍存在；合并基线失败与 GameTestServer NPE 证据见 `docs/work/merged-baseline-verify-2.md`，D11/A7 待裁决项仍在 `docs/H1-HANDOFF.md`。
