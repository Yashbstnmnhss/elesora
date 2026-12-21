# A08 · 复核 BUGS W48（桶取液按物种扣除并记录部分量）2026-12-21

状态：只读复核，未改代码。基线 `HEAD acde64e` 干净 worktree（不含主目录未提交液体改动）。

## W48 原文（`docs/BUGS.md:271`）

旧 W27：从混合 cell 用桶取液时给的物种与账本扣除不一致。修复：`LiquidFieldManager.takeSpecies` 按质量体积份额只扣除匹配物种（上限 1 桶，volume<1 记部分量），桶用 `ElesoraComponents.CONTENT_CELL` 记录被扣内容，`pour` 优先按记录回注；GameTest `LiquidGameTests.bucketFillDebitsOnlyTheMatchingSpecies`、`bucketFillFromPartialCellRecordsPartialVolume`。

## 本次证据（源码）

- `LiquidFieldManager.takeSpecies`（`LiquidFieldManager.java:415-439`）：
  - 仅当当前 cell 持有该 `species` 且 `owned > 0` 时继续（`:419-423`）；
  - `available = current.volume() * LiquidLayers.volumeShare(table, current, species)`（`:425-426`），`taken = min(volume, available)`（上限 1 桶由调用方 `volume` 传入）；
  - `moles = owned * (taken / available)`，`current.removeFraction(Map.of(species, moles), taken)`（`:431-432`）只扣匹配物种；空 cell 清 waterlogged 并同步（`:434-438`）；
  - 返回 `ContentCell.of(species, moles, taken, current.temperature())`，`taken < FULL` 时保留部分体积（`:438`）。
- `LiquidBucketInteraction` 使用 `ElesoraComponents.CONTENT_CELL` 记录/读回内容：`pour` 读 `stored`（`:55,:95`）并按记录注入/回注，余量写回栈（`:121`）；`fill` 调用 `takeSpecies`（`:161`）后 `record(...)` 写入 `CONTENT_CELL`（`:151,:166,:172-175`）。
- 验证 GameTest 仍在：`LiquidGameTests.java:656 bucketFillDebitsOnlyTheMatchingSpecies`、`:719 bucketFillFromPartialCellRecordsPartialVolume`（本轮未运行 GameTest，需 `runGameTestServer`）。

## 结论

W48 修复结论仍成立且可复验（按物种质量份额扣除、部分量记录、回注优先按记录），**未发现新缺陷**。本条目无独立单测，仅有 GameTest；本轮未运行。

## 覆盖

scope `a08-w48`：W48 行、`LiquidFieldManager.java`、`LiquidBucketInteraction.java`、`LiquidGameTests.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
