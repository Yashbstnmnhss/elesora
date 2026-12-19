# G01 审计：食物系统功能矩阵

状态：已完成（只读）。基线 `b30b345`。未修改生产代码或数据。

## 矩阵

| 能力 | 分类 | 证据 |
|---|---|---|
| 组成派生（FOOD 组件 → 元素预算） | 已实现、无测试 | `FoodSystem.nutrients/compose`；`FoodSystemTest` 15 个方法均不调用 |
| 营养 / 饱和度数值 | 已实现且有测试 | `GeneratedSources.foodValues`；`FoodSystemTest:65,84` |
| 效果与概率权重 | 已实现且有测试 | `GeneratedSources.foods`；`FoodSystemTest:93,175` |
| CONTENT 返还容器 | 已实现且有测试 | `FoodSystem.content`、`ContainerView`；`FoodSystemTest:110` |
| 烹饪 → `STATE` | 已实现且有测试（范围窄） | `FoodSystem.cooking`；`FoodSystemTest:128` |
| 毒性 / 解毒拮抗 | 已实现且有测试 | `FoodSystem.responses`、`rules/tags.json`；`FoodSystemTest:279` |
| 覆盖（decode/merge/apply） | 已实现且有测试 | `FoodOverrideSpec/FoodOverrides`；`FoodSystemTest:143-247` |
| 审计计数与覆盖 | 已实现且有测试 | `FoodAudit`；`FoodSystemTest:247` |
| 审计的容器在支撑内 / content 定义 / 食用时长 | 设计草案、未接线 | `FoodSystem.containerInSupport` 只被 `FoodSystemTest:120` 调用；`FoodAudit` 只计数 content |
| F4 金苹果涂层、F6 食用时长 | 设计草案（DECISIONS 已记待定） | `docs/systems/02-food.md:130,189`；`DECISIONS.md` F4/F6 |
| 方块食物排除 | 已实现且有测试 | `FoodObservable`、`GeneratedSources`；`FoodSystemTest:104` |
| 药水 / 牛奶桶视图 | 已实现且有测试 | `binding/container_view/{potion,milk_bucket}.json`；`H1WbPotionOwnershipTest`、`H1WbRemainderPartsTest` |
| 原版进食与返还 | 已实现且有 GameTest（仅 honey bottle） | `platform/VanillaConsumptionGameTests`（本轮新增，326/326） |
| `/food` 命令 | 已实现、无测试 | `platform/command/mvp/FoodCommand` |
| 篝火 / 自有容器程序式烹饪 | 设计草案、未实现 | `docs/systems/02-food.md:14-34`；现有仅容器环境描述 |

## 已核实的偏差

1. **组成来源与设计目标不一致（文档已记录）**：`02-food.md:162` 写“普通食物 = 配方推导（支撑 = 输入并集），不额外加营养元素”，但 `FoodSystem.nutrients` 直接由 `DataComponents.FOOD` 的 nutrition/saturation 换算元素预算（`FoodSystem.java:150-191`）。文档 `:126` 也记录了该历史实现。该路径无测试。
2. **烹饪分类比文档窄**：`FoodSystem.cooking` 只接受 type 含 `smelting` 的边（`FoodSystem.java:138`），`smoking`、`blasting`、`campfire_cooking` 都不会产生 `STATE`。文档未声明这个限制。
3. **容器食物视图已派生但无物品级测试**：`02-food.md:152` 说 honey_bottle 的 `CONTENT` 视图“已有”。实现是由 `GeneratedSources.foods:90` 读取 `food.usingConvertsTo()` 得到 shell，再由 `FoodSystem.content` 生成；`binding/container_view/` 中没有 `honey_bottle.json`，这不是缺失。现有测试只用合成的 `stew`/`bowl`（`FoodSystemTest:110`），没有对真实 honey_bottle 的断言。
4. **路径漂移**：`02-food.md:110` 写 `generated/item/food.json`，实际为 `binding/generated/item_food.json`。

## 未覆盖

- 未运行 `/food` 命令或篝火烹饪的世界级测试；上述“无测试”指静态检索现有测试类。
- 未判断偏差 1 应改实现还是改设计目标：这涉及“营养作为 observable 还是组成先验”的设计选择，交强模型/设计决策。
