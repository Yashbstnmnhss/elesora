# 06 · Crafting / Smelting / Brewing / Anvil

> 来源：`tools/.wiki/Smelting.txt`、`Anvil_mechanics.txt` 及配方系统。

---

## 1. Crafting（合成）

### 观测

- 配方把若干输入映射为输出；有 shapeless/shaped/smithing/stonecutting 等。
- 输出数量 `count` 可 >1；输入可带 tag。

### Binding 映射

| 配方形态 | 原语 | 组成 |
|---|---|---|
| 单类输入、收缩 | EXTRACT | 支撑 ⊆ 输入，计数不增 |
| 单类输入、同物质 | FORM | 完全相等（Preserve） |
| 多部件 | COMPOSITE | 构件并集 |
| 单位换算（9:1） | 单位环 | SCC 池化 |

**官能团**

```
ALLOY     = 多金属输入 → 混合 valence/cohesion
CATALYST  = 少量输入显著改变 reactivity
```

### 数值

- 质量：`MassLedger`；不守恒打 `nonSynthesis`。
- 组成预算：`atoms_max`/`composite_budget_*`（已接线）。

---

## 2. Smelting（熔炼/燃料）

### 观测

- 燃料有 burn time；熔炼有 cooking time。
- 高炉/烟熏炉加速。

### Binding 映射

| 观测 | 轴 | 方式 |
|---|---|---|
| burn time | `energy` ↑、`reactivity` ↑ | seed + verify |
| 熔炼产物 | EXTRACT（支撑 ⊆ 输入） | verify |

**官能团**

```
FUEL = energy 高 ∧ reactivity 高   → 可燃
```

### JSON

- `binding/contribution/heat/`（已有 6 条：fire/lava/magma/soul_fire/soul_torch/torch）：燃烧方块对热场贡献。
- 计划：`binding/value/burn_time.json` 按燃料 tag 映射（当前无此文件）；`binding/count/` 存整数。

---

## 3. Brewing（酿造）

### 观测

- 酿造台把原料 + 药水 → 新药水；效果/时长/等级。

### Binding 映射

| 观测 | 原语 | 组成 |
|---|---|---|
| 容器 + 内容物 | CONTENT | shell ∪ content |
| 效果强度 | `reactivity`/`energy` | verify |

### JSON

- `items/` 的容器规则 + `ContributionSpec` 内容；
- 药水身份由 `PotionView`（内容 id + 效果）派生，不按名字。

---

## 4. Anvil（铁砧）

### 观测

- 三态：anvil / chipped_anvil / damaged_anvil（**纯物理变化**）。
- 修复/合并/命名；下落伤害。

### Binding 映射

| 观测 | 原语 | 组成 |
|---|---|---|
| 三态 | VARIANT（物理） | = 基体 |
| 修复/合并 | COMPOSITE/EXTRACT | 构件并集/守恒 |

### JSON

- `variants/physical_anvil.json` + `tags/item/variant/physical/anvil.json`（已有）。
- 修复/合并走配方/质量账本。

---

## 5. 数值映射

| 量 | 来源 | provider |
|---|---|---|
| `burn_time` | 燃料表 | 计划 `binding/count/burn_time.json`（未落地） |
| `cook_time` | 配方 | 计划 `binding/count/cook_time.json`（未落地） |
| `heat_power`/`falloff` | 已有 heat contribution | `contribution/heat` |
| `anvil_mass` | 铁块/铁锭 | 账本 |

---

## 6. 不硬编码

- 配方关系全部来自 `RecipeGraph`；不列具体配方。
- 燃料/热用 contribution + provider；铁砧三态用 VARIANT，不写 id。
- 修复/合并由配方与质量账本驱动。

---

## 7. 验收

- 铁砧三态相等（数据已声明：`binding/variant/physical_anvil.json` + tag；运行时数值以审计为准）。
- 熔炼/合成质量不增；不守恒打 `nonSynthesis`（部分：`MassAudit` 只做比例审计，见 `BUGS.md` X-MP1）。
- 热贡献与 `binding/contribution/heat` 一致；测试数请重跑。
