# A08 · 复核 BUGS X14（generated 版本校验）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线为合并后干净 worktree `HEAD 906b1ae`（不含主目录未提交液体改动）。

## X14 原文要点（`docs/BUGS.md:152`）

标记"已修复 2026-12-15"：`GeneratedSpec` 增加 version 字段与 `VERSION = 1`，decode 强制整数；`mismatchWarning()`；`RulesReloadListener` 对不匹配打 WARN；`binding/generated/*.json` 当时 4 个文件全为 version 1；`GeneratedSpecTest` 通过。

## 本次证据

数据扫描（`binding/generated/*.json`，逐文件读 `version`）：
```
block_acoustic.json 1    block_electrical.json 1    block_light.json 1
block_properties.json 1  item_armor.json 1          item_food.json 1
item_tier.json 1
```
即 7 个文件全部为 1（X14 记录时为 4 个，属数据增长，非缺陷）。

源码锚点：`GeneratedSpec.java:9` `record GeneratedSpec(int version, ...)`、`:10` `VERSION = 1`、`:17-26` decode 要求 version/source/type 且 version 为整数、`:30-35` `mismatchWarning()`；`RulesReloadListener.java:785-795` 解码每个 spec 并对 `mismatchWarning()` 打 WARN（原条目写的 `:666` 已漂移）。

窄单测：
```
.\gradlew.bat test --tests "com.agsl.elesora.binding.GeneratedSpecTest" --console=plain
BUILD SUCCESSFUL in 9s
TEST-com.agsl.elesora.binding.GeneratedSpecTest.xml: tests=3 failures=0 errors=0
```

## 结论

X14 的**修复结论仍成立且可复验**：版本字段、强制解码、mismatch WARN、随包数据全部为当前版本、3/3 单测通过。仅两处 drift：数据文件数 4 → 7，警告调用点 `RulesReloadListener.java:666` → `:785-795`。按 append-only 追加 X36 记录，不改 X14 原行。

## 覆盖

scope `a08-x14`：X14 行、7 个 generated JSON、`GeneratedSpec.java`、`RulesReloadListener.java`、`GeneratedSpecTest.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
