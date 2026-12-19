# G29 审计：骨粉的原版消耗与未建模去向

状态：已完成（原版源码证据 + 项目只读盘点）。严格化学结算未定，交强模型。
基线：主工作区 `81f3e8f`。证据工具：`mc-ai-coding` MCP `get_minecraft_source`，MC 1.21.1，mojmap。

## 原版 1.21.1 事实（已核实）

- `BoneMealItem.growCrop`：仅当方块是 `BonemealableBlock` 且 `isValidBonemealTarget` 为真时进入。服务端分支内**无条件** `stack.shrink(1)`，即使 `isBonemealSuccess` 返回 false 也消耗；方法返回 true。目标无效时返回 false，**不消耗**。
- `CropBlock`：`isValidBonemealTarget = age < 7`；`isBonemealSuccess` 恒为 true；`performBonemeal → growCrops`；`growCrops = age + Mth.nextInt(random, 2, 5)`，封顶 7。即对小麦：成功使用 = 消耗 1 骨粉 + 阶段 +2..5（封顶）；阶段已满 = 失败且不消耗。
- `BoneMealItem.growWaterPlant`：水/海草/珊瑚路径成功时同样 `shrink(1)`。
- 骨粉物品被销毁，作物只改变 `AGE` blockstate，元素没有进入作物状态。

## 项目现状

- 数据：`binding/conversion/growth_bone_meal.json`（`grow_tall`，`catalyst: true, consumed: true`）；`binding/conversion/decompose_bone_meal.json`（`from: #elesora:compostable` → `bone_meal`，`medium: elesora:mineral`，`layers: 7`）。
- 代码：`PlantRelations.evaluateGrowth` 对 catalyst 只返回报告字段；`PlantsCommand` 只显示 `catalystConsumed`。没有任何入口拦截原版骨粉使用或为被消耗的骨粉记账。
- **`#elesora:compostable` 在整个仓库未定义**：`src/main/resources/data/elesora/tags` 无该文件，全仓唯一引用就是 `decompose_bone_meal.json`。运行时 `BuiltInRegistries.ITEM.getTag` 为空，`PlantsCommand.touches` 永不匹配，`/elesora crops <item>` 对任何物品都不会报告这条堆肥关系。
- `PlantRelations.compostMembers` 已有“生成 + JSON 覆盖 + tag 成员”的合并实现，但没有生产调用者，只有 `PlantRelationsTest` 直接调用。

## 化学来源与未建模去向

| 事件 | 来源 | 已建模结算 | 未建模去向 |
|---|---|---|---|
| 成功施骨粉于作物 | 1 个 `bone_meal` 的真实组成 | 无（原版消耗，Elesora 不拦截） | 物品销毁；元素既不入作物（`AGE` 不参与组成，DECISIONS C6），也不入环境/气体账本 → 账本外消失 |
| 失败（age=7 或不可施肥） | 不消耗 | 无 | 无 |
| 堆肥 | `#elesora:compostable`（空集） | 仅描述性 conversion | 无输入可命中 |

## 未决（交强模型）

1. 被消耗骨粉的元素应归入开放边界、土壤介质还是作物组成？必须先定结算协议，不能以“催化”名义跳过计量，也不得据此自创肥料配方。
2. `#elesora:compostable` 的生成位置：DECISIONS C5 要求优先从 `ComposterBlock.COMPOSTABLES` 生成、JSON 只覆盖；直接写一份完整 tag 文件会成为原版表的第二真相。

## 未覆盖

- 未运行游戏内骨粉操作与 GameTest；本报告只有原版源码与静态引用证据。
- 未检查外部 datapack 是否在运行期提供 `#elesora:compostable`。
