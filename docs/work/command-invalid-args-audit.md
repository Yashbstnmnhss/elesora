# H06 审计：命令权限与无效参数的现状

状态：已完成（只读）。基线 `2e6d958`。未改命令语义或权限（权限门属产品决策，见 H05）。

## 权限现状

`/elesora` 整棵树**没有任何 `.requires(...)` 权限谓词**（`Elesora.java:731` 根 literal；全仓唯一 `requires` 在 `CommandMenu.java:33` 用于别名继承）。Brigadier 默认谓词恒真，因此所有子命令对普通玩家可用，包括写世界的 `binding reset`、`container set/clear`、`liquid` 放置与 `debug scene ... confirm`。这不是测试缺口而是设计决策缺口，已记入 `docs/work/commands-audit.md`；本审计不为测试方便而加门或造权限。

## 无效参数现状（可测分支）

| 命令 | 分支 | 现有处理 | 测试 |
|---|---|---|---|
| `/elesora binding <id>` | 未知 id | `Elesora.java:802-818` 按 id 查询，缺失时输出无绑定提示 | 无定向单测 |
| `/elesora gas burst <color>` | 非法颜色 | 解析颜色失败时走默认/拒绝（`Elesora.java:897-928`） | 无定向单测 |
| `/elesora item name get/set/clear <key>` | 空/未知 key | `NameOverrides` 返回 null（`NameOverridesTest`） | 已有 `NameOverridesTest`（`:26-44`） |
| `/elesora crops at <pos>` | 无关联生长关系 | `PlantsCommand.report` 返回 `no growth/compost relation` | 无定向单测 |
| `/elesora science ... <seed>` | 非长整数 seed | Brigadier 参数解析失败（框架行为） | 无定向单测 |

命令注册本身由 `MvpCommandEntriesTest`（`:30`）覆盖；行为分支多为纯查询，返回值来自已被测的下层（`NameOverridesTest`、`PlantRelationsTest`、`FoodSystemTest`）。

## 未覆盖与决策

1. 未运行真实命令/GameTest 验证权限提示文本；本审计是源码静态证据。
2. 加权限门会改变现有玩家/自动化依赖，需用户/强模型决策后实施，普通模型不自行加门。
3. 无效参数分支的缺失单测不影响守恒/身份/持久化，优先级低；若后续补测，应调用命令的纯 `report/list` 方法而非构造玩家命令源。
