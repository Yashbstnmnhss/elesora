# A07 隔离试运行证据：audit-coverage.ps1

状态：已完成（隔离实例试运行 + 证据记录）。基线 `95b76ef`。工具：`tools/audit-coverage.ps1`（A06 已确认无 `Remove-Item`/`Stop-Process`）。
隔离环境：harness worktree `a07-tool-trial`，路径 `C:\Users\yang\.local\share\opencode\worktree\681765\a07-tool-trial`，从 HEAD 创建（干净，无并行会话脏文件）。
工作目录设为该 worktree；脚本用绝对路径指向主工作区文件，但 `Get-Location` 解析相对路径，因此所有相对产物都落在 worktree 内。

## 试运行 1：正常退出

命令（workdir = worktree）：
```
& 'D:\AGSLGame\workspace\mc\elesora\tools\audit-coverage.ps1' -Scope a07-trial -Include 'src/main/resources/data/elesora/rules' -Manifest 'docs/AUDIT_COVERAGE.tsv'
```
- 退出码：**0**
- 输出摘要：`scope=a07-trial expected=34 reviewed=0 missing=34`，随后列出 34 个未覆盖的 `rules/*.json`。
- 含义：脚本正确枚举了 rules 目录的 34 个文件，空 manifest 下全部标为未覆盖，不报错、不改世界。

## 试运行 2：模拟异常（不完整声明）

命令（同上，追加 `-DeclareComplete`）：
```
& 'D:\AGSLGame\workspace\mc\elesora\tools\audit-coverage.ps1' -Scope a07-trial -Include 'src/main/resources/data/elesora/rules' -Manifest 'docs/AUDIT_COVERAGE.tsv' -DeclareComplete
```
- 退出码：**1**
- 输出摘要：`cannot declare complete: 34 file(s) uncovered`（PowerShell `Write-Error`）。
- 含义：在覆盖不全时脚本拒绝“complete”声明，失败语义正确，不会把未覆盖项误报为完成。

## 隔离产物

- worktree 内新建 `docs/AUDIT_COVERAGE.tsv`（23 B，仅 header `# scope\tfile\tevidence`），是脚本在 Manifest 缺失时的自动创建。
- 主工作区同路径文件 **不存在**（`Test-Path` = false），证明未触碰共享文档。
- worktree 未运行任何服务端，`run/` 未创建；共享 `run/logs/latest.log` 未被读取或删除。

## 未执行项与原因

| 项 | 状态 | 原因 |
|---|---|---|
| 真实崩溃模拟 | 未执行 | 该脚本无外部进程/网络依赖；要模拟真实崩溃必须修改脚本，超出只读试运行范围。按 A07 不写为通过 |
| `smoke-server.ps1` | 未执行 | A06 显示它会删 `run/logs/latest.log` 且按 `forgeserverdev`/Root 全局杀 java；试运行时检测到 1 个存活的 Gradle daemon java 进程，不满足“确认无其他会话”的前提 |
| `h1-r6-world-restore.ps1` | 未执行 | 需带 `.h1-isolated-project` 标记且无 `.git` 的隔离副本，本轮未准备该环境 |

## 结论

A06 的结论得到实证：`audit-coverage.ps1` 属无破坏性工具，只要输出目录/工作目录隔离（本例用 worktree），即可安全试运行，正常/异常两档退出语义均可复现。工作树试运行结束后删除，不留临时目录。
