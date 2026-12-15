# 04 · Sound / Friction / Gravity / Waterlogging

> 来源：`tools/.wiki/Waterlogging.txt` 及各方块页（音效/摩擦/重力由 `Block` 属性给出）。
> 落地状态（2026-12-15）：`block_properties.json`、`block_acoustic.json` ✅；`binding/contribution/acoustic/` 5 条 ✅；摩擦覆盖 `binding/block_property/{honey_block,slime_block,soul_sand,soul_soil}.json` ✅；`*_tolerance/gravity_threshold/porosity_threshold` ⏳。

---

## 1. Sound（音效与隔音）

### 观测

- `SoundType` 给出 break/step 音量与音高。
- 紫水晶、羊毛、sculk 等具有吸音/隔音特性（实际效果由方块/游戏逻辑决定）。

### Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| 隔音/吸音 | `acoustic` ↑、`porosity` ↑ | FORM | verify |
| 音高/音色 | `energy`/`density` 影响 | FORM | verify |

**官能团**

```
ACOUSTIC = acoustic 高 ∧ porosity 高   → 隔音/吸音（多孔、低密度）
```

### JSON

`binding/contribution/acoustic/<id>.json`：

```json
{ "id": "elesora:acoustic_wool", "type": "elesora:acoustic",
  "tags": ["#minecraft:wool"], "outputs": { "insulation": 0.6 } }
```

### 数值

```
predictedAcoustic(组成) ≈ insulation    容差 values/acoustic_tolerance.json
```

---

## 2. Friction（摩擦）

### 观测

- `getFriction`：冰约 0.98（很滑），普通方块 0.6，灵魂沙有速度因子。
- 粘液/蜂蜜另有移动/粘滞行为。

### Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| 低摩擦 | `lubricity` ↑、`cohesion` 低 | FORM | verify + seed |

**官能团**

```
LUBRICANT = lubricity 高 ∧ cohesion 低   → 冰/灵魂沙
ADHESIVE  = adhesion 高                  → 粘液/蜂蜜
```

### JSON

并入 `binding/block_property/<id>.json`：`"friction": 0.98`。

---

## 3. Gravity（重力）

### 观测

- 沙子、沙砾、铁砧等受重力下落；其它方块悬空。
- 下落方块有 `FallingBlock` 行为。

### Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| 受重力 | `density` ↑、`cohesion` 低（松散） | FORM | verify + seed |

**官能团**

```
GRANULAR = density 高 ∧ cohesion 低   → 沙/砾/粉
```

### JSON

`binding/block_property/<id>.json`：`"gravity": true`。

---

## 4. Waterlogging（可注水）

### 观测

- 非满方块可被水源填充，二者同格。
- 某些方块可含水（楼梯、台阶、栅栏等）。

### Binding 映射

| 观测 | 轴 | 原语 | 方式 |
|---|---|---|---|
| 可注水 | `porosity` ↑ | CONTENT | verify |

**官能团**

```
POROUS = porosity 高   → 可注水/吸附
```

### JSON

`binding/block_property/<id>.json`：`"waterloggable": true`。

---

## 5. 通用数值

| 量 | 来源 | provider |
|---|---|---|
| `acoustic_tolerance` | 允许误差 | `values/acoustic_tolerance.json` |
| `friction_tolerance` | 允许误差 | `values/friction_tolerance.json` |
| `gravity_threshold` | density/cohesion 分界 | `values/gravity_threshold.json` |
| `porosity_threshold` | 可注水分界 | `values/porosity_threshold.json` |

---

## 6. 不硬编码

- 摩擦/重力/注水由 `binding/generated/block_properties.json` 从 `Block` 生成；隔音由 `binding/generated/block_acoustic.json` 生成；JSON 仅覆盖特例（`binding/block_property/` 下的 soul_sand/honey_block/slime_block/soul_soil friction；wool/sculk acoustic）。

- 代码只读 `friction`/`gravity`/`waterloggable`/`insulation` 与轴，不列冰/灵魂沙/羊毛。
- 隔音、摩擦、重力、注水都走同一套 `properties`/`contribution`；差异由数据与轴区间产生。

---

## 7. 验收

- `binding/block_property` / `binding/contribution/acoustic` 覆盖对应方块。
- `predictedLubricity`/`predictedAcoustic`/`predictedDensity` 在容差内，否则 `defect`。
- 同一方块多次解析一致。
