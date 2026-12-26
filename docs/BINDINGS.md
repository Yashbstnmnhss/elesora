# BINDINGS.md — Binding 系统设计纲领

> 2026-12-22 最新修复计划与逐项判定见 [binding-remediation-plan-2026-12-22](work/binding-remediation-plan-2026-12-22.md)（阶段 0 审计口径 → trait/variant 维度 → 未表现组分池 → 数据修复）。已锁定：通用 open trait 容器与 ElementCount 并列参与 merge/守恒/转化；exact 域基体相同+允许维度差异；root=初始自然来源；自引用配方忽略；loss 允许、multiYield 降为信息、仅 gain 报错；long 豁免 COMPOSITE/CONTENT/STATE/VARIANT 与矿石；opaque 显式忽略；无据/仅合成物品用合法 `unknown` verdict；同式多出质量进入显式未表现组分/杂质池。旧章节与旧审计结论若与此冲突，以新计划为准。

`binding/source` 明确声明的来源参与可获得性判断与世界来源阶段，即使物品没有被配方图或战利品扫描发现也不能按 `unobtainable` 排除；显式 `binding_ignored` 标签仍优先。来源本身不是组成或库存，已有世界快照不会自动重算。

全量审计使用与实际解析相同的容器优先顺序：只有被忽略且解析结果不透明的物品才跳过；启发式判为不可获得但已由容器阶段成功解析的物品仍须进入审计。显式忽略标签对应的不透明结果保持排除。

生物掉落的器官组成只在目标匹配到唯一器官规则且生成结果确实可解析时使用；没有匹配或缺少可解析组成时，交回原有目标约束求解，不能把通用微量元素回退冒充该掉落物的真实生物组成。已有世界快照不会因此自动重算；目标约束仍不能证明实际个体和掉落的库存守恒。

普通工作台的组成估算按一次合成的非空槽加权，每槽计一份。物品栏堆叠数量不增加单次消耗。基底只筛选元素支撑，留下的不同变体分别参与归一化。估算不提供拆解授权，显式装配继续按实际部件记账。

含显式 parts 的 view 域允许一个家族包含多种形态。编译时从无自引用、单产出的全部配方中按槽扣除声明的辅料。剩下唯一且与产物同形的输入才是该成员的基底。RecipeGraph 的 secondary 表示匹配到输入材料见证，表面处理恰好常有此见证；见证存在时须与基底一致。没有配方证据时保留同形声明基底；多个不同基底、未知形态和形态冲突均不授权装配。产物槽记录、组合式、合成事件校验共用编译结果。该规则不从染料差额反推已留存物质。

辅料物化首个入口只接受当前操作实际交付的完整、可分离部件，核对输入与基底和部件逐变体相等。先生成所有 Material × Form 输出，再由持有者一次性交换。配方候选、审计差额和旧世界推断不能独立授权掉落。

### 辅料质量边界与去向

以一次真实操作的已选输入栈、实际消耗份数和返回栈为边界。原版配方图只提供候选证据，不能当玩家已经消耗的账本。每种变体分别核对“输入 = 主产物 + 返还 + 留存部件 + 捕获副产物 + 未解释余量”。主产物只计不含单列部件的基体，禁止把部件在成品总式里再算一次。质量用同一世界元素表由这些份额派生，不用质量差反推组成或 mol。

1. 优先扣除未消耗的工具、原版返回容器及可验证返还物。可重复使用的工具只按实际消耗记录；磨损无法换算时保持未知。
2. 只有明确的装配证据且栈或方块能持久化时才保留涂层、蜡层等部件。堆叠、拆分、放置、破坏、去层均须携带同一份库存。去层最多释放一次，未记账的旧栈不得追溯生成材料。
3. 真实反应按通道计量分配副产物，先验证容器余量和气液接收能力。拒收则不提交本次反应。只允许经明确开放边界记录逸散，不能把未知质量记成环境损耗。
4. 纯外观 exact 别名保持基底。没有流向证据的辅料在审计中保留 unallocated、输入槽和质量，禁止作为反向合成或拆解来源。原版染色仍可操作。单配方证据不覆盖玩家自定义配方、旧档和多种候选。质量相同不足以证明逐元素守恒。

单配方差额审计与单格部件持久化范围见下文。其他实际操作的返还和副产物提交仍待验证。验收至少覆盖染色再染色、清洗、带桶配方、上蜡与刮蜡、堆叠拆分、拒收重试和跨重载，逐步核对变体收支与不可回收余量。

同形 exact 投影只代表基底。单产物配方中能唯一证明基底等质量且额外输入可核算时，单列未分配输入质量，保留损失和不稳定标记，不生成可回收物。混合证据、增重和路径不一致仍按原审计报告。

同形 exact 投影的一次多件产出可按件审计：实际输入槽中的基底数量必须与产出数量相同，单件基底与产物质量一致，其他输入均唯一且有可信质量。未分配辅料按产出件数分摊，仅作为审计信息；基底数量不符、多候选或多条配方仍不使用该推断。

装配加和、约分与微量标记均保留元素变体。显式部件参与组成时同步保存部件来源，纯别名与微量投影清除旧装配来源。

H1 的世界快照、结构物种键和变体收支契约见 [H1 处理记录](H1-IMPLEMENTATION.md)。结构未知不能从配方或名称反推。

> 性质：**全面设计纲领**。汇总此前所有讨论与决策，与上位原则及设计总纲共同约束 Binding 的实现。
> 关联：`docs/DESIGN.md`（历史决策 §16.80–16.86）、`docs/DATAPACK.md`（数据组织）、`docs/PRINCIPLES.md`（涌现判据）。
> 原则：**规则恒定，显现随机；硬件守恒；谢绝特判；数据在 data，标量在 config，算法在 code。**

---

## 0. 定位与哲学

### 0.1 一句话

Binding = **组成（元素计数）与游戏内一切可观测行为之间的自洽映射**。

```
观测行为（硬度/透光/亮度/粘滞/弹性/摩擦/重力/隔音/…）
        ⇅  双向一致
组成（元素计数）
```

### 0.2 指导哲学（用户定）

- 我们现在处于**基石阶段**：先让底层规则自洽，再谈表现。
- **深入与游戏融合**：Minecraft 已有的机制（挖掘、重力、摩擦、透光、红石、大气…）不是装饰，而是约束来源。
- **涌现式**：玩家自由合成的新物质，其行为由组成经同一模型算出，而非查表；因此"不可测、灵活、仍有规律"。

### 0.3 三条不可协商

1. **守恒**：不能凭空产生元素/计数/质量。
2. **身份由关系决定**：配方、掉落、状态、大气，而不是物品名或材质带。
3. **代码零具体名**：代码里不出现任何方块/物品/物质/元素的具体名称；规则与特例都是 datapack 数据。

---

## 1. 第一性原理与硬律

### 1.1 守恒（闭系统）

```
对任意配方/转化：输入 I → 输出 o
1. 支撑：support(o) ⊆ ⋃ support(i)
2. 计数：count_o(e) ≤ Σ n_i · count_i(e)
3. 质量：mass(o) ≤ Σ n_i · mass(i)          （可减，不可增）
```

### 1.2 守恒（开系统：化学变化）

化学变化有环境输入（空气/水/热），因此：

```
support(o) ⊆ ⋃ support(i) ∪ support(atmosphere)
mass(o)   ≤ Σ mass(i) + 大气摄入质量
```

这解释"氧化变重"——质量来自大气，不是凭空产生。**闭系统用 1.1，开系统用 1.2，不得混用。**

### 1.3 身份由关系决定

| 证据 | 关系 | 原语 |
|---|---|---|
| 有配方 | `primary` 边 | EXTRACT / FORM / COMPOSITE |
| 状态变换 | `secondary` 边 + `witness` | VARIANT / STATE |
| 掉落/世界 | loot / world fact | SUBSTANCE |
| 容器 | shell + content | CONTENT |
| 显式声明 | datapack | ANCHOR |
| 物理相同 | 变体组 | VARIANT |
| 化学相邻 | 反应 + 大气 | STATE |
| 无证据 | — | UNSOURCED（不编造） |

`MaterialKey`（硬度/音效/工具/遮挡组成的材质带）**只是粗代理**，不能当身份。

### 1.4 谢绝特判

任何"某个物品要特殊处理"都应表达为 datapack 数据 + 一个通用原语/关系，而不是 `if (id.equals(...))`。

---

## 2. 系统架构与数据流

### 2.1 组件

| 组件 | 职责 |
|---|---|
| `RecipeGraph` | 配方 → 输出→槽位 图；边分 `primary/secondary`，`witness` 记录状态来源 |
| `Conservation` | SCC 分环 → 派生 → 池化 → 归一化；写 `PartLedger` |
| `Primitive` | 唯一规则入口：九种 Kind 分派 |
| `BindingSolver` | 取组成、`shape` 塑形、组装 `Binding` |
| `CompositionSolver/Store` | 组成缓存与 `force`（权威值） |
| `MassLedger` / `MassAudit` | 质量账本与"非简单合成"标记 |
| `PartLedger` | 构件的**单一来源** |
| `CompositionData` | 每栈组成（实际合成结果，非静态） |
| `BindingAudit` | 全量审计 TSV + review |
| `SubstanceGroups`（→变体 registry） | 物理/化学变体的 datapack 读取 |

### 2.2 流程

```
recipes/loot/tags
   → RecipeGraph.build（边）
   → Conservation.solve（SCC、派生、池化、变体、构件、质量）
   → BindingSolver.resolve（stages.json 声明顺序；容器阶段见 4.6）
   → CompositionStore（权威）
   → BindingSnapshotPayload + BindingTooltip（显示）
   → BindingAudit（验收：TSV/review）
```

---

## 3. Binding 原语

### 3.1 九种 Kind

| Kind | 语义 | 组成来源 | 属性来源 |
|---|---|---|---|
| `SUBSTANCE` | 世界/掉落基础物质 | loot / world | 实测 → 种子 |
| `EXTRACT` | 收缩派生（矿→锭） | 单类输入 | 实测 → 校验 |
| `FORM` | 同物质换形（纯材料/塑形） | 单类输入 | 实测 ≈ 基体 |
| `COMPOSITE` | 多部件装配 | ≥2 类并集 | 实测 → 校验 |
| `CONTENT` | 容器（shell+内容物） | shell ∪ content | 实测 → 校验 |
| `ANCHOR` | 显式外部来源 | datapack | datapack/实测 |
| `VARIANT` | **物理**变体 | = 基体（别名） | = 基体 |
| `STATE` | **化学**变体 | 基体 + 大气增量 | 实测 → 校验 |
| `UNSOURCED` | 证据不足 | 无 | 标记，不编造 |

### 3.2 关系边

- `primary`：真实配方（输出←输入）。
- `secondary`：状态变换，带 `witness`（同物质来源）。
- **单位换算环**：锭⇄块等，SCC 内池化。
- **Preserve**：一条配方所有槽位解析到同一物质 → 产物直接取该物质组成（不裁剪）。

### 3.3 变体（物理 vs 化学）

| 类型 | 例子 | 组成 | 系统 |
|---|---|---|---|
| 物理 | 铁砧三态、切制铜、锭↔块 | = 基体 | 闭 |
| 化学 | 铜风化/氧化 | 基体 + 大气 | **开** |
| 涂层 | 涂蜡铜 | 基体 + 蜡 | 闭（蜡是输入） |

**物理变体**：`VARIANT`，严格相等。
**化学变体**：`STATE`，独立物质，不得并入基体；无反应数据则 `UNSOURCED`。
**涂蜡**：有显式输入（蜜脾），是 `COMPOSITE`/涂层，不是别名。

---

## 4. 派生规则

### 4.1 SCC 与单位换算

- 强连通分量（Tarjan）内，若是**纯单位换算**（同候选重复槽），允许池化（9:1 锭⇄块）。
- **只有纯单位换算才池化**；其余各算各的，避免把不同物质平均成 blob。
- 环内节点优先用**环外输入**派生（矿石→锭），避免互相读取导致膨胀/振荡。

### 4.2 混合与裁剪

```
单物质：mixture → 预算内按比例分配（2–3 元素）
复合物：Σ 每个配方槽位的构件组成 → gcd 约分（不设原子上限）
显示：  构件式 × 槽位数量，以 · 连接，如 3Fe·2C6
```

- 单物质：压到 2–3 元素（`Config.formulaElementCap`）。
- 复合物：`Σ parts`，允许大分子；上限不是语义，只是渲染/内存保护时再说。
- 自指边（输出出现在输入槽）→ 跳过，回落到真实配方。

### 4.3 构件（PartLedger）

- 构件**单一来源**：`Conservation.derive` 写入 `PartLedger`，显示层只读它。
- **硬不变量**：`support(formula) ⊇ ⋃ support(parts)`。
- 违反即 `defect`，进审计；不允许"式与构件两套来源"。

### 4.4 质量账本（MassLedger/MassAudit）
```
种子：体积 × 密度因子
派生：Σ 输入质量 × 保留率 / 产物数量
收尾：迭代收敛，out×count > in 就压低
```

- 不守恒的配方**不改数值硬凑**，打 `nonSynthesis` 标签，落盘 `run/elesora/non_synthesis.json`。
- 审计口径：`conserved / loss / nonSynthesis / tagged`。

<a id="color-review"></a>
### 4.5 领域中间件与颜色视图

#### 染色的判定顺序（回收目标已定，C1–C3 实施方案待验证）

新发生且输入可知的普通羊毛染色必须支持 C2，存在实际化学转化时再叠加 C3。不得为了堆叠方便把可知的染料降级成 C1。自然生成或来自旧存档的纯颜色证据仅支持 C1。可区分的物种即使来自同一种原版染料也要保留；相同实际物种无需记录花名和完整制作履历。

先问实际输入去了哪里，再选表达。以下三种路径可以在同一游戏中并存。

| 路径 | 成立条件 | 写入与限制 |
|---|---|---|
| C1 外观 | 只持有颜色、图案或静态变体信息 | 保留基材组成；沿用组件和调色板优先级。没有可回收染料库存。若配方实际消耗染料，单靠本路径不能判定质量守恒。 |
| C2 留存 | 已知实际输入、份量、留存位置及余料 | 可分离的表面层按现有装配关系表达；均匀分散的着色剂用混合物视图。基材不变，成品总量计入实际留存。来源不同但物质身份与数量完全等价时允许合并。 |
| C3 反应 | 有配平通道、满足条件且实际发生转化 | 按反应进度消耗并生成物质，剩余染料继续留在原库存或进入明确的回收端。反应结果可以不变色。 |

**质量审计分开做。** 同一材料同一形态的静态参考质量只反映基材。地毯与羊毛即使同式也需按形态和产量换算。床按实际木质和织物构件结算，不把染色前的整张床再与一套新构件相加。审计一项交易时则比较所有输入与成品、返还物、副产物、环境交换。把染料投入与基材参考值直接相减只能得到未解释差额。不能通过调大容差、删边或给环境补差值消除告警。

**示例。** 假设一次染色投入 0.10 mol 的某种染料，实测或由规则算得 0.06 mol 附着、0.04 mol 留在浴液，则再次染色要从已有附着量开始。清洗最多取回现存可分离部分。若输入仅有红色标记，洗涤不能生成 0.06 mol。示例数值不进入配置。对有实际投入的干式染色，首版建议将未返还且未反应的染料全部留在受体，按各产物可着色基材量分摊；没有可靠换算或受体容量不足时不能宣称闭合。原版兼容路径保留输出、记录无法核算的部分，仅能回收有依据的份额；模组专用操作可在提交前拒绝。洗出进入溶剂，后续需要分离才能获得干染料。

**存取与失败。** 先验证输入身份与数量可辨识、目标能容纳、拆分及合并可逆，再提交。若栈只有归一组成，缺少绝对量或图结构，不能用它恢复可分离库存。旧存档保留已知事实，未知量保持未知。分栈、合栈、放置、掉落、重连各复验一次，客户端只读。是否扩大每栈持久化范围见 [决策讨论](systems/DECISIONS.md#review-questions)。

#### 已有视图与数据约定

领域不是子系统，也不是反应，只处理**身份/表现**。关系只有三种：

| relation | 组成 | 用途 |
|---|---|---|
| `view` | 不变 | 颜色、图案、声音：只写字段 |
| `exact` | 与基体逐元素相等 | 木种/石种 series |
| `form` | 不变，体积/质量因子变 | slab/stairs/door/pane |
| `finish` | 保留基底，辅料作为独立部件 | 蜡封铜（状态保持，不阻断反应） |

**颜色是视图，不是元素**：

```
Binding / Entry {
  composition : ElementCount[]   // 化学式，2–3 元素
  color       : int RGB?         // 0xRRGGBB，-1 = 无
}
```

- 仅由颜色区分的静态变体，其基材 composition **完全相等**；颜色只改 `color`。实际留存物与化学转化按上表单独核算；
- 玻璃、陶瓦、混凝土、羊毛、床、旗帜因此不再出现染料元素汤；
- `data/elesora/rules/palette.json` 是颜色 token → RGB 的字典（`red`、`light_blue`…），按最长 token 前缀匹配物品 id；组件颜色（`dyed_color`、`potion custom_color`）优先于字典；
- 运行时染色的外观由栈颜色组件提供；有证据的实际组成才可进入栈组成，tooltip 读取两者，不回写静态 binding；
- 图案/声音同理：`patternKey` / `soundKey` 是视图，不改组成；纯图案物品（陶片、banner pattern）才允许用 pattern key 定义载体；画、床、纹饰有材料输入 → `COMPOSITE`，不挂 domain。

阶段 1：`DomainSpec` 的 `trait_differences` 允许显式差异，`required_traits` 要求成员具备指定维度。其余维度必须与基体一致或由基体继承；任一缺失/冲突时拒绝该成员，保留其原身份和部件账本。允许差异的维度不凭空继承。颜色和木种规则均使用 typed trait，RGB 的区间由数据驱动；RGB 当前仅做身份相等/传播，实际染色和颜料混合运算尚待接入，不把数值平均冒充物理染色。 已冻结且非空的组成在 `BindingSolver.compose` 的查询路径优先于临时 derived，禁止在查询阶段重解该身份。

配方传播：`binding/trait/<id>.json` 的可选 `recipe_types` 明确限定允许继承的配方类型，缺省不传播。`TraitPropagation.recipe` 对 EQUAL 维度要求所有非自引用配方、所有实际槽位及其所有候选一致；候选缺失、超过可完整证明的候选预算、冲突均不填值，不能以 witness 或排序第一项替代实际证据。`TraitCompile.propagate` 在各轮读取同一世界身份快照，只增加未声明且无冲突的维度，迭代到无变化，保存前执行；已有世界读取快照时不执行。当前仅开放 crafting/stonecutting，配方混合、反应及按权重的实际传播仍待接入。 已接受的 exact、具有可验证基体的 form/view、物理变体关系参与同一不动点：不允许差异的维度从一致基体继承；基体缺失时不以配方猜测替代，发生冲突保留原值并诊断。`bind_dump.tsv` 追加 `traits`（完整 typed JSON）与 `trait_issues`（逐维度原因）；原有列位置不变。配方缺失或多候选不可判断是信息，不意味着化学守恒失败。

后续实测已将 typed 部件身份作为只读冻结视图：从 `PartLedger` 槽位归并数量并保留各部件的完整 Trait，区分配方见证、已证实 shell/content 与未知内容；不生成第二份持久化部件账本。`Bundle.mixTraits` 只接受显式分数基准；每维按各自计数、质量或物质的量计算，权重未知时不猜测。普通上游 Bundle family 分数不是可信质量或摩尔份额，只有声明的合金计数份额在本切片接入。

**已落地的 exact 域**（`data/elesora/binding/domain/*.json`）：

| 域 | base | 成员 |
|---|---|---|
| wool | `white_wool` | `#minecraft:wool` + `#minecraft:wool_carpets` |
| stained_glass | `glass` | `minecraft:*_stained_glass` |
| stained_glass_pane | `glass_pane` | `minecraft:*_stained_glass_pane` |
| concrete | `white_concrete` | `minecraft:*_concrete` |
| concrete_powder | `white_concrete_powder` | `minecraft:*_concrete_powder` |
| terracotta | `terracotta` | `#minecraft:terracotta` |
| glazed_terracotta | `white_glazed_terracotta` | `minecraft:*_glazed_terracotta` |
| candle（finish） | `candle` | `#minecraft:candles` |
| shulker_box | `shulker_box` | `#block:minecraft:shulker_boxes` |

选择器支持 `#item tag`、`#block:block tag`、`*` 通配、显式 id；base 组成取自最终 `CompositionStore`/`forced`。单输入 crafting 配方（花→染料）归 `EXTRACT`，不再误判为 `COMPOSITE`；`PartLedger` 只在 COMPOSITE/CONTENT/STATE 写入。

**表面层只保留一个原语：`resistance`**

```
rate = kinetic_rate / (1 + R_surface)
多层：R_surface = Σ R_i
```

- 蜡封铜：`resistance = 99` → 速率 ≈ 1%；
- 裸铜：`R = 0` → 速率不变；
- 以后升级 Fick：`R = L / (D_eff·S)`，反应层仍只看到 `R`，不需要第二套机制；
- 划痕/磨损 = R 下降，重新涂蜡 = R 上升，温度进入 D_eff；这些都是同一原语的参数变化，不是新特判。

**交叉顺序**：物理变体（VARIANT）→ 化学态（STATE/反应）→ finish/涂层（view + resistance）→ 领域 exact/form。蜡封铜按氧化态分别映射到 `copper_block / exposed / weathered / oxidized`，所以蜡封不会把氧化态抹掉；蜡不改变基底的化学身份，计入装配总组成。

审计：

- `color` 不进 `support/count/mass`，守恒不受影响；
- `view` 域：composition 与基体完全一致；
- `exact` 域：composition 完全一致；
- `form` 域：composition 一致，体积允许不同；
- 颜色无来源 → `color_unknown`，不猜。

### 4.6 求解阶段与容器视图（数据驱动）

求解优先级不写成代码里的 `if` 链，而是 `data/elesora/binding/stages.json` 的 `order`：

```json
{ "order": ["direct", "tag", "bundle", "root", "feature", "property", "entity", "world"] }
```

`BindingSolver` 按序执行，第一个命中的阶段生效；未知阶段名在 reload 时 WARN。容器（`CONTENT`）是独立的首阶段：`#elesora:binding_ignored` 标签 → 容器视图 → 启发式 `unobtainable`，所以“灌装得到的桶”不会被误判为不可获得。

容器规则完全在 `data/elesora/binding/container_view/*.json`：

```json
{
  "id": "elesora:water_bucket",
  "when": { "type": "tag", "tag": "#c:buckets/water" },
  "shell": "minecraft:bucket",
  "content": { "type": "fluid" }
}
```

- `when.type`：`tag` / `component` / `item`（原版式选择器）；
- `shell`：空容器 id，组成优先取 `CompositionStore`，回退 `CompositionSolver.forced`；
- `content`：`fluid` / `potion` / `component` / `literal` / `item` 读取器；字符串形式等价于字面量。

Java 侧不再出现 `instanceof BucketItem / MobBucketItem / SolidBucketItem / MilkBucketItem / PotionItem`。

---

## 5. 化学变化与大气

### 5.1 反应式

```
组成(状态 s) = 组成(基体) + Δ(s, 环境)
```

`Δ` 来自 datapack 反应定义，环境 = 大气/温度/湿度/pH。STATE 增量按 gcd 约分，不套单物质的 2–3 元素 cap（否则氧化多级会被压成同一式）。

### 5.2 大气定义

新增 `binding/atmosphere/<id>.json`：

```json
{ "gases": { "oxygen": 0.21, "nitrogen": 0.78, "carbon_dioxide": 0.0004, "water_vapor": 0.01 },
  "temperature": 0.8, "humidity": 0.5 }
```

- 维度/群系可绑定不同大气；
- 可叠加现有 `FieldManager`/`AmbientProfile` 的实时温度与气体；
- 速率/程度由 `values/` 的数值提供器（确定性 seed）给出。

### 5.3 铜族示例（目标）

```
copper_block                         基体（物理族 VARIANT）
exposed_copper   = copper + O(air)             STATE
weathered_copper = exposed + O + CO2 + H2O     STATE
oxidized_copper  = weathered + O + CO2 + H2O   STATE
waxed_copper_block = copper + honeycomb        COMPOSITE/涂层
```

目标：物理族严格相等；化学态因大气元素而彼此不同，且不再与 stone 同式。

---

## 6. 物理属性 ↔ Binding

### 6.1 双向模型

```
正向：观测属性 → 特征 → 轴比例 → 选元素        （种子，已有雏形）
反向：组成 → PropertyModel → 预测属性 ≈ 实测   （硬约束，新）
涌现：新物质属性 = PropertyModel(组成)          （不查表）
```

### 6.2 属性 → 轴

| 机制 | 观测 | 元素轴 |
|---|---|---|
| 挖掘/工具 | hardness、tier | `cohesion`、`density` |
| 爆炸 | blast resistance | `cohesion`、`density` |
| 透光 | occlusion/skylight | `opacity` |
| 发光 | luminance | `energy` |
| 粘滞 | sticky/pull | `adhesion` |
| 弹性 | bounce | `resilience` |
| 摩擦 | friction/speed | `lubricity` |
| 重力 | falling | `density` + 低 `cohesion` |
| 隔音 | sound | `acoustic`、`porosity` |
| 燃烧 | flammability | `reactivity`、`porosity` |
| 水logged | fluid | `porosity` |

现有 5 轴：`cohesion/reactivity/energy/affinity/valence`；需按需扩展。

### 6.3 属性约束的表达

```json
{
  "observed":  { "type": "block_property", "property": "friction" },
  "predicted": { "type": "axis", "axis": "lubricity" },
  "tolerance": 0.1,
  "on_violation": "flag"
}
```

阈值走 `values/`，规则走 `properties/`，不写物品名。

---

## 7. 游戏机制作为硬约束

两组正交硬律：

```
守恒：支撑 ⊆ 输入（∪ 大气）；计数不超；质量受限
行为：预测属性 ≈ 实测属性（容差内）
```

- **种子**：无配方/无来源 → 由属性分配元素。
- **校验**：有配方/有来源 → 断言预测≈实测，违反标 `defect`。
- 违反处理：先 `flag`（不改组成），稳定后再考虑 `reject`（重新分配）。

健康指标：
- `property consistency`：各维度通过率；
- `degeneracy`：同带是否塌缩（PRINCIPLES §2）；
- `constraint density`：约束/物品数处于临界区。

---

## 8. Datapack 设计（详见 DATAPACK.md）

### 8.1 模板 A：每概念一个 registry 目录

> 2026-12-15 注：现行布局为 `binding/<type>/<id>.json`（`AGENTS.md` §10）；下面的树是历史方案，保留作记录。

```
data/elesora/
  axes/ niches/ objects/ observables/ properties/ roles/ volumes/ ores/
  biology/ continuity/ anchors/ contributions/ projections/ variants/
  values/ counts/ items/<ns>/<path>.json rules/ world/
  tags/item/variant/{physical,chemical}/<id>.json
```

### 8.2 三条数据规则

1. **一对象一文件**，可覆盖、可合并（后加载覆盖；tag `replace:false` 追加）。
2. **禁止 `getResourceAsStream`**：统一 `ResourceManager` + reload listener。
3. **标签时序**：reload 阶段不查 tag；`#tag` 成员在 `TagsUpdatedEvent` 后解析。

### 8.3 谓词与数值

- 谓词：已注册 `item/tag/item_id/target_tag/lacks_tag/block_item/is_container/is_anchor` + 原版组合子 `all_of/any_of/inverted`（`reference` 可引用命名谓词）；`match_block` 待注册（`BUGS.md` X24）。
- 数值：`binding/value/`（double）、`binding/count/`（int），只支持 `constant/ref`；其余类型按原版语义补回时再加。
- 随机项用 `hash(itemId+salt+providerId)` 确定化，保证可复现。

### 8.4 边界

| 内容 | 位置 |
|---|---|
| 全局标量/开关 | `config/`（`Config.java`） |
| 身份、关系、属性、反应 | `data/` |
| 算法、硬律 | Java |

---

## 9. 证据、锚点与来源不足

- `anchors/<id>.json`：唯一锚点来源（`mode: hard|soft`、`require` 谓词、`origin`）。删除 `sources.json`/`AnchorHolder`。
- `UNSOURCED`：无配方、无掉落、无内容物、无状态、无大气反应 → 只标记，不编造（如 `saddle`、部分自然方块）。
- 自然方块无掉落：优先由 `Composites`（宿主⊕覆盖层）或方块属性给出，而不是一律 unsourced。

---

## 10. 显示

- **每栈组成**：`CompositionData(formula, counts)`，实际合成写回，静态值只作规范值。
- **器物**：主行显示 `构件：…`（`PartLedger`），合并式放 Shift"总账"。
- **一致性闸门**：构件式必须复现器物式（支撑子集、计数误差 ≤2），否则不显示构件。
- **非简单合成**：`nonSynthesis` 打 `⚠`。
- 显示过多时按情况裁剪，注意排版。

---

## 11. 审计（唯一验收口）

启动自动跑，`/elesora audit` 可重跑：

```
输出：<服务器目录>/elesora/bind_audit.tsv + bind_review.tsv
列：id formula elements phase mass ledger edge forced counts forcedCounts
    primitive component edges artifact parts unstable flags
```

- `bind_review.tsv`：逐条 verdict + reason（不是批量计数）。
- 关键不变量：`long=0 noParts=0 ledgerError=0`、`parts ⊆ formula`、`support ⊆ inputs`、`质量不增`。

### Stage 0 审计口径（2026-12-25）

- audit/dump 共享 primitive、矿石豁免、元素种类计数与上限；COMPOSITE / CONTENT / STATE / VARIANT 不限长。
- 显式忽略标签为 OPAQUE；无获取证据或求解不出为 UNKNOWN。unknown 单列 verdict 和原因，不计入 ok，sanity 不对其生成伪错误。运行时 Binding.opaque 标志暂不改变。
- dump 保留原列并新增 reason；质量、体积保留数值精度。非有限或非正质量以及 form 无有效体积是真正错误，不设绝对质量上限。
- 产率区间考虑非自引用配方的所有槽位候选。确定 gain 为错误；loss、multiYield、possible_gain、mass_unverified 为信息。
- root 是沿来源和可逆换算找到的唯一自然来源，而非排序代表；多个或不明确来源保留空值。这里不改变编译前的 family 代表与错误材料组成的求解。


---

## 12. 当前问题清单（带证据）

> 2026-12-15 注：本节是历史快照，其中多项已修复；当前缺陷以 `docs/BUGS.md` 为唯一清单。

最近一次 smoke 基线：

```
binding audit: items=1223 long=0 noParts=0 massTagged=112
               multiYield=91 convention=21 ledgerError=0 unsourced=0
binding mismatch: 0
binding dump: items=1336 tabs=11 opaque=113 mismatch=0 file=elesora/bind_dump.tsv
tests 204/0
```

`bind_dump.tsv` 按原版创造模式物品栏分类（building/natural/colored/ingredients/tools/…）逐条导出，用于按类别核对绑定；`bind_audit.tsv` 仍是唯一验收口。

### P0 结构

1. 伪 datapack：`AnchorHolder`/`SubstanceGroups` 用 `getResourceAsStream`。
2. 锚点双源：`anchors/*.json` 与 `sources.json` 并存。
3. `shape()` 四处特判（容器/生材料/anchor/纯度）未收敛到 `Primitive`。

### P1 语义

4. 化学态塌缩：`exposed/weathered/oxidized_copper = R2On3Ye2`，与 `stone` 同式。
5. `MaterialKey` 材质带仍被当身份。
6. 粘滞/弹性/重力/隔音/真透光未接入；现有属性只覆盖 hardness/blast/light/friction/occlusion/pitch/volume/color 等。

**dump 核对（2026-12-12）**：物理变体已严格相等（`copper_ingot = copper_block = copper_door = copper_trapdoor = lightning_rod = D3Er4`，`anvil = chipped = damaged = ESw2`）；复合物 `formula = Σ parts`（如 brush `D3L2Ke3Do2Ur3Er6Ar2` = head L2Do2Er2 + binding D3Er4 + handle Ke3Ur3Ar2）。铜族化学态已分开：`exposed = D4Er4AnRy3`、`weathered = D6Er5AnRy3`、`oxidized = D8Er6Ry3`（`ReactionDelta` 改为 gcd 约分，不再被单物质的 8 原子 cap 压平）。

### P2 一致

7. `parts mismatch=11`（`copper_bulb`/`spectral_arrow`/`blast_furnace`/`honey_bottle`）。
8. 质量账本与几何质量两条路径未强制一致（2026-12-15 已统一：`MassAudit.resolveMass` 单一入口，路径不一致优先报 `ledgerError`）。
9. 属性往返（组成↔机制）从未验证。

### P3 卫生

10. `pooled=0` 死计数器；`long=0` 靠审计特判（VARIANT 计入 composite）。
11. `binding/` 81 个文件；datapack 单文件/目录混用；`state/copper.json` 死数据。

---

## 13. 决策记录（已定）

1. 物理变化 = 别名（`VARIANT`）；化学变化 = 独立（`STATE`）；涂蜡 = 涂层（有显式输入）。
2. 铁砧三态相等；铜块/切制/锁孔/格栅与铜锭相等（物理）。
3. 复合物组成 = 构件并集；单物质裁到 2–3 元素。
4. 只有纯单位换算才池化。
5. 构件单一来源（`PartLedger`），目标 `parts ⊆ formula`。
6. 质量不守恒不硬凑，打 `nonSynthesis` 标签。
7. 容器用 `shell + content` 派生。
8. 审计是唯一验收口；`bind_review.tsv` 逐条写 verdict。
9. datapack 模板 A（每概念一 registry、一对象一文件、标签合并）。
10. 谓词与数值提供器对齐 Minecraft Wiki，随机项确定化。
11. config 只放标量；身份/关系/属性/反应放 data；算法留 code。
12. 代码零具体物品/物质/元素名。
13. 迭代顺序驱动结果的映射/集合一律用 `LinkedHashMap`/`LinkedHashSet` 包装；`Map.copyOf`/`Set.copyOf` 的迭代顺序随 JVM 随机（ImmutableCollections SALT），不得作为求解输入顺序。
14. 复合物化学式 = `Σ` 配方槽位构件，gcd 约分，不设原子上限；显示为 `3Fe·2C6` 式配比，大分子由结构自然产生，不用预算压平。
15. 元素表在建世界时生成并写入 `elesora_element_table`；binding 写入 `elesora_bindings`（`CompositionStore` + `PartLedger` + `RootHolder`，`SCHEMA=29` + 元素表 seed + datapack 内容哈希 + recipe graph 指纹）。指纹匹配才 `apply()` 并跳过派生；不匹配时保留旧快照、打 WARN 并给进服玩家聊天警告，**不自动 reset**。`/elesora bindings verify` 只报告差异，`/elesora bindings reset` 显式全量重算并立即落盘，`/elesora bindings dump` 按创造模式物品栏导出 `bind_dump.tsv`，`/elesora bindings sanity` 导出语义异常。
16. 启动末尾先 `resyncVariants()`（物理变体强制等于基体）→ `Domains.apply()`（领域中间件）→ `resyncStoredParts()`（复合物 = Σ 最终构件，gcd 约分），然后才 capture/audit/dump；避免 refine/继承把式与构件分叉。
17. 领域中间件不是子系统：它只处理 **身份/表现**（颜色、series、form、图案），关系只有 `view`（只写字段，如颜色/图案/声音/阻隔）、`exact`（同组成）、`form`（组成不变、体积变）、`finish`（同状态、表面处理）。氧化/烹饪走 reactions，合金/食物/药水走各自子系统。数据放 `data/elesora/binding/domain/<id>.json`；首个样板 `binding/domain/wool.json` 把 `#minecraft:wool` + `#minecraft:wool_carpets` 统一到 `minecraft:white_wool` 的组成。原版固有颜色由 `binding/trait/color.json` 声明为 RGB 三分量向量（每分量 0–255，允许任意有限小数），作为冻结 BindingIdentity 的 trait 参与同一性比较；`ColorRules` 只从身份投影到 `BindingSnapshotPayload.Entry.color`，不参与化学式，`rules/palette.json` 保留符号显示颜色；运行时 `DyedItemColor` 组件（1.21.1 的 `DataComponents.DYED_COLOR`）优先覆盖，皮革盔甲按栈显示。`Entry` 同时携带 `pattern`/`sound` 视图键：banner 读 `BANNER_PATTERNS` 组件（图案+颜色），唱片读 `JUKEBOX_PLAYABLE` 的 song key；纯图案物品（banner pattern/陶片）优先用构建期资产 hash（`rules/assets.json`；已存在），最后 id。

18. 求解优先级是数据：阶段顺序由 `rules/solver.json` 的 `order` 决定（`SolverStages`），容器为独立首阶段；容器视图由 `binding/container_view/*.json` 的 `when`（tag/component/item）+ `shell` + `content` 读取器决定。`BindingSavedData` `SCHEMA=29`。

**form 与体积**：`form` 域不乘额外系数，体积/质量直接绑定几何事实——`VolumeModel` 用 `VoxelShape` 的 AABB 体积，质量仍走 `MassLedger`；`bind_sanity` 对 form 成员检查 `volume > 0`（`form_volume`）。

**Materialize Form 对齐（2026-12-15）**：`binding/domain/form.json` 的 `relation: form` 只是“组成不变、体积变”的关系视图；物理 `Form` 词表/匹配约束由 `rules/forms.json` 持有（见 `DATAPACK.md §4.5`、`DECISIONS.md` FM1–FM6）。binding 编译期对每个已绑定目标计算 form 投影并写入快照/审计（`form_unknown`/`form_violation` 为派生审计量），不重复持有体积/质量数字；原版 `#minecraft:wool`→`block`、`#minecraft:wool_carpets`→`carpet`，材质组成仍可由 domain 统一。`Form` 不是新的化学身份原语。实现落点：`binding/form` 解码/投影；`BindingSnapshotPayload.Entry.form`、`BindingDump`、`BindingAudit` 均输出 form；`SubstanceView.Form` 已改名 `CompositionForm`；`elesora:vial` 已移除；`materialize/form` 提供 9 个手持 Form 物品与 13 个方块 Form 模板（`FormItem`/`FormBlockItem`/`FormBlockEntity`/`FormMaterializer`）及 `FormTint` 颜色接线；`FormProperties`/`FormCapabilities`/`FormThermal`/`FormReaction`/`FormConversion` 作为运行期派生视图与行为，不写回 binding 快照。

**蜡封**：域声明 `parts: ["minecraft:honeycomb"]`，`PartLedger` 记为 `base_state + honeycomb`，组成仍由 Σ parts 产生；`resistance=99` 只改速率。铜灯泡的四个蜡封态也有独立 view 域（base 为对应氧化态灯泡）。`trace` 关系已实现：`out = base + 1 个来自当前组成（输入派生）的 marker`，最多 1 原子。涂层只引入一个原语 `resistance`：`rate = kinetic_rate / (1 + R)`，多层 `R` 相加；蜡封 `R=99`，裸铜 `R=0`。

---

## 14. 开放问题（需拍板）

> 2026-12-15 注：1–6 已由 `DECISIONS.md` OT11–OT13 等条目回答，保留作讨论记录。

1. 属性轴：7 个全加，还是先最小集 `density/opacity/lubricity`？
2. 反向模型：线性加权 vs 拟合？（倾向线性 + 少量阈值）
3. 大气来源：静态 / 运行时 FieldManager / 静态基线 + 现场修正？
4. 化学反应粒度：族级还是物品级？
5. 约束违反处理：先 `flag` 还是直接 `reject`？
6. 属性容差：按维度配置还是统一百分比？

---

## 15. 路线图与验收

> 2026-12-15 注：本路线图已被后续实现取代；当前计划见 `DECISIONS.md` 的“待落地子系统计划”。

| 阶段 | 目标 | 验收 |
|---|---|---|
| R0 | 可测量：接入未读属性，审计输出 `property consistency`（只测不约束） | 统计存在、可解释 |
| R1 | 最小轴集，重跑 | `degeneracy` 改善、无新冲突 |
| R2 | 大气 + 铜族化学反应 | 化学态不再与 stone 同式，守恒成立 |
| R3 | `parts ⊆ formula` 硬断言 | mismatch→0 或全部有 `defect` 理由 |
| R4 | `shape()` 特判迁入 `Primitive` | `shape` 只按 cap 裁 |
| R5 | datapack 模板 A + reload + 删除死数据 | `/reload` 生效、无 `getResourceAsStream` |
| R6 | 包布局：core/graph/derive/primitive/rules/view/audit | 每批 build + smoke |
| R7 | 属性约束升级为 `reject`（重新分配） | 负例可复现、守恒不破 |

**铁的纪律**：一次只改一层；每层 `build` + `smoke`；贴证据；回归敏感点（铁砧族、石材分开、锭块归并）每次必查。


### 2026-12-18 联合结算与恢复

表层装配的拆分必须核验当前物品投影、独立部件和总组成。每次只消费一件，两个输出各携带原身份，目标拒收时保留原件。没有部件证据或总组成冲突的旧物品禁止凭默认配方补发辅料。

finish 未声明 parts 时，只允许唯一单产出双槽合成推导一份辅料。两槽各自只允许一个候选，必须包含声明基底且见证一致。歧义、缺料、余物或自引用不得生成拆解凭据。染色蜡烛使用这条规则。

### 2026-12-18 持久化边界

单格表层装配随区块保存，位置归属仅来自成功消耗一件的放置。只允许把已记录部件附着到匹配的原版掉落物，不能凭静态投影额外生成掉落。多格、叠放、取消与无明确来源不新增凭据。

直接上蜡继承有凭据的单格基底组成。刮蜡只在旧装配、工具能力和实际落地基底相符时转移。基底继续随方块，刮下的材料按完整物质身份和份数归入区块残余，不赠送完整原物品。残余无回收接口，防止重复领取。

### 统一流体存档与背包交换

装桶和取样按实际参与的物品槽记账。先确认存在匹配容器，再扣储层。禁止先抽出再用另一条注入路径补偿。堆叠容器换出后要求背包可接收，不能以丢到地上作为事务成功依据。

### 载入与变体保护

只有确认绑定存档不存在才可创建空快照。读取失败时保留原文件并停止初始化。反应增量按元素与变体联合计数，约分不得改变变体。
# 统一物质计划的 bindings 边界

规则修订：铁、金、铜的粗矿与其粗矿块是一组物理形态，金属锭及其金属制品是另一组；粗矿与金属锭之间的冶炼关系不再声明为物理等价。此修改仅移除错误约束，不保证自动生成脉石、杂质和冶炼副产物，不能证明冶炼守恒。已冻结世界快照的更新仍遵循已有指纹与显式迁移流程，不自动重算旧世界。

矿石、粗矿和锭的矿物来源可以相关，但关系、相同形态族和完整组成等价是不同约束；围岩、矿物、富集物、锭及剩余物不得因同族关系强制为相同库存。生物掉落物的形态相同不证明物种身份相同。静态绑定是世界快照的参考与约束，不自动成为当前实例的实存数量。染色按下文 C1–C3 区分外观和真实投入；无法解释的配方差额不得伪装守恒。详细核查、迁移和实施顺序见 [统一物质与全相态物化计划](UNIFIED-MATTER-PLAN.md)。此段为目标，不表示实例染色和全部来源已实现。



**世界归档与可复现实验（2026-12-25）**：schema 32 冻结 `BindingIdentity`、部件、来源、非物品族的 bundle 元素/variant 计数及权重，旧档保留而非静默重编。矿石采样以世界种子和矿石完整 ID 派生独立 RNG，不推进运行时随机流。`preserve_assembly=true` 只允许 exact 域无新增部件且 base 的完整装配可解析，保留相同的单位质量与部件；例如签署/附魔书只是状态 trait，不分解原书。独立世界复验用 `tools/binding-isolated-run.py` 和 `tools/binding-reproducibility-audit.py`，同时校验元素/variant counts、物品公式、质量、trait、部件及归档 SHA256。此为实测验收工具，不代表未通过项目已满足全量守恒。


**地质/矿物谱系与功能生态位（2026-12-25）**：`MineralLineage` 由 smelting/blasting 真实候选、矿石实际掉落、projection 物性先验共同生成粗矿与精炼物；精炼物是原矿各备选共同支持的精确元素变体保留量。矿石按冻结品位与矿物、围岩成分构成代表式，不能等同实际实例库存。`NicheSpec.observed_capability` 将真实燃料表/原版装备修复材料观测接入已有 fuel/tool 物性下限，确保不是人为 hash 分配随机元素；不同有效观测参与约束竞争，相同观测允许局部重合。`RecipeSupportAudit` 写出 `bind_recipe_support.tsv`，采用每槽候选交集再跨槽并集，不以全部配方 union 当作全部合法备选证明；`variant_counts` 单列准确变体。`UNSUPPORTED/UNION_ONLY/UNKNOWN` 须保留直到修正来源；真正的总量守恒须有可信校准和余量去向。
