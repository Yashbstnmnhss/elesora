# ONTOLOGY：原语与封装概念（概念等级规范）

> 状态：工程规范，2026-12-14。是 `AGENTS.md` §4 / §11 的操作化，不是新设计提案。
> 权威：低于 `AGENTS.md`；与 `DESIGN.md` 冲突时，以 `AGENTS.md` 和本文件的判定规则为准。
> 适用范围：任何新概念、新字段、新 datapack 键、新 `SavedData` 字段，动手前先套 §2 三问。
> 来源：`AGENTS.md` §2/§4/§7/§8/§11；`DESIGN.md` §16.87；`DECISIONS.md` PD/LQ；`BUGS.md` 病例。

---

## 0. 为什么需要这条分界

已确认的缺陷有同一个根：**封装概念被当成原语，或一个封装有两个 owner**。

- T1 `setPressure`：派生量 `P` 被存成可写字段 → 视图变成原语（已修，`ThermoSystem` 派生 `P`）；
- T3 双份 `0.012`：同一事实两个 owner → 改一处另一处不动（已修，常量只留 datapack）；
- T2 `S_mix` 未接线：正确的派生量不存在，分相退回密度代理（已修：`FreeEnergy.mixingEntropy/mixingGibbs` + datapack `mix` 项）；
- B6 `query` 写 `CompositionStore`：视图回写真相；
- B10 两个 `mass()`：同一派生量两份实现；
- D3 两个 `volume` 值：同一概念两个规则 owner；
- A3 硬编码 vanilla 名：codec 视图级信息被写进代码。

"各管各的"成立的前提是：**每个概念只有一种真相等级，低等级不能写高等级**。本文件把这条从原则变成可执行的判定。

---

## 1. 两个正交坐标（最容易混）

| 坐标 | 问的是什么 | 取值 |
|---|---|---|
| **概念等级**（真相轴） | 这个概念是不是身份的一部分？由谁决定？ | 公理原语 / 本体原语 / 状态原语 / 派生封装 / codec 视图 / domain 投影 |
| **代码分层**（依赖轴） | 谁可以 import 谁？ | `L0 thermo → L1 substance → L2 reaction → L2.5 container → L3 binding → L4 materialize → L5 discovery` |

两者**正交**。派生封装可以在 L0 代码里算（L0 持有的是**算子**，不是**真相**）；`LiquidLayers` 是派生结构，却在 L4 计算。只要它不落存档、不回写状态，就不违反等级。

反过来也成立：一个 L0 的算子若把结果存进 `SavedData` 当权威，即使代码分层正确，概念等级也错了。

---

## 2. 三问判定

对任何新概念依次问：

1. **去掉它，身份还成立吗？** 不成立 → 本体原语候选。
2. **能否由已有原语 + 规则唯一算出？** 能 → 派生封装（view）。
3. **两个都否** → 需要新原语。此时先问 `AGENTS.md` §8.7："是不是已有原语的视图？" 不允许为了一个新概念开新注册表或新物种表。

两条附加硬约束：

- **单一 owner**：一个事实只能有一个决定者——世界种子 / 玩家 anchor / datapack / 运行期计算，四选一。
- **单向写入**：低等级只读高等级，不写高等级。视图可以缓存，但缓存不得成为权威。

---

## 3. 概念等级表（六层）

| 等级 | 概念 | 允许 | 禁止 |
|---|---|---|---|
| **① 公理原语** | `Relation / Constraint / Preference + Priority` | 写进 datapack 作为约束/先验/分类；可嵌套 `reference` | 写最终组成（`formula`/元素计数）——答案 |
| **② 本体原语** | `Element`、`ElementCount`、`MoleculeGraph/Compound`、`Bundle`、`COMPOSITE`（部件+角色）、`Phase` 词汇、`T/V/n_i` | 由世界种子确定性生成；anchor / 显式物品覆盖 / 玩家覆盖可固定 | 从名字/颜色/族/family 反推 |
| **③ 状态原语（单一真相）** | `ContentCell = V + Map<comp,n_i> + T`、gas node `(n,v,T)`、边界条件 | 落 `SavedData`、逐个可审计、守恒闭合 | 从缓存/视图回写 |
| **④ 派生封装（view）** | `P`、`μ_i`、`x_i`、`γ_i`、`S_mix`、`ΔG_mix`、密度/粘度/质量/颜色/熔沸点、`LiquidLayers`、稳定性、`isMixture`、相赋值 | 计算 + 缓存；按 **tick / 组成变化 / 规则哈希** 失效；序列化成 payload 给客户端 | 作为权威落盘；被低等级写入；成为第二真相 |
| **⑤ codec 视图** | `preds/`、`rules/`、`binding/` JSON、tag、recipe、component、anchor、override | 声明约束/先验/分类；可复用、可嵌套引用 | 另造选择器语言；写组成答案 |
| **⑥ domain 投影** | `Formulation(medium+actives+state+responses)`、食物/药水/合金/装备、缺陷、命名 | 只读投影，可缓存 | 成为并列引擎（另起一套守恒/动力学） |

**封装的三种形态**都归第 ④ 层管理：

- **量**（标量）：`P`、`μ_i`、`ΔG_mix`、`density`；
- **结构**：`LiquidLayers`、相分组；
- **投影**：`Formulation` 及各 domain view。

三者都不是身份，但都可以缓存。**缓存允许，第二真相不允许。**

### 3.1 Materialize `Form` 的等级（2026-12-15）

- `Form` 不是新的化学身份原语，不加入第 ② 层；化学身份仍只由元素计数、图结构、`Bundle` 分数与结构态决定。
- `Form` 是 **L4 materialize 的形态分类 / codec 模板视图**：`data/elesora/rules/forms.json` 声明形态词表、放置方式（`item` / `block`）与匹配约束；运行期由 binding 快照投影只读。
- `material × form × structure` 中的 `form` 是物化对象模板的几何/放置描述，不改变 `material` 的化学身份。
- `Form` 不拥有体积或质量的数值：物品体积仍归 `binding/volume/*.json` + `VolumeModel`，方块体积仍归 `VoxelShape`，质量仍归 `MassLedger`；`forms.json` 只引用标签/谓词做分类。
- `form_unknown` / `form_violation` 是绑定编译/审计的派生结果，不写回物质身份。
- 2026-12-15 已实现：`rules/forms.json` 词表/分类规则、`binding/form` 解码与投影、binding 快照/审计/导出输出 form；9 个手持 Form 物品 + 13 个方块 Form 模板（`FormItem`/`FormBlockItem`/`FormBlockEntity`/`FormMaterializer`）、生成式模型/贴图与 `FormTint` 渲染接线。
- 设计决定见 `systems/DECISIONS.md` FM1–FM6。
- 2026-12-15 继续实现：`FormProperties` 是 material + form 的只读派生视图（不落盘、不写 blockstate）；`FormBlockEntity` 的 `composition` 与 `temperature` 是状态原语，`HeatData` 是物品条件组件；`FormReaction`/`FormThermal` 改状态原语并通过热账/相变物化投影；`rules/form_conversions.json` 的 form `units` 是形变数量唯一 owner（体积仍 `VolumeModel`）；`FormCapabilities` 是派生视图（不存 capability 字段）。详见 `systems/07-materialize.md §11.6`、`DECISIONS.md` FM7–FM11。

---

## 4. 三身份的原语 / 视图对照

| 身份 | 原语（身份本身） | 封装 / 视图 |
|---|---|---|
| 化合物（含单质退化） | 元素计数 + 图结构；单质 = `fractions={self:1}` 且图连通 | 式子、family、名字、颜色、质量、熔沸点 |
| COMPOSITE | **部件列表 + 角色**（角色在此是原语）；`parts⊆formula`、`Σparts=式`；部件可分离 | 装配外观、工具行为 |
| Bundle / Formulation | 组分集合 + 分数（无键、`Σf=1`） | **`medium/actives` 角色由摩尔分数派生**；相、稳定性、分离结果 |

关键差异：**COMPOSITE 的角色是身份的一部分；`Formulation` 的角色是派生视图。** "角色由摩尔分数阈值派生"只适用于后者；套到 COMPOSITE 上会把身份弄丢。

`isMixture`（`fractions.size()>1`）、稳定性（`ΔG_mix<0`）、分相倾向（`ΔG_mix>0`）都是派生谓词，**不写存储字段**（`AGENTS.md` §11.12）。注意 `ΔG_mix>0` 只能叫"倾向分相"，不能叫 binodal——binodal 是两相中各组分 `μ_i` 相等。

---

## 5. "派生量不落盘"与快照例外

`AGENTS.md` §11.2 说动态结果进 `SavedData`，需要分清两类：

| 类型 | 例子 | 落盘 |
|---|---|---|
| 可重算派生量 | `P`、`μ_i`、`LiquidLayers`、颜色、公式、family | **不落盘**，每次从状态原语 + 规则算 |
| 生成结果快照 | 元素表、绑定快照、发现进度、gas/liquid field | **可落盘**，带版本哈希；规则变更不回溯旧世界 |

`ContentCell` 的 `n_i/T/V` 是状态原语，落盘合法；其上算出的 `μ_i` 不落盘。这是 R1（压力是派生量、不存 `P`）的通则化：**派生量不落盘**。

---

## 6. 病例映射（等级错误 → BUGS）

| 病例 | 等级错误 |
|---|---|
| T1 `setPressure` | ④ 派生量当成 ③ 状态原语（且可写）— 已修 |
| T3 双份 `0.012` | 一个封装两个 owner — 已修 |
| T2 `S_mix` 未接线 | ④ 缺失，被另一个错误 ④（密度）顶替 — 已接线 `FreeEnergy.mixingEntropy` + datapack `mix` |
| B6 `query` 写快照 | ⑤/④ 回写 ③ |
| B10 两个 `mass()` | 同一 ④ 两份实现 |
| B4 `preds/` 缺失 | ⑤ codec 视图缺失，代码里写死 `if` |
| D3 两个 `volume` 值 | 同一概念两个 owner |
| A3 硬编码 vanilla 名 | ⑤ 级信息写进代码（视图当原语） |
| L1 渲染 `depthTest` | ④ 的表现问题；不写账本所以不违反 R6，但识别差 |

用途：看到"算出来的数被存了"或"一个概念两处算"，即可判定等级乱了，不必逐案重新论证。

---

## 7. 命名约定（让等级在代码里可见）

| 等级 | 命名 | 例子 |
|---|---|---|
| 本体 / 状态原语 | 裸名词 | `Element`、`Bundle`、`ContentCell`、`Compound` |
| 派生封装 | `XxxOf` / `XxxView` / `resolveXxx` | `densityOf`、`chemicalPotentialOf`、`LiquidLayers`、`Solubility.of` |
| codec | `XxxSpec` / `XxxRules` | `AnchorSpec`、`FluidRules` |
| domain 投影 | `XxxView` / `XxxProjection` | `Formulation`、`OreView` |

命名不是装饰：看见 `chemicalPotentialOf(...)` 就知道它是算的、不落盘；看见 `ContentCell` 就知道它是真相。

---

## 8. 新概念接入流程

1. 用 §2 三问定等级；写出"去掉它身份是否成立"的答案。
2. 若判为派生：列出它由哪些原语 + 规则唯一算出，写明失效键（tick / 组成 / 规则哈希）。
3. 确认单一 owner：种子、anchor、datapack、运行期计算，只选一个。
4. 确认它不落 `SavedData`（除非属于 §5 的生成结果快照），不被视图回写。
5. 检查 datapack 里没有写死最终组成（除 anchor/显式覆盖）。
6. 按 §7 命名。
7. 若判为新原语：回到 `AGENTS.md` §8.7，先证明它不是已有原语的视图；不允许开新物种表。
8. 把结论追加到 `DECISIONS.md`，标 `已定 / 提案 / 待定`。

---

## 9. 实例：化学势 `μ_i` 的落位

`μ_i` 是**派生封装**（第 ④ 层），不是原语。它和 `P` 完全同级——`P` 不存，`μ` 也不存。

```
μ_i = μ°_i + R·T·ln(x_i·γ_i)
```

- `μ°_i`：来自已有 `enthalpy_terms`（描述符加权和），不新增数据；
- `γ_i`：来自已有 `χ_ij = interaction·(p_i−p_j)²`，不新增注册表；
- `x_i`、`T`：由状态原语和边界给出。

| 层 | 职责 |
|---|---|
| L0 | 只出纯算子：理想混合熵、活度修正、`μ_i`、`ΔG_mix`、Gibbs–Duhem 一致性 |
| L1 | 给 `x_i`、判定"无键多组分才适用"、缓存 view |
| L2 | 用 `Δμ_i` 算反应通量，不需要知道相 |
| L4 | 用 `Δμ_i` 算层间转移；`Solubility` 降级为 `μ` 的投影；`LiquidLayers` 只消费 |

**不新增"亲和"概念**——它本来就是 `γ_i`。世界单位、描述符派生数值是允许的简化；但不能冒称实现了真实 SI 化学势，应叫"化学势（世界单位，描述符派生）"。

分相判据按 `μ_i(x)` 的形状表述：均相稳定需 `∂μ_i/∂x_i > 0`；spinodal 为该导数为零；binodal 为两相中各组分 `μ_i` 相等。

---

## 10. 状态

1. **已定**（OT14）：本文件作为 `AGENTS.md` §4 的操作化并列存在，不整篇并入；`AGENTS.md` §4 引用本文件。

已定（2026-12-14，记录见 `systems/DECISIONS.md` OT1–OT3）：

2. `Phase` 词汇是原语，某格/某物质的相赋值由 `T/P/规则` 派生（`PhaseResolver` 是视图，见 §3/§4）。
3. `COMPOSITE` 角色是原语、`Formulation` 角色是派生，这条差异是硬规范（见 §4）。
4. 命名约定是评审约定，不自动强制；架构测试落地后再升级为硬约束。

已定（2026-12-15，记录见 `systems/DECISIONS.md` FM1–FM6）：

5. `Form` 是 L4 materialize 的 codec 分类/只读投影，不是新的化学身份原语；`rules/forms.json` 声明词表与约束，binding 编译期投影对齐，体积/质量数值仍由既有 owner 持有。

---

> 维护规则：新增概念先写等级判定，再写代码；发现既有概念等级不符，记入 `BUGS.md` 并附 `file:line`。本文件只定义等级与判定，不定义具体物质的组成——那由种子和求解器决定。
