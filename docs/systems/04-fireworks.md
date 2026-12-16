# 04 · 烟花系统（brainstorm）

> 状态：设计草案；决策见 `DECISIONS.md`（FW1–FW7）。
> 一句话：**组成决定参数，参数程序化生成花型；颜色是 tint，不是元素。**
> 实现状态（2026-12-16）：**v1 已实现（服务端计算 + 只读客户端视图 + 客户端确定性粒子渲染）**。`binding/firework/` 声明 5 预设 + 4 生成器与星/火箭组成规则；seed = 组成哈希，参数为 symmetry/energy/cohesion/colors，trail/twinkle 由 tag 派生，flight 由 `values/` 映射；预算走 config（rays×layers≤64、layers≤3、colors≤8）；服务端算 `(shape, params, seed)` 经 payload 同步；客户端按 context hash 确定性生成粒子，用原版 dust 粒子渲染，不回写任何账本。FW1–FW4、FW6 提案暂缓。

---

## 1. 构成

| 物品 | 组件 | 组成 |
|---|---|---|
| `firework_rocket` | `FIREWORKS`（flight 1..3 + explosions） | 纸 + 火药 + 星 |
| `firework_star` | `FIREWORK_EXPLOSION`（shape/colors/fade/trail/twinkle） | 火药 + 染料 + 形状修饰 |
| 弩装填 / 鞘翅加速 | transient | 不建组成 |

配方已在 `RecipeGraph`，组成不需要新表；缺的是 NBT 变体与花型语义。

---

## 2. 颜色

- 染料参与组成（星 = 火药 + 染料 + 形状物）；
- 颜色 / 褪色色走 `Tint` observable；
- **不新增“红色元素/蓝色元素”**；
- 上限 8 色，作为审计项。

---

## 3. 飞行时长

- 火药 1..3 决定 flight；
- 组成已计数，flight 是由 composition 约束的 metadata；
- `values/firework_flight_per_gunpowder` 控制映射，越界审计。

---

## 4. 程序化花型

### 4.1 参数（从组成来）

| 参数 | 来源 | 影响 |
|---|---|---|
| `symmetry` | 元素种类 / valence 分布 | 瓣数/角数 |
| `energy` | `energy`/`reactivity` 均值 | 扩散半径/速度 |
| `cohesion` | `cohesion` 均值 | 球/环/散点的紧密度 |
| `dispersion` | `volatility`/tag | 抖动、拖尾 |
| `layers` | 星数量 + 火药 parts | 多层壳 |
| `colors` | 染料种类 | 颜色分布/渐变 |
| `trail`/`twinkle` | 钻石/萤石 | 尾迹/闪烁 |

### 4.2 生成器原语（代码）

`sphere / ring / star / burst / spiral / shell`，先做前 4 个。

```json
// fireworks/patterns/ring.json
{
  "id": "elesora:ring",
  "generator": "ring",
  "when": { "cohesion": [0.6, 1.0], "energy": [0.0, 0.4] },
  "rays": { "from": "symmetry", "scale": 2, "min": 6, "max": 16 },
  "layers": { "from": "layer_count", "min": 1, "max": 3 }
}
```

- JSON 只决定“参数区间 → 生成器 + 参数映射”；
- 原版 5 花型（small_ball/large_ball/star/creeper/burst）作为预设条目；
- 模组形状物品只需进 tag，即可参与参数。

### 4.3 确定性

```
seed = hash(排序后的 (元素, 计数) + 形状修饰)
```

- 同组成 → 同花型/同角度；
- 不用世界随机数；
- 不同染料/添加物 → 不同 seed → 可“调配”花型。

### 4.4 涌现示例

```
高 cohesion + 低 energy   → 紧密球
高 cohesion + 高 symmetry → 环 / 多边形
低 cohesion + 高 valence  → 螺旋
高 energy + 低 cohesion   → 爆裂射线
skeletal tag              → 苦力怕脸（原版特例）
多星 + 多染料             → 多层彩色壳
```

### 4.5 渲染边界

- 花型是 observable（tooltip 可显示 `花型：环状 / 12 瓣`）；
- 服务端算 `(shape id, params, seed)` 并同步；
- 客户端只按生成器放粒子；
- 属于行为层 C，不是纯 JSON。

---

## 5. 守恒

```
rocket support ⊆ paper ∪ gunpowder ∪ stars
star   support ⊆ gunpowder ∪ dye ∪ shape-modifier (± trail/twinkle)
flight ≤ gunpowder parts (1..3)
colors ≤ 8
```

- 爆炸消耗 rocket：质量减少允许；
- 多星火箭：每颗星计一份支撑。

---

## 6. 身份

烟花偏观赏，建议 item 级组成 + observable（不引入 `(item, data)` 键）：

- 组成 = 火药/纸/染料/形状物并集；
- 颜色/形状/flight 全部 observable。

---

## 7. 审计

```
binding fireworks: N rockets, N stars, N patterns
flight[1..3], colors<=8, shape modifiers known
determinism: same composition -> same seed/shape
particle cap: rays*layers <= cap
binding audit: unsourced=0 mismatch=0
```

---

## 8. 已定（2026-12-14）

1. 花型 = 原版 5 预设 + 程序化生成器（FW8）。
2. seed = 组成哈希（FW5）。
3. 参数先 4 个：symmetry/energy/cohesion/colors（FW9）。
4. 服务端算并同步（FW7）。
5. 上限走 config：`rays×layers ≤ 64`、`layers ≤ 3`、`colors ≤ 8`（FW10）。

补充：item 级组成 + observable，无 `(item, data)` 键（FW11）；`trail`/`twinkle` 是 observable（FW12）；`flight` 是 metadata（FW13）。
