# G28 审计：旧 C7「同器官同环境同式」投影的现存依赖

状态：已完成（证据范围：源码引用与现有测试的只读审计）。迁移决策仍未定，属强模型/设计决策。
基线：主分支工作区，`git log -10 --oneline` 与 `git status --short` 于执行时记录；本报告不修改任何生产路径。

## 结论

生产路径不再用「器官/环境」决定化学式或物质身份。旧投影只剩 `PlantForm.formulaKey` 这个只读视图及其单测；它不落盘、不被任何生产代码调用。
因此无需重抽旧世界组成：没有已保存数据含有该投影。

## 逐路径

| 路径 | 是否使用旧投影 | 物质身份来源 | 落盘 | 测试 |
|---|---|---|---|---|
| `binding/biology/Biomass.of` | 否：`OrganSpec.elementTag` 与 `EnvironmentSpec.role/count` 只作为元素先验计数 | 由元素表求解出的 `ElementCount` 经 `Conservation.reduceCounts` | 组成进入正常绑定快照 | `BiomassTest`、`PlantDataShapeTest` |
| `binding/compile/DropBiologySource` | 否：器官匹配后提供先验 | 同 `Biomass` | 同绑定快照 | `DropBiologyBindingTest` |
| `binding/GeneratedSources` | 否：器官匹配只选先验 | 同 `Biomass` | 同绑定快照 | 绑定编译测试 |
| `binding/growth/PlantRelations` | 否：生长/堆肥守恒用 `CompositionStore` 的真实元素计数 | 配方输入输出组成 | 不落盘（求值视图） | `PlantRelationsTest` |
| `binding/growth/PlantForm` | **是**：`formulaKey = kingdom:organ:environment:backbone` | 仅由 traits 拼字符串，非化学身份 | 无 | `PlantRelationsTest.sameOrganAndEnvironmentShareFormulaAndSpeciesIsAView` |
| `platform/command/mvp/PlantsCommand` | 否：只调用 `PlantRelations` | 真实组成 | 无 | 命令测试 |

## 证据

- `grep PlantForm|formulaKey` 全仓：生产引用只有 `PlantForm` 自身；其余为 `PlantRelationsTest`（第 257–281 行）。
- `PlantForm.Species`/`view` 只在上述单测使用；`formulaKey` 字符串不进入任何 codec、SavedData 或数据文件。
- `tools/audit-datapack.py`：lookup-table violations 为 none，即 binding 数据中没有以 `formula/elements/counts` 写死生物组成的条目。
- `docs/systems/06-plants-crops.md:50` 已把 `PlantForm` 描述为“器官/环境/王国的只读视图”，与代码一致；`DECISIONS.md` C7 已修订该近似。

## 未决（交强模型）

1. 是否删除 `PlantForm`（及 `PlantRelationsTest` 中对应断言、`BiologyRules.plant_organs/plant_environments` 字段），还是保留为历史视图。删除前需确认无外部模组或旧世界数据依赖该字符串键；本审计只证明本仓库内无引用。
2. 若未来育种 profile 需要器官/环境作为分类先验，应通过谓词/数据三件套表达，而不是恢复 `formulaKey` 作为身份。

## 未覆盖

- 未运行全量测试与 GameTest（本切片为只读审计）。
- 未检查外部模组是否调用 `PlantForm` 公共 API。
