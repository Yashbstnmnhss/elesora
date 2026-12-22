# H1 普通模型任务：LiquidJournal 帧头结构边界测试（2026-12-22）

状态：只补纯单测，未改生产代码。基线 `HEAD b96dab5` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:14,91,104`：日志帧上限 4 MiB、文件上限 64 MiB，文件头损坏不得造成截断/覆盖或继续追加。现有 `LiquidJournalTest` 已覆盖单比特头损坏与有效 CRC 的字段损坏，但未直接构造 `size<=0`、`size>4 MiB`、`size!=~inverse` 的结构性帧头。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/liquid/LiquidJournalTest.java`：
`malformedFrameHeaderSizesAndInverseAreRejected`

- 构造仅 16 字节的日志帧头（magic `0x454C4A31`），分别使用：
  - `size=0`、`inverse=~0`；
  - `size=-1`、`inverse=~-1`；
  - `size=(4<<20)+1`（超过 4 MiB 上限）、`inverse=~size`；
  - `size=16`、`inverse=0`（`size != ~inverse`）。
- 每次重新打开均断言：`planRecovery(LEFT, {LEFT:L}, 10)` 返回 `UNAVAILABLE`，`updates` 与 `missing` 为空；`recover(LEFT, L)` 原样返回输入对象；`commit` 返回 0；文件字节与原始构造内容完全一致（不删除、不覆盖、不追加）。
- 不依赖主目录未提交的 `created`/`pendingCreation`/`retire` API。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidJournalTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 13s
TEST-com.agsl.elesora.materialize.liquid.LiquidJournalTest.xml: tests=25 failures=0 errors=0
```

## 边界

- 仅验证纯文件帧头解析与规划/恢复/追加拒绝，不证明真实区块保存、冻结或断电恢复；未测试 64 MiB 文件整体上限的实盘大文件。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
