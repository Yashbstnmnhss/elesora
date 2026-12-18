# 设计规格草案 — 程序化化学科技模组

**作物培育方向 · 2026-12-18**：自然授粉与人工授粉共用同一遗传、繁殖兼容性和守恒规则。作物基础类型是原版行为锚点，品系与个体遗传信息是有版本的生物状态，不是元素、化合物或新增的静态物种注册表；性状、作物外观及其产物的食物表现是下游投影。繁殖只传递遗传信息，不凭空提供物质量；严格生长/收获须从可追溯的种子与环境库存结算，缺失来源时保留原版路径并明确物质未知。规则快照与已生成后代固定，渲染不回写。详细设计与实施门槛见 [作物育种、原版衔接与程序化视觉](systems/18-crop-breeding.md)。

跨区块液体联合结算的日志允许已存在液体方块实体的空初始库存作为接收方。空库存是零 mol 的合法前态，须与方块世代、事务编号和接收后的实际库存一起保存与恢复。空前态不能被误判成无事务或作为理由直接报告结算成功。空终态的方块移除属于另一种持有者生命周期，仍需单独处理。

空的液体库存没有可推导的样品身份。取样视图对空库存返回空组成，不从空物种集合取第一项，也不因读取空容器而产生物质或异常。空组成不是新的物质身份。

玩家流体交换恢复先校验世界和玩家两侧历史的边界记录。只有不存在 `entries` 的空历史或类型正确的复合列表可作为历史，非空历史最后一笔必须包含正数 long 编号。缺失、错误类型或损坏记录不能解释成编号零，也不能通过相等快捷路径继续交换或恢复。异常历史保留原样，等待核对。

液体 WAL 的跨格恢复先以已加载的持有者快照构建候选，沿未完成日志帧收集全部参与格。缺成员、世代变化、前值冲突或超出恢复预算时不发布任何候选；已落盘成员和待重放成员可在同一计划中核对。候选规划不加载区块、不修改库存，只有实际加载流程具备持有者冻结、版本重验和统一发布时才能接入。日志压缩必须与成员关系同步，不能让旧帧的成员丢失。

液体预写日志恢复同一格的多笔历史时，先在内存中核对整条可恢复链。任一前值不一致则保留该格原始存档与冲突证据，不发布已通过的前半段。此规则不能单独保证各格及其他存储之间的全局原子性，冲突隔离仍需覆盖相关持有者。

玩家库存恢复先校验完整记录和所有受影响槽位，成功后一次发布计划。缺少类型正确的事务编号、同一事务重复描述一个槽位、槽位状态不符或中途发生错误时不保留部分计划，也不修改物品。该校验只强化已有玩家库存恢复，不能保证独立实体与维度文件之间的事务原子性。

表层装配拆分先生成只读计划，保留源栈完整快照和基底、辅料两个候选输出。提交前由实际持有者核对源栈、两个输出的接收能力以及当前绑定投影。计划只可成功消费一次，目标拒收或源栈变化时不消耗。已有单栈拆分调用继续使用相同组成和数量规则。跨不同存储的断电事务另行处理，不能把内存拆分计划当作持久化凭证。

液格库存转移在原有体积、每种 mol 与目标容量验证之外，复用完整身份的 `InventoryTransfer` 计划检查。计划只参与同步预检，不增加新的持有库存，也不等同跨存储崩溃事务。

物品过热转化必须结算物品实际携带的全部内容。当前 Form 过热路径只表达单一组成，遇到独立 `CONTENT_CELL` 或 `FINISH_ASSEMBLY` 组件时保留原物品，直到能逐部件计划产物与持久化提交。不能以整件组合物的显示组成生成单相物质并丢弃内容或辅料。

掉落 Form 过热转液时，先试算目标格的容量及每一物种能否完整写入，再以单次源消费回调与目标发布完成同步结算。目标不足或源已变化时保留整个物品，不能把拒收的部分记为环境逸散。过热转气使用气场既有源消费回调。此保证仅覆盖同步拒收，跨实体与维度文件的断电恢复仍需事务日志。

现有通用 Form 的内部换算单位由 `rules/form_conversions.json` 给出。现阶段标定视图沿用现有 `FormPhysical.mass = CompoundMetrics.mass × FormConversion.units`，将一份 Form 换算单位对应的模型物质量定义为一单位模型 mol，质量随之以同一模型单位计算。它只是已存在 Form 投影的明确化，不声称对应现实公斤。现有相变和溶解路径仍使用其他比例，在完整迁移及旧档兼容验证之前不可视为守恒闭合。原版绑定物品、组合物和带内容容器不自动套用该标定。

掉落物连续部分反应先在独立的库存转移计划中按完整物质身份、实际 mol 与目标可接受量计算。计划不持有世界、不写入库存，必须验证源减量与接收量逐种一致及数值可表示。现有 `CompoundMetrics.mass` 和 `FormKineticsRules.reactionMoles` 尚未建立单件质量与实际 mol 的共同单位，不能仅凭化学式整数推出物品库存。计划成功不代表跨存储已持久化提交。

掉落物参与分析与反应的设计见 [掉落物反应、测重与原版搬运](systems/17-dropped-material-analysis.md)。原版测重压力板保留实体计数与红石行为，hover 独立展示服务端计算的样品质量和未知部分。掉落物可以在有真实接触、有效条件和可结算的库存时参与物质过程。其拾取、漏斗搬运与相变不得复制或丢失物质。质量从实际物质及数量派生，单位不明时显示未知，不以组成比例充当绝对 mol。该方案为待实现设计。

液场水平扩散按同一时刻的液位差提出请求，每条边再以该液位差除以供给端水平出边数与接收端水平入边数之和为上限。等高对称邻格一次最多达到均衡，不能掏空中心。竖直下落、主动转移和方块液体已计算的目标液位不套此限制。

气场区块卸载时，节点进入同一维度的暂停集合，保留物种与温度，禁止输运、注入、采集和逸散。存档、总热账仍含暂停节点。恢复时按坐标移回一次，不回放离线时间。显示云团可按距离合并，开放边界判断则仅使用有通量通路的节点连通分量。少量气体也必须验证开放条件，配置衰减只施加于已确认的开放气团。

同一步液场平流使用同一快照，按供给和初始余容同比缩放，禁止新到货同一步再次流出。卸载边界暂时关闭，重新加载后从已有库存重算，不存待扣请求。形态汽化与逆反应气相释放先验收全部目标，拒收不消耗源项。

液场格间转移先按目标余容规划同一比例的各物种，核对源减与目标增后才同时发布。气体通量只消耗实际可用的各物种。预算不足阻止开新节点，已有库存不得因预算裁剪、传输阈值或体积份额过小而消失。

有限液格与所有相邻无限储层共用一步反应预算。同种储层按层合计实际湿润面积，单步以一个完整面为饱和上限。侧面为液层与储层水位的重叠部分，扣除双方实体遮挡。上下接触要求到达共享面。气场接收整批汽化量之前校验节点预算、精度和逐物种增量，拒收则原液保留，不扣潜热，不淘汰其他节点。

液格内部反应从同一份分层快照取量。只允许同层、相邻层接触，按层与物种共同限额。接触面增多不重复计算整份库存的反应速率。留液与接触汽化共享消耗预算，汽化的另一侧只限制接触量，不扣库存。

> 项目名 **Elesora**，modid `elesora`，包名 `com.agsl.elesora`。
> 本文是总纲与历史讨论稿，**不是当前实现状态**。已实现/未实现请按 `ARCHITECTURE.md`、`systems/*.md` 与 `BUGS.md` 校准。目标平台：NeoForge 1.21.1 / Java 21。

---

## 本轮设计校订 · 2026-12-17

**H1 身份与计量契约**。世界绑定快照保留元素与变体的整数计数。携带分子图的物种在此基础上区分结构指纹，未知指纹与任一已知指纹不同。式子仅用于展示。物种库存按 mol 持有，原子收支按元素及变体分别求和，不能从取整的混合视图反推库存。实施边界和交接见 [H1 处理记录](H1-IMPLEMENTATION.md)。

工程落地按[重构实施手册](REFACTOR.md)执行。现有实现、目标职责和待验证的行为变化分别列出，历史包结构草案不作为批量迁移清单。

**玩法审查提案**。新性质至少应改变一个玩家可控制的选择，并在消耗珍贵材料前提供小样或可逆的观察机会。对玩家隐藏精确参数时，仍须让两种相反的操作产生可分辨的证据。先用[十系统的玩法、质感与实现审查](PLAYABILITY.md)验证，再决定是否增加规则。文中的数值仅用作测试输入。

**原则澄清**。同一件物品可同时有材料身份、可拆构件、实际库存和外观。回答“这是什么物质”时用组成、图结构与结构态，回答“这里有多少”时用唯一库存，回答“它看起来怎样”时读取下游视图。相同颜色不能反推相同物质，外观不同也不能单独证明发生了反应。原版观测的版本与证据等级按 [ANCHORS](ANCHORS.md) 判定。

**已确认方向**。通过实际染色留存在普通羊毛上的染料，应当能在合适的溶剂与条件下被洗出。推广到所有系统：保留能影响后续操作的物种身份、数量和可分离的部件关系；任何回收只从实际剩余库存扣除。反应已经消耗的组分只能经新的有效通道重新生成。染色不保证完全脱色或无损回收。

**程序式生成与动态分配**。世界生成阶段从种子、锚点和约束得到候选材料及属性。操作阶段从实际输入、工艺条件、空间与可用量决定分配。表现阶段从结果投影名称、外观、用途和玩家反馈。烹饪、合金、武器共享此顺序，不按每种菜、配比、武器组合注册身份。由玩家改变操作顺序获得不同结果；在相同状态、相同条件下应能复现。烹饪的详细提案见 [02](systems/02-food.md)。

**讨论稿**。尚待验证的是留存量的求法、固定配比如何换算到 mol，以及液体在跨格、跨容器和跨相态后由谁持有。详见 [绑定与染色](BINDINGS.md#color-review)、[物化边界](systems/07-materialize.md#inventory-review) 和 [全系统评审与分工](SYSTEM_REVIEW.md)。方案编号只用于讨论和验收，不作为代码中的新类型。提案须经讨论后才转入已定决策。

## 0. 定位与核心原则

科技探索模组。每存档基于世界种子生成一套**自成体系的"元素周期表"**与化学规则的具体显现；玩家通过实验发现规律、归纳定律、预测新物质，再用原版容器搭建受控系统推进科技。

### 三条设计哲学（已确认）

1. **原版优先，延续玩家已经会做的事。** 先找玩家会自然尝试的动作，再找能表达它的原版物品、方块、环境和自动化机制。优先保留手势、时机、空间限制、声音和失败反馈。特殊用途物品尤其值得复用。只有现有机制确实缺少一个玩家需要控制或观察的量，才补最小扩展。新增玩法不要求玩家先学一套替代原版的操作语言。
2. **规定性质和操作，允许用途涌现。** 规则描述材料有什么性质、在什么条件下能做什么、结果如何结算。让同一操作跨领域成立。玩家可以想出作者没列举的用途，并能从现象解释缘由、改变条件复验。固定谜底、物品名分支和与输入无关的随机奖励都不能替代这种因果关系。
3. **尽量程序式生成，保护可学习性。** 先固定公理、原版锚点、操作语义和基本可达性，再让世界种子决定可行空间内的具体分布。玩家换世界仍能使用旧的实验方法，但要重新测量本世界的材料。已经查明的事实不能因开关界面、重新登录或遍历顺序而漂移。

**三者发生冲突时**，先守住身份、守恒与已有存档，再保留原版可理解的行为，随后尽量扩大仍然有效的解空间。原版接口无法承载完整物理状态时，优先补后台数据或接入现有动作。涉及原版行为改变按 VI16、VI21 说明代价与回退。

### 世界生成与持久化约束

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
                 gui/ PeriodicTableScreen, ElebookScreen, StructureDiagramWidget, PhaseDiagramWidget, ProbeHud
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

10. **乱标惩罚** → 已定（DV6）：不惩罚，标注是玩家自己的记录，不做对错判定。
11. **瞬时反应无法采样** → 已定（DV3）：允许扫描残留/前后状态差，不强制慢反应。
12. **预测-panel 泄露答案** → 已定（DV4）：定位为工程应用而非解密，`?` 只用于未测定字段，以可用性为先。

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

21. **音缀池碰撞** → 已定（NM6）：所有语言的真实不雅/歧义词进 `forbidden` 表；池大小仍需 ≥ N×1.5 的生成期校验。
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

30. ~~**G 缺熵项**：当前 G 只有能量项。相变潜热、温度对平衡的定性影响需要 `G = H - T*S`，`S` 由相态与分子复杂度推导。不补熵项，相图和温度效应都不自洽。~~ → 2026-12-15 复核：已补（`FreeEnergy.entropy` + `entropy_terms`，并含混合熵 `mixingEntropy`）。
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

温度是规则的一部分，必须可预测。原定全部 authored 在 `phases.json`；该文件不存在，当前已落地的是 `rules/thermodynamics.json`（`standard_temperature=293`、`phase_weights` 的 melt/boil 项）与 `rules/fluid.json`（`phase.hot_temperature`），其余阶梯值尚未数据化：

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

项目名 **Elesora**，modid `elesora`，包名 `com.agsl.elesora`。工程改名已在实现中执行（gradle.properties / 包路径 / @Mod / mods.toml / lang key 均为 elesora）。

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

已实现：`binding/isotope/IsotopeVariants` 按 `rules/isotopes.json` 生成 1–3 个变体，`ElementTableGenerator.java:57-60` 接入主变体；测试见 `IsotopeVariantsTest` / `ElementVariantTest`。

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

### 15.4 化合物与结构粒度契约（已定，部分实现，见 §15.7）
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
- 状态（2026-12-15）：tooltip 富文本与 `CompositionBar` 已实现 v1，见 `systems/08-text-ponder.md`；点击复制式子，详情页已由 `SubstanceDetailsScreen` 落地（PD17），elebook 整合另说。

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

> 2026-12-15 复核：压力已改为派生（`ThermoSystem.pressure()`，无字段/setter）；气体已由 `GasGrid` 节点账本取代下文的三形态/`FlockField` 设计，下文保留作历史记录。
三个层级，强度量（T、P）与广延量（气体库存）分开处理：

| 层级 | 类型 | 归属 |
|---|---|---|
| 世界/群系 | 开放大系统 | T/P 基线，**不因局部泄漏改写** |
| 方块容器 | 可控系统 | 按 `ContainerKind` 给边界与热源 |
| 密闭体积（enclosure） | 系统 | 扫描判定质量边界；壁材判定热量边界（`#elesora:insulating` tag） |

**双轴边界**（把"封闭"与"隔离"拆开）：
- 质量边界 `Boundary`：OPEN / SEMI / SEALED（物质交换，`leakRate` 0 / 参数 / 1）
- 热量边界 `ThermalBoundary`：CONDUCTIVE / INSULATING（弛豫速率 ×0.15）
- **SEALED 的 P 必须推导**：`P = n_total·R·T/V`（`ThermoSystem.pressure()` 现为派生），开放/半封闭取环境 P

**热扩散 = 解析核，不跑网格**：
`T(x) = T_ambient + Σ P_s·exp(−d/λ_s)`（`HeatSource`/`HeatField`，O(热源数)，同 tick 缓存）
λ 与源强度进 config/规则，不逐格传导。

**气体（当时设计，已被 `GasGrid` 节点账本取代）**：
1. 系统内 = 整数物种库存（守恒）
2. 开放空气 = 释放瞬间的云实体（§12.3）
3. 近似场 = `FlockField` 稀疏粒子（群鸟规则：分离 + 聚合 + 漂移 + 衰减 + 源注入 + 预算裁剪）
   - 粒子只做"场长什么样"与局部查询，不记账；真正守恒在 `ThermoSystem`
   - 预算、衰减进 `Config`（`gasNodeBudget` / `gasMassDecay`，内部名 `particleBudget`/`particleDecay`）；热源衰减进 `Config`（`heatFireFalloff` / `heatLavaFalloff`）；压力常数进 `rules/thermodynamics.json`

**反特判**：容器与密闭结构只提供"边界 + 热源 + 体积"，不定义反应；扩散与平衡都由上述模型推导。

- 证据：`FieldModelTest` 7 项——热核随距离衰减、源可叠加、粒子受预算约束并衰减/降温、封闭 P 随 n·T 增长、绝热弛豫更慢、泄漏率随质量边界变化；`SystemTest` 8 项——密闭盒体积 27、单孔即开放、库存守恒与 vent、溶剂确定性与湿度随活性、容器解析、反应釜边界。
- 服务器冒烟：`Done (2.786s)!`，config 首次生成正常（`elesora-common.toml` correcting 属正常初始化）。

### 15.12 资源与素材分工（已落地）
- **原版域覆盖** `assets/minecraft/textures/block/`：`water_still/water_flow/water_overlay/lava_still/lava_flow/fire_0` 及对应 `.mcmeta`（动画帧描述。原始素材里 4 个 mcmeta 是 0 字节，会解析失败，已按帧数补全：water_still/lava_flow frametime 2、water_flow/fire_0 frametime 1）。
  - 注意：这是覆盖原版贴图，作用于所有世界；删除对应文件即可回退。玩家只提供 `fire_0`，因此副手/侧面火仍用原版 `fire_1`。
- **mod 域暂存**（后面"物化"用，暂不接玩法）：`assets/elesora/textures/item/elebook.png`（图鉴物品已注册，id `elesora:elebook`）、`elebook_written.png`、`gui/book.png`、`gui/widgets.png`、`gui/stats_icons.png`、`gui/bubble.png`、`gui/checkmark.png`、`gui/phase/{solid,liquid,gas,plasam}.png`。
  - `plasam.png` 文件名拼写保留原样，正式启用前需确认是否改名 `plasma`。
- UI 约定：**不新开页面**；debug 信息只在世界内叠加显示；图鉴复用 `gui/book.png` 的左右两页版式。

### 15.13 场层：热场与气场（已落地）

> 2026-12-15 复核：气体已改由 `GasGrid` 节点账本（`FieldState` 持有）；`FlockField`/云实体路线不再使用。热场仍为解析核 `HeatField`。下文保留作历史记录。

**结构**：场不是逐格网格，而是"每维度一个对象 + 稀疏元素"。

```
ServerTickEvent → FieldManager.tick(server)
                    └─ Map<dimension, FieldState> → tick()
                         ├─ HeatField   （解析热源集合）
                         └─ FlockField  （稀疏气体粒子）
```

**热场 = 解析核叠加**，成本 O(热源数)，与体积无关：

```
T(x) = T_ambient + Σ P_s · exp(−d_s / λ_s)
```

- 热源**完全数据驱动**：`data/elesora/binding/contributions/heat.json` 把方块/状态映射到 `(power, falloff)`，代码里没有"火=热"的分支
  - `mode: reservoir`：物质本身是热库（岩浆、岩浆块），放置即热
  - `mode: process`：**必须处于工作状态**才发热（炉子 `lit=true`、营火 `lit=true`），熄灭即停
  - `state` 是必需字段：`process` 贡献不声明活动状态会被校验器拒绝
- 扫描：每 40 tick、围绕每个玩家半径 8 重建源列表（17³≈4900 次读取 / 2 秒）
- 远处精确回落到环境温度（测试：400 格外误差 < 0.5 K）

**气场 = 群鸟规则 + 预算裁剪**：

| 行为 | 参数 |
|---|---|
| 分离 | 半径 0.8 互推 |
| 聚合 | 半径 2.4 取平均位置 |
| 漂移 | 时间函数（确定性），**不是**压力梯度 |
| 衰减 | 每 tick ×(1−decay) |
| 预算 | 超出按离玩家远近丢弃 |

**Config 接线**（修复此前的死配置）：`ServerStartedEvent → FieldManager.applyConfig()` 读取 `particleBudget` / `particleDecay`，`FieldState.tick()` 每 tick 下发到 `FlockField`。

**对外 API**：`FieldManager.temperatureAt(level,pos)`、`FieldManager.vent(level,pos,amount,temp)`、`FieldState.gasAmountAt(...)`；调试命令 `/elesora field` 输出 `T / ambient / sources / gas / particles`。

- 证据：`FieldRulesTest` 3 项——随包 JSON 可解析且岩浆是最强常见源、衰减率可配、场内温度回落环境。
- **未接线**：`vent()` 尚无真实调用方（缺 BlockEntity 宿主）；粒子无物种身份；无气压梯度；`AreaEffectCloud` 未接。

### 15.14 气体物质与压力（部分实现：`GasGrid` + 派生 `P`；`AreaEffectCloud` 载体未接）

**结论：P 不是独立量，是 n 的另一种写法。**

```
P     = (Σ n_i)·R·T / V
P_i   = n_i·R·T / V        ← 分压 = 该物种摩尔数换算单位
```

原始量只有三个：`n_i`（物种库存，携带身份）、`T`（能量）、`V`（几何）。系统 P 是派生读数；环境 P 是外生边界条件（维度/高度给定）。

**推论（必须改；2026-12-15 已实现：`ThermoSystem.pressure()` 为派生，无字段/setter）**：
- 删除 `ThermoSystem` 的可写 `pressure` 与 `setPressure`，改为派生属性
  - `SEALED`：`P = Σn·R·T/V`
  - `OPEN`：`P = ambient`
  - `SEMI`：向 ambient 过渡
- 场里也不存 P：`P_local = P_ambient + Σ k·n_i`（由粒子的量派生）
- 出现"存着的 P"与"算得的 P"不一致时，错误会沿 ΔG / K / 相变扩散，这是必须消除的双真相

**三种边界语义**（守恒的作用域是系统边界内，不是全宇宙）：

| 边界 | 质量 | 逸散后能否回收 | P |
|---|---|---|---|
| SEALED | 严格守恒 | 不适用于（不逸散） | 派生 |
| SEMI | 按 `leakRate` 缓慢流失 | **不能** | 趋于环境 |
| OPEN | 立即全逸散 | **不能** | = 环境 |

**唯一的不可逆汇 = 衰减**；其余每一步可追溯：

```
系统库存 --vent--> 场粒子 --decay--> 大气（汇）
                       └--bottle--> 瓶（可回收，从粒子扣量）
```

任一时刻：`系统 + 场 + 瓶 + 已衰变量 = 常数`。

**空气模型**：
- 现在按 **A：无限汇**——只有 `T / P / 气氛标签`，无组成、不可采集
- 接口按 **B** 预留：`AtmosphereSpec`（`binding/atmosphere/<id>.json`）已有 `media` 字段，但运行期空气按模型 A 处理；以后启用 B 时，"能不能采空气"由数据决定，代码不写 `if (canHarvestAir)`
- 禁止把空气写成现实映射（"空气=氮氧"属特判）；若启用 B，组成应**每存档生成**

**已定（2026-12-09）**：逸散前**允许短时抢收**（瓶装，量从粒子扣，仍守恒）；空气按 **A 起步**，接口留成 **B** 的形状。

### 15.15 命名后缀（已落地）

- Markov 只产词根；物态后缀是叠加的一层：`data/elesora/rules/markov_en.json` 的 `phase_suffix`
- 键为 `Phase` 小写名（`solid/liquid/gas/plasma`），当前 `-ite / -ine / -on / -ex`
- 应用点在 `ElementTableGenerator.decorate()`：**建表后**二次遍历（物态需要完整表）
- 符号在加后缀**之前**确定，不受影响；化学式改用符号 `symbol()`，不随改名漂移
- 代价：`decorate()` 会对每个元素调一次 `simpleSubstance()`，即启动时预建 55 个单质图。**已定（NM5）：接受该成本**，因为它在每个世界创建时只决定一次。

### 15.16 已知偏离与待办（审计 2026-12-09）

**违反涌现原则（待修）**

| # | 位置 | 问题 |
|---|---|---|
| 1 | `container/SolventModel` | 按 `valence==1/2` 挑给体受体、2:1 配比、活性幂 0.6、降水 +0.25——纯特判，且供 `AmbientSampler` 算湿度（**用户明确暂缓**） |

**已修**：`EnclosureThermal` 的隔热方块名单 → `#elesora:insulating` 方块 tag；`AmbientSampler` 的维度名 → `world/ambient.json`；热源表 → `binding/contributions/heat.json`；`ContainerResolver` 的方块名映射 → `world/containers.json`（含 `conductance`）；`ElementColor` / `AtomRadius` 系数与相态颜色 → `assets/elesora/palette.json`（客户端 reload listener）。

**已知缺口**：`containers.json` 目前只有解析与测试，**还没有 BlockEntity 消费者**（`systemFor` / `pushSystemHeat` 无调用方），所以容器系统仍处于"能查、没人查"的状态。

**空转（模型有、载体无）**

| # | 问题 |
|---|---|
| 5 | 缺 BlockEntity 宿主，`ThermoSystem` / `vent()` 无真实调用方 |
| 6 | 发现系统（§4.5）、多相分离（§5）未实现；MVP 注册项只实现了 `compound_sample`（`analyzer`/`element_ore`/`compound_block` 未实现） |

**文档漂移**

| 位置 | 应为 |
|---|---|
| §8 / §15.12 的 `codex` | `elebook`（`ElebookScreen` / `elebook.png`） |
| §1.3 的 `affixes.json` 方案 | 实际是 Markov + 物态后缀（见 §15.15） |
| §8 的 `worldgen/ discovery/ network/` | 尚不存在 |
| §15.12 素材清单 | 缺 tab 切片：常态 `47,193 30×26`、选中 `81,193 32×26`、图标 `0/27/54/81,221 27×18`、箭头 `2,194` / `2,207` `20×10` |

**已定（2026-12-09）**

1. 逸散前**允许短时抢收**（瓶），量从粒子扣，仍守恒
2. 空气按 **A 起步**（无限汇 + 无组成），接口预留 **B**（有组成的储库、每存档生成）

---

## 16. predefine 阶段：原版世界的约束求解

> 定位：predefine 不是一张"原版物 → 化学式"的表，而是**世界生成时执行的一次约束满足求解**。
> 输入是"原版世界的事实"，输出是"每份原版物的化学绑定"，结果落存档。

### 16.1 三种输入

```
元素表（本存档生成） + 约束（datapack） + 锚点（世界必须为真的事实）
        ↓  BindingSolver（仅 worldgen 执行一次）
    绑定快照（SavedData + versionHash）
        ↓
运行时只问：binding(blockItem) → ChemicalBinding
```

代码里**不得出现** `if (block == WATER)`，只允许 `binding(block).composition()`。

### 16.2 四类信息的分工

| 类别 | 是否进求解 | 说明 |
|---|---|---|
| **A 硬约束** | ✅ | 配方组成方程、世界特性锚点 |
| **B 信息提供** | ❌ | DataComponent、F3、声音、光照：只影响运行时，不影响"是什么" |
| **C 功能匹配** | ✅（软） | 食物/药水/植物的角色原型 |
| **D 返回契约** | — | 求解的输出，必须一次提交完整，禁止二次推导 |
| **E 不灾难** | ✅（事后审计） | 求解后的世界代谢体检 |
| **F 额外机制** | ❌ | 能量通道，只影响动力学 |

**红线**：B 类永远不参与求解。信息影响"发生什么"，不影响"是什么"。

### 16.3 A 硬约束：配方按类型分类，不逐条配置

| 配方类型 | 化学语义 | 约束 |
|---|---|---|
| `crafting_shaped/shapeless` | **纯拓扑装配**（不改元素） | 组成严格守恒，只允许重排 |
| `smelting / blasting / smoking / campfire_cooking` | 热转化 | 守恒 + 允许挥发损失（进大气=汇） |
| `stonecutting` | 机械分割 | 组成按比例缩放 |
| `smithing_transform / smithing_trim` | 固相重排 / 表面处理 | 组成守恒（trim 只改外观，不参与化学） |
| `crafting_special_*` | **硬编码逻辑**（盔甲染色、旗帜复制、书复制、烟花、地图、修复、盾牌纹饰、 tipped arrow） | 不作为组成约束来源，按 **opaque** 处理 |
| anvil / loom / grindstone / cartography | **不走配方系统**（硬编码） | 同理 opaque，除非另做 adapter |

**合成台因此不再是难点**：它被定义为"组成不变的拓扑操作"。

**注意**：上表中 `crafting_transmute / crafting_imbue / crafting_dye` 与 `brewing` 配方类型属于更高版本；1.21.1 尚未提供（见 §16.15）。

### 16.4 锚点（Anchors）：世界必须为真的事实

锚点约束的**主体是性质，不是物质**，所以每个世界的水不同，但"水灭火"永远成立。

| 锚点 | 约束形式 |
|---|---|
| 水能灭火 | 存在常见液体 W：吸热 / 高比热 / 非可燃 |
| 岩浆能点燃 | 存在常见高温相 M：能向可燃物注入 thermal ≥ 阈值 |
| 雷击是高能通道 | electrical 通道单 tick 可注入 ≥ X |
| 铜会氧化 | ΔG < 0 且 Ea > 常温 kT·N（允许但缓慢） |
| 铜可被雷击还原 | electrical 注入可越过逆反应 Ea |
| 打蜡可抑制 | 存在"覆盖层"使 Ea 抬升到常温不可越 |
| 冰会融 | 相变阈值与环境温度映射一致 |

**优先级**：锚点 > 配方 > 偏好。冲突必须记日志，不静默。

### 16.5 B 信息通道（只读，用于动力学与观测）

| 信息 | 用途 |
|---|---|
| DataComponent（`food` / `potion_contents` / `tool` / `max_damage` / `repairable` / `compostable` / `cooking_fuel`…） | 运行时识别物质与行为 |
| F3（群系温度、湿度、光照、坐标、维度） | 边界条件 |
| 振动频率（1–15，羊毛遮挡，紫水晶中继） | 🎯 **免费光谱仪**：反应可带频率签名，校准传感器+比较器即可"听"出反应类型 |
| 音符盒音色（由下方方块材质决定） | 材质族的免费分类器 |
| 天气 / 雷暴 | 能量注入与水循环 |

**由此得到的一条一致性**：羊毛既遮挡振动又隔热——**隔音材料即隔热材料**，不需要额外规定。

### 16.6 C 功能匹配：原型 + 必要条件

```
archetype: edible      requires [nutrient, non-toxic, soluble]   ranges energy ∈ [2,6]
archetype: medicine    requires [antidote] or [regenerative]
archetype: fiber       requires [skeletal] or [insulating]
```

- 求解成功 → 绑定；失败 → **opaque**（原版行为保留，但化学上惰性）
- 植物不是一种物质，而是"掉落物集合的约束"

### 16.7 D 返回契约

```
Binding {
  composition, compoundKey
  mass, meltingPoint, boilingPoint
  gibbs(T0), tags[], archetypes[]
  versionHash
}
```

**反查**（玩家合成的新物质能否成为原版物品）：仅在约束**唯一满足**时给物品形态，否则只存在于化学系统中。

### 16.8 E 不灾难：事后体检 + 修复回路

只靠公式设计压不住，必须在求解后检查世界代谢：

```
activityIndex = 「常见物质两两之间 ΔG<0 且 Ea < 常温阈值」的比例
target        = [0.02, 0.15]
```

- 过高（什么都会自发）→ 抬高 `Ea` 基座 / 降低活泼物质丰度 → 重解（有界迭代）
- 过低（死寂）→ 降低 `Ea` 基座 → 重解

**调系数，不改结论**——与 §15.5 的 `WorldTableFactory.generateHealthy` 是同一模式。

三道结构性保险：

1. **动力学冻结**：`Ea` 基座按世界温度阶梯标定 → 常温下大多数反应被冻住
2. **能量守恒的外泵**：只有火/雷/岩浆/光能抬 μ → 无外泵则梯度自然衰减
3. **产物移出**：逸散是汇（§15.14），开放系统不积压

**校准物**：铜氧化（4 阶段 / 打蜡抑制 / 斧刮可逆 / 雷击重置 + 连锁）是现成的"允许但缓慢且可逆"样本，用它锚定全世界的 `Ea` 与可逆性，比拍阈值可靠。

### 16.9 F 能量通道（统一，不逐机制特判）

```
Channel { id, unit, conversion, decay }
  thermal / kinetic / acoustic / radiant / electrical
```

反应只声明"需要某通道注入 ≥ 阈值"。于是"雷击/落地冲击/超声波/光照"都是同一个入口，新增机制只加通道。

### 16.10 求解流程

1. 由元素表构造候选化合物池（限量：单质 + 二元 + 少量三元）
2. 对每个 binding：先过硬约束（比例/区间/相态），命中集合为空则**降级 opaque**
3. 命中多个 → 按确定性排序取一（丰度 → 稳定性 → 索引）
4. 跑世界代谢体检；超区间则调全局标量重解（迭代上限，如 3 次）
5. 提交绑定 + `versionHash` 到 `SavedData`

**确定性**：所有采样用"上下文键哈希的独立 PRNG 流"，禁止顺序抽取（见 §12.5 #42）。

### 16.11 原版机制清单（24 条，编号固定）

**A 硬约束 / 锚点**

| # | 机制 | 我们拿到什么 |
|---|---|---|
| 1 | 配方类型（合成/熔炼/烟熏/切石/锻造/酿造） | 组成方程，按类型分类 |
| 2 | 熔炉燃料（burn time） | 能量密度 `eps` 的排序约束 |
| 3 | 水/岩浆互作用（黑曜石/圆石/玄武岩/刷石） | 淬冷相变锚点 |
| 4 | 铜氧化（4 阶段 + 打蜡 + 斧刮 + 雷击） | **全世界的 Ea 校准物** |
| 5 | 火焰蔓延（flammable / catches fire） | 可燃性 ⇒ `volatile` + `eps` |
| 6 | 硬度 / 爆炸抗性 | 材料强度 = 内聚度 + 键级 |
| 7 | 雪/冰/细雪 融化与冻结 | 相变阈值与环境温度对齐 |
| 8 | 堆肥（compostable 0–1） | 生物催化通道 + 时间 |

**B 信息 / 观测**

| # | 机制 | 我们拿到什么 |
|---|---|---|
| 9 | 振动系统（15 频率，羊毛遮挡，紫水晶中继） | 免费光谱仪 + 隔音=隔热的一致性 |
| 10 | 光照（方块/天空） | 辐射通道 + 植物生长 |
| 11 | 音符盒音色（由下方材质决定） | 材质族分类器 |
| 12 | 比较器信号 | 仪器读数输出，不做新 UI |
| 13 | F3 群系温度/湿度/高度 | 已用（环境 T/P/humidity） |
| 14 | 天气（雨灭火、炼药锅积水、雷暴） | 边界条件 + 水循环 |

**C 功能匹配**

| # | 机制 | 我们拿到什么 |
|---|---|---|
| 15 | 食物（nutrition/saturation/effect） | `edible` 原型约束 |
| 16 | 药水（`potion_contents` + 酿造链） | 效果 → tag 反向映射 |
| 17 | 植物 / 骨粉 | 营养循环；植物绑定"掉落物集合" |
| 18 | 生物掉落 | 有机化学原料来源 |
| 19 | 附魔 / 经验 / 青金石 | "催化剂 + 能量 + 载体"的现成隐喻 |

**D 动力 / 能量通道**

| # | 机制 | 通道 |
|---|---|---|
| 20 | 雷击 / 避雷针 | electrical（＋铜去氧化） |
| 21 | 坠落 / 铁砧 / 三叉戟 | kinetic |
| 22 | 爆炸 | kinetic + thermal |
| 23 | 岩浆 / 火 / 灵魂火 | thermal（已有热场） |
| 24 | 红石 / 信标 / 潮涌核心 | electrical / radiant |

### 16.12 1.21.1 的两个坑

- **燃料表**：1.21.1 仍由 `AbstractFurnaceBlockEntity` 硬编码，没有 `cooking_fuel` 组件。数据化需要 mixin 读取，或维护 datapack 等价表并做版本校验。
- **酿造配方**：需确认 1.21.1 是否已完全数据驱动；否则同样维护等价表。

### 16.13 推进顺序

1. **#9 振动**（发现通道，白送，且验证 `insulating` 一致性）
2. **#4 铜氧化**（E 的校准参照物）
3. **#1 配方分类**（硬约束骨架，决定合成台定义）
4. **#2 燃料表**（能量输入来源，先解决 1.21.1 的坑）

**待定**：合成台是否正式定义为"组成不变的拓扑操作"（当前倾向：是）。

### 16.14 酿造：现成的 C 类功能数据集

酿造是**唯一自带"物品 → 效果"映射表**的原版机制，正好用于校准 C 类功能匹配。

| 角色 | 物品 | 作用 |
|---|---|---|
| 基液 | 水瓶 + 下界疣 | → 粗制药水（一切效果的入口） |
| 修正（时长） | 红石 | 延长持续时间 |
| 修正（强度） | 荧石粉 | 提升等级 |
| 修正（腐化） | 发酵蜘蛛眼 | 反转/改写效果 |
| 相态 | 火药 / 龙息 | 喷溅 / 滞留 |
| 效果剂 | 糖→速度、蛛眼→中毒、恶魂之泪→再生、岩浆膏→抗火、河豚→水下呼吸… | 直接给效果 |

其他事实：每次 400 tick，烈焰粉可支撑 20 次；**原版不提供酿造配方书**（天然不泄题）。

**一致性校验（可写成测试）**：

```
∀ 原版药水配方 (ingredient → effect):
    effect ∈ effects(binding(ingredient).tags())
```

即"中毒"必须来自绑定物的 `toxic` 标签，"再生"来自 `regenerative/nutrient`，"抗火"来自 `insulating/inert`。**推不出来就说明绑定或标签系统有问题**，这是免费的回归测试。

### 16.15 版本事实：wiki 当前版 ≠ 1.21.1

wiki 已到 26.x，以下差异必须在实现前确认，否则会照抄不存在的 API：

| 能力 | 1.21.1 | 更高版本 |
|---|---|---|
| 配方类型 | `crafting_shaped/shapeless`、`crafting_special_*`、`smelting/blasting/smoking/campfire_cooking`、`stonecutting`、`smithing_transform/trim`、`crafting_decorated_pot` | 新增 `crafting_transmute / crafting_imbue / crafting_dye`，移除部分 `crafting_special_*` |
| 酿造 | **硬编码**（`PotionBrewing`），无 `minecraft:brewing` 配方类型 | 有 `minecraft:brewing` 配方类型 |
| 燃料 | **硬编码**（`AbstractFurnaceBlockEntity`），无 `cooking_fuel` 组件 | 有 `cooking_fuel` / `brewing_fuel` 组件 |
| 配方书 | 酿造无配方书；合成/熔炉有 | 同 |

**含义**：predefine 的"约束来源"在 1.21.1 上有三块必须自建等价表（燃料、酿造、special 配方），并加**版本校验**：版本不匹配时拒绝加载等价表，而不是静默用错数据。

### 16.16 铜氧化：现成的"慢反应"数学结构

原版给出的是一套完整参数，不需要我们发明：

| 项 | 值 |
|---|---|
| 随机 tick 进入"预氧化"的概率 | `64/1125`（≈ 每分钟 5%，平均 20 分钟） |
| 判定半径 | 4 格（曼哈顿距离） |
| 邻居规则 | 附近有更低氧化阶段 → 本 tick 不氧化 |
| 传播概率 | `m·c²`，其中 `c=(b+1)/(a+1)`，`a`=附近未打蜡铜总数，`b`=其中阶段更高者 |
| 修正 `m` | 未氧化 0.75，其余 1.0 |
| 打蜡 | 完全冻结 |
| 斧刮 | 每次降一级（先去蜡） |
| 雷击 | 被击中的直接清零；额外 3–5 条随机游走，每步 1–8 段、每段在 3×3×3 里取 10 块，最多影响 40 块 |
| 铜灯亮度 | 15 / 12 / 8 / 4（按阶段） |

**三个可复用的结构**：

1. **阶段化**：反应不是一次完成，而是 4 级慢变量 → 天然对应我们的"亚稳态 + 缓慢演化"
2. **邻居比例阈值**：`(b+1)/(a+1)` 的平方 → 这是标准的**成核/传播**模型，可直接搬到结晶、聚合、腐蚀
3. **抑制 / 逆转 / 能量重置**：打蜡（抑制）、斧刮（逆转）、雷击（能量重置）→ 正好对应我们 Ea 抬升、逆反应通道、electrical 通道

**结论**：把"铜氧化曲线"作为世界生成后的**校准物**——求解器只需保证"氧化类反应"落在这条曲线的邻域，而不是凭空定阈值。

### 16.17 音符盒：材质分类器 + 频率→颜色坡

| 事实 | 数值 |
|---|---|
| 乐器（由**下方方块材质**决定） | 16 种：bass / snare / hat / bell / flute / chime / guitar / xylophone / iron / … |
| 音高 | 每乐器 25 级（0–24），共 400 个音 |
| 音高公式 | `pitch = 2^((n−12)/12)` |
| 传播距离 | 48 格 |
| 粒子颜色 | 音高对应一条完整色带（`#59E800 → #5900E8 → …`） |

**用法**：反应签名 = `(instrument, pitch)`。

- `instrument` 来自**材质族**（金属 / 木 / 沙 / 玻璃 / 石 / 羊毛…）→ 天然的"物质类别"分类器
- `pitch` 是**连续量**（0–24）→ 可直接映射 ΔG 或 Ea 的强度
- 粒子颜色坡 → 不需要新 UI 就能"看见"反应强弱

这把"发现"变成原版物理解谜：**在样品下方放音符盒，敲一下，听音色 + 看颜色**。

### 16.18 三个可直接借用的原版数学结构

| 结构 | 出处 | 复用到 |
|---|---|---|
| 邻居比例阈值 `m·((b+1)/(a+1))²` | 铜氧化 | 成核 / 结晶 / 聚合 / 腐蚀传播 |
| 离散频率 1–15 + 羊毛遮挡 | 振动 | 反应签名；隔音=隔热的天然一致性 |
| 25 级音高 + 颜色坡 | 音符盒 | ΔG / Ea 的连续可视读数 |

### 16.19 绑定 = 多投影合成的固定点

不给物品配"总表"，而是让**多个独立投影**各自给出约束与分数，绑定是它们的合成结果。

| 投影 | 数据来源 | 提供什么 |
|---|---|---|
| P1 材质族 | item/block tag（`#minecraft:logs`、`#c:ingots`…） | 同族共享绑定，避免逐物品爆炸 |
| P2 功能组件 | DataComponent（`food` / `tool` / `cooking_fuel` / `potion_contents` / `max_damage` / `repairable`…） | 功能必要条件（可食、可燃、可锻） |
| P3 配方图 | 配方 JSON（组成方程） | 组成守恒与相对比例 |
| P4 方块属性 | hardness / blast resistance / flammable / light | 物理性质区间 |
| P5 世界事实 | 水、岩浆、雷击、铜氧化 | 锚点（见 §16.20） |
| P6 贡献 | `binding/contributions/*.json` | 物理输出（热、光、声、电），分 reservoir / process |

**合成规则**：

```
候选集  = ∩ 各投影的硬约束
得分    = Σ 各投影的软偏好 + 稳定性先验
binding = argmax(得分)，平局按确定性排序
```

**涌现点**：没有"物品 → 物质"的总表；只有若干投影。新增一个投影（datapack 加一个 tag、一条配方、一个组件）会自动改变所有相关绑定，不改代码。

### 16.20 锚点 = 惊喜最小化（不是硬规则）

"以游戏为主"意味着目标不是"化学绝对自洽"，而是**玩家不觉得违和**。

| 可观测轴 | 玩家感知来源 | 绑定物预测值 |
|---|---|---|
| 相态 | 方块/流体/物品形态 | 标准态相态 |
| 可燃 | `flammable` tag、能否被点燃 | `volatile` + `eps` |
| 可食 | `food` 组件 | `edible` 原型 |
| 导电 | 红石相关、`conductive` | `conductive` tag |
| 硬度 | 挖掘时间、`hardness` | 内聚度 + 键级 |
| 毒性 | 药水效果、伤害 | `toxic` tag |
| 发光 | `light` 等级 | `luminescent` |

```
surprise(binding) = Σ_i  w_i · |predicted_i(binding) − perceived_i(vanilla)|
```

求解目标：**min(约束违反) + λ·surprise**。

于是"水灭火"不需要写成规则：水的 perceived 是**不可燃的一般液体**，求解器自然会给它不可燃、高比热、液相的绑定——**锚点从感知里长出来，不是贴上去**。

**硬锚点**（仍需少量，防玩家彻底失去锚感）——建议只保留 4 条：

1. 水不可燃（不能被点燃）
2. 岩浆能点燃可燃物
3. 雷击是 electrical 高能通道
4. 冰的相变阈值与环境温度一致

### 16.21 每个物质都有 tooltip（GT 式）

物质不需要"物品"形态，但**绑定物与玩家合成的化合物都要能看**。

| 字段 | 未发现时 |
|---|---|
| 组成 / 式 | 银河字母 |
| 相态、质量、熔沸点 | 银河字母 |
| tags / 原型 | 银河字母 |
| 已确认读数（ΔG、Ea） | 只显示测过的，未测显示 `?` |

发现状态门控属 predefine 之后的话题（Q3），见 §17。

### 16.22 原子化与特例：引擎不认名字

**原则**：求解器里没有"水"、"岩浆"、"可燃"这些词，只有**原语类型**。规律与特例都是 datapack 里的原子条目。

引擎提供的原语（注册表，写死但极简）：

| 类别 | 原语 |
|---|---|
| 投影类型 | `tag_projection` / `component_projection` / `recipe_projection` / `block_property_projection` / `world_fact_projection` |
| 约束类型 | `has_tag` / `lacks_tag` / `ratio` / `range` / `phase_is` / `mass_order` / `not` / `all_of` / `any_of` |
| 评分项 | `observable`（轴 + 权重）/ `stability_prior` / `abundance` |
| 贡献类型 | `heat` / `light` / `acoustic` / `electrical`（每个都可 `reservoir` 或 `process`） |

数据文件（全部可改，代码不感知内容）：

```jsonc
// data/elesora/binding/observables.json   —— 规律：哪些轴影响"惊喜"
{
  "observables": {
    "phase":     { "weight": 1.0 },
    "flammable": { "weight": 1.4 },
    "edible":    { "weight": 1.2 },
    "hardness":  { "weight": 0.6 }
  }
}
```

```jsonc
// data/elesora/binding/anchors/water_not_flammable.json   —— 特例：一条原子锚点
{
  "id": "elesora:water_not_flammable",
  "mode": "hard",
  "when":    { "type": "elesora:target_tag", "tag": "#minecraft:water" },
  "require": [ { "type": "elesora:lacks_tag", "tag": "volatile" } ]
}
```

```jsonc
// data/elesora/binding/projections/planks_family.json   —— 一条原子投影
{
  "id": "elesora:planks_family",
  "type": "elesora:item_tag",
  "tag": "#minecraft:planks",
  "share_binding": true
}
```

规则：

- **代码里不出现任何具体方块/物品/物质名**，只出现类型注册表
- **硬锚点不是代码里的常量**，是 `mode: "hard"` 的数据条目
- **权重不是代码里的魔法数**，是 `observables.json` 的一行
- 删掉一条 JSON = 删掉一条规律/特例，不需要重新编译

**由此得到的自检**：新增一个群系、一种材料、一条反应，只应该新增 JSON；如果必须改 Java，说明原语不够原子，回来补原语而不是加分支。

### 16.23 贡献：reservoir vs process

"把方块放在那里"不等于"它在反应"。贡献必须区分两类：

| 类型 | 含义 | 例子 |
|---|---|---|
| `reservoir` | 物质本身是热/能库，放置即生效 | 岩浆、岩浆块 |
| `process` | **只有处于活动状态才输出**，停止即归零 | 熔炉 `lit=true`、营火 `lit=true`、燃烧中的火 |

```jsonc
{
  "id": "elesora:heat_blast_furnace",
  "type": "elesora:heat",
  "mode": "process",
  "blocks": ["minecraft:blast_furnace"],
  "state": { "lit": "true" },
  "outputs": { "power": 55.0, "falloff": 2.0 }
}
```

校验器强制：`process` 贡献**必须**声明它所依赖的活动状态（`state` 非空），否则拒绝加载。
合并语义：同类型多条目命中时取 `max(power)`、`max(falloff)`，保证确定性。

### 16.24 环境档案也进数据

`AmbientSampler` 原本按维度名写死（下界 1.45 / 末地 0.60 / "reducing"），已移出：

```jsonc
// data/elesora/world/ambient.json
{
  "altitude_factor": 0.35,
  "min_pressure": 0.15,
  "fallback": { "pressure": 1.0, "atmosphere": "oxidizing" },
  "dimensions": {
    "minecraft:the_nether": { "pressure": 1.45, "atmosphere": "reducing" },
    "minecraft:the_end":    { "pressure": 0.60, "atmosphere": "delocalized" }
  }
}
```

代码里不再出现任何维度名；新增维度只加一行 JSON。

- 容器归属同样数据化：

```jsonc
// data/elesora/world/containers.json
{ "containers": { "minecraft:furnace": "FURNACE", "minecraft:soul_campfire": "CAMPFIRE" } }
```

  `ContainerResolver` 现在只做"查表 → `ContainerKind`"，代码里没有任何方块名；未知 id 返回空（降级为普通方块），未知 kind 名由 `validate()` 报错。
  `ContainerKind` 枚举本身仍是引擎原语（边界参数、温度系数），但**哪个方块是哪个容器**完全由数据决定。

**顺带审计结论**：等离子体阈值本来就是规则驱动的（`plasma_base + energy·plasma_energy`，来自 `thermodynamics.json`），四相集合是引擎原语，不算特判。

### 16.25 渲染调色板也外置

`assets/elesora/palette.json`（客户端资源，不是 datapack）：

```jsonc
{
  "phase_colors": { "solid": "#3E5C76", "liquid": "#2E6F95", "gas": "#356B6B", "plasma": "#6B3E8E" },
  "element": { "hue_affinity": 0.137, "saturation_base": 0.32, ... },
  "bond": { "hue_base": 0.52, ... },
  "atom": { "min": 0.42, "max": 1.10, "valence_lift": 0.06 }
}
```

- `PaletteReloadListener`（`RegisterClientReloadListenersEvent`）加载；缺失或解析失败回落 `Palette.DEFAULT`
- `ElementColor` / `AtomRadius` 只读系数，不再有魔法数
- 两个 Screen 的相态颜色统一走 `PhasePalette.color(phase)` → **单一来源**，不再各写一份
- 证据：`PaletteTest` 4 项——随包调色板解析、`PhasePalette` 与调色板同源、改系数确实改变颜色、半径落在配置区间

### 16.26 隔热：结构决定，密度与熔点是旁证

物理上真正决定隔热的是**孔隙率** `φ` 与固体骨架导热，不是质量：

```
k_poro = k_solid · (1 − φ)^1.5 + k_gas · φ
```

> 这是本项目的**孔隙率经验混合**（指数 1.5 为经验值，代码 `InsulationModel.porosityConductivity`），不是 Maxwell / Maxwell–Eucken 有效介质公式，文档与日志都不要按后者称呼它。

| 量 | 关系 | 说明 |
|---|---|---|
| 孔隙率 φ | **主因** | 同样物质、不同结构 → 隔热性相反（雪 vs 压实冰） |
| 密度 | 旁证 | 与 φ 反向相关但不等价 |
| 熔点 | **同源不同果** | 两者都来自晶格强度，所以相关，但不能互作输入 |
| 晶格/键型 | 底层量 | 决定 `k_solid`；离域、强键 → 高导热 |

实现：

- `InsulationModel.effectiveConductivity(k_solid, φ)` 是引擎原语（纯函数，可测）
- 数据只提供 `k_solid` 与 `φ`（材质事实）；未接材质绑定前，`φ` 按方块 tag 给近似值
- `#elesora:insulating` tag 是 **MVP 代理**，等 material binding 落地后改为由结构推导（孔隙、环/网比例）
- 证据：`InsulationModelTest` 4 项——致密体保持导热、孔隙降低导热、同物质不同结构结果不同、孔隙率被夹紧

### 16.27 组成分配：每个物品先有一个"化学身份"

`CompositionSolver` 现在真的给每个 family 分配组成，不再全是 opaque。

```
family = 命中的第一条投影 id（如 elesora:planks_family），否则目标 id 本身
seed   = worldSeed ⊕ hash(family)
候选   = 单元素 1..4 原子 ∪ 双元素 a,b∈1..3 且总数 ≤4
过滤   = CompoundGenerator.validComposition（价键可行性）
选择   = 从 hash 起点轮转，取第一个可行候选
```

性质：

- **确定性**：同 world、同 family 永远同一组成（缓存于 `CompositionSolver`）
- **family 共享**：`#minecraft:planks` 里的所有木板共用一份组成
- **可验证**：候选必须通过价键可行性，不会分配出"连不起来"的组成
- **被投影驱动**：投影可带 `profile`（目标轴值），选择改为
  `score = Σ |mean(axis) − target|`，同分用 hash 抖动打破 -->
  例：`#minecraft:planks` 目标 `reactivity 6.5`，`#minecraft:wool` 目标 `reactivity 2.0`，
  所以两种材质拿到的是"活泼"和"惰性"两类组成，而不是随机撞出来的

标准质量直接由组成推出：

```
mass = Σ count_i × (10 + 2·cohesion_i)
```

命令输出：

```
binding minecraft:oak_planks family=elesora:planks_family formula=E2F mass=41.80 opaque=false
```

**已知局限**（下一层才做）：

- `profile` 目前只能表达 `cohesion / reactivity / energy / affinity / valence` 五个轴的**目标均值**
- 组件（P2）、配方（P3）、方块属性（P4）已在后续实现中接入（见 §16.29）；`profile` 仍只表达五个轴的目标均值
- 质量单位沿用 `CompoundGenerator` 的任意单位（10 + 2·cohesion），不是克

- 证据：`CompositionSolverTest` 7 项——每个 family 都有组成、确定性、不同 family 不塌缩、质量为正、空表安全、**profile 确实改变选择**、带 profile 仍保持可行

### 16.28 绑定数据的语义：对齐原版 datapack

**目录结构**（与 `recipe/`、`loot_table/` 同构：一个条目一个文件）：

```
data/elesora/binding/projections/<id>.json
data/elesora/binding/anchors/<id>.json
data/elesora/binding/contributions/<id>.json
```

**覆盖规则**（已实现）：加载走 `ResourceManager.listResourceStacks`，同一路径取**栈顶**资源，即高优先级数据包覆盖低优先级。
玩家把同名文件丢进自己的 datapack，就替换掉 mod 默认条目——与原版配方/战利品表一致。

**单件配置（复刻 blockstate/model 约定：路径 = id）**：

```
data/elesora/binding/items/<namespace>/<path>.json
  例：binding/items/minecraft/stone.json  →  minecraft:stone
```

```jsonc
{ "family": "elesora:stone_family", "profile": { "cohesion": 8.0, "reactivity": 2.0 } }
```

**优先级链**：

```
1. binding/items/<id>.json     ← 单件覆盖，玩家可直接加
2. 命中的投影（tag → profile）
3. 没有任何证据                → opaque（不给组成）
```

文件里不写 `id`，id 由路径决定；同名文件按包优先级覆盖，天然支持 merge/replace。

**复杂逻辑不进 JSON**：JSON 只写 `"type": "elesora:xxx"` 引用内建原语，算法在 codec 后面：

```jsonc
{ "id": "elesora:recipe_graph", "type": "elesora:recipe_projection", "root": "#minecraft:logs" }
```

**待实现**：列表型文件（`contributions`）内部的 `"replace": true` 合并语义（当前是包级覆盖 + 全部追加）。

### 16.29 深度融合的数据源清单

| 源 | 用途 | 状态 |
|---|---|---|
| item / block tag | family 归属 + profile | 已用 |
| **block properties**（hardness / blast / flammable / light） | L3：无 tag 方块的 profile 约束 | 已用（`binding/block_property` + `binding/generated/block_properties.json`） |
| **data components**（`food` / `tool` / `max_damage` / `potion_contents` / `compostable` …） | P2：功能必要条件 | 已用（`ItemFeatures`、`FoodSystem`、`ContainerView`） |
| **recipes**（shaped / shapeless / smelting / stonecutting / smithing） | L2：组成沿配方图传播 | 已用（`RecipeGraph` / `Conservation`） |
| 酿造（1.21.1 硬编码） | 功能一致性校验 | 待接 |

**覆盖率度量**：`/elesora binding stats` 遍历全部物品，输出 `已绑定/总数 + 耗时`，作为 Phase A 的验收基线。

### 16.30 调试绘制（独立系统，暂缓）

世界内可视化（enclosure / 温度 / 压力 / system / gas）属于**另一个系统**。当前已实现 `/elesora field debug` 的 HUD 文本读数；完整的世界内线框/包围盒绘制未做。

### 16.31 Phase A v1：配方族传播（已落地）

**不推导化学式，先推导"同一物质"**：如果一条配方的所有输入已经属于同一族，且产物唯一，则产物并入该族。

```
repeat until stable (<= 8 passes):
  for each recipe:
     inputs 的有效族集合 = { find(item) for item in ingredients }
     output = result item
     if 集合大小 == 1 且 output 非空:
        union(output, that root)
```

- tag 形式的输入（如 `#minecraft:planks`）会展开成多个物品；只要它们已在同一族就照常合并
- 多输入且族不同的配方（蛋糕、工具）**不合并**——那是混合物，交给化学，不交给配方
- 根取字典序最小 id，保证确定性

**结果（服务器日志实录）**：

```
recipe families: 697 items in 259 groups
binding coverage: 697/1335 items (52%) in 55ms
```

对比 Phase A 之前：

| | 覆盖率 | 耗时 |
|---|---|---|
| 只有 3 条 tag 投影 | 68/1335（5%） | 26ms |
| + 配方族传播 | **697/1335（52%）** | 55ms |

**未覆盖的 48%** 主要是：无配方物品（生物掉落、创造专属）、多输入混合物、以及"配方在两个不同族之间"的物品。下一步由 L3（方块属性）与 P2（组件）补。

### 16.37 新原语：Bundle（混合物）

**单一物质只是 Bundle 的退化情形**，不新增第二套模型：

```
Bundle   = { substance_i : f_i }，Σf_i = 1
物质     = Bundle{f: 1}
m(bundle)= Σ f_i · m_i
S_mix    = −R · Σ f_i ln f_i        （已有 §11.1 的混合熵）
```

- **化合物**（chemical）：一张图，原子成键
- **混合物**（physical）：多个物质，**无键连接**，只能物理分离

这条区分是整个体系缺的最后一块地基：没有它，矿石、生物质、合金、蛋糕都无法表达。

**分离 = Bundle 的逆运算**：按相/溶解度/沸点把 `f_i` 拆开，正是 §5 多相系统的数据形态。

### 16.38 ignore：排除断言

- 原语：`excluded(item)`（tag 或单件文件）
- 推导校验：`unobtainable = 无配方输出 ∧ 无战利品来源 ∧ 无方块形态`
- 冲突策略：**作者 tag 优先**；推导结果只用于审计日志（"你排除的 X 其实有配方"）
- 覆盖率口径：`bound / (total − ignored)`

### 16.39 矿石：Bundle{矿物, 脉石}

```
ore = (1 − g)·mineral + g·host
```

| 分量 | 证据来源 |
|---|---|
| `mineral` | 该矿石熔炼产物所在的族（配方证据：矿石 → 金属） |
| `host` | 方块 tag / 岩石族（stone / deepslate / netherrack） |
| `g`（脉石比例） | 数据，按矿石家族 |

**关键推论**：熔炼的 `retention` 不再是一个拍出来的常数，而是 **`1 − g`**。
于是"熔炼失重"从矿石自身推导出来，`world/mass.json` 里的 `smelting: 0.55` 可以删掉。

未来的粉碎/水洗/磁选，就是"把 `g` 从 bundle 里移走"，不需要新机制。

### 16.40 生物学系统：三元 Bundle

植物与生物掉落统一为：

```
biomass = f_water·solvent + f_fiber·skeleton + f_func·function
```

| 类别 | f_water | f_fiber | f_func | 证据 |
|---|---|---|---|---|
| plant | 0.6 | 0.3 | 0.1 | `#minecraft:flowers` 等 |
| meat | 0.7 | 0.2 | 0.1（常带 toxic） | 实体掉落表 |
| bone | 0.1 | 0.85 | 0.05 | 掉落表 |
| leather/fiber | 0.2 | 0.7 | 0.1 | tag |

- 比例进数据；**类别由 tag / 掉落表判定**
- 腐烂 = 溶剂蒸发 + 骨架保留；堆肥 = 同上；燃烧 = 挥发分（function + 部分溶剂）

### 16.41 角色解析（解决 SolventModel 遗留问题）

三个角色**不是名字，是约束查询**，每世界解一次并存入快照：

| 角色 | 约束（数据可改） |
|---|---|
| solvent | 标准态液态 ∧ 高极性 ∧ 低内聚 |
| skeleton | 高内聚 ∧ 高价 ∧ 倾向成网 |
| function | 命中 `nutrient` / `toxic` / `medicinal` / `catalytic` 标签 |

- 求解方式与绑定器相同：候选 + 约束 + 确定性排序
- 解不出来 → 该角色为空，生物质退化为 opaque（而不是硬挑一个 valence==1 的元素）
- 结果存 `SavedData`（世界事实），所有生物质共用，保证一致

**这正好替换掉 `SolventModel` 的 `valence==1/2` 特判**：同样是"每世界选一个溶剂"，但由约束求解产生，而不是按价数硬挑。

### 16.42 统一抽象：Formulation（配方体）

溶液、熔液、合金、食物、药水、植物，全部是同一个结构的四种投影：

```
Formulation {
  medium    : 物质           // 介质：水 / 金属基体 / 生物质基体 / 溶剂
  actives   : [(物质, f)]    // 活性组分与分数，Σf ≤ 1
  state     : 介质态         // 液态(溶液) / 熔融(熔液) / 固溶(合金) / 生物质
  responses : 每条响应曲线的参数（数据）
}
```

**溶液 vs 熔液不是两种机制**，而是同一个 `Solubility(T, x)` 在"介质是常温液体"和"介质是熔体"两种状态下的取值：

```
x_sat(T) = exp(−ΔH_mix / (R·T)) · …
x > x_sat  →  过饱和析出（x_sat 是溶解度线，不是 binodal；binodal 由 μ_i(x) 公切线给出，口径见 `ONTOLOGY.md §9`）
```

## 四种系统的响应曲线

| 系统 | 介质 | 活性组分 | 响应曲线（数据参数） |
|---|---|---|---|
| **合金** | 基体金属 | 合金元素 | 硬度：中间比例**峰值**；导电：**渗流阈值**；熔点：**共晶凹陷** |
| **食物** | 生物质 | nutrient / toxic | 营养线性 + **饱和上限**；毒性有**阈值**；拮抗（antidote） |
| **药水** | 溶剂 | effect 物质 | 剂量 → 强度/时长，**非线性**；腐化 = 反向 |
| **植物** | 生物质 | 功能物 | 同食物，但**按器官分多份**（叶/种/纤维各是一个 Formulation） |

**植物为什么单列**：它不是一种配方体，而是**一组**配方体（器官），共享同一个世界角色解析结果。所以植物 = `List<Formulation>`。

## 涌现性检查

| 检验 | 结果 |
|---|---|
| 合金硬度峰 | 由晶格错配惩罚产生，不是查表 |
| 导电跃变 | 渗流阈值，纯数学 |
| 药水强度 | 剂量曲线，不是固定值 |
| 食物中毒 | 毒性分数 × 阈值，不是"这是毒物" |
| 植物 | 多器官共享角色，不是每个物种写一条 |

**没有新引擎**：Formulation 只是 Bundle + 分数 + 响应曲线 + 交互矩阵；新增系统 = 新增曲线参数，不改代码。

### 16.43 展示层：领域视图（data-declared）

**绑定是数据，展示是投影。** 不同板块显示不同字段，但不写分支——引擎只提供**查询原语**，视图由数据声明。

```jsonc
// data/elesora/display/ore.json
{
  "id": "elesora:display_ore",
  "match": { "tag": "#elesora:ores" },
  "fields": [
    { "query": "fraction_by_role", "role": "mineral", "label": "codex.field.mineral", "format": "substance" },
    { "query": "fraction_by_role", "role": "gangue",  "label": "codex.field.gangue",  "format": "percent" },
    { "query": "reduction_yield", "label": "codex.field.yield", "format": "decimal" }
  ]
}
```

**查询原语（引擎侧，极少）**：

| 原语 | 语义 |
|---|---|
| `fraction_by_role(role)` | Bundle 里该角色的分数 |
| `dominant_substance` | 分数最大的物质 |
| `mass` / `phase` | 已有 P2/P3 |
| `reduction_yield` | 熔炼可回收比例（= `1−g`） |
| `response(axis)` | 剂量曲线在给定分数下的输出 |

## 两块板块的字段

**矿石（实用性：我能提炼出什么）**

| 字段 | 显示 |
|---|---|
| 携带矿物 | 物质名 + 颜色 |
| 脉石比例 | 进度条 / 百分比 |
| 可提炼量 | `1−g`，以及"需要还原剂" |
| 伴生 | 若 Bundle 有微量第三相，显示"伴生：X 2%" |

**食物 / 药水（实用性：它对我做什么）**

| 字段 | 显示 |
|---|---|
| 营养 / 毒性 | 两条互相拮抗的条 |
| 效果 | 效果名 + 剂量曲线给出的强度/时长 |
| 腐化/拮抗 | 若与已有 tag 冲突，显示"被抵消" |

**通用物品**才回到 `式 / 质量 / 相态`。

## 为什么这是涌现的

- 引擎不知道"矿石"这个词：它只会执行 `fraction_by_role`
- 视图文件决定"显示什么、怎么称呼"
- 新增板块 = 新增一个 `display/*.json` + 可能的查询原语，不改展示代码

## 需要确认

1. **查询原语就这 6 个**（fraction_by_role / dominant / mass / phase / reduction_yield / response），够不够？
2. **display 模板同时驱动 tooltip 与图鉴页**（同一份数据），可以吗？
3. 矿石的"伴生相"要不要现在就表达（Bundle 允许任意多相，但矿石数据先只给两相）？

### 16.44 结构态：同物质、不同结构（新增第四轴）

到目前为止身份是 `(组成, 图结构)`。但石头/玻璃/沙/水晶**组成相同、图结构也相同**，差别在**介观结构**：

| 结构态 | 形成条件 | 性质后果 |
|---|---|---|
| `amorphous`（玻璃态） | 快速冷却，来不及成核 | 透明、脆、各向同性、熵高 |
| `polycrystal`（多晶） | 慢冷，大量晶核 | 坚硬、有晶界、易沿界断裂 |
| `single_crystal`（单晶） | 极慢冷 + 有序 | 解理、各向异性、低熵 |
| `granular`（颗粒） | 机械破碎 | 高比表面积、低内聚、反应快 |
| `fibrous`（纤维） | 定向生长/拉伸 | 高抗拉、低抗压、隔热 |

**判定不查表**，由**冷却速率**与**成核率**的比值决定：

```
Da = 冷却速率 / 成核速率
Da ≫ 1 → amorphous；Da ~ 1 → polycrystal；Da ≪ 1 → single_crystal
机械处理 → granular / fibrous
```

所以：**水浇岩浆 = 淬冷 = 玻璃态（黑曜石）**，**自然冷却 = 多晶（石类）**，**粉碎 = 颗粒（沙）**。
同一物质，结构不同，性质不同——这不是四套系统，是同一个 `structure` 字段。

性质映射（P2 层，数据系数）：

```
transparency ∝ (1 − crystallinity)
hardness     ∝ crystallinity × bondEnergy
porosity     ∝ granularity
cleavage     ∝ single_crystal
```

### 16.45 炉子与温度：容器只提供边界

**三层职责**（与 §15.11 一致，补上"器壁"）：

```
T_fuel       燃料决定（温度阶梯）
T_max        器壁材质决定：min(T_fuel, T_refractory)
T_effective  T_max × (1 − loss(壁厚, 隔热性)) × 容器系数
```

- 熔炉/高炉/烟熏炉**不新增方块**，先把化学跑在它们上面
- 但合金需要 >1000K，原版燃料到不了 → 需要"窑"这一档

**新材质炉子的三种走法**：

| 方案 | 做法 | 评价 |
|---|---|---|
| A 不加方块 | 只用熔炉/高炉，靠燃料 | 简单，但把合金卡死 |
| **B 通用窑（多格结构）** | 玩家用任意耐火方块围成窑，`T_max = min(壁材熔点)` | ✅ 推荐：器壁材质天然决定温度上限，无需逐材质出方块 |
| C 逐材质生成炉子 | 每种耐火材料一个方块 | 物品爆炸，且是"写死升级线" |

B 的涌现性最好：**能不能炼合金，取决于你用什么材料砌窑**——这本身就是一个发现循环。

### 16.46 熔岩是什么

```
lava = melt(host_rock)，T > T_m(host)，含溶解的矿物
```

- 身份：仍然是那个岩石物质，只是**熔融态**
- 热贡献：`reservoir`（自身温度高）
- 冷却：按 §16.44 的 `Da` 决定结构
  - 水淬 → `amorphous`（黑曜石类比）
  - 慢冷 → `polycrystal`（石类）
  - 因此原版"水+岩浆=黑曜石/圆石"不需要配方，是**同一物质的两种结构态**

**顺带**：岩浆里溶解的矿物，未来就是"岩浆湖附近矿脉富集"的化学解释。

### 16.47 无机非金属：一个物质，多个结构

| 原版物 | 我们的解释 |
|---|---|
| 石头 / 深板岩 | 同一岩石物质的 `polycrystal`，只是 host 不同 |
| 圆石 | 同一物质的 `granular`（破碎后重聚） |
| 沙 | 同一物质的 `granular`，粒度更细 |
| 玻璃 | 石英类物质的 `amorphous`（加助熔剂降低熔点后急冷） |
| 水晶/紫水晶 | `single_crystal` |
| 陶/砖 | 黏土类物质烧结后的 `polycrystal` |

于是"玻璃/石头/沙子"不是三个系统，是**同一个物质 + 结构字段**。
玻璃的透明不是写死的标签，是 `crystallinity ≈ 0` 的直接后果。

### 16.48 已确认（2026-12-10）

| # | 决定 |
|---|---|
| 1 | **ignore 双轨**：作者 tag `#elesora:binding_ignored` 为准，`unobtainable` 推导只做审计；覆盖率分母扣除 ignored |
| 2 | **Bundle 是一等原语**：单一物质是 `{f:1}` 退化；化合物=成键图，混合物=无键集合；**分离 = Bundle 的逆运算** |
| 3 | **矿石 = (1−g)·mineral + g·host**；`mineral` 是"金属 + 阴离子"的化合物（不是单质）；**熔炼 retention = 1−g**，删掉 `mass.json` 的 smelting 常数 |
| 4 | **不改原版矿脉生成**；矿石携带哪个元素**每世界可解** |
| 5 | **合金 = 溶液**；稳定合金 = `ΔG_mix<0` 且性质出现极值；只对有极值的组合生成物品 |
| 6 | **生物学 = 三元 Bundle**（溶剂/骨架/功能）；角色每世界约束求解并存 `SavedData`，解不出即 opaque（替换 `SolventModel` 的价数特判）；**实现推迟** |
| 7 | **Formulation 统一**溶液/熔液/合金/食物/药水；植物 = `List<Formulation>`（**推迟**） |
| 8 | **展示层 = 查询原语 + 数据视图**；矿石与食物/药水走各自实用字段，通用物品才显示式/质量/相态 |
| 9 | **结构态**是 `Binding` 字段：`amorphous/polycrystal/single_crystal/granular/fibrous`，由 `Da = 冷却速率/成核速率` 判定 |
| 10 | **炉子三层职责**（燃料 → 器壁 → 化学）；原版炉保留；高温柔性升级用**通用多格窑**，`T_max = min(壁材熔点)` |
| 11 | **熔岩 = 岩石熔体 + 溶解矿物**（Bundle）；冷却按 `Da` 定结构，水淬→非晶、慢冷→多晶 |

**仍待办**：S7 掉落表、R3/R6 度量、植物系统、Bundle 落地（下一步）。

### 16.55 绑定覆盖率里程碑（2026-12-10）

| 证据源 | 新增 | 覆盖率 |
|---|---|---|
| tag 投影（S1） | 68 | 5% |
| 配方族传播（S2） | +629 | 52% |
| Bundle 接线 + 单件文件 | +15 | 55% |
| 方块属性（S3） | +363 | 79% |
| 实体掉落（S7） | +17 | 81% |
| 全量战利品 + 推导 ignore | -4 / 分母 -134 | 89% |
| 配方 JSON 结果 + 战利品 tag 展开 | +31 | 90% |
| 世界物件 profile（`binding/objects.json`）+ 战利品输入种子 | +9 | 98% |
| 空槽修正（`ShapedRecipe` 的 `Ingredient.EMPTY`） | +9 | 99% |
| 停滞回填（战利品/方块/配方输入） | +2 | **100%** |

**服务器实录**：

```
binding seeds: 1233 substances, 1185 profiles
binding coverage: 1224/1224 items (100%) in 318ms, ignored 111 (tagBound=true), loot 1126
binding opaque: mixture=0 ingredientOnly=0 orphan=0
```

**停滞回填的优先级**（`buildBundles` 每轮：传播 → 无变化则回填）：

1. 配方推导（`RecipeManager` + 配方 JSON）
2. 方块属性（`binding/properties.json`）
3. 战利品（`loot_table/**`，含 tag 展开）
4. 配方输入（"能当原料用 ⇒ 存在"）

回填只在传播**停滞**时触发，所以推导永远优先于兜底。当前 100% 是"这些证据源能覆盖的上限"，不是把所有物品硬绑。

**剩余语义缺口**：`ignored 111` 是分母外（创造/调试 + 无任何证据的物品）。真正没有证据源的类别只剩"实体交互获得"（刷犰狳得鳞甲），目前靠"配方输入"这条弱证据兜住。

### 16.56 绑定空间化：稳定性 = 存在性（提案；相态谓词 A2 已实现，其余未实现）

**问题**：现在的绑定是"逐物品在候选集里挑一个 profile 最接近的组合 + 族哈希抖动"。它没有空间概念，导致两个硬伤：

1. **物态不守恒**：`dirt` 的 profile 只约束 `cohesion/energy/reactivity`，不约束相态，所以可能选到低 cohesion 的"液体元素"。~~`observables.json` 里虽然有 `phase` 权重，但 `CompositionSolver.value` 的 switch 根本没有 `phase` 分支~~ → 2026-12-15 复核：`CompositionSolver` 已按相态筛选（`matchesPhase`、`PhaseEnvelope`）。
2. **近似性丢失**：~~`jitter(familyKey, i)` 是**高频噪声**，逐物品独立，天然破坏"邻居相似"。石头/泥土/草方块之间没有任何耦合项。~~ → 2026-12-15 复核：`jitter()` 已删除；连续性（`ContinuityRules`）已接入求解（`CompositionSolver` 的 continuity 项）。

**缺失的公理**：**存在即平衡**。一个物品能在某维度/群系里长期存在，本身就是"它在该 ambient 下稳定"的观测证据。这一条不是特判，而是唯一能让"该惰的惰、该活泼的活泼"自洽的办法。

| 公理 | 内容 | 实现位置 |
|---|---|---|
| **A1 存在即平衡** | 可获得物品在其 ambient 包络内必须 `ΔG_decomp ≥ 0` 或动力学囚禁 | `Constraint`（硬） |
| **A2 物态是谓词** | `phase(composition, ambient) = 观测 phase`；方块 ⇒ solid（方块占据空间，不是流体） | `Constraint`（硬） |
| **A3 连续性是偏好** | `E = Σ profile误差 + λ Σ w_ij · d_组成(i,j)` | `Preference`（软） |
| **A4 随机性在势面** | 种子决定元素表/坐标；解是确定的最小化 | 元素表生成 |
| **A5 复合物分解** | 草方块 = `host ⊕ guest`，与矿石两相律同一条 | `Relation` / Bundle |

**稳定性裕度（廉价线性代理）**：

```
m(c, a) = Σ_e x_e · (φ_e − φ_a)
```

`φ_e` 由元素的 `affinity/valence` 派生（氧化势坐标），`φ_a` 由 ambient 的 `atmosphere/pressure` 派生（氧化性→低 φ_a，还原性→高 φ_a）。硬约束 `m ≥ 0`；精确 `ΔG` 只在最优解附近做校验。这样"泥土不能是活泼金属单质""地狱里金可以是单质""末地不该有水合物"三条**全部由同一个式子推出**，不需要任何物品名单。

**ambient 是区间不是点**：群系温度/湿度会波动，稳定性要求 `∀ a ∈ [a_min, a_max]` 成立。`world/ambient.json` 现在只有 `pressure + atmosphere`，需要补 `temperature` / `moisture` / `oxidant` 三个区间字段。

**松弛阶梯（Priority）**：相态 → 稳定性 → 动力学（玻璃/钝化膜）→ 容器（液体/气体封存）→ ignore（必须记日志，不许静默绑定）。

**验收指标（先定，再写代码）**：

| 指标 | 目标 |
|---|---|
| 相态违规数 | 0 |
| 稳定性违规数（ΔG<0 的分解通道） | 0 |
| kNN 组成距离 / 随机对组成距离 | < 0.5 |
| 三体系对照（同一元素在不同维度的稳定相） | 必须不同（氧化性 vs 还原性） |
| 配方质量残差 | 不超过 retention 容差 |

### 16.57 自由能落地：从"匹配 profile"到"存在即平衡"（提案，未实现）

16.56 只给了方向（`m(c,a)` 线性裕度）。真要落地，需要把"稳定"写成能算的自由能，否则迟早退化成拍脑袋的势。

#### 1. G 的形式

```
G(c,T) = Σ_e x_e μ°_e                       元素化学势（由种子表给出）
       + RT Σ_e x_e ln x_e                  混合熵
       + Ω Σ_(e<f) x_e x_f                  相互作用（Ω 由 affinity 差派生）
       + G_net(c)                           网络/晶格项（valence × cohesion）
       + P·V_m(c)                           压力项（气体显著）
       + Σ_s A_s γ_s                        界面项（仅复合物）
```

三个直接结论：

| 条件 | 涌现的物态 | 对应已有决策 |
|---|---|---|
| `Ω > 2RT` | 不互溶 → **两相** | "分离 = Bundle 逆运算" |
| `Ω < 0` 且性质出极值 | 稳定溶液 → **合金** | 合金判据 |
| `G_net` 高 | 难熔网络 → 高熔点 + 高势垒 | 窑 `T_max`、结构态 |

**"活泼"与"存在"在这里不矛盾**：稳定性要求对**所有分解通道** `ΔG ≥ 0`，所以一个稳定物品**不可能是一个随时会释放巨大能量的单质**；但它可以是"强氧化剂 + 强还原剂"的**化合物**——形成时已经把能量放掉了，只有被重新激活（加热、通电、破钝化膜）才释放。我们想要的"活泼"是**分解势**，不是**存在态**。

#### 2. 分解 = Bundle 划分

```
ΔG_decomp(c → c1 + c2 + …) = Σ G(ci) + Σ γ − G(c)      (部件数 ≤ 3)
稳定 ⟺ ∀ 划分: ΔG_decomp ≥ 0   或   barrier ≥ kT·ln(τ_world/τ_0)
```

搜索空间就是 Bundle 的划分——已有原语直接复用，不需要新的数据结构。

`barrier ≈ f(G_net, 界面能)`：网络越刚性、界面越钝化，势垒越高。玻璃、金刚石、氧化膜在这一层合法，仍然没有一条"某某可以亚稳"的规则。

#### 3. ambient = 活度向量 + 区间 + 位置包络

```
a = { acceptor, donor, water, heat }         抽象试剂活度，名字只在 lang 里
ΔG_channel = Σ_k ν_k (μ_k(c) − μ_k(a))
```

- 三个维度 = 同一组公式、不同 `a`
- 海拔/深度通过 `P·V_m` 与 `heat` 进入 → "同一方块在 y=-60 与 y=320 是否稳定"可算
- 群系波动 = 区间：`∀ a ∈ [a_min, a_max]`，约束更严 → 产物更惰（与直觉一致）

**活的 agent 数量固定（4 个），种类可数据化**——这是公理级选择，不是特判。

#### 4. 连续性为什么是"必需"而不是"审美"

观测 `o = F(c)` 是组成的投影：硬度 ≈ 键强、发光 ≈ 能隙、导电 ≈ 离域、可燃 ≈ 有机。求逆是**病态的**（多对一），必须正则化：

```
c = argmin ‖F(c) − o‖² + λ ‖∇_graph c‖²        // Tikhonov
```

观测轴只有 7 个，组成空间上百维，所以：

- **锚点 = 观测接近极端、F 近似可逆的点**（不是人为指定）
- 其余物品由邻近锚点传播 → 石头/泥土/草方块自然聚在一起
- `MAX_ATOMS = 4` 是 **MDL 先验**（最少原子解释观测），不是性能妥协；它让病态逆问题有唯一解，也让世界看起来像化学而不是元素汤

#### 5. 随机性的唯一合法形式

```
B = argmin E(· ; Θ)      Θ = 世界种子
```

`B` 是 `Θ` 的确定函数 → "随机"是 `Θ` 的**推前分布**。三个来源只有两个合法：

1. 种子 → 元素表（`μ°`、`Tm`、`valence`）
2. 退化最优之间的破对称（数值完全等价才允许）
3. ~~逐物品噪声~~ —— 禁止；现有 `CompositionSolver.jitter()` 属于此类，应删除

#### 6. 配方是能量约束（目前完全没用的证据源）

```
ΔG_process(recipe) = Σ G(out) − Σ G(in) − E_input ≤ 0
```

质量守恒只是一阶形式。能量约束能进一步收窄组成，并**自动解释**为什么有些配方要高温、有些常温即可。违反时是软惩罚，不是硬否决（燃料可能被低估）。

#### 7. 复合物：界面项直接给出 g

```
g = argmin [ (1−g) G(host) + g G(guest) + A(g) γ ]
```

界面能随 `g` 超线性 ⇒ 最小化把 guest 推到表面 ⇒ **草是表层，不是整体混合物**。雪草 / 菌丝 / 菌岩同一机制，无需各自规则；`g` 也不再是魔数。

#### 8. 环境可被反解（自洽校验）

一个维度里所有物品的稳定性约束构成超定方程组，可反解 `a`。若数据声明的 `a` 与反解结果不一致 → 记日志。世界自己解释自己，同时防止 ambient 被写成拍脑袋的数。

#### 9. 覆盖率的语义必须改

约束变硬后覆盖率必然下降。必须分三态：

```
bound     : 有可行解且通过全部约束
unstable  : 有解但违反稳定性 → 模型/数据缺口，要修
unknown   : 无任何证据
```

目标不是 100%，而是 **`unstable = 0` 且 `unknown = 0`**。否则一定会为了数字去静默绑定，违背"无特判"。

#### 10. 两个工程风险

| 风险 | 现象 | 对策 |
|---|---|---|
| **不可复现** | 同种子两次启动结果不同 | 求解器内所有集合遍历必须有序（现在多处 `HashMap`）；验收 = 绑定快照哈希一致 |
| **隐性特判** | 有人偷偷按 id 打补丁 | **重命名不变性测试**：物品 id / tag 做保结构重命名后，绑定结果必须同构 |

#### 11. 分阶段与验收门

| 阶段 | 内容 | 门 |
|---|---|---|
| P1 | 相态谓词 + 元素 `Tm/Tb` | 相态违规 = 0 |
| P2 | `G` 线性部分 + 稳定性裕度 | 稳定性违规 = 0 |
| P3 | 图正则逆解替换逐物品 argmin | kNN/随机对 < 0.5 |
| P4 | 分解搜索（Bundle 划分） | 无 exergonic 通道 |
| P5 | 配方能量约束 | 残差在容差内 |
| P6 | 界面项 / 复合物 | 草方块 `g < 0.2` 且表面偏析 |

**P3 实测（2026-12-10）**：`binding/continuity.json` 驱动的单遍耦合已跑通。

```
binding continuity: kNN 0.0254 -> 0.0224 (random 0.3361), ratio 0.0757 -> 0.0667
distinct 9 -> 9 [AkEn2, D, D2U, DS2, E2I, NsAg2, O3Et, O3On, S2]
binding sources: {direct=2, bundle=2312, tag=134}
```

**结论：近似性不是当前的瓶颈，粒度才是。** 全世界只有 9 种组成——不是平滑过度，而是证据本身只支持 9 个物质：

- `bundle` 分支吃掉几乎所有物品，Bundle 的基质物质只有个位数（投影 + 单件文件）
- 没有投影的物品走"世界物件 / 生物质"profile，而这两个 profile 是**常数**，于是所有掉落物收敛到同一个组成
- 所以 kNN/随机对本来就只有 0.076（邻居几乎相同），平滑只能再压到 0.067

下一步不是调 λ，而是补**物质分类**（projections）与非恒定原型 profile；连续性机制在那之后才会真正起作用。

### 16.61 拆分的真正原因：不是数学上限，是归一化（2026-12-10）

按"综合因素拆"重做后，材料键从 9 → 382，但不同组成仍只有 37–39。定位过程（实测）：

```
binding lattice: candidates=12720, valid=9513, meanVectors=7506
binding targets: affinity=3.79..7.74  cohesion=0.0..14.0  energy=0.8..10.8
                 reactivity=-1.11..6.5  valence=0.0..1.09
```

- 候选格的均值向量有 **7506 个**，不是上限问题
- 但 `valence` 目标只落在 `0.0..1.09`，`affinity` 只落在 `3.79..7.74` —— 目标被压在一个薄片里，500+ 个目标挤进 37 个 Voronoi 格

**根因**：特征用 **min-max 归一化**。原版特征分布极度偏斜（绝大多数方块硬度 < 2、valence 贡献项大多为 0），min-max 把所有东西压到低端，`target = low + (high-low)·ratio` 自然全落在低端。

**修法**：改成 **秩（百分位）归一化**。同一个分布被拉平成均匀分布，目标随之铺开。

实测（同一份代码，仅换归一化）：

```
distinct 39 → 70
targets: valence 0.0..1.09 → 1.59..2.55, affinity 3.79..7.74 → 5.01..7.44
niches: 71 materials, coverage {structural=50, tool=28, blade=18, refractory=2,
        conductor=6, insulator=1, solvent=30, fuel=15, abrasive=10, catalyst=2,
        explosive=4}, missing []
```

结论：**37 既不是数学上限，也不是求解器写错，而是统计归一化把信号压扁了**。秩归一化后 70 ≥ 60 的目标达成，且覆盖表全绿。

### 16.62 连续性启用、需求绑定与可调档位（2026-12-10）

**连续性真正启用**（之前 λ=0）：

```
binding/continuity.json: lambda 0.02, neighbors 2, max_distance 0.15, refine_epsilon 0.02
binding continuity: kNN 0.1277 -> 0.1081 (random 0.5518), ratio 0.2314 -> 0.1959
distinct 73 -> 70
```

平滑只允许在 **同一材料类 + 极小窗口** 内移动（`refine_epsilon`），因此不再出现之前"73 塌到 13"的过平滑；代价是合并掉 3 个近邻材料，kNN/随机比改善约 15%。

**覆盖表统计修正**：`solvedCompositions()` 之前返回平滑前的结果，导致 `niches: 73 materials` 与 `distinct 70` 不一致；改为取 `OVERRIDES`（平滑后）后对齐为 70。

**insulator 不再依赖强绑**：判据从 `valence ≤ 1.0` 放宽到 `≤ 1.5`（同一语义：低价数 = 绝缘倾向），候选格自然有 2 个满足项，`demand-filled []`——没有任何幻影材料，73→70 全部是真实解。

**新增 config 档位**（`Config.java`）：

| 键 | 作用 |
|---|---|
| `bindingDetail` | 特征量化级数（1–64，默认 16），直接控制材料数粒度 |
| `bindingMaterialTarget` | 目标材料数（0 = 由数据决定） |
| `bindingTargetTolerance` | 自动调节允许的偏差百分比 |

`calibrateDetail()` 在目标非 0 时按 `levels ← levels·√(target/actual)` 迭代最多 4 次，并在日志里逐轮打印 `levels/materials/deviation`。

**确定性验证**：两次连续启动的 `continuity / coverage / niches / phase` 行完全一致（含数值与公式列表），确定性由三处有序化保证：`Bundle` 分数用 `TreeMap`、`score()` 按轴名排序求和、`AxisMap.project` 排序输出。

### 16.63 场调试绘制与区域单位（2026-12-10）

**区域单位**：最小单元 = 一个方块体积，可配置。

```java
Config.fieldCellSize   // 1..16，默认 1（一格 = 一个方块体积）
Config.fieldDebugRadius // 默认 6
```

采样按 `cellSize` 步进，盒子尺寸 = `cellSize`，所以把 `fieldCellSize` 调大就得到"粗粒化"视图。

**调试绘制**（仿原版碰撞箱的线框）：

- 命令：`/elesora field debug [radius]`
- 服务端按网格采样 `T` 与 gas，打包成 `FieldDebugPayload` 发给执行者
- 客户端在 `RenderLevelStageEvent.AFTER_TRANSLUCENT_BLOCKS` 用 `LevelRenderer.renderLineBox` 画线框，20 秒后自动消失
- 颜色：温度低→蓝、高→红（250–1000K 归一）；透明度：gas 越多越实
- 只发送"有信号"的格子（`|T−ambient| > 1K` 或 `gas > 0.005`），避免空包

**证据**：`FieldDebugPayloadTest` 验证 `StreamCodec` 往返（位置/温度/气量/单元尺寸），136 tests 全绿；服务端启动无异常。

**容器与 enclosure 也画出来了（依据热力学 system）**：

- `Enclosure` 现在携带 `interior`（内部空气格），用来推导真实墙体，而不是只画包围盒
- 服务端在采样时做三件事：`EnclosureScanner.scan`（solid 判定）、`EnclosureThermal.classify`（保温/导热）、`ContainerResolver.reactorSystem(enclosure, ambient, thermal)` 得到 `ThermoSystem`（boundary SEALED/SEMI、thermal、T、P、volume）
- 绘制分层：
  - **墙体**：密封=青绿，漏气=橙红（一眼看出是不是闭合系统）
  - **包围盒**：白色
  - **容器方块**（`ContainerRules` 命中的）：品红
- 聊天栏同时打印：`sealed / volume / size / T / P / walls / containers`
- 数据包上限：内部格 512、墙体 4096、容器 64，超出截断

**状态边界**：显示的 T/P 来自 `reactorSystem(...)` 构造出的初始系统（ambient × 温度系数），容器状态还没有持久化累积——所以现在看到的是"该系统的当前参数"，不是"历史演化后的参数"。

### 16.64 关系抽象与首次测量（2026-12-10）

**抽象**：转化不是"物品之间的边"，而是**五条正交轴上的算子元组**：

```
组成  Unity / Merge / Split / Substitute / Synthesize / Degrade
结构  Melt / Quench / Anneal / Comminute / Sinter / Draw
形式  Cast / Cut / Plate / Powder / Fill
能量  Absorb / Release / Store / Conduct
装配  Join / Detach / Connect
```

**约束 A6（关系分层）**：每条边必须在五轴上标注"保持/改变"，**身份推导只沿保持轴传播**。

```
同物质 ⟺ 组成保持子图连通
同结构 ⟺ 结构保持子图连通
同器物 ⟺ 装配保持子图连通
```

**首次测量（只读，按配方类型分组）**：

```
crafting   n=901  unity=101  loss=590  gain=197  phase=0
stonecutting n=250 unity=140 loss=6   gain=104  phase=0
smelting   n=70   unity=31   loss=21   gain=18   phase=0
smithing   n=27   unity=0    loss=0    gain=0    phase=0   (结果为空)
blasting   n=24   unity=0    loss=9    gain=15   phase=0
campfire   n=9    unity=7    loss=2    gain=0    phase=0
smoking    n=9    unity=7    loss=2    gain=0    phase=0
```

样本暴露了三处**测量本身不可用**：

| 现象 | 样本 | 原因 |
|---|---|---|
| 形式算子破坏质量账 | `planks→button r=1.89`、`bricks→slab×6 r=2.0` | 质量是"物质质量"，没有按**形式体积**折算（半砖/按钮/台阶各占不同体积） |
| 相变检测恒为 0 | 所有类型 `phase=0` | 用的是"物品在 293K 的相"，而熔化发生在**配方温度**，配方里没有温度信息 |
| smithing 全零 | `getResultItem` 为空 | 已知问题，锻造产物不在测量里 |

**结论**：抽象成立，但**算子分类目前无法从数据判定**——缺三条测量，而不是缺代码：

1. **形式体积因子**：每个 form 占多少"物质单位"（块=1，半砖=0.5，按钮=？），否则 Merge/Split/Unity 全被形式算子污染
2. **配方温度**：从配方类型 + 燃料推出加工温度，才能判定是否跨越 `Tm`（Melt/Quench）
3. **锻造产物**：从配方 JSON 取 result（已有扫描，但 `RecipeRelations` 没走那条路）

在这三条补齐前改并查集或 compose，等于拿噪声当判据。

### 16.65 形式体积因子：从碰撞箱推导（2026-12-10，已实现）

**来源**：不写 JSON、不读模型，直接用服务端的碰撞/视觉形状。

```java
VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
double volume = Σ (box.sizeX * box.sizeY * box.sizeZ)      // toAabbs()
if (volume <= 0) volume = 同法算 getVisualShape(...)         // 植物/火把
if (volume <= 0) volume = 1.0                               // 液体/异常
clamp(volume, 0.02, 1.0)
```

非方块物品用**极小的数据表**（`binding/volumes.json`，按 `#c:` 标签）：锭 1/9、粒 1/81、粉 1/9、宝石 1/9、杆/板 1/18。

**接入点**：`mass = compositionMass × massFactor × volume`。

**验收（配方质量比，容差前 → 后）**：

| 配方 | 之前 r | 之后 r | 期望 |
|---|---|---|---|
| 石砖 → 半砖 ×6 | 2.00 | **1.00** | 守恒 ✓ |
| 闪长岩 → 墙 | 1.00 | **0.38** | 墙体积小 ✓ |
| 深板岩 → 台阶 | 1.00 | **0.75** | 台阶=3/4 ✓ |
| 原木 → 木炭 | 0.17 | 0.17 | 冶炼损耗（retention）✓ |
| 铜块 → 錾制铜 ×4 | 4.00 | 4.00 | **原版抽象**（1→4），非体积问题 |

体积分布（1224 项）：`1.0=866`、`0.75-1=64`、`0.5-0.75=74`、`0.25-0.5=64`、`<0.25=156`；样本 `candle=0.02`、`fence=0.094`、`ingot=0.111`。

**遗留异常（已定位并修复）**：按钮曾出现 `m=8.5 / 4.5`，原因是**按钮没有碰撞箱**（可以穿过去），`getCollisionShape` 返回空 → 体积兜底成 1.0 → 按钮和整块一样重。

修法：碰撞箱为空时改用**选择框（outline shape）**：

```java
volume = shapeVolume(state.getCollisionShape(...));
if (volume <= 0) volume = shapeVolume(state.getShape(...));      // 按钮/火把/树苗/草
if (volume <= 0) volume = shapeVolume(state.getVisualShape(...));
```

修复后：`empty-shape: 163 → 0`，按钮体积 `0.02`、质量 `0.2`（对比木板 `4.5`，r=0.04）。

**非方块物品**：默认体积改为 `0.1`（之前 1.0，等于"锭和整块一样重"），`#c:` 标签表覆盖锭/粒/粉/宝石/杆/板。

体积分布（1224 项）：`1.0=428`、`0.75-1=65`、`0.5-0.75=87`、`0.25-0.5=106`、`<0.25=538`。

**说明**：体积不守恒是正常的——现实里也没有"体积守恒"，原版切割 1→4 就是设计选择。体积因子只负责把**形状**折进质量，不承担"配方必须守恒"的职责。

### 16.66 容器与 enclosure：四层模型（提案，未实现）

**现状的五个结构性问题**

| 问题 | 后果 |
|---|---|
| `ContainerKind` 是 enum，物理属性写死在代码里 | 违反"内容进数据" |
| 没有状态持久化，每次 `reactorSystem(...)` 都新建对象 | T/P/contents 从不累积 |
| `Enclosure` 没有身份 | 无法"记住一个房间" |
| 几何只有体积，没有表面积/泄漏面积/壁厚 | 热与泄漏算不准 |
| 壁面只分 insulating/conductive 两类 | 丢掉强度、热容、界面 |

**四层拆分**

```
Geometry   几何：V、A、leaks、bbox、id        扫描一次，缓存
State      状态：contents(Bundle)、T、P       每 tick 演化，持久
Walls      壁面：U、C_wall、strength、interface  由方块属性算
Processes  过程：导热、泄漏、相变、反应
```

| 层 | 量 | 来源 |
|---|---|---|
| Geometry | `V` 内部体积 | `interior.size()` × 单元体积 |
| | `A` 内表面积 | 内部格与非内部格的接触面数 |
| | `leaks` | 逃逸点，每点 1 面 = 泄漏面积 |
| | `id` | `hash(bbox + 内部格集 + 单元尺寸)`（壁面变化不改身份，见 `DECISIONS.md` CT1） |
| Walls | `U` 传热 | 壁材 conductance × 厚度倒数 |
| | `C_wall` 热容 | 壁材 `mass × 比热`（质量已有） |
| | `strength` 耐压 | 壁材 `getExplosionResistance()`（已有） |
| | `interface` | 壁材组成（后接腐蚀/催化） |
| State | `contents` | `Bundle`（摩尔数） |
| | `T` / `P` | `P·V = n·R·T`，P 不独立存 |

**过程方程**

```
导热   Q = U·A·(T − T_amb)
泄漏   dm/dt = −k·A_leak·(P − P_amb)/√T
破裂   P > strength → vent + 方块破坏
```

**身份与持久化**：`ContainerStateSavedData: Map<id, State>`；方块变化命中 bbox 时把 id 标记 dirty，下次访问重扫。单格容器（锅/桶）仍用 BlockEntity，多格房间用指纹 + SavedData，两者都产出同一个 `ThermoSystem`。

**数据化**：`ContainerKind` 的字段搬进 JSON（`kinds` + `blocks` 映射），并删掉 `purpose` 文案字段。

**验收**：密封房间守恒残差 = 0；泄漏率 ∝ 泄漏面积；预热时间 ∝ `C_wall`；破裂阈值 ∝ 壁材抗爆；运行期扫描次数 = 0（只在变化时）。

**分阶段**：几何补全 → 状态持久化 → 导热/泄漏 → 数据化 → 界面接反应。

### 16.67 物品 tooltip 展示绑定（已实现 v1；见 `systems/08-text-ponder.md`）

**目标**：悬停物品能看到它在这个世界里的"化学身份"，与 `/elesora binding <id>` 一致。

**关键约束：tooltip 在客户端渲染，绑定数据在服务端。**

| 方案 | 做法 | 评价 |
|---|---|---|
| A 悬停时发包查询 | 每次 hover 一个往返 | 延迟、刷屏、离线不可用 |
| **B 登录时同步快照** | 一次发 `id → (family, formula, mass, phase, volume)` | **推荐**：1224 条约 100KB，hover O(1) |
| C 客户端自己算 | 需要 recipes/loot/tags | 客户端没有完整数据，不可行 |

**快照内容**（每个物品一条）：

```
family（材料键 / 投影 id → 本地化名）
formula（元素式）
mass、volume、密度 = mass/volume
phase（SOLID/LIQUID/GAS）
evidence（投影 / 方块属性 / 战利品 / 特征）
```

**展示分级**（config：`tooltipMode`）

| 模式 | 内容 |
|---|---|
| OFF | 不显示 |
| **COMPACT（默认）** | 式 + 相态 + 质量 |
| FULL | 再加体积、密度、证据链（按住 shift） |

**本地化**：所有文案走 lang key（`elesora.tooltip.formula` 等），代码里只有 key；元素符号直接显示（不是文案）。

**风险**：

1. 快照与服务器不同步 → 登录时发一次，规则重载后重发
2. 快照被客户端篡改 → 仅展示用，不参与逻辑
3. 与其它 mod 的 tooltip 冲突 → 只 append，不改原行
4. 性能 → hover 只查 map，无计算

**验收**：任意物品 hover 的式/质量与 `/elesora binding` 完全一致；关闭 config 后不产生任何包。

**已定案（2026-12-10）**：

- **默认档位**：所有物品都显示**化学式**（命名系统落地后再决定是否替换/隐藏）
- **展开**：按住 Shift 显示 `质量 / 熔点 / 沸点 / 相态`，不再多（避免提示框爆炸）
- **门控**：`Config.tooltipEnabled`（默认 true）；关闭后不发包
- **同步时机**：`OnDatapackSyncEvent`（登录与 datapack 重载都会触发）
- **文案**：全部走 `elesora.tooltip.*` / `elesora.phase.*` lang key，代码里只有 key
- **数据**：`Binding` 增加 `melting` / `boiling`（由 `CompositionSolver` 用同一套 `PhaseResolver` 算出），快照字段为 `id / formula / phase / mass / volume / melting / boiling`
- **验证**：`BindingSnapshotPayloadTest` 验证序列化往返；137 tests 全绿

**修正（同日）**：化学式里的 `+1` / `+2` 已删除——那是"混合物里还有几种物质"的占位符，不是化学式的一部分。现在：

- `formula` 只表示**主导物质**的式
- 混合物在快照里另带 `parts`（最多 4 项），格式 `式 百分比`，例如 `H2Ac2 70%`
- tooltip 默认只显示主导式；按住 Shift 才显示 `组分：…`
- 物质式由 `BindingSolver.substanceFormula(substance)` 统一解析，保证同物质同式

### 16.68 绑定自洽性修复：同物质同式（2026-12-10）

**用户报告的三个缺陷**：铜四态互不相干、木棍/船/红石与本体无关、食物几乎全一样。

**根因**：`compose` 把**物品特征**（颜色、形状、堆叠）与物质 profile 平均后再求解，等于让"形状"改写"组成"。铜的四种风化态颜色不同 → 四种不同化合物；木棍没有方块形态 → 与木板无关。

**修法**：

1. 组成只取**物质 profile**（`profileOf(matrixName)`）；物品特征仅在物质没有证据时兜底
2. 非方块物品统一视为**固相**（`holdsFluid` 只对药水放行），否则同一物质会因为形态不同走不同相位约束
3. 基础材料（无配方产出者）的 profile 改为**特征投影**，不再用常数 `ObjectRulesHolder`
4. `bindingDetail` 提到 64，并在**建族之前**设置（否则播种时用的是默认 16）
5. `MaterialKey.itemKey` 增加营养/饱和度/耐久/标签签名，食物不再整块合并
6. demand 兜底加距离上限（`DEMAND_MAX_DISTANCE = 1.5`），够不着就报 missing，不再把木板强绑成耐火材

**修复后实测（2026-12-10 18:26）**：

```
binding spread: [block_pickaxe...solid_2 n=113 f=1 [ORy],
                 planks_family n=112 f=1 [DS],
                 logs_family n=41 f=1 [S],
                 wool_family n=31 f=1 [O3Et], ...]
binding foods: 42 items (23 base, 19 derived), 5 formulas, base 2 [PEe2, VEe]
niches: 39 materials, coverage {...}, demand-filled [], missing []
binding coverage: 1224/1224 (100%), phase violations=0, relaxed=0
```

**结论**：单物质族已做到 `f=1`（同物质同式），幻影强绑消失。**仍有两个未解决**：

1. `distinct 34 / targets 58`：432 个材料键只投影出 58 个目标向量，目标空间太薄
2. 23 个基础食物只有 2 种式：食物落在"低 cohesion / 低 valence"角落，该区域的组成格点稀疏

两处都是**目标空间 → 组成格点**的单射率问题，不是族划分问题。

### 16.69 矿石视图：从配方结构推导（2026-12-10，已实现）

**判据（全部结构化，无物品名）**：

```
输入是方块 + 输出不是方块 + 输入可用镐开采 + 输入不是任何配方的产物 + 质量比 < 0.9
```

- "方块/非方块" → `Block.byItem`
- "可用镐开采" → `BlockTags.MINEABLE_WITH_PICKAXE`
- "世界生成" → 不是配方产物（排除工具熔炼、可合成方块）
- "有损耗" → `输出质量 / 输入质量` = 品位 g

**实测**：

```
ores: 18 extracted, average grade 0.11,
e.g. [iron_ore->iron_ingot g=0.11, emerald_ore->emerald g=0.11,
      copper_ore->copper_ingot g=0.11, lapis_ore->lapis_lazuli g=0.11,
      deepslate_emerald_ore->emerald g=0.11, deepslate_copper_ore->copper_ingot g=0.11]
```

18 个全部是真矿（含深板岩变种）。误判清零：`potato->baked_potato`、`iron_pickaxe->iron_nugget`、`cactus->green_dye` 都被四条判据排除。

**已知局限**：所有矿的 g 都是 0.11——品位取的是质量比，而当前矿石方块质量接近。真实品位应来自**矿物相占比**（Bundle 里矿物/脉石的比例），需要两相 Bundle 落地，是下一步。

**两相 Bundle 已落地（同日）**：

- 品位改为 **掉落质量 / 矿石质量**：用 `LootTable.getRandomItems` 对矿石表采样 16 次取期望，掉落量随矿种变化（青金石一次掉多个，钻石只掉一个）
- 两阶段回填：`ore = (1−g)·脉石 + g·矿物`，脉石 = 矿石自身材料键，矿物 = 熔炼产物的材料键；跑两轮让 g 收敛
- 需要补 `LootContextParams.BLOCK_STATE`（否则 loot 采样直接崩服，已修）

**实测**：

```
ore phases pass 0: applied 7
ore phases pass 1: applied 6
ores: 18 extracted, average grade 0.31
  ancient_debris g=0.95, netherrack g=0.95, lapis_ore g=0.89,
  deepslate_lapis_ore g=0.71, copper_ore g=0.44, deepslate_copper_ore g=0.36,
  emerald_ore g=0.12, deepslate_diamond_ore g=0.12, nether_quartz_ore g=0.11
ore bundles: [lapis_ore=Bundle{gangue=0.324, mineral=0.676}]
binding coverage: 1224/1224 (100%), phase violations=0, relaxed=0
niches: 54 materials, demand-filled [], missing []
tests: 137, failures: 0
```

品位不再均匀（0.11–0.95），青金石矿的 Bundle 已是两相（脉石 0.324 / 矿物 0.676）。

**仍不完美**：`ancient_debris` / `netherrack` 的 Bundle 仍是单相（矿物键与脉石键相同 → 跳过）；`netherrack→nether_brick` 属于"窑炉类"误入（它确实是方块→非方块+损耗），暂按可熔炼矿物处理。

**修复（同日）**：

1. 矿物的键改用 `MaterialKey.of(产物).id()`，不再取产物 Bundle 的 dominant → 矿物键与脉石键相同时也能建两相
2. 品位**只计算一次**（两轮回填复用），避免回填后质量变化导致品位被反复抬高
3. 新增 `binding/ores.json`：矿物必须落在 `#c:ingots / #c:gems / #c:raw_materials / #c:nuggets / #c:dusts / #minecraft:coals` 之一，或**本身是能熔炼成上述矿物的中间物**（如 netherite_scrap → 锭）

**实测**：

```
ore phases pass 0: applied 18
ore phases pass 1: applied 14
ores: 16 extracted, average grade 0.28
  deepslate_lapis_ore g=0.95, lapis_ore g=0.95,
  deepslate_copper_ore g=0.57, copper_ore g=0.54,
  emerald_ore g=0.12, diamond_ore g=0.12, nether_quartz_ore g=0.12, gold_ore g=0.12
ore bundles: [lapis_ore=Bundle{gangue=0.325, mineral=0.675},
              deepslate_copper_ore=Bundle{gangue=0.576, mineral=0.424}]
```

`netherrack→nether_brick` 已被排出（16 个矿，比之前少 2 个），两相 Bundle 对青金石/铜矿成立。

**遗留**：`ancient_debris` 也被一并排除了——它的产物 `netherite_scrap` 不在矿物标签里，而"中间物"规则没命中（疑似 `RecipeIndexHolder.isOutput` 把 ancient_debris 误判为配方产物）。待查。

**定位与修复（同日）**：日志 `ore rejected` 直接给出原因：

```
ancient_debris->netherite_scrap not-mineral
redstone_ore->redstone output-is-block
```

两处都是判据过窄：

1. **`netherite_scrap` 不是"熔炼成矿物"，而是"合成成矿物"**（碎屑 ×4 + 金锭 → 下界合金锭）。把 `smeltsToMineral` 从"只看 cooking 配方"改成"扫全部配方"，中间物规则即命中
2. **`redstone` 是 `BlockItem`（红石线）**，被"输出是方块"误杀。改成只在输出是**实体方块**（有硬度或可被工具开采）时才算方块，红石粉放行

**实测**：

```
ores: 19 extracted, average grade 0.29
  lapis_ore g=0.95, deepslate_lapis_ore g=0.95, ancient_debris g=0.95,
  deepslate_copper_ore g=0.57, copper_ore g=0.54,
  emerald_ore g=0.12, diamond_ore g=0.12, gold_ore g=0.12
ore bundles: ancient_debris=Bundle{gangue=0.05, mineral=0.95}
ore rejected: [dark_oak_log->charcoal not-pickaxe, rabbit->cooked_rabbit not-block,
               sand->glass output-is-block, ...]
```

`ancient_debris` 恢复且为两相；`netherrack→nether_brick` 保持排除（`not-mineral`）。

### 16.72 药水视图：溶液 + 浓度（2026-12-10，已实现）

**状态向量**：

```
Solution { solvent（可动相公式）, effects（效果数）, concentration（剂量浓度） }
```

- `solvent` 不是写死的"水"，而是 `SolventModel` 推导出的**可动相**（标准温度下熔点最低的液相），与 §16.60 一致
- `concentration = 1 + amplifier + duration/3600`，对多效果取均值（单剂量 = 1.0）
- 效果数直接读 `PotionContents.getAllEffects()`

**实测**：

```
potions: 4 solutions, average concentration 1.06
  tipped_arrow solvent=D effects=1 c=1.25
  potion solvent=D effects=0 c=1.0
  lingering_potion solvent=D effects=0 c=1.0
  splash_potion solvent=D effects=0 c=1.0
```

**已知边界**：默认 `potion` 条目没有效果（效果来自 NBT/组件实例，不在默认栈上），所以 `effects=0`；`tipped_arrow` 有 1 个效果，浓度 1.25。真正的"配方→效果"映射要等药水配方系统。

**改为枚举药水注册表（同日）**：不再读默认 `ItemStack`，而是遍历 `BuiltInRegistries.POTION`：

```
Variant { id, effects（MobEffectInstance 数）, concentration, water }
concentration = mean(1 + amplifier + duration/3600)，水瓶固定 1.0
```

**实测**：

```
potions: 46 variants {water=4, effects=1=39, effects=2=3}, average concentration 2.42
  strong_turtle_master effects=2 c=5.11
  strong_slowness effects=1 c=4.11
  long_turtle_master effects=2 c=3.72
  long_water_breathing effects=1 c=3.67
  long_swiftness effects=1 c=3.67
binding coverage: 1224/1224 (100%), phase violations=0
niches: 83 materials, demand-filled [], missing []
```

新增命令 `/elesora potion` 打印同一份摘要，便于客户端核验。

### 16.77 组成式改为"轴分配"，不再元素汤（2026-12-10）

**用户报告**：红石块组成 `BeWvVRtYo2LTh`（7 个元素）、铜的各风化态看着不像同一种物质。

**根因**：分配器按"特征槽位"逐个选元素（最多 8 个），于是一个物品被拆成 8 个不同元素——形式上像化学式，读起来是元素汤。

**改法**：

```
1. 先按轴算强度比例 ratio ∈ [0,1]（5 条轴）
2. 只取 |ratio − 0.5| 最大的 3 条轴（信息量最大的轴）
3. 每条轴选一个元素，数量 = 1 + round(ratio × 3)（1–4）
4. 总原子数 ≤ 8，按元素索引排序
```

于是式长最多 3 种元素、带计数，例如 `R2V3Ye2`、`Do3Et3Ar2`、`An3On5`。

**实测**：

```
binding samples: [flow_banner_pattern ... U2Do2Er2 m=9.6,
                  music_disc_creator_music_box ... U2Do2Er2,
                  charcoal [logs_family] Do3Et3Ar2 m=7.48]
binding spread: [planks_family n=112 f=1 [An3G3Ta2],
                 block_pickaxe...solid_2 n=103 f=1 [R2V3Ye2],   ← 铜的全部风化/涂蜡态
                 logs_family n=41 f=1 [Do3Et3Ar2],
                 wool_family n=31 f=1 [An3Se2Ar3]]
binding continuity: distinct 81
niches: 82 materials, demand-filled [], missing []
binding coverage: 1224/1224 (100%), phase violations=0
binding foods: base 13 / 25 formulas
tests: 138, failures: 0
```

铜的 103 个方块（含氧化/涂蜡）现在共享**同一个式子** `R2V3Ye2`，不再是 8 元素汤。

**仍待查**：`block_axe...open_0` 族 `f=5`（36 个物品 5 种式），应是树叶/树苗类混入，待定位。

### 16.78 物品 = 部件装配（2026-12-10，第一片已实现）

**模型**：

```
Assembly { parts: [ Part { role, substance, fraction, formula } ] }
```

| 物品类 | parts |
|---|---|
| 武器/工具 | `head`（硬度最高）+ `handle`（硬度最低） |
| 混合物/合金 | `mixture`（不拆） |
| 方块/材料 | `bulk` |
| 碗/桶/药水 | `shell` + `content`（待做） |

**角色分配（谓词，无名字）**：只有"工具类"（`TOOL` 组件或 `maxDamage > 0`）才拆 head/handle；head = 平均 cohesion 最高，handle = 最低。非工具的多组分记 `mixture`。

**实测**：

```
assemblies: 1224 items
  kinds {bulk=847, mixture=310, head=25, head+handle=19, handle+head=23}
  e.g. [iron_sword [head:IRa, handle:H2G],
        diamond_pickaxe [head:ErRy, handle:H2G],
        netherite_axe [handle:ELe, head:OtRy]]
binding coverage: 1224/1224 (100%), phase violations=0
niches: 82 materials, demand-filled [], missing []
tests: 138, failures: 0
```

**第一次尝试的错误**：对所有多组分都套 head/handle → 350 个物品变成 `part+handle+head+part` 四段，蜡烛被标成"柄+头"。加 `TOOL`/耐久判据后收敛为 5 类。

**下一步**：工具属性从 parts 派生、合金数值（`shell`/`content` 已由 `ContainerView` 落地）。

### 16.79 部件装配：完整设计（提案；head/handle 与 shell/content 已落地，属性派生待做）

**核心命题**：物品不是"一个物质"，是**有角色的部件集合**。

```
Assembly {
  parts:   [ Part { role, substance, bundle, form } ]
  merged:  Bundle                 // 所有 part 元素合并 → 化学式
}
```

**角色表**

| 角色 | 判据（谓词） | 出现在 |
|---|---|---|
| `head` | 平均 cohesion 最高 | 工具/武器 |
| `handle` | 平均 cohesion 最低 | 工具/武器 |
| `binding` | 体积最小、柔性最高 | 弓箭、绑扎 |
| `shell` | `use_remainder` 的剩余物 / 配方里的容器项 | 碗、桶、瓶 |
| `content` | 物品自身 / 配方里的内容物 | 食物、药水、液体 |
| `shaft` | 细长件（体积 ≤ 杆阈值） | 火把、箭 |
| `fuel` | 高 energy、可氧化 | 火把、灯笼 |
| `mixture` | 非工具的多元组分 | 合金、混合物 |
| `bulk` | 单组分 | 方块、锭、粉 |

**推导链（全部无物品名）**

```
配方输入 + use_remainder  → parts
部件性质（cohesion/energy/体积）→ 角色
Σ parts 的元素计数          → 化学式
Ω（互溶度）                 → 合金 vs 复合的显示差异
```

**显示规则**（用户已定）

```
化学式 = 按元素计数，如 C2O5V3
合金/溶液（Ω<0） → 详情：组分 A 70% / B 30%
复合/装配（Ω>0） → 详情：部件 head R2V3Ye2 / handle Do3Et3Ar2
```

**性质派生**（后续会牵动数值）

| 性质 | 公式 |
|---|---|
| 硬度 | `head.cohesion` 主导，`handle` 韧性次之 |
| 耐久 | `head.mass × handle.toughness` |
| 附魔性 | `handle` 的缺陷容量（§16.74） |
| 质量 | Σ part 质量 |
| 热容 | Σ part 质量 × 比热 |

**按部件反应**

| 部件 | 参与 |
|---|---|
| `content` | 氧化、腐败、药水效果 |
| `shell` | 腐蚀、导热、耐压 |
| `head` | 磨损、卷刃 |
| `handle` | 疲劳、断裂 |

**与已有系统的对应**

- 矿石 `(1−g)·脉石 + g·矿物` = `Assembly{gangue, mineral}`
- §16.59 的 `shell ⊕ content` = `Assembly{shell, content}`
- §16.60 的连续相 = `content` 的溶剂视图
- §16.69 的品位 = 两个 part 的相分数

**落地顺序**：部件提取 → 角色分配（已完成）→ shell/content → 合并式验证 → 属性派生 → 按部件反应 → 合金数值。

**开放问题**

1. 部件上限：工具 3（head/handle/binding），容器 2（shell/content）
2. 角色是否允许数据覆盖：默认派生，数据可覆盖特例
3. 属性派生是否改原版数值：会牵动战斗平衡与合金系统，建议单独一期

### 16.73 品位改为矿物相原子占比（2026-12-10）

**问题**：原来的 `g = 掉落质量 / 矿石质量` 在 0.95 处截断聚集，且不是"矿物相占比"。

**改法**：

```
g = 矿石组成中属于"矿物元素"的原子数 / 总原子数
矿物元素 = 熔炼产物组成的元素集合
若两者无交集 → 回退到"金属性前 1/3 元素的原子占比"
截断只保留 [0.02, 0.98] 的安全边界，不再压到 0.95
```

同时把分配槽位从 6 提到 8（矿物与脉石的原子分数因此细到 1/8）。

**实测**：

```
ores: 19 extracted, average grade 0.53
  redstone_ore g=0.75, deepslate_redstone_ore g=0.75,
  ancient_debris g=0.63, iron_ore g=0.63, deepslate_iron_ore g=0.63,
  diamond_ore g=0.5, coal_ore g=0.5, gold_ore g=0.5, copper_ore g=0.5,
binding continuity: distinct 77, ratio 0.512
niches: 80 materials, demand-filled [], missing []
binding foods: base 13 / 23 formulas
binding coverage: 1224/1224 (100%), phase violations=0
tests: 137, failures: 0
```

品位不再是 0.95 一刀切，而是按矿物相原子占比落在 0.5 / 0.63 / 0.75 三档（= 4/8、5/8、6/8）。**仍受组成原子数限制**：分配组成是 8 原子，所以品位只能取 1/8 的倍数；要更细需要更长组成或更细的矿物拆分。

### 16.74 缺陷/附魔视图（2026-12-10，已实现）

**定位**（§16.49）：附魔不改变组成，只改变**结构缺陷**。所以它是一个派生视图，不进 `Binding`。

**派生**：

```
latticeOrder = 1 − normalize(mean(reactivity))     归一化用元素表实际范围，不用常数
defectCapacity = 1 − latticeOrder
defectLevels(stack) = Σ 附魔等级（读取 ENCHANTMENTS 组件）
```

**实测**：

```
defects: lattice order distribution {ordered=41, mixed=798, defective=385},
  e.g. [flow_banner_pattern order=0.26, music_disc_creator_music_box order=0.26,
        charcoal order=0.33, dark_oak_button order=0.48, netherite_axe order=0.47]
```

分布不再退化（此前用 `/10` 归一，1224 个全落在 ordered）。

**同材料附魔不变式**：绑定只以物品 id 为输入（`resolve(ResourceLocation)`），**不接受 ItemStack**，所以同物品不同附魔的组成天然相同；`DefectView` 只读取附魔等级做展示/玩法，不参与身份。测试 `DefectViewTest` 覆盖"opaque 绑定无晶格序"。

**状态（2026-12-15）**：按 §16.76 保持派生量、不存组件：`DefectView.defectLevels = enchantLevels + fatigueLevels`（`DefectView.java:80-82`），注入/铁砧转移/砂轮退火由原版机制自然产生；尚未做专属的附魔→缺陷数值曲线。

### 16.75 品位：原子占比 + 掉落质量的合成（2026-12-10）

**问题**：纯原子占比受 8 原子组成量化（0.5/0.63/0.75 三档）；纯掉落质量比被 0.95 截断；掉落数量比又因各矿都掉 1 个而全等。

**做法**：两条独立信号各占一半，再做安全截断：

```
atomShare = 矿石原子到矿物质心的相似度加权平均（连续，非 n/8）
massShare = 期望掉落质量 / 矿石质量
g = 0.5·atomShare + 0.5·massShare,  clamp [0.02, 0.98]
```

**实测**：

```
ores: 19 extracted, average grade 0.39
  ancient_debris g=0.75
  lapis_ore g=0.65, deepslate_lapis_ore g=0.65
  copper_ore g=0.54, deepslate_copper_ore g=0.54
  diamond_ore g=0.32, emerald_ore g=0.32, gold_ore g=0.32,
  nether_quartz_ore g=0.32, iron_ore g=0.31
binding continuity: distinct 76
niches: 79 materials, demand-filled [], missing []
binding coverage: 1224/1224 (100%), phase violations=0
binding foods: base 13
```

品位从"18 个 0.49"变成 **0.31–0.75 的多档分布**，且不再撞 0.95 上限。

**尝试过并回滚的**：把多相 Bundle 的组成做加权混合（`(1−g)·脉石 + g·矿物` 的元素加权）——会让 11 个方块违反固相约束（`relaxed=0, violations=11`），已回滚，Bundle 保持"多相但组成取主导相"。

**两相组成已落地（同日，带相态修复）**：

```
反复: blend = Σ fraction_i · (组成_i 缩放到 10 原子)
      若 phase(blend) != 目标相 → 把最小的"solute"分数 ×0.6 归一化，重试
      最多 6 次；仍不通过则退回主导相组成
```

**实测**：

```
ore bundles: [ancient_debris=Bundle{gangue=0.268, mineral=0.732} f=E4OtRyLe4,
              lapis_ore=Bundle{gangue=0.419, mineral=0.581} f=D6Er2Ry2,
              deepslate_lapis_ore=Bundle{gangue=0.409, mineral=0.591} f=D6I2Ra2]
ores: 19 extracted, average grade 0.29
  ancient_debris g=0.58, lapis_ore g=0.55, deepslate_lapis_ore g=0.51,
  copper_ore g=0.40, deepslate_copper_ore g=0.36, redstone_ore g=0.30,
  iron_ore g=0.26, gold_ore g=0.23, nether_quartz_ore g=0.23
binding phase: violations=0 relaxed=0
binding continuity: distinct 80
niches: 83 materials, demand-filled [], missing []
binding foods: base 13
```

矿石的式子现在是**多元素混合式**（10 原子），不再是单一主导相；相态违规回到 0。

### 16.76 缺陷玩法的落地方式：不存组件，走原版机制（2026-12-10）

**决定**：缺陷**不新增持久组件**，而是定义为 `ItemStack` 的派生量：

```
defect = enchantLevels(附魔等级和) + fatigueLevels(耐久损耗 × 3)
```

于是三种玩法**自动成立**，不需要拦截任何事件：

| 玩法 | 对应原版机制 | 派生结果 |
|---|---|---|
| **注入** | 附魔台附魔 / 使用磨损 | 附魔等级↑、fatigue↑ → defect↑ |
| **转移** | 铁砧合并（原版会转移附魔与耐久） | defect 随物品状态一起转移 |
| **退火** | 砂轮祛魔 / 修复耐久 | 附魔清空、耐久回满 → defect↓ |

这样做的理由：附魔本来就是"结构缺陷"，而原版已经把缺陷的两个可观测量（附魔、磨损）都放在物品上了。再存一份会与它们不同步——违反"自洽"。

**新命令**：`/elesora defect`（主手物品）→ 打印 `enchant / fatigue / order / capacity`。

**实测**：

```
defects: lattice order distribution {ordered=36, mixed=822, defective=366}
defects: injection=enchant+wear, transfer=anvil, anneal=grindstone/repair
binding coverage: 1224/1224 (100%), phase violations=0
niches: 83 materials, demand-filled [], missing []
ores: 19 extracted (0.23–0.58), potions: 4 solutions
tests: 138, failures: 0
```

**仍然需要客户端**：附魔/铁砧/砂轮的实机行为只能在客户端验证；服务端冒烟只能证明派生量与分派逻辑不变。

### 16.70 食物特征拆分与材料数达标（2026-12-10）

**改动**：把聚合的 `food` 特征拆成 `nutrition` 与 `saturation` 两条独立维度，接入：

- `ItemFeatures`：分别归一（营养/20、饱和度/20）
- `binding/axes.json`：`energy` / `reactivity` / `affinity` 三轴分别给两者权重
- `FeatureAllocator`：`nutrition → affinity`、`saturation → energy`
- 分配槽位上限从 4 提到 **6**（每槽 1 原子，总原子 ≤ 6）

**实测**：

```
binding continuity: kNN 0.247 -> 0.2381 (random 0.4901), ratio 0.504 -> 0.486
                    distinct 62 -> 62, targets 25
niches: 65 materials, coverage {structural=59, tool=29, blade=5, refractory=1,
        conductor=3, insulator=6, fuel=12, abrasive=1, explosive=4}
        demand-filled [], missing []
binding foods: 42 items (23 base, 19 derived), 9 formulas, base 6
   [SwSh2YeE2, SwOlEtYeE2, SwShEtYeE2, TSwOlEtE2, SwShOlYeE2, TSwEEtYeNg]
binding coverage: 1224/1224 (100%), phase violations=0, relaxed=0
tests: 137, failures: 0
```

**对照**：

| 指标 | 拆分前 | 拆分后 |
|---|---|---|
| distinct | 53 | **62** |
| 材料数（niche 口径） | 54 | **65** |
| 食物式数 | 7 | **9** |
| 基础食物式数 | 4 | **6** |

**失败尝试（记录）**：把"每槽原子数随特征值放大（1–3）"加上后 distinct 反而掉到 53、食物式仍是 9——因为计数放大让不同食物落到同一组高计数元素上。已回滚，保持"每槽 1 原子"。

### 16.71 食物系统：营养向量 → 组成（2026-12-10，已实现）

**问题**：食物之前靠"特征分位点选元素"，23 个基础食物只有 4–6 种式。

**历史方案，仅用于理解旧数据**。后续营养观测只用于约束候选与校准表现，不由饥饿值增减已有物料。旧做法给食物一条**专用派生链**（不是特判，是独立系统），把原版 `food` 组件映射成营养向量，再由营养向量直接决定原子数：

```
C = 1 + round(nutrition × 0.6)        // 碳水骨架
H = 2 + round(saturation × 0.5)       // 水/还原度
O = 1 + round(saturation × 0.35) + variant
N = nutrition ≥ 12 ? 3 : ≥ 8 ? 2 : 1  // 蛋白
```

- 元素用**坐标规则**挑选，不用名字：H = valence 1 且 cohesion 最小；O = valence 2 且 affinity 最高；C = valence ≥3 且 energy 最高；N = valence ≥3 且 affinity 最高
- `variant` = 物品标签集合哈希 mod 3，用来区分"同样的营养但不同生物来源"（鱼/肉/菜）

**实测**：

```
binding foods: 42 items (23 base, 19 derived), 23 formulas, base 13
  [Do2Et2Ne3, Do7Et6Ne4, Do3Et2Ne4, Do3Et3Ne4, Do3Et3Ne3, Do3Et2Ne3, ...]
binding continuity: distinct 72, ratio 0.570
niches: 75 materials, demand-filled [], missing []
binding coverage: 1224/1224 (100%), phase violations=0, relaxed=0
tests: 137, failures: 0
```

| 指标 | 之前 | 现在 |
|---|---|---|
| 基础食物式数 | 4–6 | **13** |
| 食物总式数 | 9 | **23** |
| distinct | 62 | **72** |
| 材料数 | 65 | **75** |

矿的两相 Bundle 仍然生效（`ore phases pass 0/1: applied 7/6`，品位 0.12–0.95）。

**已知边界（2026-12-15 复核更新）**：

1. ~~状态仍是"点源叠加 + 粒子预算"~~ → 已演进：气体是 `GasGrid` 节点账本、液体是 `ContentField` 账本（`ContentCell = V + n_i + T`），粒子只负责渲染。
2. `FieldManager.vent()` 仍无真实调用方（只有定义）；气体由其他路径产生，调试视图可同时有热与气。
3. ~~`ambient` 仍按 anchor 单点采样~~ → 环境温度已按查询位置取（`FieldManager.temperatureAt(level,pos)`，液体/气体/设备多处使用）。

**状态（2026-12-10）**：P1 已落地（仅方块，`Phase.SOLID` 硬筛）。实测 `violations=0 relaxed=0`，覆盖率仍 100%，耗时 317→457ms。非方块物品暂不约束（等 `form` 层）。

**P1+ 世界包络（同日）**：约束从"293K 一个点"改成 **世界温度包络**——用原版群系 `baseTemperature` 的极值（`0.0 … 2.0`）经 `AmbientSampler` 同一公式换算，实测 `239K … 360K`；方块必须在该区间两端都是固相。

```
phase envelope: 239K .. 360K
binding phase: violations=0 relaxed=0
```

**同时校准了相态模型**（数据改动，`rules/thermodynamics.json`）：旧参数 `melt = 150 + 40·cohesion + 12·polarity` 的值域只有 150–550K，意味着 300K 附近近一半组合是液体，"固/液"根本分不开。改为引入 **valence（网络）项**并放大尺度：

```
melt = 30 + 110·cohesion + 95·valence + 8·polarity
boil = 120 + 200·cohesion + 100·valence + 0.4·mass + 100·(p−p0)
```

于是：分子型低 valence 仍接近液态（水类 ~275K），普通固体 ~570–1000K，难熔网络 ~1300K+。副作用：元素表从 55 个降到 53 个（生成时也按相态过滤），属于同一套模型的连带结果。

### 16.58 世界化学：一次编译、每世界不同、随时间演化（提案，未实现）

**架构前提**（用户确认）：绑定在**世界初始化时**算一次，慢一点没关系，放加载界面。由此得到一条硬架构结论：

> **绑定 = 世界编译期；运行期只读快照。**

运行期禁止再解方程，只做查表 + 状态推进。这条结论解锁了三件目前做不了的事：全局优化、分解搜索、反应网络的固定点求解。

#### 1. 每世界差异的唯一旋钮

世界之间的差异**只允许**来自元素表（`μ°_e`、`φ_e`、`Tm`、`valence`）这一次抽签。于是：

```
世界 A：φ_Au 高 → 金在潮湿环境里 ΔG < 0 → 会生锈
世界 B：φ_Au 低 → 金是惰性金属 → 永远不锈
```

同一条公式，两种世界。**没有"金会氧化"这条规则**，只有"这一世界的金恰好落在可氧化带"。

抽签必须有**相关性**（同族元素 φ 接近），否则每个金属独立随机，世界会像噪声而不是化学。相关性由表的生成方式给出（φ 是元素在表里位置的平滑函数），不是后处理。

#### 2. "活泼"如何变成随时间的过程

关键区分：**生成包络**与**暴露包络**。

```
生成包络 a_ref  : 该物品生成处的环境区间  → 必须满足 ΔG ≥ 0（否则它根本不该在那）
暴露包络 a_exp  : 雨、水、熔岩、光照、玩家操作 → 允许 ΔG < 0 → 反应速率 > 0
```

这才是"稳定但会慢慢变化"的自洽解释：它对其**生成环境**是稳定的，对**更强的暴露**不是。铜在原版就是这样——干空气里不反应，潮湿空气里慢慢长铜绿。

速率：

```
r = k0 · exp( −(E_a − α·|ΔG(a_exp)|) / RT ) · Π a_k^{ν_k}
dx/dt = r / (1 + β·x)            // 钝化 → 抛物线生长，自限制
```

`E_a` 来自 `KineticsRules`（已有的 formation/cleavage 能量），`α` 是"驱动力降低有效势垒"的系数（Marcus 式），`x` 是表面转化深度。

#### 3. 为什么它不会把世界毁掉

如果反应不自限制，物品在其生成环境里迟早会被吃光 —— 与"它存在于那里"矛盾。所以**存在公理反过来强制钝化**：

```
Pilling–Bedworth 比 = V_oxide / V_metal
  > 1  → 致密膜 → 自限制（铜、铝、钛、金的世界）
  < 1  → 疏松膜 → 持续反应 → 该组合不可能长期存在 → 被 A1 否决
```

PB 比可以由质量与密度（已有）算，不需要名单。结论：**patina 是表面现象，芯部性质不变**；"金变活泼"不会变成"金装备五分钟消失"。

#### 4. 生成态 = 该群系的平衡表面态（铜四阶段的推广）

```
x_gen = x*(a_biome)        // 令 dx/dt = 0 的解
```

- 潮湿群系生成的铜 = 已氧化态
- 干燥群系生成的铜 = 新鲜态
- 把干燥区的方块搬到潮湿区 → 开始缓慢氧化（玩家可观察）
- 蜡封 / 油封 / 干燥储存 = 提高 `E_a`（数据化的机制，不是物品名单）

原版铜的四阶段只是这条律在一种材料上的投影，**其他材料自动获得同样的行为**，只是视觉不一定有专属模型。

#### 5. 存储与渲染的现实边界

| 层面 | 做法 |
|---|---|
| 化学 | 通用：每个方块位置存一个 `conversion depth`（量化到 N 级） |
| 渲染 | **只有数据里声明了阶段模型的方块才有专属贴图**（铜系）；其余材料化学上真实、视觉上中性 |
| 物品 | 存在 `ItemStack` 组件的 `surface` 字段（与 `defects` 同级，不进身份） |

这条必须写在设计里，否则会变成"为什么我的金块看不出在氧化"的长期争议。后续可以加通用覆层（tint/coat），但不是第一期。

#### 6. 账要平

氧化是**吸氧反应**，不是状态切换：

```
m_after = m_before + m_oxidant − m_vent
```

与 `world/mass.json` 的 `alpha / kappa` 一致走账。副产品可作为"逸散"进入环境（已有 `FieldManager`）。这也给了一个免费的自检：patina 增重必须与吸收的氧化剂量吻合。

#### 7. 玩家必须能"读"出这个世界的化学

否则"这世界的金会锈"就是随机惩罚。要求：任何一个物品都能查询

```
φ（该世界的活泼度） / 预计速率 / 当前表面态 / 达到下一阶段的条件
```

这正是 6 个展示原语里的 `response`。它是 Elebook 的前置，不是附加功能。

#### 8. 最深的一层：世界化学是一个固定点

初始化时求解的不是"每个物品一个组成"，而是三元组

```
(组成 c, 反应网络 R, 环境 a)
```

满足：存在性（c 在 a 下稳定）、变换性（R 的每条通道都被 c 的组分支持）、能量/质量守恒。这是一个**固定点问题**：先猜 c，推出 R，检查 R 是否允许 c 存在，不满足则修正 c，迭代到自洽。

- **涌现**：没有任何一条"某物是什么"被写下来，它是解
- **随机**：固定点问题的**参数**（元素表）是抽签的
- **必然**：给定参数，固定点唯一（退化时按种子破对称），可重算、可审计

#### 9. 性能预算与钩子

| 项 | 数值 |
|---|---|
| 钩子 | `ServerAboutToStartEvent`（世界数据已可读，种子可用，玩家未进入） |
| 当前耗时 | 绑定 300ms 量级 |
| 加约束后预估 | 2–15s（分解搜索为主） |
| 上限 | 硬超时 + 降级（只做线性裕度，跳过精确 ΔG），并记日志 |
| 产物 | 快照写入 `SavedData` + 版本哈希；可选导出审计文件（每物品的组成/证据/最紧约束） |

**审计文件**很关键：它让"100% 覆盖"变成可离线检查的声明，而不是启动日志里的一行字。

#### 10. 风险清单

| 风险 | 说明 | 对策 |
|---|---|---|
| 存档迁移 | 规则/表变化后旧世界的 patina 进度失效 | 进度以 `(化学版本, 组成)` 为键；版本变则按映射迁移或重置并提示 |
| 渲染缺口 | 无阶段模型的方块看不出变化 | 见 §5，明确边界；后续加覆层 |
| 玩家挫败 | 装备"无缘无故"变差 | 只改表面性质 + 可维护（蜡/油/干燥）+ 生成态已平衡 |
| 速率标定 | 太快像腐蚀，太慢像没做 | 以"世界年龄"为尺度：默认一个游戏日的暴露 < 1 级；数据可调 |
| 不可复现 | 固定点迭代对顺序敏感 | 全部有序遍历 + 迭代上限 + 收敛判据写进日志 |

### 16.59 物化（Materialize）：Form × Material × Presentation（2026-12-15 已对齐，v1 分类/投影/模板/贴图已实现）

> **2026-12-15 对齐结论（与下方草稿冲突时以本块为准，决定记录见 `systems/DECISIONS.md` FM1–FM6）**
>
> - `Form` 是 L4 materialize 的 **形态分类 / codec 视图**，不是新的化学身份原语；化学身份仍由元素计数、图结构、`Bundle`、结构态决定。
> - 词表、放置方式与匹配约束放 `data/elesora/rules/forms.json`；谓词复用 `preds/`，不另造选择器语言。
> - 最终手持 Form：`raw / nugget / dust / gem / ingot / plate / rod / brick / shard`；`gem` 是手持晶体形态，`StructureKind.SINGLE_CRYSTAL` 仍表示微观晶型。
> - 最终方块 Form：`block / slab / stairs / wall / pillar / pane / bars / fence / fence_gate / door / trapdoor / cluster / carpet`；命名按原版词缀。`bud` 暂不做；木质专用 `log/wood/stem/hyphae` 不进通用词表。
> - `brick` 独立 Form；`shard` 纳入 v1；`raw` 取代 `lump`；`nugget` 用原版词，不造 `granule`。
> - `carpet` 是薄层方块形态，不绑定羊毛、不做材质/结构名单查表；原版 `#minecraft:wool`→`block`、`#minecraft:wool_carpets`→`carpet`，材质组成仍可相同。未来若需材料可行性，由性质/结构派生谓词判断。
> - `vial` 不再作为独立物品；Ponder 引用改用原版空瓶子 `minecraft:glass_bottle`，hover/tooltip 仍读取栈上原有组成数据，不改原版瓶子行为。容器/器皿与 `article`/工具属于 COMPOSITE/Assembly/容器，不进入固相 Form 词表；`crucible` 从固相 Form 移出。
> - binding 编译期必须对齐 form 投影并进入快照/审计（`form_unknown`/`form_violation` 为派生审计量）；体积数值仍归 `binding/volume/*.json` + `VolumeModel`，质量仍归 `MassLedger`，`forms.json` 不重复写数值。
> - 现有 `SubstanceView.Form` 与物理 `Form` 撞名，计划改名为 `CompositionForm`。
>
> **2026-12-15 实现状态**：`rules/forms.json` 已落地（22 个 form：手持 9 + 方块 13）；binding 快照/审计/导出已带 form 投影与 `form_unknown`/`form_violation`；`#minecraft:wool`→`block`、`#minecraft:wool_carpets`→`carpet`；`elesora:vial` 已移除，`SubstanceView.Form` 已改名 `CompositionForm`；程序化灰度贴图已由 `tools/generate_form_textures.py` 生成（10 张物品牌 + 10 张方块牌，灰度 × 运行时 tint）。9 个手持 Form 物品（`elesora:form_*` + `FormItem` + `elesora:composition`）与 13 个方块 Form（`elesora:form_*` 方块/`FormBlockItem`/`FormBlockEntity`/`FormBlocks`）已注册；`FormMaterializer` 支持 `material × form → item/block` 与 `extract` 往返；`tools/generate_form_models.py` 生成全部展平 tintable 模型与 blockstate；`presentation/client/FormTint` 接入物品/方块颜色处理器。2026-12-15 继续实现 A–D：`FormProperties` 材质→属性派生视图（hardness/blast/light/friction/sound/thermal/conductivity/flammability/porosity/formValid）与 `FormBlockBehavior` 动态方块 getter；`FormBlockEntity` 温度 + `HeatData` 物品热组件 + `FormThermal` 相变（相→液/气，HeatLedger 闭合）与 `FormReaction` 反应组成更新；`rules/form_conversions.json` 单位 owner + `FormConversion` + `elesora:form_conversion` 合成配方；`rules/form_capabilities.json` + `FormCapabilities`/`FormElectrical`/`FormExplosive` 特殊能力通用层。详见 `systems/07-materialize.md §11.6` 与 `systems/DECISIONS.md` FM7–FM11。

**先回答"物品会不会推成液体、算不算错误"**：不算错误，那是**范畴错误**。`item` 不是相态的载体，`material` 才是。

```
物品 = 形式（form：块/锭/粉/瓶/桶/碗）
物质 = 组成（composition）+ 相态（phase）+ 结构（structure）
```

"这瓶药水是液体" 的准确说法是"**这瓶**（固体的玻璃壳）**装着液体**"。所以绑定要产出的是**分层**的组成，而不是一个笼统的"物品组成"。

#### 1. 三层与职责

| 层 | 回答的问题 | 数据/来源 |
|---|---|---|
| **Material** | 它是什么、什么相、什么结构 | 绑定（16.56–16.58） |
| **Form** | 它以什么形态被拿在手里 | `forms/*.json` + 组件推导 |
| **Presentation** | 它看起来/堆叠/工具属性如何 | 组成 → 颜色/粗糙度/图案 |

#### 2. Form 不写名单，靠组件推导

| 观测（原版组件/事实） | 推导出的 form | 说明 |
|---|---|---|
| 是 `BlockItem` | `bulk_solid` | 方块占据空间 ⇒ 固体 |
| 有 `use_remainder` | `container` | 剩下的是**空壳**（碗/瓶/桶） |
| 有 `potion_contents` | `vial` | 玻璃壳 + 液体内容 |
| 有 `durability` / `damage` | `article`（工具/装备） | 实体件，非散料 |
| 无上述特征、可堆叠 | `bulk_solid`（默认） | 标记 `form_unknown` |

**关键推导**：`use_remainder` 这一条同时解决桶、碗、瓶：

```
shell   = 剩余物（空桶/空碗/空瓶）的物质
content = 物品自身的物质
```

于是"水桶/蘑菇煲/药水/龙息"全部变成 `shell ⊕ content`，**不需要逐个声明**。龙息的 content 是气体，也自然表达。

#### 3. 错误分类（这就是"算不算错误"的答案）

| 情况 | 分类 | 处理 |
|---|---|---|
| 方块体相 = 液/气 | **hard** `form_violation` | 候选筛选阶段直接禁止 |
| 容器外壳 = 液/气 | **hard** | 同上 |
| 容器内容 = 固 | **soft** | 允许（悬浊液/膏体/药膏），记日志 |
| 粉末/片材 = 气 | **hard** | 同上 |
| 无 form 证据 | **soft** `form_unknown` | 默认 bulk_solid，标未验证 |
| "物品本身是裸流体" | 不存在 | 原版没有这种物品，不用处理 |

覆盖率记账改成：

```
bound / unstable / unknown / form_unknown
hard 违规 = 0 是硬门；soft 只统计不否决
```

这样"药水是液体"不会被误判为失败，而"泥土是液体"仍然会被抓住。

#### 4. 混合物的表现形式：Bundle → 呈现类

`Bundle` 只是"有哪些物质、各占多少"，它怎么"看得见"由 **Ω（互溶）× 相态 × 结构** 三个量决定：

| 条件 | 呈现类 | 例子（不写名字，只说结构） |
|---|---|---|
| `Ω > 2RT` 且 固+固 | **异质复合**：颗粒/脉状/层状 | 矿石、花岗岩类 |
| `Ω < 0` 且 固 | **均一固溶体** | 合金、掺杂晶体 |
| 固 + 液 | **悬浊/膏体** | 泥浆、药膏 |
| 液 + 液，`Ω < 0` | **溶液** | 盐水、酸液 |
| 液 + 液，`Ω > 2RT` | **乳浊** | 油水 |
| 含气 | **场** | 复用 `FieldManager`，不做方块 |

**这条是"混合物实际表现形式"的答案**：不需要给每种混合物写表现，只需要三个量 + 一张六行的表。

#### 5. 我们自己的 form 模板（真正需要新方块/物品的地方）

原版物品继续用原版形态和派生绑定。**新物质**（合金、合成化合物）需要能"装得下"：

```
item:  raw / nugget / dust / gem / ingot / plate / rod / brick / shard
block: block / slab / stairs / wall / pillar / pane / bars / fence / fence_gate / door / trapdoor / cluster / carpet
```

（容器/器皿/工具不属于固相 Form：`vial` 已删除，`crucible` 归容器，`pile` 仅作外观呈现，`bud` 暂缓。）

每个模板带一个 `material` 组件（与 `defects` 同级，**进身份**，因为它就是这个物品的本体）。这样：

- 任意物质都能被物化成合适的形态
- 熔炼/浇铸 = `material` 在 `Tm` 两侧切换 form（固 → 液 → 固）
- 原版锭 ↔ 通用锭 可以互转，但配方默认仍吃原版，避免连锁破坏

**身份问题**：`(material, form, structure)` 描述物化对象模板；按 `ONTOLOGY.md`，`form` 是 codec 形态分类/投影，不是化学身份原语，化学身份仍只由组成/图/结构态决定；`(item id)` 只是原版物品的退化情形。这与"名字只是标签"一致。

#### 6. 渲染：组成 → 外观（palette 的延伸）

```
color      = Σ x_e · color_e                    元素色的加权混合
metalness  = f(导电/自由电子)                    金属光泽
roughness  = f(结构：单晶 < 多晶 < 非晶)
pattern    = 呈现类（异质 → 颗粒/脉状；均一 → 纯色）
```

这不是"随机贴图"，是**同一套数据投影到视觉**。任何新物质都能立刻看起来像某种材料，不需要美术逐个做。

#### 7. 物化 = 绑定的逆映射

```
binding:     item   → material          （它是什么）
materialize: material × form → item     （怎么把它做出来）
```

这让"合成/冶炼/浇铸"变成同一个操作：找 form + 检查相态与温度，而不是每种产物写一条配方逻辑。

#### 8. 与已有设计的接缝

| 已有设计 | 在这里的角色 |
|---|---|
| `SolventModel` 的 roles（溶剂/骨架/功能） | 直接就是 `shell/content` 的角色化推广；valence 特判可以借这条替换掉 |
| `Formulation`（溶液/熔液/食物/药水） | 与 `content` 一一对应，不再另起一套 |
| `containers.json` | form 的容量/导热来源 |
| `FieldManager` | 气体呈现 |
| `defects` 组件 | 与 `material` 组件的同级先例 |

#### 9. 验收指标

| 指标 | 目标 |
|---|---|
| `form_violation`（hard） | 0 |
| `form_unknown`（soft） | ≤ 5%，且清单固定 |
| 容器类物品的 shell/content 都能分行显示 | `/elesora binding` 可见 |
| 任意 Bundle 都能落到 6 类呈现之一 | 覆盖 100% |
| 通用 form 的熔铸往返 | `material` 与质量闭环 |

### 16.60 角色不是本质：溶剂 = 连续相（对 `SolventModel` 的修正）

**结论**：溶剂 / 溶质 **不是本质**，是**封装概念**——"谁是连续介质、谁是分散相"。它必须由相态 + 分数 + 互溶度**派生**，不能存储、不能进身份。

```
连续相 = 在该温度压力下处于同一个相、且分数最大的组分
溶剂   = 连续相的组分
溶质   = 其余组分（分散相，可以是多相）
```

现状问题：`SolventModel.of` 用 `valence == 1` 挑 donor、`valence == 2` 挑 acceptor。这与化学无关，是纯特判，而且和"哪个组分构成连续相"是两件事。

替换方向：

| 现在 | 之后 |
|---|---|
| 全局固定一个 donor/acceptor 对 | `continuous(Bundle, T, P)` 查询 |
| 溶剂是"表里价数为 1 的元素" | 溶剂是"该物品组成里占连续相的那个组分" |
| `humidity` 依赖全局溶剂 | `humidity` 依赖"本世界最稳定的液相组分"（同一查询） |

**推论**：一个 Bundle 可以同时有多个**角色视图**（溶剂 / 骨架 / 功能 / 壳 / 内容），但它们全部是查询结果。`roles` 不写进 `Binding`，也不写进 `ItemStack` 的身份——这与"名字只是标签"是同一条原则。

**生物学系统**（延后）里"体液溶剂"就是 `continuous(body, bodyT, P)`，不需要为生物单开一套价数规则；卡住的 `valence == 1/2` 特判可以整体删除。

**已执行（2026-12-10）**：

1. `niches.json` 里我手写的 `solvent` 条目已删除——它把"低价数 + 高亲和"这块性质区域贴了个"溶剂"标签，而溶剂是**关系**不是类别，属于又造特判。
2. `SolventModel.of` 的 `valence == 1 / valence == 2` 选择已删除，改为**从相态推导**：在元素表里取"标准温度下为液相、熔点最低"的物质作为可动相（迁移相）。没有 valence 判据，没有 donor/acceptor。
3. `SystemTest` 的旧断言（"溶剂至少两个元素"）随之改为验证**推导性质**：两次调用同一物质、且有正的液相窗口。

覆盖表里 `solvent=34` 的条目已消失，剩下的都是性质区域（结构/工具/刃/耐火/导体/绝缘/燃料/磨料/炸药）。

### 16.49 附魔：结构缺陷操作，不是化学

**定位**：附魔不改变组成，只改变**结构/缺陷状态**。所以它的自然位置是 `structure` 轴旁边的一个 `defects` 视图，而不是新的物质。

| 连接点 | 原版机制 | 我们的对应 | 是否派生 |
|---|---|---|---|
| **可附魔性** | 每种材料写死（木 15 / 金 22…） | `enchantability = f(crystallinity, purity, latticeOrder)` | ✅ 派生（单晶/高纯 > 非晶/含杂） |
| **桌力（30 级）** | 书架数量 | 书架=有机纤维 → 贡献 **resonant 场强** | ✅ 场（复用现有场系统，新增通道） |
| **青金石** | 消耗品 | **催化剂**（净系数 0，损耗走熵） | ✅ 机理 |
| **经验** | 等级消耗 | **能量通道**（aetheric/radiant） | ✅ 通道 |
| **铁砧合并** | 转移/叠加 | 缺陷模式的**转移**，代价=机械能 + 熵增 | ✅ 操作 |
| **砂轮祛魔** | 返还经验 | 缺陷**退火**（结构回到低缺陷态） | ✅ 逆操作 |

## 效果 = 属性修饰，不是查表

```
sharpness  → 刃性（edge hardness）修正
efficiency → 硬度/脆性权衡
unbreaking → 韧性（toughness）修正
protection → 面密度/韧性修正
```

于是同一个"锋利 I"在世界 A 和世界 B 上数值不同，因为底材不同——**附魔是系数，不是固定值**。

## 反特判写法

- 不写 `#enchantable` 标签，而是 `enchantability(binding)` 计算
- 原版 `enchantable` 组件只作为**兼容锚点**：派生值与它冲突时记日志，不静默覆盖
- 附魔名仍是原版名（显示层），效果数值由我们的轴投影

## 一个必须定的边界

**附魔要不要进身份？**

| 方案 | 含义 | 后果 |
|---|---|---|
| **A 不进身份** | `defects` 存在 `ItemStack` 组件，不进 `Binding` | 身份空间不爆炸，✅ 推荐 |
| B 进身份 | `(组成, 图, 结构, 缺陷)` | 每个附魔组合都是新物质，缓存爆炸 |

推荐 A：附魔是**实例状态**，不是**物质身份**——同一块铁，附魔前后仍是同一种铁。

**已定（2026-12-10）**：采用 **A**。`defects` 存 `ItemStack` 组件（`elesora:defects`），不进 `Binding`；护甲纹饰同理，外观取表面层物质的颜色/光泽/氧化。

补充（2026-12-14）：数值投影、映射位置、轴集、只读边界、容量、与原版效果关系、铁砧代价见 `DECISIONS.md` EN1–EN7。

### 16.50 知识力（暂缓）

用户提出：世界需要一个**恒定的"知识力"概念**（暂定名），用于附魔/发现/知识类系统。当前不定义，只记录约束：

- 它必须是**公理级常数或每世界采样一次的常数**，不能是"资源条"（否则会退化成特判式货币）
- 它与 `R`、`κ` 同级：只出现在公式里，不出现在配方里
- 若引入，必须能解释：附魔为什么消耗经验、砂轮为什么返还、发现为什么加速
- 与 §16.49 的 `resonant` 场是**可能的两条路**（场 vs 常数），届时二选一或分层

**不在本轮实现范围内。**

### 16.51 名字只是标签（重要原则）

用户的关键类比：**"红"这个字不必对应某个固定的 RGB 值，它只是一个标签；真正确定的是坐标。**

推论：

- `minecraft:iron_ore` 只是**标签**，不承诺携带"铁"；底层是 `Bundle{矿物, 脉石}`
- 我们生成的元素名同样是标签；玩家可以重命名（L3），底层数值不变
- **不追求与 vanilla 语义一致**：用 `surprise`（"应像金属"）做软约束，而不是硬编码
- 因此"这个世界的铁矿不是铁"是**合法结果**，因为"铁"本来就只是个词

这也解释了为什么颜色/名称/相态图标都只是视图：**标签可换，坐标不移**。

### 16.52 混合物的可扩展地基

不新增"是不是混合物""稳不稳定"这类**存储字段**——它们是**可计算的谓词**：

| 量 | 定义 | 何时可用 |
|---|---|---|
| 是否混合物 | `fractions.size() > 1` | 立即 |
| 是否单质/化合物 | `fractions.size() == 1` 且图连通 | 立即 |
| 是否稳定 | `ΔG_mix < 0` | 已具备（`FreeEnergy.mixingGibbs`） |
| 是否会分相 | `ΔG_mix > 0` 只给“不稳定倾向”，不等于 binodal；binodal = `μ_i(x)` 公切线共存区，spinodal = `d²G/dx² = 0` | 判据已有；多相分离未实现 |

这样地基是**可扩展的**：`ΔG_mix` 已由 `FreeEnergy.mixingGibbs` 提供，Bundle 的结构无需改动。

**组分相态**：`Bundle` 的每个条目自带相态（油水、矿浆都是多相），不是一个整体相态。

### 16.53 结构态的证据（起步方案）

`structure` 先由**数据声明**（单件文件或方块 tag），等"加工历史"（冷却速率、机械处理）落地后再改为推导。

```jsonc
// data/elesora/binding/items/minecraft/glass.json
{ "structure": "amorphous" }
```

### 16.32 证据来源解耦：6 个独立系统

> 2026-12-15 复核：这是目标架构；代码中尚无 `EvidenceSource`/`Evidence` 实现（各 holder 仍直接读数据）。

绑定器只消费**统一的证据结构**，不直接读 tag/配方/组件。

| 系统 | 输入 | 输出（证据） | 独立理由 |
|---|---|---|---|
| **S1 TagSource** | item/block tag | family 提示 + profile 目标 | 只关心"属于哪一族" |
| **S2 RecipeSource** | recipe manager | 族等价 + 质量比例 | 只关心"和谁同质、比例多少" |
| **S3 PropertySource** | block state properties | profile 目标（硬度/可燃/透光） | 只关心"物理像什么" |
| **S4 ComponentSource** | data components | 功能必要条件（可食/可锻/可装瓶） | 只关心"能拿来做什么" |
| **S5 AnchorSource** | `binding/anchors/*` | 硬/软约束 | 只有"世界必须为真" |
| **S6 OverrideSource** | `binding/items/<id>.json` | 显式绑定（覆盖一切） | 只有"玩家说了算" |

统一结构：

```java
record Evidence(
    ResourceLocation target,
    String familyHint,              // 可为空
    Map<String, Double> profile,    // 目标轴值
    double weight,                  // 该来源的可信度
    SourceKind kind                 // S1..S6
)
```

**合并**：

```
优先级：S6 > S5 > S1 > S2 > S3 > S4
同一来源多条证据：profile 取加权平均，权重由来源决定
family：取最高优先级来源给出的 hint
```

每个 Source 是一个 `EvidenceSource` 实现（`load(reload) → normalize(registry) → emit(id)`），互不引用。新增来源 = 新增一个实现 + 一个 JSON 目录，不改绑定器。

### 16.33 数值分层：原子量 / 封装量 / 观测量

| 层 | 定义 | 例子 | 谁定 |
|---|---|---|---|
| **P1 原子量（primitive）** | 不能再拆、由世界生成的量 | 元素 `v/χ/γ/ρ/ε`、tag、`n_i`、`T`、`V` | 元素表 / 系统 |
| **P2 封装量（encapsulated）** | 由 P1 经**具名公式**算出的物理量 | 质量、熔点、硬度、极性、稳定性、**隔热性**、孔隙率 | 公式 + datapack 系数 |
| **P3 观测量（observable）** | 玩家能感知 / 游戏直接消费的量 | 相态、颜色、发光、放热、可食、可燃 | P2 的下游投影 |

关键规则：**每个封装量都必须是一个具名公式**（注册为原语），系数放 `formulas.json`。新增一个封装量 = 新公式 + 数据，不写在调用点里。

映射关系（当前 / 计划）：

| 封装量 | 公式 | 输入（P1） | 系数位置 | 状态 |
|---|---|---|---|---|
| 质量 `m` | `Σ n_i · (10 + 2γ_i)` | `n_i, γ` | 代码常量 10/2（待入 data） | ✅ |
| 极性 `π` | `\|χ_a − χ_b\| · min(n_a,n_b)` 或组成极差 | `χ, n` | — | ✅ |
| 稳定性 `S` | `base − π·w − \|γ̄−4\|·w + 环/离域/张力/拥挤项` | `π, γ, 拓扑` | `thermodynamics.json` | ✅ |
| 熔点 `T_m` | `melt_base + γ·w + π·w` | `γ, π` | `thermodynamics.json` | ✅ |
| 沸点 `T_b` | `boil_base + γ·w + m·w + (P−P0)·w` | `γ, m, P` | 同上 | ✅ |
| **孔隙率 `φ`** | 结构推导（空腔/环网比例，`Porosity` + `PorosityRules`） | 拓扑、组成 | `rules/porosity.json` | ✅ |
| **隔热性 `k_eff`** | `k_solid(1−φ)^1.5 + k_gas·φ`，`k_solid=f(γ, 离域)` | `γ, φ` | `formulas.json` | ✅ 公式，⏳ `k_solid` |
| 硬度 `H` | `γ̄ + 键级·w + 环数·w − 转动自由度` | `γ, 拓扑` | 待入 | ⏳ |
| 发光 `L` | `f(ε, 离域长度)` | `ε, 拓扑` | 待入 | ⏳ |
| 放热功率 `P_heat` | `(T_sys − T_amb) · conductance`（process） | `T, conductance` | `containers.json` | ✅ 公式，⏳ 宿主 |
| 可食 `edible` | 标签集合判定 | tag | `archetypes` | ⏳ |

**自检**：任何 P3 观测量都必须能沿 `P1 → P2 → P3` 追到源；追不到就说明有隐藏特判。

### 16.34 原语审查：能否再约简 / 是否完备 / 是否合理
#### 1. 原语否？——S1–S6 不是原语

尝试把六种来源互相归约：

| 来源 | 实际形态 |
|---|---|
| S1 tag | `Relation(item, tag, true)` |
| S2 recipe | `Relation(inputs[], output, counts[])`（n 元） |
| S3 block property | `Relation(blockstate, key, value)` |
| S4 component | `Relation(item, key, value)` |
| S5 anchor | `Constraint(when, require, mode)` |
| S6 override | `Relation(item, binding, value)` + 最高优先级 |

所以最小集是 **3 + 1**：

| 原语 | 作用 |
|---|---|
| `Relation(target, key, value, context)` | 断言"世界里有这么一条事实" |
| `Constraint(when, require, mode)` | 限制合法绑定 |
| `Preference(axis, target, weight)` | 约束不足时排序 |
| `Priority(source)` | 冲突时谁赢 |

tag / recipe / component / anchor / override 都只是**这些原语的编解码视图**。
推论：新增"证据来源"不该新增系统，而是新增一个 `Relation` 的 **codec**（读什么数据 → 变成同一张断言表）。

#### 2. 全面否？——三处表达不了，两处不值得

| 不能表达 | 原因 | 处理 |
|---|---|---|
| 连续场（T、P 随位置变化） | 不是"关系"，是解析函数 | 保持独立原语（`HeatField`），不塞进关系表 |
| 时序/机理步骤 | 需要有序序列 | 用 `Relation(target, step_i, …)` 带序号 |
| 概率/权重采样 | 值不是标量 | 值允许分布，权重进 `Preference` |

| 不值得精确表达（经济妥协） | 妥协方式 | 损失 |
|---|---|---|
| 真实孔隙率/晶格 | tag/拓扑代理 | 同物质不同结构可能同值 |
| 全量 stoichiometry 配方 | 只传播"同族"，不传播配比 | 蛋糕类混合物保持 opaque |
| 全部 data component | 只读约 10 个关键组件 | 冷门组件不参与 |
| 真实热传导 | 解析核 + 单系数 | 无各向异性 |

这些妥协必须**写在数据里**（`compromises` 注释或字段），不能默默承担。

#### 3. 合理否？——涌现结果的验收标准

"合理"不是像现实，而是**可接受**。给 6 条可测标准：

| # | 标准 | 度量 |
|---|---|---|
| R1 | 确定性 | 同 seed/同数据 → 绑定逐字段相同 |
| R2 | 单调性 | 内聚度排序 vs 硬度排序，秩相关 > 0.6 |
| R3 | 不塌缩 | 独立物质数 / 物品数 > 0.25 |
| R4 | 无矛盾 | 不存在被两个互斥约束同时命中的绑定 |
| R5 | 优雅降级 | opaque 率 ≤ 50%，且每条都有 `reason` |
| R6 | 扰动稳定 | 新增一条配方，绑定变化 < 5% |

**已知风险**：

- 配方族会把"所有木制品"并成一个物质（R3 会下降）→ 需要"结构差异"作为二级信号
- tag profile 是作者猜的，可能与配方族冲突 → 由 `Priority` 决定，冲突要记日志
- 数据包一改，同一世界内已缓存绑定不变，但**重载后**会变 → 绑定必须存快照 + 版本哈希

#### 结论

- **原语应约简为 3+1**（Relation / Constraint / Preference + Priority），六种来源降级为 codec
- **完备性可接受**：连续场与机理序列已在别处表达，其余靠代理
- **合理性可测**：R1–R6 全部能写成测试；R3/R6 是当前最危险的

### 16.35 守恒优先 + 质量亏损的补偿公理

> 2026-12-15 复核：`MassRules.alpha/kappa` 已加载但当前无消费者；本节公理尚未接线。

**原则**：质量不能凭空消失。配方/熔炼造成的质量差必须记账，不允许静默丢弃。

```
m_out + m_vent + m_energy = m_in
m_vent   = α · deficit          (α = vent_fraction，数据)
m_energy = (1 − α) · deficit
ΔH_bonus = m_energy · κ          (κ = 每单位质量的能量当量，世界常数)
```

- **亏（output < input）**：一部分逸散到大气（汇），一部分转成**能量密度**。
  于是木炭"更轻、更热"是推导结果，而不是我们单独给木炭写特例。
- **盈（output > input）**：必须从环境摄入（空气/水等），并要求环境里存在可摄入物种；
  否则该配方判为**非守恒**，拒绝绑定（记日志，不静默）。

这属于"脱离现实、但可自洽"的公理：现实里木炭的失重变成 CO₂/水，我们允许它**部分变成焓**，
用 `α` 与 `κ` 两个系数控制"多现实"。这两个系数进世界规则（每世界可采样一次）。

### 16.36 隔热 / 隔音 / 易燃：三个不同的封装量

它们不是同一个轴，甚至可以**反相关**：

| 量 | 主导因素 | 公式草案 | 典型反例 |
|---|---|---|---|
| 隔热 `k_eff` | **孔隙率 φ** | `k_solid(1−φ)^1.5 + k_gas·φ` | 混凝土致密→隔热差 |
| 隔音 `TL` | **面密度**（质量定律）+ 吸声 | `20·log10(m_area·f) + α·φ` | 羊毛轻→隔音差，但吸声好 |
| 易燃 `ignition` | 化学（挥发分、ε、O₂、T） | 走反应通道，不是材料常数 | 铁致密但不燃 |

**关键区别**：隔热与 φ 正相关，隔音主要与面密度正相关——所以"轻而蓬松"的羊毛隔热好但隔音差；
"重而致密"的混凝土反过来。

**注意一个游戏事实**：原版羊毛会**完全遮挡振动**（sculk 传感器）。这是**游戏规则**，不是物理推导。
所以它是 `acoustic_occlusion` 类型的**贡献/锚点**（数据），不能拿来当"羊毛隔音好"的物理证据。

**结论**：三者分别建模，不合并成一个"隔绝性"轴；易燃根本不属于传输量，而是反应触发条件。

### 16.80 绑定改为"守恒派生"（2026-12-10）

**用户判断**：绑定不该是"物品 id → 化学式"的查表，而是"这次合成台放了什么 → 产物是什么"。基本件静态，其余由配方输入推出来；式是元素计数（`C2O5V3`）。

**硬律（不可协商）**

```
对任意配方/转化：输入 I → 输出 o
1. 支撑：E(o) ⊆ ⋃ E(i)                  不能凭空生出新元素
2. 计数：count_o(e) ≤ Σ n_i·count_i(e)    每种元素不能凭空变多
3. 质量：m(o) ≤ Σ n_i·m(i)               整体可以消失（损耗）
```

**落地**

| 组件 | 作用 |
|---|---|
| `RecipeGraph` | 从 recipe manager 建 输出→槽位 图；槽位保留全部候选（tag 不取首个） |
| `Conservation` | SCC 分环 → 依赖序两遍派生；输出 = 输入混合按质量加权，再按产物自身支撑筛元素 |
| `Composites` | 无配方方块：无工具掉落若为另一物品且支撑覆盖，则 `宿主 ⊕ 覆盖层` |
| `Operators` | 每条配方按自身数据判 combine/eliminate/react/reshape；工位只作先验，冲突记日志 |
| `RootHolder` | 派生件的族标签 = 谱系根（最重输入递归到底），替掉"材料键" |

**派生规则**

```
槽位权重 = 组成质量 × 体积 × 质量因子
mixture  = Σ 槽位（候选平均）× 权重
kept     = 产物自身支撑 ∩ mixture 支撑        （同族变异时丢掉 <20% 的痕量输入）
counts   = 8 原子预算按 mixture 比例分配，硬上限 8
环        = SCC 合并取均值（锭⇄块 9:1）
自指边    = 输出出现在输入槽（染色/重涂）→ 跳过，回落到真实配方
```

**实测**

```
binding conservation: outputs=828 derived=828 repaired=335 rebuilt=0 unresolved=0
                      cyclic=48 pooled=3 distinct=101 phaseClash=0
binding composites:   blocks=257 applied=10
binding operators:    {reshape=193, combine=137, react=363, eliminate=135}
  by station: crafting={combine=137, eliminate=135, react=298, reshape=35}
              stonecutting={reshape=127, react=40}  smelting={reshape=25, react=20}
binding tag dirt:   6 formulas [dirt Ow2Sw3On3, grass_block DOw2Sw3On3,
                                mycelium Ow2Sw3On3Sh, coarse_dirt, moss_block, muddy_roots]
binding tag planks: 2 formulas [wood Do3Et3Ar2×10, bamboo Er2Et3Ye3]
binding tag logs:   1 formula  [Do3Et3Ar2×40]
binding tag wool:   1 formula  [An3Se2Ar3×16]
binding tag swords: 5 formulas [wooden_sword=Do3Et3Ar2, iron=E3In2Ne3, diamond=ErV7, …]
binding tag wooden_stairs: 2 formulas [oak Do3Et3Ar2×10, bamboo Er2Et3Ye3]
binding coverage: 1224/1224 (100%)   phase violations=0   tests 143/0
```

**结论**

- 草/菌丝/泥土：三种不同式（草 = 泥土 + 覆盖元素，菌丝 = 泥土 + 另一种覆盖元素）。
- 木板/木棍/楼梯/木剑：`Do3Et3Ar2`，与原木同式；竹制品单独一式。
- 铜矿/深板岩铜矿：两相不同（脉石不同），符合矿石模型。
- 工位 ≠ 算子：合成台 298 条被判 react、135 条 eliminate，说明"合成台=组合"只是先验。

**已知残余**

1. ~~`wool_carpets`（`E2OAn2SeLeAr`）仍不等于羊毛（`An3Se2Ar3`）：地毯染色配方的候选表里缺自身，未被识别为自指边。~~ → 2026-12-15 复核：§16.84 已记录地毯=羊毛修复。
2. `netherite_sword` 含 O/H/Le：下界合金链的输入本身带这些元素，可解释但不好看。
3. `root` 标签取"最重输入"，多输入装配（信标、TNT）会归到某一个根，标签偏粗。

**下一步**：自指边按"同物质族"识别（而非 id 精确匹配）、按部件显示、把 `Operators` 接到反应速率上。

### 16.81 每栈组成组件 + 器物构件显示（2026-12-10）

> 阅读限定：下文描述当时的实现。保留实际来源是设计目标。质量加权后的简式、支撑裁剪与 tooltip 均不能证明逐元素守恒。若同色异源在现有栈中已不可区分，不得靠 RGB 逆推出染料。

**动因**：染料应当"罂粟染的和甜菜根染的不一样"，但静态绑定只能给一个规范值。组成必须能落在**栈**上。

**新增**

| 组件 | 作用 |
|---|---|
| `ElementCount.CODEC / STREAM_CODEC` | 元素计数的序列化 |
| `CompositionData(formula, counts)` | 栈上的组成：式子 + 计数，`persistent` + `networkSynchronized` |
| `ElesoraComponents.COMPOSITION` | 注册的 `DataComponentType` |
| `CraftingComposition.onCrafted` | `PlayerEvent.ItemCraftedEvent`：读合成格里的**实际栈**，按质量加权合并，按产物支撑筛选，写回组件 |
| `BindingTooltip` | 栈上有组件就用它的式子，否则回落静态绑定 |

**写入策略（不污染原版）**

```
输入里有任一带组件  → 一定写（传播）
产物组成 ≠ 静态组成 → 写（多义）
否则               → 不写，保持原版无 NBT
```

所以铁锭这类"多条配方但组成一致"的物品不会被写 NBT；不同来源的染料会各自带组件、互不堆叠。

**器物（组合）显示**

`BindingSnapshotPayload` 增加 `artifact` 标志与 `parts`：

```
物质：组成 Do3Et3Ar2
器物：构件 head <式> · handle <式>        （Shift 再给总账，标注"仅核对"）
```

**一致性闸门**：构件式必须能复现器物自身式（支撑为子集、计数误差 ≤2），否则不显示构件、只显示式。
这条闸门当场抓出了下面的种子问题，因此暂时把错误的构件显示挡掉了，而不是让它说谎。

**新证据（同一份启动日志）**

```
binding tag minecraft:leaves:  1 formula [E2Ke2An3 ×10]      ← 树叶不再 5 种式
binding tag minecraft:saplings:1 formula [L2Or3Ti3 ×10]
binding tag c:gems:   4 formulas [diamond R2V3Ye2, emerald E3In2Ne3, amethyst U2Do2Er2, quartz D3Er2Ry2]
binding tag c:ingots: 4 formulas [copper E3InNe3, iron E3In2Ne3, gold ErRV5Ye, netherite Er2Ot2Ry3]
binding tag c:raw_materials: 1 formula [EUDoEr2InNe2 ×3]     ← 生铜/生铁/生金同式（问题）
binding conservation: outputs=828 derived=828 repaired=335 rebuilt=0 unresolved=0 phaseClash=0
binding coverage 1224/1224 (100%)   phase violations=0   tests 147/0
```

**定位到的真正瓶颈：非方块种子的身份**

`diamond = R2V3Ye2`（与石/铜同带）、`raw_copper = raw_iron = raw_gold = EUDoEr2InNe2`、`stick = Er3R2In2`（选了竹子的配方）。
根因不是派生，而是**种子的证据不足**：非方块物品 `Block.byItem` 为 AIR，特征几乎全零，只能落进"物品带"，而带与带之间没有语义差异。

可用的结构性锚点只有两条，都还没接：

1. **来源方块的特征**：`diamond` 的来源是 `diamond_ore`（硬度 3.0 / 石声），用它替换空特征；
2. **物品类别标签**（`c:gems` / `c:ingots` / `c:raw_materials`）：作为"身份组"而不是"组成共享组"。

`stick` 的两配方（木板 / 竹子）属于"多来源"，正是每栈组件要解决的：静态值只能是规范值，实际值由合成时的输入决定。

**下一步**：接来源方块特征作为种子主证据 → 再放开构件显示闸门。

### 16.82 种子主证据 = 来源方块特征（2026-12-10）

**做法**：新增 `SourceBlocks`（方块 → 单掉落物 的反向索引，挑硬度最低的来源）。
`ItemFeatures.of` 在 `Block.byItem == AIR` 时改用来源方块的特征，而不是全零。

**派生再修两条**

1. **规范配方按质量选**：同一物品多条配方时，选"输入总质量最大"的那条（`stick` 从竹子改回木板）。
2. **装配不再被基底支撑裁剪**：多来源（≥2 种物质）时，输出取各自物质的主导元素各一个（最多 3 个），
   所以"钻石剑"的式里同时有钻石元素和木头元素；单来源（提取）仍按基底裁剪。

**实测**

```
binding conservation: outputs=828 derived=828 rebuilt=0 unresolved=0 cyclic=48 snapped=1 distinct=215 phaseClash=0
binding craft probe: polymorphic=261 differing=77
  e.g. magenta_dye(5) E3L2An3 | E2L2An3, diamond(5) D8 | D2I3Ra3, copper_ingot(8) D5I3 | DE2UIYNe2
binding tag c:dyes:   10 formulas
binding tag c:ingots:  4 formulas [copper DE2UIYNe2, gold DITRV2YeRa, iron E2ITYNe3, netherite …]
binding tag c:gems:    6 formulas
binding tag c:rods:    2 formulas [stick T6V2, blaze_rod U2Do2Er2]
binding tag minecraft:swords: 6 formulas
binding tag minecraft:logs:   1 formula [Do3T3Ar2×40]
binding tag minecraft:planks: 2 formulas [wood Do3T3Ar2×10, bamboo T2V3Ye3]
binding tag minecraft:dirt:   6 formulas
parts diamond_sword = [head DI2RVYeRa2, handle T6V2]     ← 闸门打开，构件=钻石+木
binding coverage 1224/1224 (100%)   phase violations=0   tests 147/0
```

**尚未修**

1. ~~`raw_copper` 与 `raw_iron` 仍同式（`E4V2Ne2`）~~ → 2026-12-15 复核：`bind_dump.tsv` 中 `raw_iron=EOl2`、`raw_copper=ETa2`，已不同式。
2. ~~`wool_carpets`（`E2L4An2`）仍不等于羊毛~~ → 2026-12-15 复核：§16.84 已记录地毯=羊毛修复。
3. 魔法/附魔类物品表达式偏长（`netherite_sword E2UEr2OtRy3Le`），因为输入链本身多元素。

### 16.83 质量账本 + 非简单合成标签（2026-12-10）

**原则**（用户定）：先让最大多数配方满足守恒；实在不守恒的**不改数值硬凑**，而是判定"它不是简单合成"，打标签留待以后改配方/换机器。

**`MassLedger`**（沿配方链推导质量）

```
种子：体积 × 密度因子（几何质量）
派生：Σ 输入质量 × 元素保留率 / 产物数量
选边：优先"单位质量最省"的配方（守恒友好），跳过循环依赖
收尾：迭代 6 次，凡 out×count > in 就把 out 压到 in/count（单调下降，必收敛）
```

`BindingSolver.compose` 若有账本值就用账本值，否则回落体积质量。

**`MassAudit`**（打标签，不改值）

```
|r−1| ≤ 5%   → conserved
r < 0.95     → loss        （提取/提纯，允许消失）
r > 1.05     → nonSynthesis（不是简单合成）
|r−1| > 25%  → 该产物打 tagged，tooltip 显示 "⚠ 非简单合成"
```

**实测（同一份日志）**

```
relations stonecutting: unity=227 loss=23 gain=0     ← 原来 gain=46，已归零
  copper_block->chiseled_copper x4  r=1.0  m=132.2/132.2
relations blasting:     gain=0
relations smelting:     gain=1
relations crafting:     unity=532 loss=278 gain=78
mass audit: conserved=864 loss=369 nonSynthesis=17 tagged=257
```

**结论**：切石机/高炉这类 1→N 已经守恒；合成台剩下的 78 条视为"非简单合成"（染色、织物、模板压印等），保留标签，不动数值。

**下一步**：给这些 tagged 配方在配方书/图鉴上显式标注，或按用户方案改成专用机器。

### 16.84 同物质守恒（Preserve）+ 覆盖层用颜色定（2026-12-10）

**Preserve 短接**：一条配方若所有槽位解析到**同一种物质**（同 `MaterialKind`），则产物直接取该物质的组成，不做 3 元素裁剪。
于是"原木=木板=木棍=羊毛=地毯"严格相等，而不是"近似"。

**覆盖层改用颜色**：草/菌丝/灰化土的掉落都是泥土，特征又几乎相同，之前会撞成同一个覆盖元素。
改成 `floorMod(tagHash×31 + mapColour 分量, 候选元素数)` 选取覆盖元素——颜色是它们唯一的真实差别。

**实测**

```
binding tag minecraft:wool_carpets: [DEU2LAnSeW×16]   = 羊毛  ✓
binding tag minecraft:wool:         [DEU2LAnSeW×16]
binding tag minecraft:dirt: 7 formulas
  dirt E2Ow2On3 | grass E2Ow2HOn3 | podzol E2Ow2On3Ar | mycelium E2Ow2VOn3 | coarse | moss | muddy
binding tag minecraft:logs:   1 formula  [Do3T3Ar2×40]
binding tag minecraft:planks: 2 formulas [wood Do3T3Ar2×10, bamboo R2V3In2]
  parts diamond_sword = [head DI2RVYeRa2, handle Do3T3Ar2]
mass audit: conserved=898 loss=334 nonSynthesis=18 tagged=250
binding coverage 1224/1224 (100%)   phase 0   tests 147/0
```

**仍未修**：`raw_copper` 与 `raw_iron` 同式（两种矿方块的硬度/音效/颜色完全一致，现有特征里没有可分的量）。
需要新的证据源（矿脉标签或掉落数量进轴），先挂着。

### 16.85 全量验收工具 + 容器内容物（2026-12-10）

**审计工具**（用户要求"写个工具快速验证所有 bind 产出"）

```
启动时自动跑，也可在游戏内 /elesora audit 重跑
输出：<服务器目录>/elesora/bind_audit.tsv
列：  id  formula  elements  phase  mass  ledger  artifact  parts  unstable  flags
```

`ledger` 列用来区分"质量来自配方账本"还是"体积兜底"，是定位质量问题的关键。

**本轮审计发现并修掉的三类问题**

| 现象 | 根因 | 修法 |
|---|---|---|
| `netherite_sword` 质量 6.69、无构件、`ledger=-` | `SmithingRecipe.getIngredients()` 返回空，锻造配方从未进图 | 用 `isTemplate/Base/AdditionIngredient` 反查三格建边 |
| `shield` 质量 438.52 | 质量取每槽候选的**最大值**，被竹子木板抬高 | 改为候选均值；盾牌 → 246.07 |
| 式子 8 元素、`红石粉` 与 `Shift 组分` 对不上 | 式与组分来自两条计算路径 | 单物质不显示组分；多组分格式统一 `名称 式` |

**容器类特判**（`ContainerView`）

```
BucketItem  → shell + 流体（BuiltInRegistries.FLUID 的路径做身份）
PotionItem  → shell + 药水（POTION_CONTENTS 的 potion id + 效果列表做身份）
组成 = 原式 + 内容物哈希加 1（元素集合不变，系数不同）
构件 = [shell <式>, content <内容名>]
```

于是水桶、岩浆桶、各种药水不再共用 `L2Do2Er2`，且 tooltip 的构件行能读出内容物名字。

**仍未修**：`saddle` 既无配方也无内容物，仍与药水同式——它属于"来源不足"，只打 `unsourced` 标记，不编造。

### 16.86 变体原语：物理变化 = 别名，化学变化 = 独立（2026-12-10）

**动因**：铜的风化/氧化/涂蜡此前被"方块类继承"启发式当成了同一种物质，导出了错误的等式；而铁砧 `chipped/damaged` 又确实该与铁砧同式。两者的区别不是"有没有配方"，而是**变化是物理还是化学**。

**判据（第一性原理）**

```
物理变化（塑形/单位换算/损伤）  → 组成守恒，式完全相等
表面附着（涂层、着色剂留存）→ 保留基材和附着物，按可分离性选组合或混合视图
化学变化（如有成键变化的氧化）→ 按实际反应物、产物与反应进度结算
```

所以绑定里需要一个新的规则原语：**变体（Variant）**，带一个 `change` 维度。

**原语（代码只按数据分派，无物品名）**

| Kind | 语义 | 组成 |
|---|---|---|
| `VARIANT` | 物理变体（`kind=physical`） | = 基体的组成（别名，不重算） |
| `STATE` | 化学变体（`kind=chemical`） | 自己的组成（独立物质，绝不并入基体） |

`Primitive.of(id)` 最先查变体表；命中即返回 `VARIANT/STATE` 与基体 id。其余原语（SUBSTANCE/FORM/COMPOSITE/EXTRACT/CONTENT/ANCHOR/UNSOURCED）不变。

**数据（datapack）**

`data/elesora/binding/substances.json`：

```json
{
  "variants": [
    { "kind": "physical", "base": "minecraft:copper_ingot",
      "members": ["copper_block", "cut_copper", "chiseled_copper", "copper_grate"] },
    { "kind": "physical", "base": "minecraft:anvil",
      "members": ["chipped_anvil", "damaged_anvil"] },
    { "kind": "chemical", "base": "minecraft:copper_block",
      "members": ["exposed_copper", "weathered_copper", "oxidized_copper"] }
  ]
}
```

- `physical` 成员 = 基体的别名；导入阶段一次性 `force(member, base 组成)`。
- `chemical` 成员**不别名**，各自派生/立项，只是被打上 `STATE` 标记。
- 声明过的变体**同时从** `poolFamilies`（单位换算池）与 `propagateForms`（方块类继承）两个启发式里排除，避免"两套逻辑打架"。

**塑形一致性**

`shape()` 碰到 `VARIANT` 时**按其基体塑形**（`shape(base, 组成)`），而不是按自身标签再裁一次。否则 `copper_block`（`c:storage_blocks`，被裁到 2 元素）与 `cut_copper`（不被裁）会分叉。审计里 `VARIANT` 计入复合物的长度额度（沿用基体的长度上限）。

**实测（同一份启动日志）**

```
copper_ingot = copper_block = cut_copper = chiseled_copper = copper_grate = D3Er4   ← 物理，相等
anvil = chipped_anvil = damaged_anvil = E2SSw2Et                                   ← 物理，相等
exposed_copper = weathered_copper = oxidized_copper = R2On3Ye2                    ← 化学，与基体不同
iron_sword EDoSUrSwEtAr / stone R2On3Ye2 / andesite DErROnRyYe                      ← 未回归
primitive: VARIANT / STATE 出现在审计列
binding audit: items=1224 long=0 noParts=0 ledgerError=0  tests 155/0
audit parts mismatch=11（三部件复合物原子预算那一类，未动）
```

**为什么不是"给铜写死"**：变体表是 datapack 数据，换任何 `kind` 组合都走同一条 `Primitive` 分派；代码里没有铜、铁砧或任何物品名。

**待议（下次）**：整套 datapack 的组织方式需要重审；`state/copper` 旧标签文件已不再被读取，`substances.json` 是否并入统一的 relations 文件届时一并定。

---

### 16.87 分离与提纯：局部规则的涌现（方向已定，未实现）

分离提纯不是"操作"原语，而是 `Bundle` / `Formulation` 的**无键代数在势差下的自然结果**。设备只提供边界条件（容器、温度、排液口、汇），不提供配方、不新增注册表。玩家永远不操作"萃取"这个概念，只做边界条件的事；分层、分配、移出产物后反应恢复，都是局部规则自己发生的。

**核心原则：各管各的，各司其职。** 每个子系统只回答一个问题、只写自己的原语、只读别人的派生视图。整体看起来复杂，只是局部规则叠加的表象——复杂度在观察者的描述里，不在规则里。耦合只有两种：派生视图（上一步输出是下一步输入）和势差（R5：各系统只看到 `Δχ` / `Δμ` / `ΔP`，自己决定动不动）。

**已定决定（2026-12-14）**

1. 介质 / 溶质的角色由**摩尔分数阈值**派生，不依赖尚未落地的 `Formulation` role。
2. 允许同一物种**跨两相分数分配**——这是真萃取的前提；布尔互溶做不到。
3. `polarity_gap` 放 `fluid.json → mixing`，与密度轴分开，避免和 `solubility` 参数出现双真相。

**两个轴必须分开**

| 问题 | 判据 | 当前代码状态 |
|---|---|---|
| 能不能互溶 / 溶质往哪相跑 | 极性差 / `Δμ` | `Solubility` 已有链路；`Miscibility` 已改用极性差（`polarity_gap`），密度只排序 |
| 谁在上谁在下 | 密度（重力势） | 正确 |

`Miscibility.miscible()` 当时是 `|Δdensity| ≤ density_gap(400)`；`Solubility` 已具备完整亲和链：`CompoundMetrics.polarity/cohesion` → `polarityOf = tanh(polarity/scale)` → `base·exp(−(polarityWeight·|Δpolarity| + cohesionWeight·cohesion)/(R·T))`，以及 `mixedPolarity/mediumPolarity`。亲和力原语已经在，分相判据已于 2026-12-15 接上（改用 `mixing.polarity_gap`，见 `BUGS.md` X1）。密度只保留"排序"职责。

**职责表（谁也不许写别人的状态）**

| 子系统 | 只管 | 绝不管 |
|---|---|---|
| `Miscibility` | 介质间极性差够不够大 → 分不分相 | 谁在上、往哪转移、溶多少 |
| 密度 | 重力势 → 层的上下顺序 | 能不能互溶 |
| `Solubility` | 给定溶质 + 相极性 → 溶解度 | 相是否存在、相在哪 |
| `ContentCell` 账本 | `Σn` 守恒、取/放记录 | 分层结果、反应方向 |
| `ReactionEngine` | ΔG / Ea / 通道 / 通量 | 层结构、物品名 |
| 容器 / 工作站 | 提供 `T/P/V`/边界/汇 | 配方、产物 |
| 渲染 | 画层 | 写账本（R6） |

**局部流水线（逐步独立，串起来才像"操作"）**

```
摩尔分数阈值 → 介质/溶质角色（视图）
介质极性差 > mixing.polarity_gap → 分成两个相（Miscibility）
密度 → 相排序（LiquidLayers）
Solubility(溶质, 相极性) × 相体积 → 各相份量（允许跨相分配）
Σn 前后闭合 → 守恒审计
渲染 → 只读画层
```

每一步可单独测、单独关掉：关掉溶解度分配只剩分液，打开就出现萃取——不是加了一个功能，是加了一条局部规则，整体行为自己变了。`D`（分配系数）是两份 `Solubility` 的比值，是派生量，不是写死的数字。

**必须守住的失败模式**："各管各的"成立的前提是没有人写别人的状态，否则涌现退化成第二真相。历史上出现过三条这类病灶——`ThermoSystem.setPressure`（T1）、Java/datapack 双份 `0.012`（T3）、`S_mix` 无人接线（T2），三者均已在 2026-12-14 修复（P 派生、常量只留 datapack、`FreeEnergy.mixingEntropy` + `mix` 项）。因此本节明确：**相结构不落存档、分配结果不落存档，只有取出后的 `compound_sample` 进账本**。

**前置债务**：互溶分组的传递闭包问题（`BUGS.md` W25）仍需修；此前的 `mix()` 丢 `rejectedVolume` 与 `Map.copyOf` 顺序问题已修复。改成按相分数分配后，复杂度降为 O(物种×相数)。

**验收**：双层层截图已存在；补 GameTest——取层前后 `Σn` 闭合（含残渣），以及"产物积累停住的反应在排掉一层后恢复"。

**跨存档可迁移的规律**："极性差大就分相、溶质往亲和的相跑、移走产物反应继续"；不迁移"哪两种物质分层"——那由种子和组成决定。

### 固相 Form 固化状态（2026-12-15 追加）

- **热与相变**：`FormBlockEntity` 持久化 `composition/temperature/structure/phase_change_progress/target/reaction_progress/reverse_composition/reaction_direction/catalyst_* /diffusion_gradient_used`；`FormThermal` 实现 solid→liquid/gas、liquid/gas→solid、潜热钉温平台（`T_m/T_b`）与密封容器 R4 饱和蒸气压限制，全部经 `HeatLedger`（含 `solids`/`items` 账目）闭合。
- **结构态与物性**：`elesora:structure` 加工结构组件 + WS11/WS19/WS25 `Da` 冷却判定；`FormProperties` 输出 `k_solid/φ/k_eff`（结构感知 `PorosityRules` + `InsulationModel` + `VolumeModel` 面积）；WS24 `Bi` 守卫；`Enclosure.geometryKey` 与 `EnclosureWallSavedData` 持久化 `T_wall/C_wall`（WS17）。
- **多相反应与能力**：`FormReaction` 覆盖固-气/固-固/固-液、表面催化、孔隙比表面/扩散预算、进度/平衡/逆反应组成、化学计量回吐多邻接相；`FormExplosive` 红石触发、`FormElectrical` 红石发射/衰减已接线。
- **质量/体积与 units**：`rules/form_conversions.json` 的 22 个 units 与 `VolumeModel`/`VoxelShape` 按 `S=2073600` 统一（`volume=units/S`）；`binding/volume/form_*.json` 补齐 9 个手持 Form 精确体积，`VolumeModel` 支持精确 ID；`FormPhysical` 统一 `volume/mass/density/conservesVolume/conservesMass` 投影并按全 22 Form 校验。
- **要求谓词**：`forms.json` 的 `requires` 已实现为材料派生属性谓词（`elesora:material_property`），约束不再重复存放在 `form_properties.json`。
- 最新验证基线：单测 434/0、GameTest 135/135、`gradlew build` 通过（提交 `7b02f6b` 起）。

### 有限液体与计量（2026-12-16）

- 每个物种的 `n_i` 表示配方单元的物质的量。体积是独立状态。已有 cell 在桶、瓶、吸收体、场和液体方块间流转时直接搬运原有份额。仅有体积的天然边界和未带 cell 的流体容器用同一换算 `n = ρ V / M`，其中 ρ 为该世界的液体密度，M 为组成的式量，单位采用模组内部标度。旧存档的 n 不重算。各组分按 `n_i M_i / ρ_i` 归一分摊实际体积，分相、扩散、抽取和汽化共用这套口径。相密度用各组分质量之和除以估算体积之和。液体方块从仅含组成的指令输入初始化时也用同一换算。蒸发与冷凝移动完整配方单元，允许小数 mol，保持元素变体。满格不吸收，潜热按实际转移的原子摩尔数计。各物种用自身式子判断相态，未挥发的物种留在原位。禁止把按库存放大的混合物视图送入分子图或结构哈希。
- 转移逐物种核对 `Σ n_i`，混温按实际接收量的热容加权。反应按计量数 ν 和进度 ξ 计算 `Δn_i = ν_i ξ`，上限为所有反应物 `n_i / |ν_i|` 的最小值。封闭反应逐元素（含变体）检查 `Σ_i a_ei ν_i = 0`，其中 a 是式中计数。质量由元素账派生，分子总摩尔数可以变化。开放系统要计入实际跨界通量。天然储层补给只与绑定介质交换体积，溶质的量不随总量同比放大或缩小。有限液体倒回天然储层时逐物种按 `n_i M_i / ρ_i` 还原边界体积。
- 自由液体优先下落，先填下方有限液体的剩余容量。水平扩展到空格沿用原版坡度搜索。已连通的液体方块按实际体积差找平，整份搬运各组分，按热容混温。孔隙储液按剩余容量接收。液体分层与分液共用 §16.87 的分配结果；介质间按两两极性相容分组，溶质才按介质体积与温度相关亲和力分配。全部低于介质阈值时仍按两两相容分组。
- 耕地的水源资格来自已加载液体中达到介质比例的可灌溉组分。高温液体不提供灌溉。按原版同层或高一格的水源范围给 NeoForge 提供临时灌溉区域，湿度升降和降雨仍由耕地自身处理。与原版水一样，仅判断水源存在，不从账本扣液。海绵实际吸走液体时则必须扣账。
- 取样瓶按点击高度只取选中相，取完为止。手持带组成的非方块 Form 潜行右击液体或相邻接触面可尝试溶入一件。以一整块对应的 `reaction_moles` 为换算基准，按 Form 体积缩放，保证同材质形变前后总投料相同。溶入体积按 `n M / ρ` 估算。单次只接收整件，若容量不足、没有介质或加入后的摩尔分数超过 `min(1, s(T, p) / γ)`，物品留在手中。p 是介质极性。对多层液体按各相分配后分别核对上限。此处只判断本次投料，不追溯旧液体的析出。




### 2026-12-18 联合结算与恢复

水平相邻且有液位差的已加载液体方块按连通分量读取同一批初值，重力优先。每批最多 64 格，超出部分后续重新采样。提交前复核方块实例和库存，提交后先标记全部参与格待保存，再通知邻格。载入以方块库存为准，修复派生热量和液位，禁止从热量反推 mol 或重放输运。

### 2026-12-18 持久化边界

跨区块水平联合结算使用维度内的预写日志。单批所有成员的方块世代、前序编号、初值和终值写入同一带校验帧，强制写入完成才提交内存。重启逐格按世代、编号和初值匹配，已提交不重复，缺证不猜。日志不负责普通区块回档、玩家背包或未保存的新方块。

### 统一流体存档与背包交换

液场、储层、气场及手持交换凭据在每个维度共用一份 SavedData。保存时一次抓取活动与暂停气体，不在模拟 tick 内为每次交换写盘。恢复只能在物品槽位前后状态与提交顺序均吻合时执行。不同维度、区块方块实体与世界数据之间仍需单独的提交证据。

重力耦合仅开放给已加载、无实体阻挡、同物质的自由液场与相邻原版储层。液场在上时向下交付，储层在上时只释放超过基准体积且可由下方已有液场接收的余量。不凭原版源方块创建物质。跨表示时逐物种复核实际 mol 差额和显热差，超出数值精度或超出温度范围拒绝整笔。热量及环境收支与物质一并保存。

玩家交换记录的世界侧必须和直接承载物质的库存一起保存。液场和储层用维度存档，方块实体取样及单格部件放置用区块附件。维度在登录时核对，区块在发送时核对，按各自的前后槽位图重演或撤销，不能强制加载邻块。玩家主动移动物品产生歧义时拒绝自动修复。

气体凝结按完整物质身份分别计算分压与饱和度，选取超饱和度最高的物种并只扣除该身份。式子仅用于显示，同式结构态和变体独立结算。

### 跨格日志的结构完整性

液体跨格事务日志读取时，校验和只证明字节未意外改变，不能证明字段结构正确。事务帧和每个参与格的必要字段必须具备写入协议要求的类型；缺失或类型错误不得通过 NBT 的默认零值或空复合标签恢复。遇到结构不合法的完整帧，暂停后续跨格日志提交并令联合恢复计划不可用，单格恢复保留原始存档，保留日志文件供诊断。此规则不替代所有参与格的冻结、联合提交或真实断电一致性验证。

物品栈的 Form 计量统一经过可表达未知的 `quantity(stack, table)`；带独立内容物或辅料的栈在部件数量标定完成前返回未知。不得通过旧的栈质量快捷接口绕过部件检查，也不得用零质量伪装未知。组成与形态的单独计算仍是模型量，不证明对应实体的物理质量已标定。

跨格恢复规划必须保留尚未被所有成员确认的事务关联：某个格先确认落盘后，从该格发起恢复仍必须发现并等待其未确认的关联格。只有整帧成员都确认后才能从规划关联中排除；日志压缩可清理已无关联的索引。规划不加载缺失区块，不等同于已经实施世界级冻结。

事务日志的类型正确不代表库存有效：体积和温度须为有限数，物种量须为有限正数，物种组成须有合法的非负元素/变体编号及正计数。不能让解码时的裁剪、合并或过滤把损坏库存变成另一份合法库存。写入前按相同约束验证，失败时不得改写或截断日志；读取损坏帧时按日志不可用处理。
