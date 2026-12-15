# 05 · Oxidation / Weather / Biome / Altitude / Daylight

> 来源：`tools/.wiki/Oxidation.txt`、`Weather.txt`、`Biome.txt`、`Altitude.txt`、`Daylight_cycle.txt`。

---

## 1. Oxidation（铜的风化/氧化/涂蜡）

### 观测

- 铜有 4 个氧化阶段：none → exposed → weathered → oxidized。
- 风化由随机刻/环境推进；**没有配方**。
- 涂蜡（蜜脾）阻止继续风化；涂蜡是显式输入。

### Binding 映射

| 变化 | 类型 | 组成 |
|---|---|---|
| none → exposed/weathered/oxidized | **化学（开系统）** | 基体 + 大气元素（O/CO₂/H₂O） |
| 涂蜡 | 涂层（闭系统） | 基体 + 蜜脾（蜡） |

**官能团**

```
OXIDIZABLE = affinity(氧) 高 ∧ valence 中   → 可风化
HYDROPHILIC= affinity(水) 高                → 易吸湿/风化加速
```

### 守恒（开系统）

```
support(state) ⊆ support(base) ∪ support(atmosphere)
mass(state)   ≤ mass(base) + 大气摄入
```

这解释"氧化变重"：质量来自空气。

### JSON

- `variants/chemical_copper.json`（已有，STATE）。
- `atmospheres/<id>.json`：O₂/CO₂/H₂O/温度/湿度。
- `binding/reaction/<id>.json`：铜族氧化已按形态分文件（block/cut/chiseled/grate/bulb/door/trapdoor/stairs/slab，共 27 个文件；如 `copper_exposed.json`），涂蜡由 `binding/domain/waxed_*.json` 表达，形如：
  ```json
  { "id": "elesora:oxidize_exposed_copper",
    "base": "minecraft:copper_block",
    "product": "minecraft:exposed_copper",
    "add": { "oxidizer": 1 },
    "atmosphere": "minecraft:overworld",
    "kind": "oxidation" }
  ```
- `binding/medium/<id>.json` 只声明角色，`binding/role/<id>.json` 决定选元素的方式：
  ```json
  // medium-oxidizer.json
  { "id": "oxidizer", "role": "elesora:oxidizer" }
  // role-oxidizer.json
  { "id": "elesora:oxidizer", "property": "reactivity", "order": "max" }
  ```
  已实现 `oxidizer/solvent/inert/coating/hydration/entity_trace` 六组 medium+role。
- `add` 的 key 是 medium id；`ReactionDelta` 按 `medium → tag` 选元素，叠加到 base 组成。

---

## 2. Weather（天气）

### 观测

- 雨/雷暴影响天光、火、作物、生物生成。
- 群系/维度影响降水与温度。

### Binding 映射

| 观测 | 影响 | 方式 |
|---|---|---|
| 降水/湿度 | 化学风化速率、相态 | state 环境项 |
| 雷暴 | 能量/点燃 | state 环境项 |

不直接改组成，而是作为 `atmospheres/` 的输入。

---

## 3. Biome（群系）

### 观测

- 温度、湿度/降水、海拔；影响雪/冰/植被/风化。

### Binding 映射

- `atmospheres/<id>.json` 的温度/湿度基线；
- 与 `FieldManager` 的运行时温度/气体叠加。
- 影响 STATE 的增量与相态，不改 identity。

---

## 4. Altitude（海拔）

### 观测

- 海拔影响温度/气压（游戏内表现），影响雪线等。

### Binding 映射

- 作为 `atmospheres/` 的运行时修正项（温度/气压），不进入配方守恒。

---

## 5. Daylight cycle（昼夜）

### 观测

- 天光随时间变化；影响生物生成/植物。

### Binding 映射

- 天光是 **环境输入**，影响 STATE/相态与 Light 的观测，不直接改组成。

---

## 6. 数值映射

| 量 | 来源 | provider |
|---|---|---|
| `oxidation_delta` | 每阶段增量 | `values/oxidation_delta.json` |
| `oxidation_rate` | 湿度/温度函数 | `values/oxidation_rate.json` |
| `atmosphere_oxygen` | 群系/维度 | `atmospheres/<id>.json` |
| `temperature_bias` | 海拔修正 | `values/temperature_bias.json` |

确定性：速率用 `hash(itemId+salt+providerId)`，避免同物品随机漂移。

---

## 7. 不硬编码

- 代码不列"铜/exposed/weathered"；只按 `STATE` + `atmospheres` + 反应增量处理。
- 涂蜡是 COMPOSITE（有显式输入），不是 STATE。
- 风化无配方 → 由 `reactions/` 数据驱动；缺数据则 `UNSOURCED`，不编造。

---

## 8. 验收

- 铜族物理变体严格相等；化学态彼此不同，且不再与 stone 同式。
- 开系统守恒：`support(state) ⊆ support(base) ∪ atmosphere`，质量不超。
- 群系/海拔/天气改变时，STATE 的增量随之变化（环境驱动）。
- 实测（占位介质）：`copper_block D3Er4`、`exposed D2Er3Ry2`、`weathered E2U2Sw2`、`oxidized E2U2Er2`、`stone R2On3Ye2`。
- cut/chiseled/grate 同步分化：`exposed_cut_copper D2Er3Ry2`、`weathered_cut_copper DU2Er3`、`oxidized_cut_copper DU3Er3`。
- 门/活板门/灯泡也走同一 reaction 链；涂蜡反应（`coating`）覆盖 block/cut/chiseled/grate/bulb/door/trapdoor。
