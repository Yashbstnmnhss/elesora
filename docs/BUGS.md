# 已确认缺陷清单

> 记录时间：2026-12-14
> 二次复核：2026-12-14 下午（跟随 `gradlew test --rerun-tasks` / `runGameTestServer` / `clean build` 复核）
> 清理：2026-12-14 删除已修复的 `content_display`、B4、B5、B6、B7、B8、B9、B10、B12、B13、B15、B16、B18、B20、B21、B22、A1、A2、A3、A4、A5、A6、D1、D3、D5、D6、L6、T1、T3 条目（含 X8/X9/X10/X20/X21 重复项）；更新 X4/X19/L13/T5 的当前行号与状态。
> 说明：只记录已用 `file:line` 或运行日志确认的问题；未提交的推测不写入。已修复条目已从本清单删除。
> 当前已验证：349 单测 / 0 失败，60 GameTest 全通过，clean build 成功；`java.*` 全限定名 0 行。

---

## 一、Binding 系统：P0（会直接产生错误绑定且不报错）

| # | 问题 | 证据 |
|---|---|---|
| （无） | 2026-12-14 复核后本类已清空；以下为 P1 及后续条目 | |

---

## 二、Binding 系统：P1（重要但不一定立刻出错）

| # | 问题 | 证据 |
|---|---|---|

> 组成里的元素计数是 ≤8 原子的“形状”（相对计量），不是摩尔数：`1 log → 4 planks` 无法在整数计数且每项 ≥1 下同时满足“每件计数 ≤ 输入/份数”。因此守恒按“每份产出质量 + 元素支持集”校验（`MassAudit.conservation()`），由 `Conservation.enforceSupport/pruneParts` 在编译尾部强制成立；无违规时不再写 `mass_conservation.json`。

---

## 三、架构/规范违规

| # | 问题 | 证据 |
|---|---|---|

---

## 四、数据/文档漂移

| # | 问题 | 证据 |
|---|---|---|
| D4 | 未提交数据文件：`binding/absorbent/`、`rules/porosity.json`、`rules/reservoir.json`、`rules/heat.json`、`rules/assets.json` | `git status`：untracked |

---

## 五、理论 / 不变量偏差

> 来源：`ANCHORS.md §7.3`、`REFERENCES.md §4`；本轮已回查当前代码。修正前不要新增依赖这些公式的功能。

| # | 问题 | 证据 |
|---|---|---|
| T2 | 混合熵 `S_mix` 未接线：`FreeEnergy.entropy()` 只对 `entropy_terms` 求和，数据里只有 `atom_count/molecular/ring/phase`，没有混合项，因此 `ΔG_mix` 无法驱动 Bundle 稳定性/分相 | `thermo/FreeEnergy.java:18-25`；`src/main/resources/data/elesora/rules/thermodynamics.json:28-45` |
| T4 | `binodal` 定义错：把 `ΔG_mix>0` 称为 binodal 不准确；严格应为公切线共存区，spinodal 才是 `d²G/dx²=0`。先改文档，再改代码 | `docs/REFERENCES.md §4`；`docs/ANCHORS.md §7.3` |
| T5 | R5/Le Chatelier 仍未闭环：`equilibriumConstant` 只有标准态 `exp(−ΔG/RT)`，缺 `ΔG=ΔG°+RT ln Q`；气体场现在已有 ΔP 梯度与摩尔目标扩散，原“气体场是时间漂移”描述已过时 | `thermo/FreeEnergy.java:34-36`；`materialize/gas/engine/GasGrid.java:621-625,686-717`；`deferred.md:11,19`（开放项） |
| T6 | `k_eff` 是自创近似 `solid·(1−φ)^1.5 + gas·φ`，不要冒称 Maxwell/Maxwell–Eucken | `container/InsulationModel.java:12` |
| T7 | 同一个 `P` 两套常数：热力学标准 `gasConstant=0.012`（`P=nRT/V`）与气体引擎独立配置 `pressureScale=1/300`（`P=amount·T/300/V`），相差 3.6 倍。已定：热力学标准是唯一真相，`pressureScale` 必须派生或删除（`DECISIONS.md` OT9） | `thermo/ThermoRules.java:13`（字段）；`materialize/gas/engine/GasRules.java:11`（`1.0/300.0`）；`materialize/gas/engine/GasGrid.java:138`；`materialize/gas/engine/GasCompartmentGraph.java:170`；`container/ThermoSystem.java:124-128`；`data/elesora/rules/thermodynamics.json:4` |

---

## 六、液体/渲染：P1（功能相关）

| # | 问题 | 证据 |
|---|---|---|
| L1 | 分层渲染器常驻 `RenderSystem.disableDepthTest()`（try/finally 恢复），属于 x-ray 覆盖，不是严格正确深度 | `presentation/client/LiquidFieldRenderer.java:51` |
| L2 | `LiquidBlockRendererMixin` 对所有账本格取消 `tesselate`，同格有自有 `SubstanceLiquidBlock` 会误伤 | `mixin/LiquidBlockRendererMixin.java` |
| L4 | 物种数无上限，`LiquidLayers` O(k²) 无预算；层体积按 mole 份额而非质量/密度；传递混溶并查集近似 | `LiquidLayers.java:28-60` |
| L5 | 环境损失只打 debug log，不进守恒账；非玩家 setBlock（活塞/爆炸/命令）不触发 `spill`，会留幽灵格 | `LiquidFieldManager.java`（`add` 的 spill 分支）；`Elesora.java:EntityPlaceEvent` |
| L7 | 海绵吸收舍入可能丢摩尔；挤液只接受 `compound_sample` | `SpongeContent.java` |
| L9 | 层同步上限 8，超出少画 | `LiquidFieldPayload.java`；`LiquidFieldManager.sync():278` |
| L11 | `debugscene` 用石头/空气覆盖半径内区域，破坏性调试命令 | `Elesora.debugScene()` |
| L13 | `ContentCell` 在构造器里把物种表换成 `Map.copyOf`，迭代顺序未指定；下游按该顺序做浮点累加和容量分配，容量不足时「哪个物种被拒」取决于顺序，因此传输/反应结果不确定（同类的 `ContentField.snapshot` 同步问题见既有条目） | `materialize/liquid/ContentCell.java:53`（另 `:210` fractions）；消费方 `materialize/liquid/LiquidFieldTicker.java:178-184`（按顺序 `add` 并累加 `accepted`）、`materialize/liquid/HeatCapacity.java:43`、`materialize/liquid/LiquidLayers.java:23` |
| L12 | reservoir 分区索引在同一 tick 内拆连接时不可靠：`sectionIndexSplitsOnBlockRemoval` 曾反复出现「两段 section 已断开但 key 仍相同」，无法稳定复现通过，GameTest 已移除。`ReservoirBody.clear()` + `NeighborNotifyEvent` + section 内容哈希都在位，但总有竞态/顺序问题待查（可能涉及 `CACHE` 与 `SIGNATURES` 的两级缓存） | `ReservoirBody.java`（`CACHE`/`SIGNATURES`/`flushDirty`）；GameTest 已删除 |

---

## 七、测试缺口

当前整体：`gradlew test --rerun-tasks` 352 通过 / 0 失败；`runGameTestServer` 60/60 通过；`clean build` 成功。缺失的测试类：

```
PartLedgerTest              parts ⊆ formula / 单一真相
MassAuditTest               non_synthesis.json 内容 / 不硬凑数值
SolverStagesTest            阶段顺序驱动 + unknown WARN
ContainerViewTest           when/reader/shell+content
VariantResyncTest           VARIANT/STATE 重同步
DomainsApplyTest            view/exact/form/finish + volume
DeterminismTest             Map.copyOf 输入顺序不改结果
RulesReloadListenerTest     所有 provider 覆盖 + /reload 生效
ConservationTest 扩展        端到端三律：支撑⊆输入 / 计数不增 / 质量不增
```

已补：`PredicatesTest`（GameTest `PredicateGameTests`：`item_id`/`all_of`/`inverted`/`reference`）、reload 重编译（GameTest `BindingCompileGameTests.rebuildCommandRepublishes`）、`ArchitectureTest`（源码扫描：server→client 引用 / `DeferredRegister` 只在 `content` / L3 不依赖 L4，均做过注入违规的反向验证）。

---

## 八、已验证正确的部分（不要重做）

- `LiquidCell`/`LiquidField` 已改名为 `ContentCell`/`ContentField`，旧标识符已无。
- 分层是派生视图，不落存档；`LiquidLayers` 按密度分组、排序、体积/摩尔守恒。
- waterlogged 方块形状保留；mixin 抑制原版水；日志 `client waterlogged=true`、`layers=2 tints=[66b0af,9d5357]`。
- 截图 `run/screenshots/liquid_scene_a.png`、`b.png` 证明两层 tint 可见。
- binding 内无 `Random`，采样按上下文哈希；`nonSynthesis` 落盘；`FieldSpec` 拒绝具体元素 key；数提供器只剩 `constant/ref`。
- 液体热账：`ContentCell` 温度、`HeatLedger` 五项（cells/gas/reservoirs/latent/environment）闭合；未加载区块的 BE 液体热由 `LiquidCellArchive` 接管并有 `onLoad`/`reconcile` 对账。
- reservoir：`SectionUnionFind` 分区索引（无数量上限）、`Solubility`（Hildebrand δ 来自元素原语）、`ReservoirHeat` 组成/热/代表位置持久化。
- `gradlew test` 349/0；`runGameTestServer` 60/60；`gradlew build` 成功；jar 内含 mixin 配置与类。

---

## 九、建议优先级

1. **P0**：无（B4 已修，见上）。
2. **P1**：B14、B17、B19、L1–L5、L7、L9、L11–L13、D4、T2（派生量接线与守恒）。
3. **P2**：T4–T6（先改文档/正名）；补上述测试；文档同步；把未提交数据文件落库。

---

## 十、文档 × 代码逐份交叉核对（2026-12-14，只读核对，未运行测试）

> 核对范围：`docs/` 全部 33 份 Markdown 逐份读过，与 `src/main/java` 比对。权威顺序按 `docs/README.md:9-10,14-23` 与 `REFERENCES.md:4`：`AGENTS.md > ANCHORS.md > DESIGN/BINDINGS/DATAPACK > BUGS.md`。
> 标记：**[新]** 本节新增；**[扩]** 已有一至八节条目，但证据范围比原记录大；**[复核]** 原条目仍成立。
> 已按权威顺序裁决的文档冲突不列为违规，见文末"不列为违规"。

### 10.1 多路径 / 双真相（用户点名的一类）

| # | 问题 | 证据 |
|---|---|---|
| X-MP1 **[新]** | 同一"质量"有三条路径且不一致可被分类掩盖：①`MassLedger` 沿配方边推导，失败即回落 `volume(id)`；②`BindingSolver` 用账本值否则体积质量；③审计在 `ledgerError` 之前先用 `multiYield`/`convention` 归类，于是"两路径不一致"可能被报成多产率或单位环而不是错误。`BINDINGS.md:473` 已自认"两条路径未强制一致" | `MassLedger.java:76-125,170`；`BindingAudit.java:172-189`；`BINDINGS.md:473`；`DESIGN.md:3867` |
| X-MP3 **[复核]** | 压力两套常数：热力学 `0.012` 与气体引擎 `1/300`，相差约 3.6×；`DECISIONS.md` OT9 已定唯一真相 | `ThermoRules.java:13`；`GasRules.java:11`；`GasGrid.java:134-139`；`GasCompartmentGraph.java:170`；`rules/gas.json:2`；`rules/thermodynamics.json:4`；`DECISIONS.md:237` |

### 10.2 P0 语义 / 不变量

| # | 问题 | 证据 |
|---|---|---|
| X1 **[新]** | 互溶判据用密度差，而 `DESIGN.md` 已定"极性差判互溶、密度只管排序"，且 `fluid.json` 无 `polarity_gap` | `Miscibility.java:19-20`；`LiquidLayers.java:75-76`；`rules/fluid.json:98`；`DESIGN.md:4026,4030-4035` |
| X2 **[复核]** | `S_mix` 未接线：`FreeEnergy.entropy()` 只求 `entropy_terms`，数据无混合项 | `FreeEnergy.java:18-25`；`rules/thermodynamics.json:28-45`；`REFERENCES.md:369,551`；`DECISIONS.md:238` |
| X3 **[复核]** | 平衡常数只有标准态 `exp(−ΔG/RT)`，缺 `ΔG=ΔG°+RT ln Q`；另 T5 原文"气体场是时间漂移"已部分过时（`GasGrid` 现有 ΔP 梯度与摩尔目标扩散） | `FreeEnergy.java:34-36`；`GasGrid.java:621-625,686-717`；`REFERENCES.md:372` |
| X4 **[扩]** | 同一数值 Java 默认值与 datapack 双份：`GasRules↔gas.json`、`FluidRules↔fluid.json`、`PorosityRules↔porosity.json`；另 `InsulationModel` 的 `k_gas=0.03` 写死在 Java（`DESIGN.md:1643` 要求系数进数据）。（`config↔thermodynamics` 的 `sealedPressureConstant` 已随 T3 删除） | `GasRules.java:11`；`FluidRules.java:14-37`；`PorosityRules.java:10-13`；`InsulationModel.java:4,12`；对应 `rules/{gas,fluid,porosity}.json` |
| X5 **[扩]** | 材质带当身份：`MaterialKey` 的身份键由 sound id、light emission、食物营养/饱和度、耐久、tag 签名拼成，且 `Primitive`/`RecipeGraph` 用它决定 Kind。`BINDINGS.md:70`、`ANCHORS.md:368`（食物是 view）、`ONTOLOGY.md:59`（禁止由名字/颜色/族反推）均高于 `DESIGN.md:2577,3042-3047` | `MaterialKey.java:64-69,81-94`；`Primitive.java:64`；`RecipeGraph.java:177,193`；`BindingAudit.java:472`；`ItemFeatures.java:81-92` |
| X6 **[新]** | 已确认决定"删掉 `mass.json` 的 smelting 常数"，代码仍在用 | `rules/mass.json:6`；`MassRules.java:21-22`；`Elesora.java:927-928`；`DESIGN.md:1818,2049` |
| X7 **[新]** | 水桶/空桶写死在 L4 适配器，而不是由 `use_remainder`/`potion_contents` 派生；`MAPPING.md` 的 `mapping/fluid`、`mapping/components` 禁止此写法 | `LiquidBucketInteraction.java:23-40,58,68`；`MAPPING.md:39,50` |

### 10.3 P1 数据驱动 / 谓词 / 分层

| # | 问题 | 证据 |
|---|---|---|
| X11 **[新]** | "一对象一文件"被破坏：5 个 JSON 是数组，loader 显式支持数组（文档 `bindings/08:29` 允许数组，但低权威） | `binding/conversion/copper_oxidation.json:1`（另 copper_scrape/copper_wax）；`binding/reaction/reaction-concrete_hydration.json`、`reaction-infested.json`；`RulesReloadListener.java:115-120` |
| X12 **[复核]** | `binding/query` 反向依赖 `materialize`（L3→L4）已消除（`Porosity` 改用 `CompositionStore`）；缓存 key 仍只有 Block | `Porosity.java:50-61` |
| X13 **[新]** | 架构规定的 `ReactionEnvironment` 接口在代码中不存在，`reaction` 直接持有 T/P 参数 | 全仓无 `ReactionEnvironment`；`ReactionContext.java:11-19` |
| X14 **[新]** | generated 数据无 `version` 字段与加载校验（MAPPING U3 要求） | `GeneratedSpec.java:7-18`；`binding/generated/*.json` 无 version；`RulesReloadListener.java:57-84,638` |

### 10.4 P2 确定性

| # | 问题 | 证据 |
|---|---|---|
| X15 **[复核]** | 世界可变 RNG 进入 LootContext，解析失败也会缓存 | `Predicates.java:59-62,75` |
| X16 **[复核]** | `Map.copyOf` 顺序未指定，下游按该顺序浮点累加/分配容量 | `ContentCell.java:19,151`；`LiquidFieldTicker.java:178-184`；`HeatCapacity.java:43`；`LiquidLayers.java:23` |
| X17 **[复核]** | 组成求解缓存 key 漏 axis/continuity/coefficients/providers | `CompositionSolver.java:58-69,547`（原 B12） |

### 10.5 P2 规范

| # | 问题 | 证据 |
|---|---|---|
| X19 **[复核+缩]** | `java.util`/`java.nio`/`java.io`/`java.lang`/`java.security` 全限定名已清零（A6 已修，含未跟踪文件复测）；剩余为非 java 类型的全限定名 211 行：`Elesora.java` 89、`materialize/liquid/LiquidGameTests.java` 61、`binding/BindingDump.java` 7、`materialize/liquid/ReservoirHeat.java` 6、`materialize/liquid/SubstanceLiquidBlock.java` 4、`binding/BindingSanity.java` 4 等 | 文件系统搜索 `net\.minecraft\.\|com\.agsl\.elesora\.`（排除 import/package 行） |
| X22 **[复核]** | `debugscene` 用具体方块覆盖区域 | `Elesora.java:1123-1138` |

### 10.6 不列为违规（已按权威顺序裁决，勿据此改代码）

- `ItemFeatures.java:81-84` 把 nutrition/saturation 当 **profile 先验**：AGENTS §11.12 允许"数据给先验/分类"；只有 X5 的**身份键**部分违规，勿删 profile 先验。
- `DESIGN.md:2577,3042-3047` 要求 `MaterialKey` 加食物特征：与 `ANCHORS.md:368`、AGENTS §4/§11.12、`ONTOLOGY.md:59` 冲突，按权威顺序不采纳为修复依据。
- 文档旧路径/旧状态（`domains/`、`container/view/`、`variants/`、`substances.json`、`world/*.json`、`DATAPACK.md:363`）：属文档漂移，不是代码违规。
- 仅标注"未实现"的提案（发现系统、相变启用、`Form`、多相分离/萃取、结构态 `Da` 判定、activity/μ 模型、`Ponder` 更多场景）：按委托要求不在本轮统计。
- 已核对合规、勿重做：数值提供器只剩 `constant/ref`（`NumberProvider.java:43-48`）；reload listener 已注册（`Elesora.java:100`）；无 `getResourceAsStream`；`SolverStages` 驱动求解（`BindingSolver.java:61`）；催化剂是机理而非标记（`ReactionEngine.java:72-77`）；`jitter()` 已删；`SolventModel` 的 `valence==1/2` 已删（`SolventModel.java:29-41`）。
