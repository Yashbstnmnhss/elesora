# A04 / O02 · 数据层审计（工作记录 2026-12-21）

状态：本切片为只读审计 + 契约回归测试，未改生产代码。基线 worktree 从 `HEAD 2e15c98`（`docs: reserve D7-D10 for data-audit worktree`）创建；主目录 `D:\AGSLGame\workspace\mc\elesora` 的未提交液体改动保持原样，未纳入本审计。

## 任务与边界

对应 `docs/ORDINARY-MODEL-DETAILS.md` A04 / O02：按 `preds` / `rules` / `binding` 分类运行既有数据审计，区分**文件存在**、**成功解码**和**实际被引用**，不据测试名或文档标题推断功能完成。

范围 `a04-datapack-shape`：409 个文件（`preds` 1 + `rules` 34 + `binding` 374）。`docs/AUDIT_COVERAGE.tsv` 已逐文件登记；`tools/audit-coverage.ps1 -DeclareComplete` 输出 `expected=409 reviewed=409 missing=0` 与 `SATURATED`、exit 0。

## 执行的命令与实际结果

| 命令（cwd = 本 worktree） | 结果 |
|---|---|
| `python D:\AGSLGame\workspace\mc\elesora\tools\audit-datapack.py` | `files: 374`；`periodic law no-variation: none`；`lookup-table violations: none`；`unknown keys`: 仅 3 个 `contribution\heat\impact*fireball.json` 的 `entities`；`conversion 1615 / projection 8 / reaction 64 / variant 37` 均 `duplicates=0` |
| `python <temp>\a04_checks.py`（遍历 437 个 `data/elesora/**/*.json`） | 条件类型 10 种：`elesora:item_id`×112、`elesora:target_tag`×18、`elesora:material_property`×16、`minecraft:any_of`×19、`minecraft:survives_explosion`×3、`elesora:all_of`×3、`minecraft:all_of`×1、`elesora:block_item`×1、`elesora:lacks_tag`×1、`minecraft:reference`×1；引用 1 个 `elesora:water_not_flammable`，解析到 `preds/water_not_flammable.json`，缺失 0 |
| `python <temp>\a04_whitelist.py` | `dirs 39 whitelist 25`；无白名单的 14 个类型目录：`absorbent, alloy, count, environment, equipment, field, firework, food, geo_environment, motif, organ, potion, storage, value` |
| `.\gradlew.bat test --tests "com.agsl.elesora.content.DataContractTest" --console=plain` | `BUILD SUCCESSFUL in 23s`；JUnit XML `tests=3 failures=0 errors=0 skipped=0` |
| `& 'D:\...\tools\audit-coverage.ps1' -Scope a04-datapack-shape -Include @(...) -DeclareComplete` | `expected=409 reviewed=409 missing=0`，`SATURATED`，exit 0 |

## 已确认发现

**D7（P2，工具漂移，未修复）** — `tools/audit-datapack.py` 的 `contribution` 白名单缺 `entities`，把 3 个合法文件报成 unknown keys；39 个 `binding` 类型目录只有 25 个有白名单，其余 14 个完全不检查键名。交叉核对证明 `entities` 是契约字段：`ContributionSpec.decode` 读取（`ContributionSpec.java:15,45-53`），`BindingRules.java:108-115` 校验 id，`BindingSolver.java:785,804` 用它匹配实体来源。影响是审计假阳性与静默漏检，不影响运行期账本。`tools/` 被 `.gitignore:10` 忽略，修复留在主工作副本的本地工具，不在本分支提交。

## 数据本身：未确认缺陷

- `rules/` 与 `preds/` 的 35 个 JSON 中不存在 `formula` / `elements` / `counts`（无“答案”落盘）；`binding` 中同样为零（audit-datapack 的 lookup-table violations: none）。
- `preds/water_not_flammable.json` 由 `binding/anchor/water_not_flammable.json` 的 `minecraft:reference` + `name` 实际引用，文件存在且可解析；X26 所述修复在 HEAD 成立。
- 数据中出现的全部 `elesora:` 条件类型都在 `BindingPrimitives.PREDICATE_EXTENSIONS` / `PREDICATE_COMPOSITION` / `NON_LOOT_CONDITION_TYPES` 内；无未注册词汇。
- `conversion` / `reaction` / `variant` / `projection` 无重复定义；`periodic_law.json` 四轴均有变化量。
- `rules/fluid.json` 第二反应锚点的 `reservoir_only` 由 `FluidRules.ReactionAnchor.CODEC` 的 optionalFieldOf 解码（`FluidRules.java:248`），不是被忽略的死字段。

## 交付物

- `src/test/java/com/agsl/elesora/content/DataContractTest.java`：3 个回归测试——静态规则/谓词不存最终组成、所有谓词引用可解析、`entities` 是热贡献的已解码契约字段。测试用明确的构造样本与当前数据，不写死生产规则。
- `docs/AUDIT_COVERAGE.tsv`：scope `a04-datapack-shape` 的 409 行覆盖记录。
- `docs/BUGS.md` D7：唯一确认发现。

## 覆盖与未覆盖

覆盖：409/409 枚举文件；对最后一批（3 个 `contribution/heat/impact*fireball.json`、`preds/water_not_flammable.json`、`rules/fluid.json` 与全部 `rules/` 的顶层键）系统性通读，零新增确认条目；coverage 脚本 exit 0。

未覆盖：主目录未提交的液体改动（新 `fluid.json` 内容、`milk_bucket.json` 的 `fluid_carrier`、3 个 `physical_raw_*.json`）不在 HEAD，本审计未评价；合并后应重跑。未运行完整 `gradlew test` / `runGameTestServer` / smoke（本切片无生产代码改动，且主目录存在他人进行中的工作）；这里只给出窄测试证据，不声称全量绿。

## 待办

1. 主工作副本修正 `tools/audit-datapack.py`：`contribution` 白名单补 `entities`，并为 14 个无白名单类型补键集合；修完 `unknown keys` 应为 `none`。
2. 合并本分支后，在有液体新数据的基线上重跑 A04。
3. D7 修复后按 BUGS 规则把条目移入“已验证正确（不要重做）”并保留编号。
