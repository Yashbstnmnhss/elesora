# A06 / O01 · 验证工具破坏范围盘点（2026-12-21）

状态：只读审计，未运行任何 smoke / 恢复 / 视觉 / 生成脚本。脚本位于主工作副本 `D:\AGSLGame\workspace\mc\elesora\tools`（被 `.gitignore:10` 忽略，不在本 worktree）。覆盖清单 scope `a06-tool-safety`：8/8 文件，`audit-coverage.ps1 -DeclareComplete` 输出 `SATURATED`、exit 0。

## 逐项结论

| 工具 | 破坏范围 | 并行安全性 |
|---|---|---|
| `smoke-server.ps1` | `-Root` 默认硬编码主目录（`:3`）；无条件删除 `<Root>\run\logs\latest.log`（`:10`）；两次按 `CommandLine -match 'forgeserverdev' -or -match <Root>` 强杀 java（`:12-14`、`:50-52`）；启动 `runServer --no-daemon`（`:16`） | **不安全**：即使用 `-Root` 指向副本，`forgeserverdev` 匹配仍是全局的，会杀掉其他人启动的开发服务器；默认 Root 还会删主目录日志。登记为 D8 |
| `h1-r6-world-restore.ps1` | 强隔离门禁：Root 必须有 `.h1-isolated-project` 标记且不得有 `.git`（`:9-12`）；拒绝覆盖已有实验产物（`:21-23`、`:116`）；仅在 `build\h1-r6-world-restore` 内复制世界、替换 region 并写报告（`:118,122,160`） | 满足标记与无 `.git` 时安全；worktree 含 `.git` 文件会被门禁拒绝，属预期。正常运行只写自身 `build/` 子目录 |
| `audit-coverage.ps1` | 只在清单文件缺失时创建并追加行（`:33-36`、`:56`） | 安全；本审计已使用 |
| `generate_form_models.py` / `generate_form_textures.py` | 按传入 `output` 目录 `mkdir` + `write_text`，未删除文件（`:201-283` 等） | 传入隔离输出目录时安全；不要传主工作副本资源目录 |
| `visual-compare.ps1` / `visual-diff.ps1` / `pair-zoom.ps1` | grep `Remove-Item|Stop-Process|Start-Process|Copy-Item` 零命中 | 未见删除/杀进程；仍不运行（需要客户端与截图，且主目录有他人进行中的工作） |

## 可复用的隔离执行方式

1. 任何 smoke / GameTest / 客户端演示都先 `git status --short`，确认没有他人进行中的 Gradle 或服务器进程；有则只记录未执行。
2. `smoke-server.ps1` 只有在专用副本目录（自身 `gradlew.bat`、`run/`、无其他进程）且不存在其它 `forgeserverdev` java 进程时才可运行；否则不运行，不能声称 smoke 通过。
3. 恢复实验只用带 `.h1-isolated-project` 标记、无 `.git` 的隔离项目副本，保留 `build/h1-r6-world-restore*` 证据；真实存档不参与。
4. 资产生成传独立 `output` 目录，生成后人工比对再决定是否拷回资源目录。
5. 本轮实际只执行了只读审计与窄单测；未运行上述任何脚本，报告不声称 smoke / 恢复 / 视觉通过。

## 未覆盖

视觉脚本未逐行通读（仅 grep 破坏性操作）；客户端 auto-demo、真实断电与截图需人工与隔离世界，本轮未做。
