# 01 · Light（光照）

> 来源：`tools/.wiki/Light.txt`（curl 缓存）。
> 落地状态（2026-12-15）：`binding/generated/block_light.json` ✅；`binding/contribution/light/` 1 条 JSON 覆盖 ✅（其余由生成）；`binding/block_property/` ✅；`light_tolerance/opacity_tolerance` 与 `property consistency` 审计 ⏳。
> Binding 目标：把"发光/透光"变成对组成的**硬约束**与**反推模式**。

---

## 1. 观测（wiki 事实）

- 光照等级 0–15；方块光从光源按**曼哈顿距离**每格 −1。
- 天光在露天为 15；水平/向上传播 −1；穿过 light-filtering 方块按方块衰减。
- 不透明方块阻断天光；玻璃/铁栏杆等透明方块不衰减。
- 发光方块表给出每个方块的 emission level（0–15）。

---

## 2. Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| emission level | `energy` ↑ | SUBSTANCE/ANCHOR | seed + verify |
| 透光/遮挡 | `opacity` ↓ | FORM | verify |
| 天光衰减 | `opacity` + `porosity` | FORM | verify |

**约束（verify）**

```
predictedEnergy(组成) ≈ level / 15         容差 values/light_tolerance.json
predictedOpacity(组成) ≈ 1 − transparency   容差 values/opacity_tolerance.json
```

**反推（seed）**

```
LUMINOPHORE = energy 高 ∧ cohesion 中低
TRANSPARENT = opacity 低 ∧ porosity 低（致密但透光）或 porosity 高（多孔透光）
```

> 反推不是"发光=萤石"，而是"高能低凝聚模式"；不同元素组合只要落进区间都可发光（有效退化性）。

---

## 3. 数值映射

| 量 | 来源 | provider |
|---|---|---|
| `level` | 方块 emission 0–15 | 数字或 `uniform` |
| `falloff` | 每格衰减（通常 1） | 数字 |
| `light_tolerance` | 允许误差 | `values/light_tolerance.json`（如 0.12） |
| `opacity_tolerance` | 允许误差 | `values/opacity_tolerance.json`（如 0.15） |

所有随机/区间项用 `hash(itemId+salt+providerId)` 确定化。

---

## 4. 数据来源（生成 + JSON 覆盖）

- **基座（生成）**：`binding/generated/block_light.json`
  ```json
  { "source": "block/light", "type": "elesora:light" }
  ```
  内部遍历 `BlockState`，读 `getLightEmission()` 生成 contribution。
  原版光级数据**不手写**。
- **JSON（override / special）**：`binding/contribution/light/<id>.json` 仅用于覆盖某方块或特例（模组方块、特殊状态）。
  合并规则：同一方块已有 JSON light，则跳过生成项。
- `binding/block_property/<id>.json` 记录 `opacity`（同样可由方块属性生成或 JSON 覆盖）。

---

## 5. 不硬编码的实现

1. `Primitive`/`BindingSolver` 只读 `energy`/`opacity` 轴，不读物品名。
2. `binding/contribution/light` 由 loader 加载；`verify` 在审计里比较 `predicted` 与 `observed`。
3. 无配方发光方块：`FeatureAllocator` 用 `energy` 轴分配元素（seed）。
4. 透明方块：同一条 `opacity` 约束，不区分玻璃/冰/铁栏杆。

---

## 6. 验收

- `binding/contribution/light` 加载数 > 0，审计 `property consistency(light)` 有统计。
- 发光方块 `predictedEnergy` 与 `level/15` 在容差内，否则标 `defect`。
- 同一方块多次 `verify` 结果一致。
- `binding audit` 不回退（`long=0 noParts=0 ledgerError=0`）。
