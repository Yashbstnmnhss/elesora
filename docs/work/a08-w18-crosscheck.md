# A08 · 复核 BUGS W18「跨账本总审计不存在」（2026-12-21）

状态：只读复核。未改生产代码，未把 W18 改成"已修复"。基线为合并后干净 worktree `HEAD 4bd5a81`（不含主目录未提交的液体改动）。

## W18 原文

`docs/BUGS.md:252`：`| W18 | 跨账本总审计（liquid+gas+瓶/reservoir+环境）不存在 | liquid 包 audit 0 命中；ContentLedger 无校验 |`

## 当前代码事实

| 事实 | 位置 |
|---|---|
| 已有只读聚合 `ContentLedger.Audit(fieldMoles, blockMoles, gasMoles, environmentMoles, environmentVolume, fieldCells, blockCells)`，含 `liquidMoles()` / `totalMoles()` / `balanced(expected, tolerance)` | `materialize/liquid/ContentLedger.java:41-54` |
| `ContentLedger.audit(level)` 汇总 `ContentField.snapshot()` + `LiquidCellIndex.loadedCells()` + `gasGrid().totalMoles()` + environment | `ContentLedger.java:57-74` |
| 热侧有跨账本 `HeatLedger.Report(cells, gas, reservoirs, solids, items, latent, environment, total)` | `materialize/liquid/HeatLedger.java:29` |
| 瓶/样品载体持有 `CONTENT_CELL`（含摩尔），不在 `Audit` 字段内 | `materialize/liquid/LiquidCarrier.java:34,45,54,68,70` |
| `audit` 命令仅输出 binding 审计；启动日志也只报 binding masses/audit | `Elesora.java:544-570,887-898,1243` |
| 全仓 `ContentLedger.audit(` 调用只在 `src/test/java`（`LiquidConservationFixGameTests`、`LiquidPlaceBreakGameTests`、`H1WbDualSourceGameTests`、`LiquidBehaviorConservationGameTests` 等 20 处），生产运行期无调用点 | `git grep` 结果 |

## 结论

W18 **部分过时，不能整条判为已修复**：

1. "liquid 包 audit 0 命中" 与 "`ContentLedger` 无校验" 已被 `ContentLedger.java:41-74` 推翻——物种侧已覆盖 field、block、gas、environment，并提供 `balanced`。
2. 原始范围中的**瓶/载体**（`LiquidCarrier` 的 `CONTENT_CELL`）与 **reservoir** 仍未进入物种审计；`HeatLedger.Report` 只在热侧覆盖这些 owner。
3. 聚合只被测试调用，运行期/命令没有统一入口，也没有"每身份前后账目 + 未解释差额"的报告。

因此现状应记为：**物种跨账本聚合已存在但覆盖不全且无运行期入口；统一总审计仍未完成**。本轮用 D10（已占号块内追加）记录该复核结论，不改动 W18 原行、不重编号。

## 覆盖

scope `a08-w18`：上述 5 个文件由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
