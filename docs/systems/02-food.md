# 02 · 食物系统（brainstorm）

> 状态：设计草案。
> 一句话：**食物数值从 `DataComponents.FOOD` 生成；组成仍由配方 + 容器关系决定。**

---

## 1. 边界

| 做 | 不做 |
|---|---|
| nutrition / saturation / eat time / 食用后效果 → 生成 | 饥饿机制本身 |
| 容器食物（碗、瓶、桶）的 content 关系 | 饱和度回复公式 |
| 食物 → `edible` observable、毒 → `toxic` | 药水效果数值（见 03） |

---

## 2. 生成源

```json
// generated/item/food.json
{ "source": "item/components/food" }
```

生成器读 `DataComponents.FOOD`（`FoodProperties`）：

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

## 6. 开放问题

1. 饱和度是否单独作为 `values/food_saturation`，还是并入 `edible` 权重？
2. 食用后效果用 `Effect` 注册表（生成）还是 wiki 表？
3. 蛋糕/南瓜派等“方块食物”是否进 food 系统，还是只走 block properties？
4. 生食/熟食（smelting）是否作为 `VARIANT`？倾向不是：烹饪是 STATE（加热改变组成）。
