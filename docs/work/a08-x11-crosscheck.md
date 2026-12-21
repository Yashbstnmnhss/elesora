# A08 · 复核 BUGS X11「一对象一文件」2026-12-21

状态：只读扫描，未改数据/代码。基线 `HEAD 7268233` 干净 worktree（不含主目录未提交液体改动；主目录当前多 3 个 `binding/variant/physical_raw_*.json`，已在 a04-working-tree-recheck 中核对）。

## X11 原文（`docs/BUGS.md:143`）

标记"已修复 2026-12-15"：拆分 5 个数组 JSON 为单对象文件；`RulesReloadListener.decodeAll` 删除数组分支；全目录 307 个 binding JSON 均非数组（`count/`、`value/` 为标量 provider，其余为对象）、237 个对象 id 无重复；`BindingDataShapeTest` 扫描断言。

## 本次扫描（脚本 `scan_x11.py`，遍历 `binding/**/*.json`）

```
files: 374
arrays: 0
scalars: 18
  count/ 5 个 + value/ 13 个（与 X11 说明一致：标量 provider）
parse errors: 0
ids total: 292 distinct: 292
duplicate ids: 0
id-stem mismatches: 146
```

- **非数组**：374 个文件 0 个数组；`array` 数组分支已不存在。
- **标量 provider**：18 个，全在 `count/`、`value/`（分配/质量/产量等标量规则），符合 X11 的描述。
- **id 唯一**：292 个带 `id` 的对象全部唯一（307 升至 374 个文件、237 升至 292 个 id，属数据增长）。
- **无 id 对象的 64 个文件**：`variant/` 30、`generated/` 8、`ore/` 7、`volume/` 8、`axis/mdl.json` 1、`storage/netherite.json` 1、`item/` 2、`value/repair_bonus.json` 1 等；这些类型的 id 由路径或 `source`/`type`/`base` 字段表达（如 `VariantSpec` 用 `base`/`members`，无 `id` 字段），不是遗漏。
- **id 与文件名不同**（146 个）是设计预期：文件名是规则名，`id` 是显式目标（`alloy/netherite.json → minecraft:netherite_ingot`、`container_content/water.json → elesora:content/water`），不受 AGENTS §7 "路径即 id" 约束的例外是隐式 id 规则与显式目标规则并存（`DATAPACK.md` 既有约定，未改）。

## 结论

X11 修复结论仍成立且可复验：0 数组、0 解析错误、292 个 id 无重复、标量 provider 仅存在于 `count/`/`value/`。**X11 本身未发现新缺陷**。

扫描同时发现一处独立的规范漂移（登记为 **D13**）：`binding/item/minecraft/stone.json` 使用 `minecraft/` 命名空间子目录且无 `id` 字段，违反 `AGENTS.md` §10"不写 `minecraft/` 目标命名空间目录"；`RulesReloadListener.itemIdOf`（`:679-691`）仍按该路径推导 `minecraft:stone`，`DESIGN.md:1879-1880` 与 `RefactorRulePathTest:211` 仍以它为样例。未改动数据/生产，已记录。

## 覆盖

scope `a08-x11`：X11 行、扫描脚本输出、`BindingDataShapeTest`、`RulesReloadListener` 涉及段落，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
