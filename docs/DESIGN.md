# 设计规格草案 — 程序化化学科技模组

> 项目名 **Elesora**，modid `elesora`，包名 `com.agsl.elesora`。
> 本文是设计与数据格式规格，尚未实现。目标平台：NeoForge 1.21.1 / Java 21。

---

## 0. 定位与核心原则

科技探索模组。每存档基于世界种子生成一套**自成体系的"元素周期表"**与化学规则的具体显现；玩家通过实验发现规律、归纳定律、预测新物质，再用原版容器搭建受控系统推进科技。

### 两条总原则

1. **规律恒定，显现随机。** 随机的是元素名称、数值、格位、标签映射、特例位置；不随机的是周期律形状、键合语法、G/Ea 公式结构、算子原语、守恒律。玩家归纳出的规律必须能跨存档、跨新元素复用。
2. **静态规则写 datapack，动态结果存存档。** `data/<modid>/rules/*.json` 是作者可改的规则；种子生成的具体元素表与发现进度存 `SavedData`。规则变更不回溯影响旧世界（版本化快照）。

### 涌现的来源

> 极少量公理（属性轴 + 山峰序列 + 图编辑原语 + G 函数 + μ 传质） + 可配置特例 → 极大内容空间。

一切游戏内表现（颜色、气泡、放热、沉淀、毒、提纯）都是计算结果的下游渲染，**禁止按现象特判**。

---

## 1. 元素层

### 1.1 规模（无定长，有边界）

行长度序列由 JSON 定义，可为锯齿形，不必矩形。种子在每行基准长度上做有界浮动。

- 硬约束：行数 ≥ 4，每行 ≥ 4，总数 32–120，默认 48–72。
- 低于 32：周期律样本不足（看不到山峰重复）；高于 120：音缀池碰撞、组合爆炸。
- 音缀池大小必须 ≥ N × 1.5。

```jsonc
// periodic_law.json
{
  "row_lengths": [2, 8, 8, 12, 12, 16],
  "row_jitter": [-1, 1],
  "min_rows": 4,
  "min_row_length": 4,
  "total_min": 32,
  "total_max": 120,
  "valence_sequence": [1, 2, 3, 4, 3, 2, 1, 0],   // 周期内的"山峰"，恒定
  "scale_per_period": [1.15, 1.35],               // 种子取值区间
  "axes": {
    "affinity":   { "base": 2.0, "per_group": 0.35, "per_period": 0.25, "wave_amp": [0.2, 0.6], "wave_freq": 0.125 },
    "cohesion":   { "base": 2.0, "per_period": 0.45, "peak_group": 4.5, "falloff": 0.35, "noise": [0.0, 0.4] },
    "reactivity": { "base": 5.0, "per_group": -0.4, "parity_bonus": 0.8, "noise": [0.0, 0.5] },
    "energy":     { "base": 1.5, "per_period": 0.3, "per_group": 0.15, "noise": [0.0, 0.4] }
  },
  "tag_by_group": {
    "0": ["conductive"], "1": ["hard"], "2": ["catalytic"], "3": ["skeletal"],
    "4": ["toxic"], "5": ["luminescent"], "6": ["volatile"], "7": ["inert", "insulating"]
  },
  "tag_shuffle_salt": "tags",
  "exception_budget": [0.05, 0.08]
}
```

公式形态（系数由种子抽，形状与单调方向固定）：

```
v(p,g)       = VALENCE_SEQ[g mod 8]                       // 可被特例覆盖
chi(p,g)     = chi0 + a*g + b*p + A*sin(2*pi*g/8 + phi)   // A、phi 种子定但有界
cohesion     = c0 + c*p - d*|g - 4.5| + noise(seed,p,g)
reactivity   = r0 + e*(8-g) + f*(p % 2) + noise
energy       = u0 + u1*p + u2*g + noise
scale(p)     = product(scale_per_period sampled per period)
```

族→标签映射按种子洗牌。玩家发现的是"同族共享标签"这个元规律，而不是哪个族具体带什么。

### 1.2 属性轴

| 轴 | 范围 | 含义 | 游戏映射 |
|---|---|---|---|
| `v` 连接数 | 0–4 | 有机式价键位 | 能连几个键，决定分子图 |
| `chi` 亲和度 | 0–10 | 拉电子倾向 | 键极性、腐蚀、反应方向、μ_e |
| `gamma` 内聚度 | 0–10 | 晶格/分子间强度 | 硬度、熔点、爆炸抗性 |
| `rho` 活泼度 | 0–10 | 活泼程度 | 自燃、衰变、反应速率 |
| `eps` 能焓 | 0–10 | 能量密度 | 燃料值、发光、等离子体 |
| `tags[]` | 离散 | 本质标签 | `toxic` / `conductive` / `catalytic` / `volatile` / `luminescent` / `antidote` / `inert` / `hard` / `skeletal` … |

### 1.3 命名（中英词缀平行）

英文：`前缀 + 词根 + 后缀`，如 `vor-en-ol`。中文：`类别前缀 + 音译字根 + 形态后缀`，如 `火戈醇`。

中文前缀是语义类别：`金/石/火/水/气/毒/光/晶/腐`；字根由英文音缀确定性映射（`vor→戈`、`kal→洛`、`nyx→夕`、`lum→明`、`ther→特`、`aes→瑟`）；后缀：`素/质/烷/醇/酯/盐/晶`。

中英共享一张"语义键"表，保证双语名可互查。元素符号取主音节首字母 + 周期序号，冲突时按策略重采样。

```jsonc
// affixes.json
{
  "en": {
    "prefix": [ {"id":"vor","semantic":"volatile","zh":"火"}, {"id":"kal","semantic":"hard","zh":"金"} ],
    "root":   [ {"id":"en","semantic":"backbone","zh":"戈"}, {"id":"ox","semantic":"reactive","zh":"弥"} ],
    "suffix": [ {"id":"ol","semantic":"alcohol-like","zh":"醇"}, {"id":"ite","semantic":"crystal","zh":"晶"} ]
  },
  "forbidden": ["组合过滤表：不雅/歧义组合"],
  "symbol": { "max_length": 2, "collision_policy": "resample_suffix" }
}
```

### 1.4 命名特例（可收集定律卡）

特例是 datapack 的重点可改内容，用与反应相同的谓词语法定义。

```jsonc
// exceptions.json（每条独立文件）
{
  "id": "elesora:inert_pair",
  "name": { "en": "Inert Pair Effect", "zh": "惰性对效应" },
  "when": { "all_of": [
    { "type": "elesora:valence", "lte": 1 },
    { "type": "elesora:affinity", "gte": 7.0 }
  ]},
  "override": { "v": 0, "tags_add": ["inert"] },
  "observables": ["no_reaction_despite_high_potential"],
  "weight": 0.08,
  "lore": {
    "en": "Some elements refuse to bond even when they should...",
    "zh": "某些元素即便亲和度极高，也拒绝成键。"
  }
}
```

候选效应：`惰性对效应`、`对角律`、`镧系收缩`、`歧化效应`、`协同效应`（两标签共存涌现第三标签）。发现后收入手册并给出 lore。

### 1.5 标准态（参考系）

| 参考量 | 值 | 作用 |
|---|---|---|
| `T0` | 293 K（建议固定；可选种子微扰 ±10K 并显示） | 周期表物态、G° 基准 |
| `P0` | 1 游戏单位 | 相图原点 |
| `pH0` | 7（中性，即标准 μ_e） | 酸碱基准 |
| `G°` | 各物质在 T0/P0/pH0 下的自由能 | ΔG° 参考 |

周期表展示的是标准态物态。生物群系温度只改变局部有效 T，不改变标准态标注。

---

## 2. 化合物层

### 2.1 分子图

化合物 = 图 `G = (V, E)`。节点是元素原子（带电荷），边是键（(order, type)）。元素给出连接数上限；生成器按官能团片段反复拼装，按剩余连接位与 χ 兼容性选片段，带种子随机。

- 键型：单 / 双 / 三键（消耗多个连接位）；`delocalized`（环上交替键序，带来稳定、导电、显色、催化）；分子间弱边（氢键类似物 / 离子对 / 范德华，主导熔沸点与溶解）。
- 单质 = 单元素化合物的一种结构变体（`X8` 环 vs `X∞` 网状 → 硬度/物态不同）。
- **规范 ID**：图同构规范化哈希（canonical labeling）。同分异构体必须不同 ID，同结构必须同 ID。这是技术难点，见 §8。

### 2.2 官能团语法

```jsonc
// functional_groups.json
{
  "id": "elesora:hydroxyl",
  "name": { "en": "hydroxyl-like", "zh": "羟" },
  "pattern": {
    "nodes": [ {"role":"anchor","v_min":2}, {"element":"H"} ],
    "edges": [ {"a":0,"b":1,"order":1} ]
  },
  "descriptor_effects": [ {"key":"polarity","add":1.2} ],
  "icon": "OH"
}
```

### 2.3 描述符 → 游戏性质（非加和的核心）

性质依赖**图拓扑**而非原子数值之和：

```
hardness      <- mean(gamma) + bondOrderSum*w1 + ringCount*w2 - rotationalFreedom
conductivity  <- delocalizedChainLength * carrierCount          // 乘法，非加法
toxicity      <- union(tags) 经拮抗表处理（toxic + antidote -> 抵消）
stability     <- -polarity*w + delocBonus + symmetryBonus - ringStrain
color         <- 能隙 = f(delocalizationLength, polarity) -> 光谱映射
fuelPower     <- sum(eps) + bondEnergySum
phase         <- 由 §5 的 μ 模型决定，不写死
```

所有描述符在生成时算一次并缓存。

### 2.4 显示

Tooltip：GT 式缩合式（带下标）+ 可交互二维结构图。节点画元素符号与家族色，单/双/三键画 1/2/3 条线，离域环画虚线圈，悬停原子看已发现属性。第一阶段先用文字式，第二阶段做结构图 GUI。

---

## 3. 谓词系统

照搬 MC 战利品表/进度触发器风格：`type` 决定条件类型，`all_of / any_of / not` 组合。自定义类型与原生类型（群系、光照、天气、坐标、时间）可混用。

```jsonc
{
  "all_of": [
    { "type": "elesora:has_tag", "slot": "a", "tag": "acidic" },
    { "type": "elesora:has_tag", "slot": "b", "tag": "basic" },
    { "type": "elesora:electron_potential", "slot": "a", "min": 6.0 },
    { "type": "elesora:bond_polarity", "min": 2.0 },
    { "type": "minecraft:location", "biome": "#minecraft:swamp" }
  ]
}
```

实现：`Codec<T>` + 注册表 + reload listener，与 MC 内置条件表同构。

自定义谓词类型：`has_tag`、`electron_potential`、`bond_polarity`、`valence`、`affinity`、`bond_order`、`ring_size`、`delocalized`、`phase`、`composition_count`、`mixture_purity`、`nearby_block`、`container_temperature`、`discovered`、`biome`/`dimension`（原生）。

---

## 4. 反应层

### 4.1 定义：谓词 + 算子，不是配方表

> `ReactionTemplate = when(谓词) + operator(自定义图编辑脚本) + kinetics + observables + discovery`

```jsonc
// reactions/<id>.json
{
  "id": "elesora:neutralization",
  "name": { "en": "Neutralization", "zh": "中和" },
  "when": { "all_of": [
    { "type":"elesora:has_tag", "slot":"a", "tag":"acidic" },
    { "type":"elesora:has_tag", "slot":"b", "tag":"basic" },
    { "type":"elesora:electron_potential", "slot":"a", "min":6.0 }
  ]},
  "operator": "elesora:transfer",
  "mechanism": "elesora:surface_path",
  "kinetics": { "ea_base": 18 },
  "conditions": { "t": [250, 900], "ph": [0, 14] },
  "observables": ["color_shift", "temperature_rise"],
  "discovery": { "samples_needed": 3, "law_threshold": 5 }
}
```

ΔG 不手写，统一由 G 函数算；Ea 只写基础值与催化修正。一条模板可匹配海量组合。

### 4.2 算子 DSL（datapack 完全可自定义）

算子 = 图编辑原语的组合脚本，复用谓词 codec。

```jsonc
// operators/transfer.json
{
  "id": "elesora:transfer",
  "max_steps": 8,
  "steps": [
    { "match": {"all_of":[{"type":"elesora:bond_polarity","min":2.0},{"type":"elesora:atom_tag","tag":"labile"}]},
      "edit": {"op":"move_atom", "target":"site", "source":"slot_b"} },
    { "match": {"type":"elesora:valence_overflow"},
      "edit": {"op":"break_bond", "target":"weakest"} }
  ],
  "validate": [
    {"type":"elesora:valence_satisfied"},
    {"type":"elesora:mass_conserved"},
    {"type":"elesora:charge_conserved"}
  ]
}
```

**核心原语（写死在代码，集合很小）**：`find_site`、`add_edge`、`remove_edge`、`set_order`、`add_node`、`remove_node`、`move_atom`、`change_phase`、`set_charge`、`mark_delocalized`、`merge_phases`、`split_phase`。

硬守恒律（质量/电荷）不可被 datapack 关闭；软约束（价键、稳定规则）可配置。步数上限防死循环。

### 4.3 热力学 / 动力学引擎

```
G(C)  = Σ 原子能焓 + Σ 键能(order, 极性) - 离域奖励 + 环张力 + 相态项(T,P)
ΔG    = Σ G(产物) - Σ G(反应物)                       // 自动，无需逐条写
K     = exp(-ΔG / (R*T))                              // 平衡 -> 产率
Ea    = Σ 断键能*k - 催化减免 + 模板基数
rate  = A * exp(-Ea / (R*T))
ΔG    = ΔG° + R*T*ln(Q)                               // Q=活度商 -> 勒夏特列
```

抗衡：低温 ΔG<0 但 Ea 高→不动；高温速率快但放热反应 K 下降→产率差。**存在最优温度**。

副产物：同一反应物集合匹配多个通道，按速率权重分配产物（归一化保证质量守恒）→ 产率与副产物涌现。

### 4.4 自发 / 热寂的防护

"电子量 budget" = 局部化学势 μ_e，不是全局守恒归零量。电子从高 μ_e 流向低 μ_e，转移量受 `min(供体余量, 受体容量, Δμ驱动)` 限制。世界不热寂靠五机制：

1. **动力学冻结**：Ea >> kT 时反应不发生，世界天然充满亚稳态。
2. **外部能量泵**：燃料、烈焰粉、闪电、阳光、群系温差持续抬高 μ_e，制造梯度。
3. **产物移出**：气体逸出、晶体析出、玩家取走 → 勒夏特列推正向。
4. **容器隔离**：每个容器局部 μ_e 不同，物质不能自由穿透 → 只有局部平衡。
5. **催化/光/等离子体循环**：催化剂不消耗，高能通道把产物泵回高能态。

### 4.5 发现机制（四阶段）

| 阶段 | 玩家行为 | 系统判定 | 解锁 |
|---|---|---|---|
| ① 察觉 | 看到现象 / 探针扫描 | 反应完成事件发生在附近，或探针检测到前后状态差 | "未知现象 #N" |
| ② 辨认 | 在实验记录本里标注反应类型 | 标注匹配实际模板 | 模板名、示意图 |
| ③ 测定 | 对进行中的反应连续采样 N 次 | 采样数达标 | ΔG/Ea/产率曲线 |
| ④ 掌握 | 同模板发现 ≥ N 个实例 | 归纳条件满足 | 定律卡 + 预测能力 |

三条发现途径：主动实验、意外发现（非预期副产物→异常卡）、野外观察（岩浆/水、雷击、堆肥）。

多人：察觉共享给附近在线玩家；辨认/测定需本人操作。发现记录按玩家存 `SavedData`。

容器 GUI **只显示仪器读数**（T/P/pH/组成/现象），不显示"下一步放什么"，不接 JEI 配方书。

掌握后解锁**预测面板**：选两已知化合物 + 条件，给出预测（未验证环节打问号）；玩家先提交预测再实验验证，命中给研究点并解锁更深定律。

---

## 5. 物理变化与分离提纯（第一性原理）

### 5.1 多相模型

```
System = { phases: [ { state, species: {compoundId: amount}, T, P } ] }

mu_i^state = mu_i°(T,P,state) + R*T*ln(a_i^state)
a_i^state  = x_i^state * exp( Σ_j eps_ij * x_j^state / (R*T) )
```

`eps_ij = f(|chi_i - chi_j|)` → "相似相溶"是推导结果，不是写死规则。
相间传质通量 ∝ `mu_i^alpha - mu_i^beta`，迁移率由 T 和分散度 S 决定。

**提纯 = 控制条件使目标相形成 + 玩家物理移走一相。** 移走后系统重新平衡。没有"提纯配方"这个概念。

### 5.2 分离法的涌现

| 分离法 | 来源 | 容器/操作 |
|---|---|---|
| 蒸馏/蒸发 | T_boil 差异 → 气相富集 | 炼药锅加热、烟熏炉、沙漠露天 |
| 分级结晶 | 过饱和 → 先达到 μ 相等的先析出 | 雪原炼药锅、桶静置 |
| 熔炼分层（金属/渣） | 混合能产生 binodal 区 → 两液相按密度分层 | 高炉、熔炉 |
| 萃取 | 溶剂 χ 接近溶质 → 分配系数高 | 炼药台换溶剂、调 pH |
| 色谱/吸附 | E_ads = f(chi_i, gamma_surface) → 迁移速度差 | 切石机造活性晶面 + 溶剂流 |
| 粉碎+筛分/风选 | 碎块尺寸由最弱键与硬度决定 | 砂轮 |
| 电解/电泳 | 带电物种迁移 ∝ 电荷/质量 | 红石/闪电/等离子体 |
| 沉淀 | 改 pH 使溶解度跨阈值 | 炼药台、炼药锅 |

纯度 = `n_target / Σn`（移出相）。GUI 显示各相组成条、μ 差、溶解度/蒸气压曲线、T–组成相图（binodal 曲线）与 T–P 相图。

`phase_change` 是普通反应之一：Ea≈0，ΔG 按 μ 差算。

### 5.3 反特判自检

| 现象 | 禁止做法 | 正确做法 |
|---|---|---|
| 冒泡 | 检测到冒泡→判定蒸发 | 气相质量>0 → 渲染气泡 |
| 变色 | 配方绑定颜色 | 离域长度/能隙 → 光谱映射 |
| 放热 | 标记 exothermic | ΔH<0 → 局部 T 上升 |
| 沉淀 | 写死结晶配方 | 过饱和 → 成核 → 沉降 |
| 提纯 | 提纯配方 | μ 差 → 传质 → 移相 |
| 毒性 | 硬编码 toxic | 元素标签 + 拮抗 + 描述符 |

---

## 6. 容器 × 因素矩阵

**框架：生物群系提供恒定边界条件，容器建立可控隔离/封闭子系统。**

环境边界：温度（雪原低 / 平原中 / 沙漠高 / 下界极高 / 末地异常）、湿度（沼泽高 / 沙漠低）、气氛（下界=还原高能 / 末地=低μ_e离域场 / 深海=高P）、光照。

| 容器 | 可控因素 | 系统类型 | 典型反应 |
|---|---|---|---|
| 熔炉 | 低-中 T、燃料=能量、氧化气氛 | 开放 | 分解、脱水、氧化 |
| 高炉 | 高 T、长保温 | 半封闭 | 冶炼、还原、多键形成 |
| 烟熏炉 | 中 T + 高通量气流 | 开放高通量 | 干燥、挥发、快速氧化 |
| 铁砧 | 机械 P、冲击能、需工件带余热 | 封闭（工件内） | 锻造、合金、拓扑重排、多键 |
| 砂轮 | 分散度 S、摩擦热 | 开放 | 粉碎、提纯前置、提速 |
| 切石机 | 晶面取向/形状因子 | 封闭 | 解理、催化活性面 |
| 炼药台 | 介质、pH=μ_e、T（烈焰粉）、3 并行瓶 | 半封闭 | 中和、络合、聚合、催化 |
| 炼药锅 | 环境温度（随群系）、露天/加盖、流体 | 开放/可封闭 | 溶解、结晶、相变、蒸发、发酵 |
| 桶 | 密封、时间、无气体交换 | 封闭 | 陈化、发酵、趋近平衡 |
| 堆肥箱 | 生物催化、慢速随机 tick | 半开放 | 聚合、腐殖化 |
| 营火/灵魂营火 | 氧化 vs 还原气氛、不同 T | 开放 | 燃烧、气氛控制 |

示例工艺链：沙漠炼药锅蒸发结晶 → 砂轮粉碎 → 熔炉脱水 → 烧红 → 铁砧锻造成环状离域结构 → 炼药台 pH 调萃取 → 桶密封陈化 → 取走产物，平衡再开。

---

## 7. 数据格式规格汇总

```
data/<modid>/rules/
  periodic_law.json        # 规模、山峰序列、趋势系数区间、族标签映射、特例预算
  elements.json            # 属性轴定义、标签定义、符号生成、调色板
  affixes.json             # 中英词缀表、语义键、禁用组合
  functional_groups.json   # 官能团图片段
  descriptors.json         # 图描述符 -> 游戏属性映射
  bonding.json             # 键型、连接数规则、离域条件
  phases.json              # 标准态、相变阈值、活度模型
  thermodynamics.json      # G 函数系数
  kinetics.json            # Ea 公式、催化修正、速率常数
  conditions/<name>.json   # 自定义谓词类型（与反应内嵌同构）
  operators/<name>.json    # 算子脚本
  reactions/<name>.json    # 反应模板
  exceptions/<name>.json   # 命名效应（特例）
  carriers.json            # 通用物品/方块载体定义
```

世界存档：`SavedData` 存元素表快照 + 规则版本号 + 生成种子；玩家发现数据独立存。

---

## 8. Java 类结构草案

```
com.<modid>/
  <Mod>.java                      @Mod 入口
  registration/  ModRegistries, ModItems, ModBlocks, ModDataComponents, ModCreativeTabs, ModConditions, ModOperators
  worldgen/      ElementTableSavedData, ElementTableGenerator, WorldSeedBridge, RuleVersionGuard
  element/       Element, PeriodicLaw, PropertyAxes, AffixNamer, NamedEffect
  compound/      MoleculeGraph, AtomNode, BondEdge, FunctionalGroup,
                 GraphCanonicalizer, DescriptorCalculator, CompoundRegistry
  thermo/        FreeEnergyFunction, PhaseSystem, ChemicalPotential, PhaseEquilibrium, PhaseDiagram
  reaction/      Condition, Operator, ReactionTemplate, ReactionEngine, ReactionChannel, ConservationValidator
  discovery/     DiscoveryManager, DiscoveryStage, AnalysisProbe, LaboratoryNotebook, PredictionPanel
  container/     ContainerState, AmbientConditions,
                 FurnaceIntegration, AnvilIntegration, BrewingIntegration, CauldronIntegration,
                 GrindstoneIntegration, StonecutterIntegration, BarrelIntegration, ComposterIntegration
  network/       ModPackets, SyncRulesPacket, SyncDiscoveryPacket, SyncElementTablePacket
  client/        ClientSetup,
                 gui/ PeriodicTableScreen, ReactionCodexScreen, StructureDiagramWidget, PhaseDiagramWidget, ProbeHud
```

### 启动顺序（关键）

1. reload datapack 规则 → 2. 生成/读取元素表（依赖世界种子）→ 3. 生成化合物集合与规范 ID → 4. 预计算描述符与 G° → 5. 世界生成读取元素表放置矿物 → 6. 登录同步规则包 + 发现数据。

---

## 9. 分阶段实施

| 阶段 | 范围 |
|---|---|
| P1 | 元素表生成 + 周期表 GUI + 分析仪 + 手册 + 文字式；无反应 |
| P2 | 官能团/化合物生成 + 结构图 GUI + 描述符性质 |
| P3 | 反应引擎 + 谓词/算子 DSL + T/P/pH + 4 个核心容器（熔炉系、铁砧、炼药台、炼药锅）+ 发现机制 |
| P4 | 多相分离/相图 + 副产物/预测 + 砂轮/切石机/桶 + 特例效应 + 美术打磨 |

---

## 10. 漏洞与迷糊处（初版清单；部分已在 §11 细化或暂缓）

### 10.1 热力学自洽（最高优先级）

1. **G 必须是良定义状态函数**：不能含路径依赖（历史温度、曾暴露环境），否则 ΔG 无意义。所有输入必须是当前状态。
2. **随机系数的"世界活性"风险**：质量守恒反应中原子项会相消，ΔG 实际只由键能/拓扑/相态决定 —— 这降低了风险，但也意味着**键能函数的排序**决定一切：若排序不合理，所有反应会同向。必须有界系数 + 基准项 + 生成后自检（sanity check），确保常见通道（燃烧/中和/相变）的 ΔG 分布合理，不会全正（死寂）或全负（瞬间反应完）。
3. **守恒律**：质量/电荷必须硬守恒。算子图编辑后必须过 validator；副产物按速率权重分配时必须按通道归一化质量。
4. **电子预算与 pH/μ_e 的关系需明确定义**：当前说"budget = 转移量上限""pH = 溶液 μ_e"，两者是相关但不同的量，需要在公式层写清。
5. **"v 山峰序列"与特例覆盖的层级**：山峰是"默认规律"还是"硬规律"？特例能改 v 的话，玩家归纳的规律会被打破 —— 这是有意的（特例），但需要明确例外比例与提示机制，否则玩家无法区分"我记错了"和"这是特例"。

### 10.2 相模型

6. **移相的质量守恒**：玩家取走一相后重平衡不能凭空产生物质；总量必须守恒。
7. **eps_ij 的对称性/有界性**：必须对称且保证混合自由能有合理曲率（熵项主导），否则相图出现非物理区域。
8. **开放/封闭边界未显式建模**：熔炉有烟囱、桶没有，需要一个 `boundary` 标志（open/sealed/semi）决定气体/物质是否可逸出。
9. **等离子体的进入/退出路径**：T0 下不存在，高能容器如何电离、如何复合，缺具体阈值公式。

### 10.3 发现机制

10. **乱标惩罚**：玩家随意标注会不会错误解锁？需要校验、冷却或"置信度"机制。
11. **瞬时反应无法采样**：阶段③要求对进行中的反应采样，但反应可能 1 tick 完成。需要慢反应机制/可重复触发/允许扫描残留。
12. **预测-panel 泄露答案**：若预测直接给结果，玩家可不实验抄答案。需要隐匿不确定环节，验证后才解锁。

### 10.4 算子 DSL

13. **作者可关闭硬校验导致世界崩坏**：质量/电荷校验必须不可关闭。
14. **组合终止性**：循环引用 / 无限步骤 → 步数上限 + 依赖检测。
15. **性能**：每容器每 tick 跑图匹配不现实 → 降频（5–20 tick）+ 事件驱动 + 缓存。

### 10.5 载体与网络

16. **compound_id 的形态**：资源位置 vs 整数 ID。建议整数 ID + 客户端查表，避免注册表问题。
17. **堆叠混合**：DataComponent 不同不可堆叠，需要显式处理。
18. **真实流体**：1.21 的 FluidStack 数据组件支持需确认；不确定则先用"瓶装"物品代替真流体。
19. **启动顺序**：元素表必须在世界生成前可用（见 §8）—— 需要验证 NeoForge 的 datapack reload 与 worldgen 时序。
20. **客户端同步**：自定义 JSON 规则不会自动同步。元素表可由种子本地重算，但 datapack 规则差异会导致两端表不一致 → 必须登录时发送规则包/版本哈希。

### 10.6 命名与数据

21. **音缀池碰撞**：中文词缀可能产生不雅/歧义组合，需要过滤表；N 与音缀池大小的耦合要有生成期校验。
22. **规则版本迁移**：datapack 改动后旧世界的 compound_id 是否失效？方案：世界表快照 + 规则版本哈希，不匹配时只读或提供迁移。
23. **图规范 ID（canonical labeling）**：同结构同 ID、异构体不同 ID，是算法难点。需要选定算法（如简化的 Morgan/Weisfeiler-Lehman 哈希 + 同构验证回退）。

### 10.7 概念需厘清

24. **"budget / μ_e / pH" 三者关系**需一张明确定义表。
25. **"化合物式"与"分子图"双表示**的对应关系、显示规范需要定稿。
26. **副产物通道的质量归一化**与产率语义（摩尔产率 vs 质量产率）未定。

### 10.8 范围与工程风险

27. **GUI 工作量巨大**：周期表、结构图、相图、手册、预测面板 —— 分阶段，P1 只做周期表 + 手册。
28. **容器 mixin 兼容性**：与其他 mod 改同一 BlockEntity 有冲突风险，需要开关或软依赖。
29. **性能预算**：反应引擎与相平衡求解的复杂度必须设上限（物种数、相数、通道数）。

### 10.9 第二轮深挖（新增）

30. **G 缺熵项**：当前 G 只有能量项。相变潜热、温度对平衡的定性影响需要 `G = H - T*S`，`S` 由相态与分子复杂度推导。不补熵项，相图和温度效应都不自洽。
31. **原子项相消的双刃剑**：质量守恒反应中 `Σ原子能焓` 两边抵消，ΔG 只看键能/拓扑/相态 —— 随机原子常数不会破坏 ΔG（好），但**键能排序**完全决定反应方向，必须专门设计并自检。
32. **温度模型未定义**：燃料 → 实际 T 的映射（煤 / 烈焰粉 / 岩浆桶各多少 K）、各容器升温曲线与散热速率都没有定。没有它，`T` 只是空变量。
33. **催化剂如何"在位"**：催化剂不消耗但必须存在于反应场所。原版容器槽位有限（熔炉 input/fuel/output；炼药台 ingredient + 3 瓶）。需要定义催化剂载体（垫在锅下的方块？input 槽中带标签且不消耗的物品？）。
34. **原料获取链缺失**：元素/化合物如何进入世界？worldgen 按相态/标签/群系放置矿石的规则、分析仪揭示哪些属性、化合物→掉落物/矿石的映射都未定。
35. **分析仪揭示粒度**：玩家拿到元素样本后，分析仪一次性给全部轴（v/chi/gamma/rho/eps/tags），还是逐项实验解锁？这直接决定探索节奏，需要定。
36. **"标注"UI 可实现性**：MC GUI 不适合自由文本输入。发现阶段②应做成"已知反应类型列表 + 不确定"的滚动选择，而非自由输入。
37. **研究点货币**：预测奖励需要一种进度资源，名称、获取、消耗、解锁内容均未定义。
38. **移相动作未定义**：玩家如何从炼药锅取晶体 / 气体 / 液体？右键、桶、漏斗各对应哪一相？需要逐容器定义"物理移相动作"。
39. **群系温度数值化**：原版群系温度是 0–2 的标度（且主要为客户端属性），需映射到我们的 T(K)，并明确服务端取值方式。
40. **化合物数量上限与生成深度**：官能团拼装必须设深度/数量上限与去重策略（广度优先截断 + 种子采样），目标约 200 种，否则组合爆炸。
41. **规范 ID 算法风险**：Weisfeiler-Lehman 哈希对极少数非同构图会碰撞，需要回退到精确同构验证（带回溯），且要保证性能可接受。**→ 暂缓，工程问题出现再处理。**

---

## 11. 第二轮决策细化

### 11.1 复杂度 / 熵：本世界的"经验公式"

不使用真实热力学数据，而是定义一套可计算的结构复杂度 `K`，再由它推导熵：

```
K = a1*N_heavy + a2*N_rot + a3*N_branch - b1*N_ring + b3*N_deloc - b2*Sym

S = S0 + s1*ln(1+K) + S_mix + s_phase[state] + s2*ln(T/T0)
S_mix = -R * Σ_i x_i*ln(x_i)                 // 相内混合
```

- `N_rot` 可旋转键数（由键序与相邻原子体积推导）→ 柔性贡献熵。
- `Sym` 对称性近似分（相同分支数、环对称），不精确但够用。
- `s_phase`: gas > liquid > solid，`plasma` 最高。
- 所有系数在 `descriptors.json` 中 authored。

于是 `G = H - T*S` 成立，且**温度效应是推导出来的**：
高温偏向"分子数多、气态、柔性链"（裂解、气化）；低温偏向"少分子、凝聚、成环"（聚合、结晶）。

### 11.2 温度阶梯：fixed，不生成

温度是规则的一部分，必须可预测，全部 authored 在 `phases.json`：

| 来源 | T (K) |
|---|---|
| 雪 / 冰（环境） | 250 |
| 平原环境（T0） | 293 |
| 木头 / 煤炭（熔炉） | 500 |
| 木炭 / 烈焰粉 | 700 |
| 岩浆桶（高炉） | 1000 |
| 灵魂火 | 1300 |
| 闪电 / 等离子体 | 3000 |

容器修正：熔炉 ×1.0，高炉 ×1.6，烟熏炉 ×1.1 但通量更高，炼药台 = 基温 + 烈焰粉 350K，炼药锅 = 群系环境温度。
热演化：`T(t+1) = T_ambient + (T - T_ambient)*exp(-k*dt)`，`k` 由容器保温性决定（桶慢、锅快）。

### 11.3 对抗性系统：避免"死世界"的核心

不是靠特例堆砌，而是让 **ΔG 内部的项互相反号、随条件翻转**：

| 对抗轴 | 低温/低能侧 | 高温/高能侧 |
|---|---|---|
| 焓 vs 熵 | 少分子、强键、凝聚、成环 | 多分子、气态、柔性、裂解 |
| 键能 vs 环张力/位阻 | 成环稳定 | 开环、解聚 |
| 内聚相变 vs 热运动 | 固化、结晶 | 熔化、气化 |
| 生成 vs 移出 | 封闭容器达平衡 | 开放边界/玩家取走推正向 |
| 规律 vs 特例 | 常规趋势 | 异常元素/命名效应翻盘 |

再加上 §4.4 的五机制（动力学冻结、外部能量泵、产物移出、容器隔离、高能循环），系统不会收敛到全局静止。**特例是对抗系统的一部分，不是补丁。**

### 11.4 world predefined vs element generated（职责边界）

**Predefined（datapack，静态）：**
周期律形状、属性轴、谓词/算子原语、公式结构；标准态 T0/P0/pH0；温度阶梯、容器热学参数、群系→边界条件映射；官能团图片段、守恒律、音缀池、效应模板库；载体槽位与操作。

**Generated（每存档，由种子）：**
元素表（格位/名称/数值/标签映射）、特例实例落点、化合物集合与 G°、相变阈值、worldgen 资源分布（哪些元素在哪些群系富集）。

**Hybrid：** 特例效应模板 predefined，具体落在哪个格位 generated。

实现顺序：规则 reload → 取世界种子 → 生成元素表 → 派生化合物/G°/相变 → worldgen 读取表放置矿物 → 登录同步。worldgen 与 SavedData 的时序需在实现期验证（开放项）。

### 11.5 催化剂 = 机理，不是标记

去掉 `catalyst` 标记。改用**基元步骤 + 机理**：

- **基元步骤 (elementary step)**：一次过渡态，`when + operator + Ea_step`。
- **机理 (mechanism)**：有序步骤序列，中间体在内部产生与消耗。
- **有效 Ea = 路径上各步 Ea 的最大值**（决速步）。
- **催化剂 = 在早期步骤被消耗、在后期步骤被再生，净系数为 0 的物质**。它是机理的涌现结果，不是属性。
  例：无催化 `A+B→AB`，Ea=60；有催化 `A+C→AC`(20) + `AC+B→AB+C`(25)，最大=25，C 净零。
- 由此免费获得：抑制剂（不可逆结合阻断某步）、促进剂、副产物通道。

数据格式：`reactions/<id>.json` 的 `operator` 改为可引用 `mechanism`，mechanism 引用 elementary steps。

### 11.6 分析仪揭示粒度（探索节奏）

信息分层 = 进度分层。仪器逐级解锁：

| 仪器 | 揭示 | 玩法节点 |
|---|---|---|
| 肉眼 / 粗探针 | 物态、颜色、现象 | 发现"未知现象" |
| 元素分析谱 | `v` 连接数、tags | 填入周期表，看到"山峰"→ 第一个顿悟 |
| 物性测试仪 | `gamma`、`rho` | 材料用途可预测 |
| 电子势滴定 | `chi`、pH/μ_e | 解锁反应预测 |
| 量热计 | `eps`、G°、ΔG、Ea | 进入工程阶段 |

先给 `v` 是关键：玩家最早就能归纳周期律，这是"好玩"的峰值。系统正确不等于好玩 —— 信息释放节奏是玩法调参的主旋钮。

### 11.7 四相的通用容器方法

定义 `PhaseContainer` 抽象，原版方块映射到一组操作：

```
add(compound, amount, phase?)
extract(phase) -> item/stack        // 物理移相
setT(T) / ambientT()
setP(P)
vent()                              // 开放边界放走气相
seal()                              // 封闭边界
agitate()                           // 砂轮：提高分散度 S，加速传质
surface()                           // 切石机：造催化活性面
```

映射：

| 容器 | 操作 |
|---|---|
| 炼药锅 | 开放，ambient T；vent、蒸发/结晶；右键取固相、桶取液相 |
| 熔炉/高炉/烟熏炉 | 燃料设 T；output 取相；分层后按相取（金属/渣） |
| 炼药台 | 半封闭；3 瓶=3 并行液相；pH 由试剂；取瓶 |
| 铁砧 | 固态工件；setP 冲击；取成品 |
| 桶 | seal；静置分层；取上层/下层 |
| 砂轮 | agitate 提 S |
| 切石机 | surface 造活性面 |

气相：仅在高温或密封下存在，`vent` 释放；可用"收集瓶"DataComponent 捕获。等离子体：不能装瓶，只能在能量源旁观测/转化。

### 11.8 暂缓项（按你的决定）

- 规范 ID 算法（§10 #41）：先不处理，真出工程问题再说。
- 研究点货币（§10 #37）：后定。
- 客户端同步（§10 #20）：采纳"datapack 由服务端管理"；客户端按种子本地重算，登录只传规则版本哈希。

---

## 12. 元抽象：把"抽象"也抽象掉

> 用户核心方法论：我们讨论的一切都是世界观方法论，本质是**分层抽象**；抽象过程本身也应可抽象，以极大提高灵活度。

### 12.1 六层结构

```
L5 认知层   分析仪揭示粒度、手册、发现状态机、预测面板
L4 表现层   载体物品/方块、GUI、现象渲染、中英命名
L3 实例层   元素表、化合物集合、相图、特例落点   ← 每存档生成
L2 参数层   所有系数 = ValueProvider，按上下文采样  ← 每存档浮动
L1 骨架层   不变量：属性轴集合、山峰序列、图原语、守恒律、相态集合
L0 元层     定义术语类型/Provider 类型/宏，抽象操作本身可配置
```

**L0 是关键**：表达式的"项类型"（linear / sin / noise / parity / gaussian / min / max / macro…）与 Provider 类型都是注册表。datapack 可以用**宏（macro）**把已有项组合成新的命名抽象，再被上层引用 —— 这就是"抽象的抽象"。

### 12.2 统一表达式 DSL + ValueProvider

所有公式不再写死数字，而是写**表达式树**，叶子是 MC 风格 `NumberProvider`：

```jsonc
{
  "type": "sum",
  "terms": [
    { "type": "const", "value": 2.0 },
    { "type": "linear", "var": "group",
      "coef": { "type": "minecraft:uniform", "min": 0.25, "max": 0.45 } },
    { "type": "linear", "var": "period",
      "coef": { "type": "minecraft:gaussian", "mean": 0.25, "deviation": 0.04 } },
    { "type": "sin", "var": "group", "freq": 0.125,
      "amp":  { "type": "minecraft:uniform", "min": 0.2, "max": 0.6 },
      "phase":{ "type": "minecraft:uniform", "min": 0.0, "max": 6.283 } },
    { "type": "noise", "seed_salt": "cohesion", "vars": ["period", "group"] }
  ]
}
```

自定义 Provider 类型（采样上下文不同）：`per_world`、`per_element`、`per_period`、`per_group`、`per_compound`、`per_container`。MC 原生 `constant/uniform/binomial/gaussian` 全部可用。

宏示例（L0 定义新抽象）：

```jsonc
// macros/trend_shape.json
{
  "id": "elesora:trend_shape",
  "expression": { "type": "sum", "terms": [
    { "type": "macro_ref", "id": "elesora:linear_trend" },
    { "type": "macro_ref", "id": "elesora:wave" }
  ]}
}
```

上层只需 `"expression": {"type":"macro","id":"elesora:trend_shape"}`。修改宏即修改所有引用处 —— 灵活度远超硬编码。

**温度阶梯同样浮动**：

```jsonc
"fuel_temperature": {
  "coal":       { "type": "minecraft:uniform", "min": 480, "max": 520 },
  "blaze_powder":{ "type": "minecraft:uniform", "min": 670, "max": 730 }
}
```

在 `per_world` 上下文中一次性采样并存档。熵系数、键能、相变阈值、音缀权重同理全部走 Provider。

### 12.3 四相的 MC 表示（回应"喷溅药水是否算气相"）

**是。** 喷溅/滞留药水的 `AreaEffectCloud` 实体正是现成的气相载体：有半径、持续时间、颜色、效果，且会扩散消散。

| 相 | MC 表示 | 持续性 | 捕获方式 |
|---|---|---|---|
| 固 | 物品 / 方块 / 掉落物 | 稳定 | 直接拾取 |
| 液 | 流体 / 药水瓶 / 炼药锅流体 | 稳定 | 桶 / 瓶 |
| **气** | **`AreaEffectCloud` 实体 + 粒子**，挂 compound DataAttachment | 按蒸气压与挥发度持续，超时消散 | 玻璃瓶 / 注射器类物品（DataComponent 存 compound） |
| **等离子** | 火 / 岩浆 / 闪电 / 信标光束 + 发光粒子 | 需能量源维持，断能即复合 | 不可装瓶，须经能量通道转化 |

气相细节：
- 半径 ∝ 气体量 × T；持续时间 ∝ 挥发度；颜色来自化合物；药效来自 `toxic`/`corrosive` 等标签。
- `vent()` = 生成云；`seal()` = 气相留在容器内且量受蒸气压上限约束；云消散 = 扩散到环境或冷凝回落。
- 用 NeoForge `AttachmentType` 给 `AreaEffectCloud` 挂 compound ID，不改原版实体类。

等离子细节：T0 下不存在；只在能量源旁（闪电、岩浆、灵魂火、红石高能）产生，携带高能化合物，断能后退化为气相或固相。

### 12.4 命名

项目名 **Elesora**，modid `elesora`，包名 `com.agsl.elesora`。实际工程改名（gradle.properties / 包路径 / @Mod / mods.toml / lang key）尚未执行，待切换到实现时统一处理。

### 12.5 元抽象引入的新风险

42. **采样流的稳定性**：不能用顺序 `Random` 逐项抽取，否则 datapack 新增一个系数会让后面全部值漂移，旧世界无法复现。必须用**按上下文键哈希的独立 PRNG 流**（如 `hash(worldSeed, "affinity", period, group)`），每项独立采样。
43. **宏递归/循环引用**：L0 宏可互相引用，需循环检测与展开深度上限，否则 reload 时栈溢出。
44. **Provider 上下文缺失**：`per_container` 等上下文在元素表生成阶段尚不存在，需要明确定义回退规则（退化为 `per_world` 或报错）。

> **决定：§12 的元抽象（表达式树 / ValueProvider / 宏）暂缓。** 它们不阻碍 MVP，MVP 阶段所有系数用普通 JSON 数字；待核心循环跑通后再引入抽象层，届时只需替换系数读取方式，不改上层结构。

---

## 13. MVP 内容与兼容性

### 13.1 MVP 目标

最小可玩循环：

> 采矿得到元素样本 → 分析仪揭示 `v` → 周期表出现"山峰" → 用原版容器处理得到化合物 → 分析仪读到现象 → 手册记录发现。

### 13.2 新增物品/方块（极简集）

只注册 **2 个物品 + 2 个方块**，其余全部复用原版：

| 注册项 | ID | 作用 |
|---|---|---|
| 物品 | `elesora:compound_sample` | **通用载体**。所有元素样本、化合物、气体胶囊、液体瓶都是它，靠 DataComponent `elesora:compound` 区分 |
| 物品 | `elesora:analyzer` | **分析仪/探针/手册三合一**。右键打开周期表与手册；对容器右键读取状态并采样 |
| 方块 | `elesora:element_ore` | **元素矿**。worldgen 放置，矿脉归属元素由世界表决定，掉落 `compound_sample` |
| 方块 | `elesora:compound_block` | **物质块**。玩家用化合物建造，性质由化合物描述符决定（硬度/发光/爆炸抗性等） |

**不再新增**：机器、流体、专门试剂瓶、单独的元素物品、单独的反应堆方块。
- 液体 = `compound_sample` 的 bottle 类别模型；气体 = canister 类别模型（捕获自 `AreaEffectCloud`）。
- 单质 = 单元素化合物的特例，共用同一载体。
- 原料获取链：`element_ore` → `compound_sample`；合成/反应场所：熔炉系、炼药台、炼药锅、铁砧（原版）。

### 13.3 单物品多形态的实现

- **物品模型**：`item_model` DataComponent + `minecraft:select`（property=`component`）按 `elesora:compound_kind` 选模型；类别固定为 `ingot / powder / crystal / bottle / canister` 五档。
- **颜色**：自定义 `ColorHandler` 从 stack 的 DataComponent 读化合物 → 元素家族调色板。
- **堆叠**：DataComponent 不同不可堆叠，天然满足"不同化合物不混堆"。
- **方块颜色**：`compound_block` 用 BlockEntity 存 compound ID + BlockEntityRenderer 渲染着色立方体，避免动态 blockstate。
- **气体捕获**：对 `AreaEffectCloud` 用玻璃瓶/空 `compound_sample` 右键 → 写入气相化合物 ID。

### 13.4 JEI 策略：只做索引，绝不注册配方

**核心原则：不在 JEI 注册任何配方，防止泄题。** 发现玩法依赖玩家自己实验，JEI 配方书会直接毁掉它。

MVP 阶段：**完全不依赖 JEI**（无 compileOnly、无运行时依赖）。只保证不冲突：
- `compound_sample` 的 subtype 由 DataComponent 区分，JEI 不会把不同化合物合并成一个。

后续可选 JEI 插件（单独模块，软依赖）：

| 功能 | 做法 |
|---|---|
| 物质索引 | 注册 subtype interpreter，让每种已发现化合物在 JEI 中独立可搜 |
| 自定义渲染 | ingredient renderer 画结构式/颜色 |
| 信息页 | 点击显示该物质的**已发现**属性；未发现显示 `???` |
| 不注册 | 不调用 `registerRecipes`，不显示任何产出关系 |

配套：在自己的手册里提供完整索引与发现状态，JEI 只是"目录"，不是"答案"。

### 13.5 其他 mod 兼容与扩展

**不引入硬依赖。** `neoforge.mods.toml` 中所有外部 mod 依赖均 `optional`。

公开 API（供其他 mod 接入）：
- `ICompoundCarrier`：让其他 mod 的物品成为化合物载体。
- `CompoundRegistry`：只读查询化合物、描述符、发现状态。
- `ReactionHostAdapter`：注册到 `ReactionEngine`，让其他 mod 的机器也能承载反应（如 Create / IE 的设备）。
- 事件：`ElementTableGeneratedEvent`、`CompoundDiscoveredEvent`、`ReactionCompletedEvent`。

数据驱动扩展：
- `carriers.json` 声明某物品 ID 是载体及其槽位行为 —— modpack 作者不改代码即可扩展。
- 所有规则 JSON 可被 datapack 覆盖/新增。

可选软集成（按优先级）：
1. **Jade / WTHIT**：tooltip provider 显示化合物摘要（仅已发现部分）。
2. **EMI / REI**：与 JEI 同等策略的索引插件。
3. **KubeJS**：暴露注册表与事件，脚本可生成规则 JSON、拦截发现事件。
4. **Create 等科技 mod**：通过 `ReactionHostAdapter` 接入，而非硬编码联动。

**mixin 冲突防护**：
- 能用 NeoForge 事件就不用 mixin；必须 mixin 的容器（熔炉、炼药台）加开关配置可单独关闭。
- 关闭后该容器退化为"仅显示读数、不执行反应"，核心循环仍可用炼药锅/铁砧跑通。
- mixin 使用低优先级并避让常见方法名。

### 13.6 MVP 明确不做

- §12 元抽象（表达式树/Provider/宏）—— 系数先用普通数字。
- 研究点货币、预测面板的高级奖励。
- 规范 ID 算法优化（先用手写 ID 规则）。
- 真实流体、新机器、新 GUID 图形系统。
- 多语言全量翻译（先 en_us + zh_cn 基础 key）。

### 13.7 待定

45. 分析仪是否作为**开局赠送物品**？还是用原版材料合成？赠送能立即引导玩家进入发现循环，推荐赠送。
46. `compound_block` 的 BER 着色与 Sodium/OptiFine 等渲染优化的兼容性需实测。
47. 元素矿的 worldgen 分布规则（按群系/相态/标签）尚未定 —— 这是原料链的最后一块。
48. 气体采集是否允许"空瓶"直接捕获，还是需要专门的 `canister` 物品（当前倾向复用 `compound_sample`）。

---

## 14. 同位素：化学身份相同，核芯计数不同

### 14.1 本质定义

不照搬现实物理，引入一条更深层的新轴：

> `n` = **核芯计数**（抽象的质量/能量载体）

`n` 是本世界"更深一层"的量，类似现实中质子数/中子数之和，但不需要对应真实粒子：

- **不改变** `v` / `chi` / `gamma` / `rho` / 标签 → 化学性质几乎相同，周期表占同一格
- **改变** 质量、能焓 `eps`、稳定性、相变阈值 → 物理性质不同

这条轴让人能区分三个原本容易混淆的概念：

| 概念 | 变的是什么 | 表现 |
|---|---|---|
| 结构异构 / 同素 | 原子连接方式 | 同组成、不同图 → 性质不同 |
| 同位素 | 核芯计数 `n` | 同位置、同键合、不同质量/能量/稳定性 |
| 异常元素 | 周期格点属性被覆盖 | 有意打破规律的例外 |

### 14.2 生成规则

- 每个元素生成 1–3 个变体：一个主变体（丰度高），其余稀有。
- `n` 的基准由周期/内聚度推导，种子做有界浮动；按上下文键哈希独立采样（同 §12.5）。
- 高 `n` 的稀有变体更不稳定 → 走衰变/等离子体通道，由动力学引擎处理。
- 变体分配、丰度、稳定性参数全部写进 datapack（`isotopes.json`）。

### 14.3 数据流影响

- `Element` 增加 `variantId` / `coreCount` / `abundance` / `stable`。
- 化合物的 `ElementCount` 必须引用"元素 + 变体"，而不仅是元素索引。
- 热力学的 `mass` / `energy` / 相变阈值按变体计算；`gibbs` 的化学项不变。
- 元素数据表展示时，主变体占一格，稀有变体以角标列出。
- 命名带数字且有语义：`vor-12`（主）、`vor-14`（稀有）—— 数字是身份的一部分，不是兜底乱码。

### 14.4 玩法价值

- 化学性质相同但质量不同 → 必须用**物理手段**分离：离心、热扩散、气化速率差，正好复用已有的相/传质模型。
- 稀有变体不稳定 → 衰变供能、辐照改性、等离子体触发。
- 发现流程：先发现元素格位 → 质谱仪揭示"这格有多个变体" → 手册出现同位素条目。
- 因为是"同化学、异物理"，它天然制造需要第一性原理推断的谜题，而不是新增特判配方。

### 14.5 当前状态

概念已定；实现排在反应引擎之后。MVP 阶段暂时保留单变体（coreCount 由元素索引派生）。

---

## 15. 已确认决定（更新于 2026-12-09）

### 15.1 语言与构建
- **回退到 Java**。NeoForge 的 dev 运行 classpath 不含 `kotlin-stdlib`；`implementation` / `localRuntime` / `jarJar` 三种方式都无法让 `kotlin.jvm.internal.Intrinsics` 进入 mod 类加载器。正规方案是 `kotlinforforge` 库 mod，但本项目决定全 Java。
- Gradle 家目录 `D:\AGSLGame\gradle-home`；NeoForge 官方 maven 重写到 `neoforged.forgecdn.net`。

### 15.2 Tag 系统（基础已完成）
- 最小基本集 10 个：`hard / skeletal / conductive / insulating / luminescent / toxic / antidote / catalytic / inert / volatile`。
- 判据：tag 对应**独立游戏机制**，不重复数值轴；tag 是**一组系数**，属性按公式按需计算，不是"soft/middle/hard"等级值。
- `tags.json` 定义 `id / category / group_weights / effects / antagonists / synergies`；效果 key 与 thermo 术语注册表共用；`PropertyCalculator = 基础项 + tag 系数`。
- 显示名放独立 `data/elesora/lang/<code>.json`，不与规则混在一起。
- 植物 / 食物 / 药水的建模与命名**暂不实现**，只做过讨论。

### 15.3 反应全动态（已完成）
- 删除固定 `reactions.json` 与模板类；`transforms.json` 只定义原子算子的能量参数：`combine / split / add / eliminate / polymerize / ionize`。
- `ReactionEngine.evaluate(context)` 对任意化合物对跑所有算子，产出通道：ΔG / Ea / K / rate / 自发标记 / 守恒校验 / 配平系数。
- MC 风格 codec 分派 DSL：`RulePredicate` 与 `RuleOperator` 都是 sealed interface + type 注册表；引擎不写字符串比较。递归谓词用 `Codec.lazyInitialized`。
- **移除 standard pH**：pH 与 H 元素高度绑定，T/P 是不得不规定的边界条件，pH 应从组成涌现，不能特判。

### 15.4 化合物与结构粒度契约（已定，待实现）
- **图是唯一真相**；组成 key、片段包、命名都是视图或缓存，不能反向定义化学。
- 化合物身份 = `(CompositionKey, StructureHash)`；取消预生成，改为惰性构造 + LRU 缓存。
- 结构来源：**历史驱动** —— 反应算子修改连接图；单质用确定性价键构造（亲和度配对 + 种子破平局）。先生成图，后检测模式并打包。
- 键只有一种原语：`Bond(a, b, order)`。`共价/离子` 是 Δχ 连续量越过 datapack 阈值后的 regime 质变，不是两种边；离域是环上交替键序的图性质；位阻是原子半径 AABB 重叠惩罚，进能量函数。
- 片段包：datapack 只定义**关系约束**（大小、价键模式、Δχ 区间、是否成环），具体子图由引擎检测出来后才打包；固定词缀只绑定到约束类，不绑定到具体元素组合。
- 最小可发现单元 **M1 = 2 原子 + 1 键（键对）**；层级 M1 键对 → M2 三原子角 → M3 四元环 → M4+ 复合模式。
- 玩家命名的对象：**抽象 motif 类为主**（键级桶 / Δχ regime / 端点价键类 / 标签集合），具体实例命名作为玩家主动下钻的可选覆盖。命名只是视图，不参与规则计算。

### 15.5 其他已落地
- 周期表排版：s/p/d/f 分块对称；周期长度 >18 触发"内过渡系"detached 行。
- 符号规范：优先单字母大写，冲突取前两字母/其他组合；首字母大写其余小写；同位素 `-number`。
- 生成多样性自检 + 按上下文哈希重掷（`WorldTableFactory`）；元素表存 `SavedData` 快照。

### 15.6 渲染与文本（方向已定）
- 渲染分四类：(1) 文本化学式（tooltip/聊天栏/书）；(2) 3D 分子结构展示；(3) 特色文本设计（待用户提供样例）；(4) 元素引用的自定义文本组件（聊天栏/告示牌）。
- **先从文本化学式入手**：`FormulaText.of(Compound)` 生成 `Component`，用 Unicode 下标数字（MC 位图字体渲染，保持像素风格），需要时再换自定义 bitmap 字体提供器。
- **颜色不是写死字段**：由元素生成因素推导 —— 色相来自亲和度/能焓并受种子基准色相约束，饱和度来自活泼度，亮度来自内聚度，标签做局部偏移；datapack 只定义权重与约束。
- 物品/方块外观色 = 组成元素颜色按原子数混合；"外观反映化学组成"，不需要逐物品写颜色。
- 3D 渲染用 MC 风格几何要素（像素化小方块原子 + 细方块键），做成独立模块以便 JEI/手册复用；主色调倾向待用户进一步明确。
- 元素引用文本组件先走"约定式"：普通 `Component` + Hover/Click 事件，ID 编码在点击命令中；真自定义 Component 序列化等到需要跨存档持久化时再做。

### 15.7 图层的当前实现状态
- 已落地 `Atom` / `Bond(order)` / `MoleculeGraph` / `MoleculeGraphBuilder` / `StructureHash` / `GraphDescriptors`。
- `Compound` 携带图与结构哈希，`key = formula@structureHash`；同组成不同结构算不同化合物。
- 结构哈希用 WL 颜色细化 + 颜色类内回溯的规范标记（≤12 原子、有探索上限），同组成不同结构可区分。
- `ring/network/molecular` 热力学项改为从图推导，不再写死结构类型。
- 反应算子在图层面产生新结构哈希；`ElementTable` 携带世界种子，图构造与热力学都从它派生。
- `CompoundLibrary` 惰性构造 + LRU 缓存；开服不再预生成全量化合物，命令与健康检查只取有限样本。

### 15.8 结构生成的"三条独立规则 + 两候选竞争"（涌现核心）
结构不是一次算出来的，而是**三套最小规则各自约束、互相否决**：

| 规则 | 只负责 | 越界时 |
|---|---|---|
| 连通性 | 用一条生成树保证每个原子至少一键、分子不断裂 | 无（硬约束） |
| 化学饱和 | 按 `共价本底 + |Δχ|` × 不饱和度 ÷ (1+键级) 花掉剩余价键，含配位成本 | 无（只花价键预算） |
| 几何位阻 | 硬球接触排斥 + 键长上限 + 1–3 距离容差判重叠 | **否决化学**：拆除最弱的键 |

- **两候选竞争**：同一组成生成"链式候选"（只升键级、不加邻居）与"成环候选"（可加邻居），用结构代价
  `环张力 + 配位拥挤 − 键级收益` 择优。链多、笼少是竞争结果，不是规则硬编码。
- **键级吸收不饱和度**：真实有机分子靠双/三键花掉价键，而不是无限加邻居；`COORDINATION_COST` 让原子优先升键级。
- 组成合法性也是化学推导：`容量 ≥ 原子数−1` 且 `一价原子 ≤ 2`（否则无法连成一条分子），不合法的组成不进入化合物集合。
- 同位素键级、环张力、拥挤度、键级平均值进入 `GraphDescriptors`，再影响 `polarity / stability / energy` —— **同组成不同结构 → 性质不同**，异构成真。
- 证据：`EmergentReportTest` 输出 30 个样本，链 30 / 环 0（小分子），稳定性 9.58–12.09 有分布；`EmergentStructureTest` 验证连通性、价键不溢出、异构体性质不同、拥挤随半径增长。

### 15.9 反应层的涌现化（已完成）
- **删除固定算子表**：`transforms.json`、`TransformDefinition/TransformRules/TransformRegistry/RuleOperator` 全部移除。反应不再是"遍历 6 个配方模板"。
- **通道由分子图实际位点枚举**，只有三类生成器，且都只读图：
  | 通道 | 枚举来源 |
  |---|---|
  | `formation` | A 的空价键原子 × B 的空价键原子；产物 = 两图并集 + 该位点新键 |
  | `saturation` | 单体内空价键原子对：已成键则升键级，未成键且间距 ≥2 则闭环 |
  | `cleavage` | 单体每条键；产物 = 沿该键断开的两个连通分量 |
- **产物拓扑来自真实图编辑**，不是"把原子并成一个 blob"；因此同组成不同位点会得到不同产物与不同 ΔG。
- `kinetics.json` 只提供能量参数（形成/断裂/饱和/转移基数、键能标度、位阻惩罚、转移阈值、通道上限），datapack 可改；`KineticsHolder` 加载。
- `ReactionChannel` 携带 `reactantAtoms / productAtoms`，守恒可验证；`ReactionTest` 断言每个通道原子守恒。
- **温度归一化修正**：`G = H − (T/T₀)·S·entropy_scale`。此前 `T·S` 让熵项（~1200）淹没焓项（~10），所有反应都自发；现在 ΔG 落在 ±21 且随温度变化（证据：300K `-10.06` → 900K `-19.27`；混合体系 8 通道中有 `21.48` 非自发与 `-20.97` 自发并存）。
- 证据：`ReactionReportTest` 输出不同分子对的通道数 `1 / 8 / 1`（位点数量驱动），三类 kind 同时出现。

### 15.10 化反的机理与催化剂（已完成，§11.5 落地）
- **机理 = 基元步骤序列**。`ReactionChannel` 现在携带 `List<ElementaryStep>`，每步是 `(kind, detail, Ea_step)`；通道 `Ea = max(各步 Ea)`（决速步），由 `rateDeterminingEnergy()` 复核。
- 三类通道的基元步骤：
  | 通道 | 步骤 |
  |---|---|
  | formation | `approach`（前沿接触、位阻与极性决定）+ `bond`（成 σ 键） |
  | saturation | `approach`（π 重叠）+ `order`（键级 +1）或 `close`（闭环） |
  | cleavage | `activate`（键振动到极限）+ `break`（断键） |
- **催化剂 = 机理的涌现结果**：`ReactionContext.catalyst` 是真实化合物；存在时 formation 改走两步路径
  `adsorb(催化剂结合) → transfer(表面转移并释放催化剂)`，净方程不含催化剂（`ReactionTest` 断言）。
  实测：直接路径 `Ea=17.22`，催化路径 `Ea=9.47`（吸附步决速）。
- **对抗性现在是三重的**（同一对数同一条件下）：
  | 对抗 | 证据（600 K） |
  |---|---|
  | 焓 vs 熵 | `saturation` ΔG=+9.6（非自发），`cleavage` ΔG=−14.86（自发） |
  | 热力学 vs 动力学 | `cleavage` ΔG 最负但 Ea=29.79 → rate 仅 15.96；`formation` ΔG=−3.35 但 Ea=17.22 → rate 91.48 |
  | 平衡 vs 速率 | K 分布 0.26 / 1.59 / 7.88，产率与速度不同向 |
- **`R·T` 单位修正**：`gas_constant` 由 8.314 改为 0.012（本世界能量单位）。此前 `R·T` 过大导致 `K≡1.0`、产率永不分化；现在同一温度下 K 出现 0.26–7.88 的真实分布。
- 证据：`MechanismReportTest` 打印 direct/catalyzed 两栏通道与 `formation barrier direct=17.22 catalyzed=9.47`。

### 15.11 热力学 system / 区域量 / 区域物质（已落地）
三个层级，强度量（T、P）与广延量（气体库存）分开处理：

| 层级 | 类型 | 归属 |
|---|---|---|
| 世界/群系 | 开放大系统 | T/P 基线，**不因局部泄漏改写** |
| 方块容器 | 可控系统 | 按 `ContainerKind` 给边界与热源 |
| 密闭体积（enclosure） | 系统 | 扫描判定质量边界；壁材判定热量边界 |

**双轴边界**（把"封闭"与"隔离"拆开）：
- 质量边界 `Boundary`：OPEN / SEMI / SEALED（物质交换，`leakRate` 0 / 参数 / 1）
- 热量边界 `ThermalBoundary`：CONDUCTIVE / INSULATING（弛豫速率 ×0.15）
- **SEALED 的 P 必须推导**：`P = n_total·R·T/V`（`recomputeSealedPressure`），开放/半封闭取环境 P

**热扩散 = 解析核，不跑网格**：
`T(x) = T_ambient + Σ P_s·exp(−d/λ_s)`（`HeatSource`/`HeatField`，O(热源数)，同 tick 缓存）
λ 与源强度进 config/规则，不逐格传导。

**气体 = 三种形态，无逐格场**：
1. 系统内 = 整数物种库存（守恒）
2. 开放空气 = 释放瞬间的云实体（§12.3）
3. 近似场 = `FlockField` 稀疏粒子（群鸟规则：分离 + 聚合 + 漂移 + 衰减 + 源注入 + 预算裁剪）
   - 粒子只做"场长什么样"与局部查询，不记账；真正守恒在 `ThermoSystem`
   - 预算、衰减、λ 全部进 `Config`（`particleBudget` / `particleDecay` / `heatFireFalloff` / `heatLavaFalloff` / `sealedPressureConstant`）

**反特判**：容器与密闭结构只提供"边界 + 热源 + 体积"，不定义反应；扩散与平衡都由上述模型推导。

- 证据：`FieldModelTest` 7 项——热核随距离衰减、源可叠加、粒子受预算约束并衰减/降温、封闭 P 随 n·T 增长、绝热弛豫更慢、泄漏率随质量边界变化；`SystemTest` 8 项——密闭盒体积 27、单孔即开放、库存守恒与 vent、溶剂确定性与湿度随活性、容器解析、反应釜边界。
- 服务器冒烟：`Done (2.786s)!`，config 首次生成正常（`elesora-common.toml` correcting 属正常初始化）。

### 15.12 资源与素材分工（已落地）
- **原版域覆盖** `assets/minecraft/textures/block/`：`water_still/water_flow/water_overlay/lava_still/lava_flow/fire_0` 及对应 `.mcmeta`（动画帧描述。原始素材里 4 个 mcmeta 是 0 字节，会解析失败，已按帧数补全：water_still/lava_flow frametime 2、water_flow/fire_0 frametime 1）。
  - 注意：这是覆盖原版贴图，作用于所有世界；删除对应文件即可回退。玩家只提供 `fire_0`，因此副手/侧面火仍用原版 `fire_1`。
- **mod 域暂存**（后面"物化"用，暂不接玩法）：`assets/elesora/textures/item/codex.png`（图鉴物品已注册）、`codex_written.png`、`gui/book.png`、`gui/widgets.png`、`gui/stats_icons.png`、`gui/bubble.png`、`gui/checkmark.png`、`gui/phase/{solid,liquid,gas,plasam}.png`。
  - `plasam.png` 文件名拼写保留原样，正式启用前需确认是否改名 `plasma`。
- UI 约定：**不新开页面**；debug 信息只在世界内叠加显示；图鉴复用 `gui/book.png` 的左右两页版式。
