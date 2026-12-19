# A06 审计：smoke / 恢复 / 视觉工具的删文件与进程作用范围

状态：已完成（只读脚本审计，未执行任何脚本）。基线 `b39c200`。
方法：逐行读 `tools/*.ps1`，grep `Remove-Item|Stop-Process|Set-Content|Delete|Clear-Content`。

## 破坏性操作清单

| 脚本 | 操作 | 位置 | 作用范围 | 风险 |
|---|---|---|---|---|
| `smoke-server.ps1` | `Remove-Item $Root\run\logs\latest.log -Force` | `:10` | 仅 Root 下的 latest.log | 删除其他会话刚写入的服务端日志（证据丢失） |
| `smoke-server.ps1` | `Stop-Process` 匹配 `CommandLine -match 'forgeserverdev'` **或** `-match [regex]::Escape($Root)` | `:12-14,50-52` | 所有 forgeserverdev 进程 + 命令行含 Root 路径的所有 java 进程 | **两处全局杀进程**：`forgeserverdev` 是无路径限定的全局匹配；Root 匹配会命中任何在该工作区跑 gradle/gametest 的其他会话 |
| `smoke-server.ps1` | `Stop-Process -Id $proc.Id` | `:53` | 仅本脚本 `Start-Process` 启动的进程（`-PassThru`） | 无 |
| `h1-r6-world-restore.ps1` | `Set-Content $reportPath` | `:160` | build 下自己的报告文件 | 无（写入自有产物） |

视觉脚本（`visual-compare.ps1`、`visual-diff.ps1`、`pair-zoom.ps1`、`audit-coverage.ps1`）与工具 Java 文件均无删除/杀进程操作。

## 保护机制（恢复脚本）

- `h1-r6-world-restore.ps1:9-12`：要求 `<Root>/.h1-isolated-project` 标记文件存在且 `<Root>/.git` 不存在，否则抛错。这阻止在共享 git 项目上直接运行。
- `:21-23`、`:116`：已有实验目录/证据目录存在时拒绝覆盖，不删除世界。
- `Snapshot`（`:45-61`）只读（Get-FileHash/Get-ChildItem），不修改被测世界；世界复制用 `Copy-Item` 到 `build/h1-r6-world-restore` 下。

## 可安全隔离的执行方式

1. **smoke-server.ps1**：默认 Root 会匹配共享工作区内所有 java 进程，且 `forgeserverdev` 是无路径限定的全局匹配——改 Root 只能缩小后者，**不能消除前者**。因此只有在确认没有其他模型、客户端、真实世界或 gradle 会话在运行时才能执行；否则应记录“未执行”，不声称 smoke 通过。若必须执行，使用独立复制的项目目录（含独立 `run/`），并确认该时段无其他 forgeserverdev 进程。
2. **h1-r6-world-restore.ps1**：按脚本自身约束，只在带 `.h1-isolated-project` 标记且无 `.git` 的隔离副本中运行；证据目录已存在时脚本自行拒绝。它不删除原世界，适合隔离恢复实验。
3. **视觉脚本**：无删除/杀进程，只需保证输出目录不与其他会话冲突。

## 未覆盖

- 未运行任何脚本；本审计只证明脚本源码层面的作用范围，不证明运行时实际命中了哪些进程。
- 未审计 `tools/.wiki/wiki.ps1`（文档工具，非运行验证路径）。
