# 02 · 食物系统（brainstorm）

> 状态：设计草案。
> 一句话：**食物数值从 `DataComponents.FOOD` 生成；组成仍由配方 + 容器关系决定。**
> 实现状态（2026-12-16）：`FoodSystem` 组成派生已实现；`generated/item/food.json` 生成源（`item/food`）、`values/food_nutrition` / `values/food_saturation`、效果概率权重、CONTENT 返还容器、烹饪走 `RecipeGraph` 判 `STATE`、toxic/antidote 拮抗、方块食物排除已实现（`FoodObservable`、`GeneratedSources.foods/foodValues`、`Primitive`，JUnit `FoodSystemTest`）；`binding/food/overrides/` 数据驱动覆盖（`FoodOverrideSpec`/`FoodOverrides`/`FoodAudit`，营养/饱和度/效果覆盖、`N overrides` 审计与 generated∨override 覆盖检查）已实现；F4/F6 仍待定。容器食物另见 `binding/container_view/`（桶/药水已有）。

---

## 1. 边界

| 做 | 不做 |
|---|---|
| nutrition / saturation / eat time / 食用后效果 → 生成 | 饥饿机制本身 |
| 容器食物（碗、瓶、桶）的 content 关系 | 饱和度回复公式 |
| 食物 → `edible` observable、毒 → `toxic` | 药水效果数值（见 03） |

---

## 2. 生成源

食物不读 datapack，直接读运行时组件：`FoodSystem.nutrients(ItemStack)` 取 `DataComponents.FOOD`（`FoodProperties`）后换算元素预算，因此不存在食物专用的物品级 generated 数据文件。

- `nutrition`（0..20）
- `saturation`（modifier）
- `eat_seconds`
- `using_converts_to`（碗/瓶返还）
- `effects`（概率效果）

输出：`observable/edible`、`values/food_*`、`contribution`（如 `heat` 不适用，仅作为属性）。

JSON 只用于**覆盖**（模组食物/特例），例如：

```json
// food/overrides/<id>.json
{ "id": "minecraft:golden_apple", "nutrition": 4, "saturation": 1.2, "effects": ["absorption", "regeneration"] }
```

---

## 3. 容器食物

已有 `containers/` 与 `ContainerView`。食物系统只负责**引用**：

| 物品 | 表达 | 说明 |
|---|---|---|
| mushroom_stew / rabbit_stew / beetroot_soup | `CONTENT`（碗 + 内容） | 吃完返还碗 |
| honey_bottle | `COMPOSITE`（瓶 + 蜜） | 已有，honey 元素来自配方支撑 |
| milk_bucket | `CONTENT`（桶 + 奶） | 喝完返还桶 |
| cake | 放置型 | 方块食物，走 block properties |

守恒：返还容器（碗/瓶）必须在食物配方的输入支撑内。

---

## 4. 组成

- 普通食物 = 配方推导（支撑 = 输入并集），不额外加“营养元素”。
- 营养/饱和度是 **observable**，不是元素；避免把“食物”当元素。
- 毒（蜘蛛眼、河豚）走 `toxic` 标签；与 `antidote`（牛奶）形成拮抗，已有 tag 定义。

---

## 5. 审计

```
binding food: N edible, N contents, N overrides
binding audit: unsourced=0 mismatch=0
```

- 每个 `edible` 物品都有 generated 或 override；
- 每个 `CONTENT` 食物有 content 定义；
- 返还容器在配方支撑内；
- nutrition 落在 0..20，eat time > 0。

---

## 6. 已定（2026-12-14）

1. 饱和度单独走 `values/food_saturation`（F1）。
2. 食用效果从 `DataComponents.FOOD` 生成（F2）。
3. 方块食物只走 block properties（F7）。
4. 生食/熟食**不是 `VARIANT`**：烹饪改变组成，走 `RecipeGraph` smelting，得到独立物质（F3）。
5. 概率效果保留原版 `probability`（F8）；营养/饱和度是 observable（F9）；毒/解药用 tag 拮抗（F10）；炖菜/奶/蜜为 `CONTENT`（F5）。
6. 仍待定：F4（金苹果涂层 vs 状态）、F6（eat time/堆叠数 observable vs property）。
