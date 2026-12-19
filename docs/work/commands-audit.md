# H05 命令盘点：COMMANDS.md 与实际注册

状态：已完成（只读盘点，未改任何命令或权限）。基线：worktree `gametest-baseline`，HEAD `7cf1a73`。
方法：读 `docs/COMMANDS.md` 与 `platform/command/`、`Elesora.java` 注册段；逐条比对路径、权限谓词与实现类。

## 结论

- 文档中的命令均已注册，没有“文档有、代码无”的条目。
- 有 5 类“代码有、文档未列或未展开”：`binding <id>`、裸 `gas <color> [count] [density]`、`item name get/set/clear`、别名 `debugscene`/`name`、`inspect biology at`/`inspect crops at|list`。
- 整个 `/elesora` 树没有任何权限谓词：`Elesora.java:731` 的根 literal 没有 `.requires(...)`；全仓唯一的 `requires` 是 `CommandMenu.java:33` 的别名继承。Brigadier 默认谓词为恒真，因此包括 `binding reset`（`Elesora.java:762`）、`container set/clear`、`liquid` 放置与 `debug scene ... confirm`（`Elesora.java:1138-1172`）在内的所有子命令对普通玩家可用。
- 没有死命令类：`mvp/*Command` 全部经 `MvpCommandEntries` 注册。

## 需要产品/设计取舍的候选（未实施）

| 候选 | 影响 | 证据 |
|---|---|---|
| 给 `/elesora` 根加一个权限门（如 op 级），别名经 `CommandMenu` 自动继承 | 一次改动覆盖全部子命令；会改变现有非 op 玩家/自动化依赖 | `Elesora.java:731`；`CommandMenu.java:33` |
| 仅给写世界/存档的子命令加门（`binding reset`、`container set/clear`、`liquid` 放置、`debug scene confirm`） | 保留只读查询给所有玩家；需逐条列出写入命令，维护成本更高 | `Elesora.java:762,841-896,1138-1172` |
| 为 `binding <id>` 与裸 `gas` 补文档或标记弃用 | 纯文档/兼容性；`COMMANDS.md` 已承诺旧路径继续工作，删除前必须先改文档 | `Elesora.java:802,929-942` |

## 未覆盖

- 未验证多人服务器上的实际权限配置、命令方块/函数调用与玩家依赖。
- 未运行命令相关 GameTest（仅静态注册比对）。
