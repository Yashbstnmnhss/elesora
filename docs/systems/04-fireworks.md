# 04 · 烟花系统（brainstorm）

> 当前正常制作接入原版火箭、烟火之星与渐变特殊配方：当全部输入都具有实例库存或是已标定 Form、返还可核对时，逐来源分摊并写入实际结果。渐变结果会复制原星组件，库存必须重新结算而不是重复累加。普通纸、火药和染料如果没有实例来源仍为未知；带库存的发射尚未接入，跨存储断电恢复尚未实现。相关接线未经游戏验证。

> 本轮实例边界：hover 色块取当前火箭/烟火之星的原版组件；绑定快照明确只是类型预览。对有原版烟花组件的火箭，停用基于类型快照的额外粒子，保留原版实例效果，避免同一种物品的不同花色被统一覆盖。其余无组件火箭的旧渲染仍依赖实体消失推测爆炸，卸载和离开范围会误判，尚未修复；不得声称全部发射路径已正确。

> 本地 1.21.1 源码中的火箭特殊配方一次产出三件，烟火之星和渐变配方各有组件规则。正常制作已按实际件数分摊已知库存，实体发射尚未接入。颜色、形状和飞行时间不是可逆的原料账本。按用户要求未运行测试。

> `CraftingAllocation` 根据实际配方输出和返还建立逐槽候选，输入限定为已标定 Form 或持有完整账本的实例；普通纸、火药和染料不能因物品 ID 自动获得库存。满足条件的特殊配方已写入火箭或星的结果组件，弩装填、实体、发射与爆炸的库存转移仍未接入。

> `IngredientInventory` 提供按来源和完整物种分组的每件精确库存、持久化 codec 和网络 codec；构造时复核分配，读取时限制预算。普通配方可以从有账本的实际投入制作纸、火药和染料；`MassLedger` 类型结果不足以证明任意现存栈的实际 mol，RGB 也不能恢复染料来源。已有无账本旧栈保留未知。

> 防丢门控：有账本的火箭目前不通过原版手持、鞘翅、弩装填/射出或投射物发射器路径发射；没有账本的火箭保留原版路径。原版实体构造器会复制传入栈，而手持发射随后仅扣一件，不能在未限制数量和建立所有权转移时把实体中复制的整栈当作新库存。上述门控仅编译，未启动游戏验证，其他模组或旧有已生成实体仍需审计。

> `UnitCalibration.calculate` 只提供精确计算：调用方必须同时提供已证实的单件模型质量、完整单一物种身份、该物种每个元素变体的精确模型质量和基准快照标识；逐原子求模型摩尔质量后，以单件质量除以该值。`MassBasis` 把质量表与标识作为不可变副本一起传递，库存质量计算还要求账本标识与之相同；该类型不证明标识和质量表真的来自已保存的世界快照。缺失任一变体、无效数量或超出有理数预算时返回未知。此方法不提供或认证纸、火药、染料的数据，也不证明混合物能由单一式量标定；当前无生产接线和旧档迁移。


<a id="play-04"></a>

## 原版玩法实验 · 把烟花当作可重复的远距离观察实验（设计提案）

标记沿用[接入与验收说明](../MC_INTEGRATION.md#play-guide)。下列均为待验证目标，原版动作与新增效果分别说明。

### 沿用 · 同批烟花两种发射方式

**玩家操作**。同批火箭分别按原版直接使用和装入弩发射，在相同背景观察花型、朝向与遮挡。用望远镜看远处同伴的发射。

**接入与结算**。CrossbowItem 构造 FireworkRocketEntity 的路径与手持发射共享同一配方快照。区分装填时的物品移交和发射时的实体移交，不能扣两遍。轨迹、碰撞及伤害沿用原版。

**画面与反馈**。在真实爆点生成花型，按轨迹方向建立局部朝向。主瓣形状由同批参数决定，粒子密度随画质调整；墙后不能出现透视轮廓。

**对照验收**。取消装填、已装填弩重连、碰撞提前结束和多观察者分别核实。多投射物效果不能产生额外可回收星。

### 组合 · 用靶块触发实验场

**玩家操作**。先用原版能触发靶块的投射物打靶，让红石线路启动已验证可发射该弹药的发射器。轮流装入只改变一个组分的样品。

**接入与结算**。TargetBlock.onProjectileHit 和 DispenserBlock.dispenseFrom 分别负责信号和实际输出。模组只在成功生成对应火箭实体后读取参数。若设备只吐出物品，则保留物品，不补造爆炸。

**画面与反馈**。靶块命中、线路动作、弹药离开、花型展开各有先后。空仓时只保留原版反馈。

**对照验收**。连续命中与空仓对照，按实际发射数核算。重放演示不消耗世界中的火箭。

**稳定与变化**。发射路径不会重抽配方。材料决定可复现的外形参数，方向、遮挡和观察位置改变看到的图案。

---

## 烟花装配与表现 · L27（实施提案）

星和火箭分别保留构件与用量。发射前可分离部分受实际部件限制；燃烧后的颜色序列不能兑换回染料。

**验收场景**。复制形状参数只复用图案信息，重新制作必须消耗新的实际材料。发射、实体生成与爆炸各自核对责任，避免重复扣量。

**视觉**。同一发射结果驱动客户端花型和褪色；粒子预算减少只降低采样数量。回放不得重新结算燃料。

[原版接入与回退](../MC_INTEGRATION.md) · [任务分工](../SYSTEM_REVIEW.md)

---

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
