# 03 · Explosions / Redstone

> 来源：`tools/.wiki/Explosion.txt`、`Redstone_mechanics.txt`。
> 落地状态（2026-12-15）：`binding/generated/block_properties.json`、`block_electrical.json` ✅；`binding/contribution/electrical/` 5 条 ✅；`blast/conductor/signal_tolerance` ⏳。

---

## 1. Explosions

### 观测

- 爆炸有 **power**；对每个方块，`intensity -= (blastResistance + 0.3) × 0.3`。
- 爆炸破坏半径由 power 与 **blast resistance** 共同决定。
- 实体击退与伤害用 exposure、knockback resistance 等计算。

### Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| blast resistance | `cohesion` ↑、`density` ↑ | COMPOSITE | verify |
| 爆炸 power（TNT 等） | `energy` ↑、`reactivity` ↑ | COMPOSITE | seed + verify |

**官能团**

```
LATTICE  = cohesion 高 ∧ density 高   → 高抗爆（石/金属/黑曜石）
ENERGETIC= energy 高 ∧ reactivity 高  → 爆炸物
```

### 数值

```
predictedCohesion(组成) ≈ g(blastResistance)   容差 values/blast_tolerance.json
```

### JSON

并入 `binding/block_property/<id>.json`：

```json
{ "id": "minecraft:obsidian", "hardness": 50.0, "blast": 1200.0 }
```

---

## 2. Redstone

### 观测

- 信号强度 0–15；导线/元件按规则衰减/增强。
- 方块可导电、可被激活、可输出信号。
- 元件：线、火把、中继器、比较器、活塞、观察者等。

### Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| 导电/可激活 | `valence` 中高、`affinity` 中 | COMPOSITE | verify |
| 信号强度/能量 | `energy`、`reactivity` | COMPOSITE | seed + verify |

**官能团**

```
CONDUCTOR = valence ∈ [中,高] ∧ affinity 中  → 导电/信号
ACTIVE    = energy 高 ∧ reactivity 中高       → 可激活/放大
```

### JSON

`binding/contribution/electrical/<id>.json`：

```json
{
  "id": "elesora:electrical_redstone_block",
  "type": "elesora:electrical",
  "blocks": ["minecraft:redstone_block"],
  "outputs": { "signal": 15, "conductive": 1.0 }
}
```

`outputs` 支持 number provider。

### 数值

```
predictedValence(组成) ∈ conductorRange     容差 values/conductor_tolerance.json
predictedEnergy(组成) ≈ signal / 15          容差 values/signal_tolerance.json
```

---

## 3. 不硬编码

- 抗爆/导电由 `binding/generated/block_properties.json`、`binding/generated/block_electrical.json` 从 `Block`/`BlockState` 生成；`binding/contribution/<type>/<id>.json` 仅覆盖特例。

- 代码只读 `blast`/`signal`/`conductive` 与轴，不列 TNT/红石元件名。
- 抗爆/导电用 `properties`/`contribution` 数据；同一 `blast` 约束覆盖所有方块。
- 红石元件的行为差异用 contribution 数据表达，不用 `if (id.equals(...))`。

---

## 4. 验收

- `binding/block_property` 覆盖抗爆方块；`binding/contribution/electrical` 覆盖红石元件。
- `predictedCohesion`/`predictedValence` 在容差内，否则 `defect`。
- 信号/抗爆的 provider 解析确定（同方块多次一致）。
