# 已确认缺陷清单

> 记录时间：2026-12-14
> 二次复核：2026-12-14 下午（跟随 `gradlew test --rerun-tasks` / `runGameTestServer` / `clean build` 复核）
> 清理：2026-12-14 删除已修复的 `content_display`、B4、B5、B6、B7、B8、B9、B10、B12、B13、B15、B16、B18、B20、B21、B22、A1、A2、A3、A4、A5、A6、D1、D3、D4、D5、D6、L1、L2、L4、L5、L6、L7、L9、L11、L12、L13、T1、T2、T3、T4、T5、T6、T7 条目（含 X2/X3/X8/X9/X10/X20/X21/X-MP3 重复项）；更新 X4/X19/X22 的当前行号与状态。
> 说明：只记录已用 `file:line` 或运行日志确认的问题；未提交的推测不写入。已修复条目已从本清单删除。
> 当前已验证：373 单测 / 0 失败，70 GameTest 全通过，clean build 成功；`java.*` 全限定名 0 行。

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

---

## 五、理论 / 不变量偏差

> 来源：`ANCHORS.md §7.3`、`REFERENCES.md §4`；本轮已回查当前代码。修正前不要新增依赖这些公式的功能。

| # | 问题 | 证据 |
|---|---|---|

---

## 六、液体/渲染：P1（功能相关）

> 证据来源：`run/screenshots/liquid_*.png`（2026-12-14 23:06，交互式运行产出）+ `gradlew runClient` 自驱探针（`ELESORA_LIQUID_SCENE=1 ELESORA_SCENE_EXIT=1`，2026-12-15 10:47）。

| # | 问题 | 证据 |
|---|---|---|
| V1 | **两层在画面上几乎不可区分**：俯视时第二层只表现为一块**内嵌的、亮度略高/略低的矩形**，没有界面线、没有色相差异；`liquid_scene_a` 与 `b` 视觉相同（相机在同一区间，见 V7） | `run/screenshots/liquid_scene_a.png`、`b.png`（2026-12-15 10:52）；日志 `layers=2 volume=0.25`；`LiquidFieldRenderer.java:119-121,156-170` |
| ~~V2~~ | **已撤回**：此前判为"半透明灰白矩形面盖在墙上"的那块，实为**聊天栏 HUD 底色**（文字背景框），不是液面或残影。撤回依据：`liquid_break.png` 中该矩形边界与文字换行宽度一致，且多张图位置恒定 | 2026-12-15 复核 |
| V3 | **低液量被渲染成"石板"而非水**：破坏后残留 3 处液体（探针日志 `north=elesora:substance[level=6]`），画面是三块**很薄的方盒**（有 1–2px 侧壁），颜色为灰紫、与先前蓝色无关；观者会读成石块/压力板 | `liquid_natural_break.png`（2026-12-15 10:52）；探针日志 `after natural break`；`LiquidFieldRenderer` 以 `box(...)` 画层高 |
| V4 | tooltip 组成条不是"条"：每段为纯色药丸、符号+计数居中，看不出原子分数；两物种色（粉/紫）对比弱 | `sample_tooltip.png`；`CompositionBar`/`ClientCompositionBar` |
| V5 | 未知元素与已知元素同排显示成 `I?2`（符号内嵌问号），与"未知整段灰 + `?`"约定不一致 | `sample_tooltip.png` |
| V6 | 截图在**冷启动第一次**运行会产出 0 KB 黑帧；同一次会话内重跑即正常（136–308 KB）。判为启动时序/窗口呈现问题，非代码回归 | `run/screenshots/liquid_*.png`（10:47 全 0 KB；10:52 正常） |
| V7 | 探针的 `a`/`b` 两张截图机位相同：相机切换在 `ticks>=160`，而 `b` 在 `ticks==160` 抓取，同一 tick 边界竞争；`a` 在 150，仍在"俯视固定"区间（90–160） | `LiquidSceneProbe.java:60-81`；两张图尺寸 136/137 KB、时间戳同一秒 |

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

**测试隔离缺陷（2026-12-15 发现）**：GameTest 位于 `src/main/java` 且共享同一个 `ServerLevel` 的 SavedData/静态 Store；`LiquidGameTests` 中有 14 处 `ContentField.get(level).clear()`（如 `LiquidGameTests.java:597,652,868,…`），`SampleCarrierGameTests.java:106,142` 同样清理全局字段。并行批次里一个测试的 `clear()` 会把其他测试的 `ContentField` 整表清空（实测 `size0=2 → size1=0`，`LiquidPlaceBreakGameTests.diagnosticCellInWaterloggedSpaceLifetime` 日志），导致跨测试的"液体消失/数量异常"假象。当前两条 required 断言（破坏转 level、双物种保持）在多次运行中稳定通过；涉及跨 tick 计数的断言不可靠，需按测试隔离（独立 SavedData key 或串行 batch）后再写。**`CompositionStore` 同样存在并行清空干涉**：`BindingCompileGameTests` 的 `queryDoesNotPublishComposition`/`compilePublishesComposition`/`rebuildCommandRepublishes` 会 `CompositionStore.clear()` 后快照恢复或 `binding reset` 重建，而 `LiquidGameTests.openLiquidsReactAfterMixing` 读取 `minecraft:water_bucket`/`lava_bucket` 锚点组成时可能在空窗期读到空表 → 报 `anchor compositions missing`（2026-12-15 复现一次、重跑通过；根因是全局静态 Store 在 GameTest 间共享，未彻底隔离，暂以 `openLiquidsReactAfterMixing` 最多 80 tick 重试缓解，其余依赖锚点组成的测试按同样风险对待，后续应把 GameTest 改为串行 batch 或独立 Store key）。另一处时序型不稳定：`LiquidGameTests.spreadHandoffConservesLedger` 显式调用 `LiquidFieldTicker.tick`，当测试恰好落在 `gameTime % 20 == 0` 时会触发 `evaporate`（620K 物种）吃掉 2%，与是否通过取决于批次时序（2026-12-15 观察到一次 4.0 → 3.92 失败、重跑通过）。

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

1. **P0**：无。
2. **P1**：无（B14、B17、B19 已修，D4 数据文件已入库）。
3. **P2**：无（T4 文档口径已修）。

---

## 十、文档 × 代码逐份交叉核对（2026-12-14，只读核对，未运行测试）

> 核对范围：`docs/` 全部 33 份 Markdown 逐份读过，与 `src/main/java` 比对。权威顺序按 `docs/README.md:9-10,14-23` 与 `REFERENCES.md:4`：`AGENTS.md > ANCHORS.md > DESIGN/BINDINGS/DATAPACK > BUGS.md`。
> 标记：**[新]** 本节新增；**[扩]** 已有一至八节条目，但证据范围比原记录大；**[复核]** 原条目仍成立。
> 已按权威顺序裁决的文档冲突不列为违规，见文末"不列为违规"。

### 10.1 多路径 / 双真相（用户点名的一类）

| # | 问题 | 证据 |
|---|---|---|
| X-MP1 **[新]**（**已修复 2026-12-15**） | 同一"质量"有三条路径且不一致可被分类掩盖。修复：① 新增 `MassAudit.resolveMass(id, volumeMass)` 作为唯一质量入口（记录体积质量、存在账本则返回账本值否则取两位小数体积质量），`BindingSolver.compose` 与 `containerStage` 统一经它取质量，不再各自判断账本/体积；② `MassLedger.solve()` 开始时清空旧账本，避免 `volume(id)` 回落经 `BindingSolver` 读到上一轮残留账本造成双路径循环，保证回落只走体积质量；③ `BindingAudit` 先检查 `MassAudit.massPathsAgree(id, binding)` 再判 `unstable` 的 `multiYield`/`convention`，路径不一致优先计入 `ledgerError`；`bind_audit.tsv` 的 `ledgerError=0`。新增 GameTest `MassConservationGameTests.massResolvesThroughTheSingleEntry`（遍历全部 item：非不透明 binding 均有体积质量、有账本时 mass=账本值、无账本时 mass=体积质量、路径一致）；单测 390/0、GameTest 106/106 | 修复前 `MassLedger.java:12-14,76-125,170`、`BindingSolver.java:181-186,569-573`、`BindingAudit.java:172-189`；修复后 `MassAudit.resolveMass/volumeMassOf/massPathsAgree`、`MassLedger.solve`、`BindingSolver`、`BindingAudit`、新增 GameTest |

### 10.2 P0 语义 / 不变量

| # | 问题 | 证据 |
|---|---|---|
| X1 **[新]**（**已修复 2026-12-15**） | 互溶判据用密度差，而 `DESIGN.md` 已定"极性差判互溶、密度只管排序"，且 `fluid.json` 无 `polarity_gap`。修复：`LiquidLayers.miscible`、`Miscibility.miscible` 改按 `Solubility.polarityOf` 归一极性差 `≤ mixing.polarity_gap`；移除 `splitByDensitySpread`，密度只保留层排序；`FluidRules.Mixing` 新增 `polarity_gap`（默认 0.5，`fluid.json` 同步）；`debugscene` 选样改按极性差。测试：单测 380/0、GameTest 100/100；断言 `LiquidLayersTest.miscibilityUsesThePolarityGap`。注意：`CompoundMetrics` 定义下纯单质物种极性恒 0（不同纯元素互溶），需 ≥2 元素物种才有极性差 | 修复前 `Miscibility.java:19-20`；`LiquidLayers.java:75-76,144,172-179`；`rules/fluid.json:98`；修复后 `LiquidLayers.miscible`、`Miscibility.miscible`、`FluidRules.Mixing` |
| X4 **[扩]**（**已修复 2026-12-15**） | 同一数值 Java 默认值与 datapack 双份。修复：新增 `substance/serialization/RuleDefaults`（从随包 `data/elesora/rules/*.json` 读取严格 codec 默认值 + 部分 JSON 深合并后解析），`GasRules`/`FluidRules`/`PorosityRules` 删除全部手写 `DEFAULT` 常量与 codec 字面默认值，改为 `RuleDefaults.load`/`withDefaults`，JSON 成为唯一 owner；`fluid.json` 补全 effect 字段（min/max_viscosity、min_light、tinted），`PorosityRules` 新增 `gas_conductivity=0.03` / `conductivity_exponent=1.5` 进 `porosity.json`，`InsulationModel` 改为读 `PorosityRules.Holder.get()`（不再写死）。同时暴露并修正旧测试与 JSON 的漂移（hot tint 13917202、lava effect min_light 12）。测试：单测 383/0、GameTest 104/104；新增 `InsulationModelTest.conductivityCoefficientsComeFromPorosityRules` | 修复前 `GasRules.java:11`、`FluidRules.java:14-37`、`PorosityRules.java:10-13`、`InsulationModel.java:4,12`；修复后 `RuleDefaults.java`、`rules/{gas,fluid,porosity}.json`、`InsulationModel.java` |
| X5 **[扩]**（**已修复 2026-12-15**） | 材质带当身份：`MaterialKey` 身份键由 view 特征拼成且 `Primitive`/`RecipeGraph` 用它决定 Kind。修复：新增 `MaterialIdentity.of(id)` 以组成（`CompositionStore` 规范排序计数，先查 canonical 变体基）优先、缺失时回落到变体组/图节点 id 作为分类身份；`Primitive.singleKindInput`、`RecipeGraph.computeMultiKind`/`witness`、`BindingAudit.multiKind`、`Conservation.kindOf` 全部改用 `MaterialIdentity`；`MaterialKey` 身份键删除食物营养/饱和度、耐久、tag 签名与 soundClass（只保留 tool/group/occlude/hardness 粗分类与 profile/phase 先验），`variantOf`/`identityHash` 改用物品注册 id 稳定哈希。新增单测 `MaterialIdentityTest`（同组成不同名同身份、不同组成不同身份、缺失回落 node）、GameTest `BindingCompileGameTests.materialKeyIgnoresViewFingerprints`（不同耐久/tag 剑同粗分类）；单测 395/0、GameTest 109/109 | 修复前 `MaterialKey.java:34-44,58-64,81-94`、`Primitive.java:64`、`RecipeGraph.java:129,179,195`、`BindingAudit.java:482`、`Conservation.java:1074`；修复后 `MaterialIdentity.java`、`MaterialKey.java`、上述调用点、新增测试 |
| X6 **[新]**（**已修复 2026-12-15**） | 已确认决定"删掉 `mass.json` 的 smelting 常数"，代码仍在用。修复：`rules/mass.json` 删除 `retention`/`fallback_retention`，仅保留 `alpha`/`kappa`；`MassRules` 删除 `retention` 字段与 `retentionOf`；`Elesora.buildRecipeFamilies` 的 `MassFactors.Edge` 不再按配方类型查常数，retention 恢复中性 1.0（矿石 `1−g` 由矿石 bundle 派生，不再走纯常数表）。新增 `MassRulesTest`（断言 mass.json 无 retention 键、vent/enthalpy 分摊正确）；单测 385/0、GameTest 104/104 | 修复前 `rules/mass.json:6`、`MassRules.java:21-22`、`Elesora.java:1096-1098`；修复后 `mass.json`、`MassRules`、`Elesora.buildRecipeFamilies`、`MassRulesTest` |
| X7 **[新]**（**已修复 2026-12-15**） | 水桶/空桶写死在 L4 适配器，而不是由 `use_remainder`/`potion_contents` 派生。修复：`ContainerViewSpec` 解析 `when.predicate.items` 并暴露 `items()`；`ContainerView` 新增 `hasReader`/`itemsForShell`；`LiquidBucketInteraction` 删除 `Items.WATER_BUCKET/BUCKET`、`WATER_ID`、`SoundEvents.BUCKET_*` 与"water"字面量：倒入由 `ContainerView.of(heldId)` + `hasReader("fluid")` + 自身 `CompositionStore` 组合作出，空壳由 `Content.shellId()` 解析，声音读 `FluidRules.sound("bucket_empty"/"bucket_fill")`；装满由 `itemsForShell(shellId,"fluid")` 候选桶按 `CompositionStore` 组成匹配（支持水/岩浆等任意 fluid 容器），reservoir 提取无匹配时回注避免泄漏。新增 GameTest `LiquidPlaceBreakGameTests.bucketInteractionHandlesAnyFluidContainer`（岩浆桶倒入/空桶装回岩浆桶）；单测 385/0、GameTest 105/105 | 修复前 `LiquidBucketInteraction.java:23-40,58,68`；修复后 `LiquidBucketInteraction.java`、`ContainerView.java`、`ContainerViewSpec.java`、新增 GameTest |

### 10.3 P1 数据驱动 / 谓词 / 分层

| # | 问题 | 证据 |
|---|---|---|
| X11 **[新]**（**已修复 2026-12-15**） | "一对象一文件"被破坏：5 个 JSON 是数组，loader 显式支持数组。修复：`binding/conversion/{copper_oxidation,copper_scrape,copper_wax}.json` 拆成 10 个单对象文件（`convert_copper_*`/`scrape_copper_*`/`wax_*`），`binding/reaction/{reaction-concrete_hydration,reaction-infested}.json` 拆成 23 个单对象文件（`hydrate_*_concrete`/`infest_*`）；`RulesReloadListener.decodeAll` 删除数组分支（`loadAll` 死代码一并删除）；全目录 307 个 binding JSON 均非数组（`count/`、`value/` 为标量 provider，其余为对象）、237 个对象 id 无重复；新增 `BindingDataShapeTest` 扫描断言无数组文件且 conversion/reaction 全为单对象；同步修正 `docs/bindings/08-block-conversion.md`、`docs/bindings/README.md`。单测 387/0、GameTest 105/105 | 修复前 `binding/conversion/copper_oxidation.json:1` 等 5 文件、`RulesReloadListener.java:115-120,143-169`；修复后拆分文件、`RulesReloadListener.decodeAll`、`BindingDataShapeTest` |
| X12 **[复核]** | `binding/query` 反向依赖 `materialize`（L3→L4）已消除（`Porosity` 改用 `CompositionStore`）；缓存 key 仍只有 Block | `Porosity.java:50-61` |
| X13 **[新]** | 架构规定的 `ReactionEnvironment` 接口在代码中不存在，`reaction` 直接持有 T/P 参数 | 全仓无 `ReactionEnvironment`；`ReactionContext.java:11-19` |
| X14 **[新]**（**已修复 2026-12-15**） | generated 数据无 `version` 字段与加载校验（MAPPING U3 要求）。修复：`GeneratedSpec` 增加 `version` 字段与 `VERSION = 1` 常量，decode 强制要求整数 `version`（缺失/非整数报错，经 `decodeAll` WARN）；新增 `mismatchWarning()`，`RulesReloadListener` 加载时对每个 spec 校验并对不匹配打 WARN；`binding/generated/*.json` 4 个文件全部补 `"version": 1`；`docs/bindings/README.md` 示例同步。新增 `GeneratedSpecTest`（缺 version/非整数拒绝、mismatch 警告含版本与期望、随包 4 文件均为当前版本）；单测 390/0、GameTest 105/105 | 修复前 `GeneratedSpec.java:7-18`、`binding/generated/*.json`、`RulesReloadListener.java:666`；修复后 `GeneratedSpec`、4 个 generated JSON、`RulesReloadListener`、`GeneratedSpecTest` |

### 10.4 P2 确定性

| # | 问题 | 证据 |
|---|---|---|
| X15 **[复核]**（**已修复 2026-12-15**） | 世界可变 RNG 进入 LootContext，解析失败也会缓存。修复：`Predicates.context` 使用按 target 确定性种子的独立 `RandomSource.create(seed)`，不读 `serverLevel.getRandom()`；`parse` 解析失败只打 WARN 不再写入 `cache`（`Optional.empty` 不再缓存，后续可重试）；新增 `cachedPredicates()`/`cachedParsed(JsonElement)` 包内查询供测试。新增 GameTest `PredicateGameTests.failedPredicateParseIsNotCached`（无效条件解析失败后对应 key 不在缓存、缺失 reference 不匹配）、`randomChanceUsesDeterministicContextRng`（`minecraft:random_chance` 多次测试结果恒定）；单测 392/0、GameTest 108/108 | 修复前 `Predicates.java:151-159`（失败缓存）；修复后 `Predicates.parse/context/cachedPredicates/cachedParsed`、`PredicateGameTests` |
| X16 **[复核]**（**已修复 2026-12-15**） | `Map.copyOf` 顺序未指定，下游按该顺序浮点累加/分配容量。修复：`CompositionData` 新增 `canonicalKey()`（formula + 元素/变体/计数）；`LiquidLayers.Layer` 构造器将 `amounts`/`species` 规范化为按 `canonicalKey` 排序的不可变 `LinkedHashMap`/List（不再 `Map.copyOf`）；`ReservoirHeat.State.species` 规范化排序并保持分数归一，`ReservoirHeat.snapshot` 改 `TreeMap` 不可变视图；复核 `ContentCell` 已用排序 `LinkedHashMap` 规范化、`ContentField.snapshot` 已用 `TreeMap`、`HeatCapacity`/`LiquidFieldTicker` 仅迭代有序 `cell.moles`。新增单测 `LiquidLayersTest.layerAmountsKeepCanonicalOrderIndependentOfInsertion`、`reservoirSpeciesKeepCanonicalOrderAndFractions`；单测 392/0、GameTest 106/106 | 修复前 `LiquidLayers.java:89`、`ReservoirHeat.java:46,58,311`；修复后 `LiquidLayers.Layer`、`ReservoirHeat.State/snapshot`、`CompositionData.canonicalKey`、新增单测 |
| X17 **[复核]**（**已修复 2026-12-15**） | 组成求解缓存 key 漏 axis/continuity/coefficients/providers。修复：`AxisMapHolder`/`ContinuityHolder`/`NumberProviders` 各自新增 `REVISION`（`AtomicLong`，每次 `set`/`clear` 递增并暴露 `revision()`）；`CompositionSolver.solve` 的缓存 key 追加 `:ax{revision}:co{revision}:np{revision}`（系数经 `NumberProviders` 同源覆盖）；新增单测 `CompositionCacheTest.axisContinuityAndProvidersPartitionTheSolveCache`（axis map/continuity/provider 变更各使缓存条目增加，未变更命中）；单测 393/0、GameTest 108/108 | 修复前 `CompositionSolver.java:58-69`；修复后 `CompositionSolver.solve`、`AxisMapHolder`、`ContinuityHolder`、`NumberProviders`、`CompositionCacheTest` |

### 10.5 P2 规范

| # | 问题 | 证据 |
|---|---|---|
| X19 **[复核+缩]** | `java.util`/`java.nio`/`java.io`/`java.lang`/`java.security` 全限定名已清零（A6 已修，含未跟踪文件复测）；剩余为非 java 类型的全限定名 211 行：`Elesora.java` 89、`materialize/liquid/LiquidGameTests.java` 61、`binding/BindingDump.java` 7、`materialize/liquid/ReservoirHeat.java` 6、`materialize/liquid/SubstanceLiquidBlock.java` 4、`binding/BindingSanity.java` 4 等 | 文件系统搜索 `net\.minecraft\.\|com\.agsl\.elesora\.`（排除 import/package 行） |
| X22 **[复核]**（**已修复 2026-12-15**） | `debugscene` 用具体方块覆盖区域（内容硬编码；已加 `confirm` 门禁）。修复：新增 `rules/debug_scene.json` + `DebugSceneRules`（floor/wall/air/container/waterlogged/interior_height/wall_height/containers 偏移），由 `RulesReloadListener` 经 `ViewSpecs` 加载并设 Holder；`Elesora.debugScene` 删除 `Blocks.STONE/AIR/OAK_STAIRS` 等具体方块硬编码，按规则解析 `BuiltInRegistries.BLOCK`，容器偏移也由数据给出；保留 preview/`confirm` 门禁。新增单测 `DebugSceneRulesTest`（默认值来自规则 JSON）；既有 GameTest `DebugSceneGateGameTests.previewDoesNotMutateAndConfirmDoes` 通过；单测 397/0、GameTest 109/109 | 修复前 `Elesora.java:1277-1330`；修复后 `DebugSceneRules.java`、`rules/debug_scene.json`、`RulesReloadListener`、`Elesora.debugScene`、`DebugSceneRulesTest` |
| X23 **[新]**（**已修复 2026-12-15**） | 液体面频闪/z-fighting：每个 quad 正反两次发射（共面重复几何），且顶面只抬高 `0.002`。修复：`LiquidFieldRenderer.quad` 只发射一次正向顶点（删除镜像反向 `emit`）；`box` 使用 `SURFACE_OFFSET = 0.006` 统一抬高顶面并将各侧面顶/底同步到同一偏移，避免远距离/掠射角与方块面同深度。新增源码约束单测 `LiquidFieldRendererSourceTest.quadsAreEmittedOnceWithOffsetSurface`（无 `-nx,-ny,-nz` 反向发射、单 emit 路径、存在 SURFACE_OFFSET 及顶面公式）。**客户端 auto-demo 证据（2026-12-15 13:19）**：`$env:ELESORA_LIQUID_SCENE='1'; $env:ELESORA_SCENE_EXIT='1'; $env:ELESORA_QUICKPLAY='新的世界'; gradlew runClient` BUILD SUCCESSFUL 37s；`run/logs/latest.log` 记录 `liquid scene: client cells=36`（13:19:45）→ `screenshot a/b/inside requested` → `after ledger break`/`after flow ticks` → `exit requested`；截图刷新 `run/screenshots/liquid_scene_a.png`(143514B,13:19:45)、`liquid_scene_b.png`(313351B,13:19:46)、`liquid_inside.png`(287498B,13:19:47)、`liquid_break.png`(298823B,13:19:48)、`liquid_natural_break.png`(281048B,13:19:50)，`liquid_scene_b.png` 目视水体 tint 正常、无共面重影；单测 397/0、GameTest 109/109 | 修复前 `LiquidFieldRenderer.java:51,92-139,263-294`；修复后 `LiquidFieldRenderer.quad/box`、新增 `LiquidFieldRendererSourceTest`、客户端 auto-demo 截图/日志 |

### 10.6 不列为违规（已按权威顺序裁决，勿据此改代码）

- `ItemFeatures.java:81-84` 把 nutrition/saturation 当 **profile 先验**：AGENTS §11.12 允许"数据给先验/分类"；只有 X5 的**身份键**部分违规，勿删 profile 先验。
- `DESIGN.md:2577,3042-3047` 要求 `MaterialKey` 加食物特征：与 `ANCHORS.md:368`、AGENTS §4/§11.12、`ONTOLOGY.md:59` 冲突，按权威顺序不采纳为修复依据。
- 文档旧路径/旧状态（`domains/`、`container/view/`、`variants/`、`substances.json`、`world/*.json`、`DATAPACK.md:363`）：属文档漂移，不是代码违规。
- 仅标注"未实现"的提案（发现系统、相变启用、`Form`、多相分离/萃取、结构态 `Da` 判定、activity/μ 模型、`Ponder` 更多场景）：按委托要求不在本轮统计。
- 已核对合规、勿重做：数值提供器只剩 `constant/ref`（`NumberProvider.java:43-48`）；reload listener 已注册（`Elesora.java:100`）；无 `getResourceAsStream`；`SolverStages` 驱动求解（`BindingSolver.java:61`）；催化剂是机理而非标记（`ReactionEngine.java:72-77`）；`jitter()` 已删；`SolventModel` 的 `valence==1/2` 已删（`SolventModel.java:29-41`）。

---

## 十一、流体 / 广义含水 / 浸润专项（2026-12-15，只读审查 `materialize/liquid` 全部 58 文件）

> 标记规则同 §十：**[新]** 本节新增；**[扩]** 已有条目证据扩展，**不重复计数**。
> 与 §十 重复的部分已合并到对应 X 条目，不另立 ID。

### 11.1 新增确认（[新]）

| # | 问题 | 证据 |
|---|---|---|
| W2 | **"体积"两套分配口径**（**已修复 2026-12-15**）：层体积按**质量**份额（`layerVolume`），溢出/混合/流动按**摩尔**份额。修复：新增 `LiquidLayers.volumeShare(table, cell, species)`（质量份额，`table==null` 回退摩尔份额）；`LiquidFieldManager.spill`、`LiquidFieldManager.mix`、`LiquidFieldTicker.spread` 三处逐物种体积分配统一改用它。测试：单测 `LiquidLayersTest.transferVolumesFollowTheSameMassSharesAsLayers`（各物种体积份额之和=1 且等于层体积占比）；GameTest `LiquidPlaceBreakGameTests.mixingConservesVolumeAndMoles`（混合前后总体积、总摩尔守恒，层体积之和=cell 体积）；381 单测 / 101 GameTest 通过 | 质量：`LiquidLayers.java:114-123`（`volumeShare` 新增）；摩尔原路径：`LiquidFieldManager.java:201-202`、`:447-448`、`LiquidFieldTicker.java:179-183` |
| W3 | **"是否浸润"有两个 owner**（**已修复 2026-12-15**）：`Wetting` 改为单一视图：有容量时 `wetness = storedVolume / capacity`（`Wetting.of(state, capacity, storedVolume)` / `(level, pos, storedVolume)`），无容量时才回退原版内禀值（moisture 公式、wet sponge、`waterlogged=true` 作为兼容视图）；`LiquidFieldRenderer` 改传 `ContentCapacity` 容量与 `cell.volume()`；`WaterloggedWettingGameTests` 改为断言填充比例（满=1、半=0.5、空=0）。blockstate 仅作视图（`add` 写 `WATERLOGGED=true`、空了清掉），不再是浸润来源。测试：381 单测 / 101 GameTest 通过 | 修复前 `Wetting.java:12-25`（读 blockstate）；修复后 `Wetting.of(state, capacity, storedVolume)`、`LiquidFieldRenderer.java:144`、`WaterloggedWettingGameTests` |
| W4 | **反应不是动力学，是插入时的一次性事件**（**已修复 2026-12-15**）：① 已从 `LiquidFieldManager.add` 移出，改由 `LiquidFieldTicker.tick` 每 tick 驱动（BE 在 `diffuse` 中调用）；② 量按 Arrhenius：`fraction = clamp(FreeEnergy.rate(ea, T) × rate_scale, 0, max_fraction)`，`moles = min(vapor, contact) × fraction`；③ `ea / rate_scale / max_fraction / vapor` 全部进 `FluidRules.ReactionAnchor` 与 `fluid.json`（默认 24.0 / 0.05 / 0.5 / "a"）；④ 产物改为真实产物：只汽化 `vapor` 侧为同组成气相（`inject` 按原 `moles`、原 `cell.temperature()`），接触侧不消耗；⑤ ΔG/Q 门控**显式定界**：锚点是非热力学淬冷事件，不套 ΔG/Q（化学 ΔG/Q 归 `ReactionEngine`），见 `DECISIONS.md` RX10。新增 GameTest `LiquidPlaceBreakGameTests.anchorReactionVaporizesOnlyTheVolatileSide`（水减少、岩浆不变）通过；单测 382/0、GameTest 104/104 | 修复前 `LiquidFieldManager.java:114-122`、`LiquidReaction.java:74,93-94`；修复后 `LiquidFieldTicker.tick` 反应段、`LiquidReaction.reactPair/inject`、`FluidRules.ReactionAnchor`、`rules/fluid.json`、`DECISIONS.md` RX10 |
| W5 | **三条"水"无总账**（**已修复 2026-12-15**）：新增 `ContentLedger.audit(ServerLevel)` 汇总 `ContentField` 单元格 + `LiquidCellIndex.loadedCells`（已加载的 `SubstanceLiquidBlockEntity`） + `FieldManager.state(level).gasGrid().totalMoles()`（气体节点） + `ContentLedger` 环境项，返回 `Audit(fieldMoles, blockMoles, gasMoles, environmentMoles, environmentVolume, fieldCells, blockCells)` 及 `liquidMoles()/totalMoles()/balanced(expected, tol)`。新增 GameTest `crossLedgerAuditBalances`（放入 field cell 3.0 摩尔 → 总账 +3.0 且 fieldCells+1；环境账 +1.5 → 总账 +1.5；注入气体 2.0 → gasMoles/totalMoles 同步 +2.0）。范围：已加载世界（未加载区块 BE 不在内）；天然 reservoir 惰性读仍不入账（无限边界，留待 reservoir 有限系统） | 修复前无汇总入口；修复后 `ContentLedger.audit`/`Audit`、`LiquidPlaceBreakGameTests.crossLedgerAuditBalances` |
| W6 | `restore()` **体积截断、摩尔不截断**（**已修复 2026-12-15**）：体积 `min(FULL,…)`，moles 直接合并 → 可造出超过容量的浓度。已改为超容量时按 `volume/wanted` 比例截断并把多余摩尔与体积记入 `ContentLedger` 环境账；新增 GameTest `LiquidPlaceBreakGameTests.restoreNeverCreatesOverCapacityConcentration` 通过 | `LiquidFieldManager.restore` |
| W7 | **逐物种 `add` 而 `add` 内含 `react`+`sync`**（**已修复 2026-12-15**）：`add` 中的 `react` 已在前轮移出（改由 ticker 驱动）；本轮新增包内 `LiquidFieldManager.addBatch`（不 sync、保留拒绝量环境记账），`spill`/`mix`/`LiquidFieldTicker.spread` 的逐物种循环改用它，每次转移只在末尾 `sync` 一次（`spill` 末尾 `sync(level,pos)`、`mix` 末尾原有的 `sync(level,to)` 覆盖邻位）。新增 GameTest `LiquidPlaceBreakGameTests.mixTransfersThreeSpeciesInOneBatch`（三物种一次 mix 后各自摩尔=源×0.5、总量 1.25 守恒）通过；单测 382/0、GameTest 102/102 | 修复前 `LiquidFieldManager.java:118`（react）、`:123`（逐次 sync）、`:203-205`、`:449-451`；修复后 `addBatch` 与三处批量调用 |
| W8 | **浸没逻辑硬编码且无视数据**（**已修复 2026-12-15**）：`0.06`/`-0.05`/`-20`/`2.0`/`0.6` 原全在代码。已修：浮力上浮用 `LiquidProbe.properties(...).buoyancy()*0.1`；`drag / air_threshold / drown_damage` 搬进 `FluidRules.Immersion` 规则（`fluid.json` 的 `immersion` 节，默认 0.6 / -20 / 2.0，与旧值一致）；`can_drown=false` 不扣氧气不伤害；`can_swim` 参与上浮判断（`fluid.json` 的 `can_swim` 默认改 true）。测试：`LiquidPlaceBreakGameTests.immersionRespectsCanDrownRule` 通过；382 单测 / 101 GameTest 通过 | 修复前 `LiquidImmersion.java:27-35`；修复后 `LiquidImmersion.java`、`FluidRules.Immersion`、`rules/fluid.json` |
| W9 | **容量与浸润语义不一致**（**已修复/口径已定 2026-12-15**）：`Wetting.of(state, capacity, storedVolume)` 统一为 `storedVolume/capacity`（0=空、1=满）。剩余"非 waterloggable 非满形状容量=0"经确认为设计边界（`DECISIONS.md` CAP1）：只有 waterloggable / air / absorbent / 满立方体孔隙四类可盛我们液体，炼药锅/漏斗/门/地毯/铁轨/草/雪层等内容归原版或薄装饰，不纳入账本（既有测试 `partialBlockCategoriesBehaveByKind` 已固化） | `ContentCapacity.java:27-36`、`:65-72`；`Wetting.java`、`LiquidFieldRenderer.java:144`；`DECISIONS.md` CAP1/CAP2 |
| W10 | **反应锚点静默失败**（**已修复 2026-12-15**）：按 item 组成（`minecraft:water_bucket`→`CompositionStore`）匹配，组成缺失时直接 `continue` 无 WARN。已修：`LiquidReaction.speciesOf` 缺失时经 `warnMissing` 只打一次 WARN（按缺失 id 记入 `MISSING_WARNED`，`missingWarned()` 包可见供测试）；新增单测 `LiquidReactionTest.missingAnchorSpeciesWarnOnce`（缺失锚点两物种各触发一次警告，重复调用不增加） | `LiquidReaction.java:101-108`（修复前）；`LiquidReaction.speciesOf`/`warnMissing`；`LiquidReactionTest` |
| W19 | ~~**`FluidRules` 大半字段无消费者**~~（**2026-12-15 复核为不成立**）：`axes` 各字段经 `LiquidProperties`/`LiquidCalibration`、`flow` 经 `SubstanceFlowing`、`motion/fall` 经 `SubstanceFluidType`、`buoyancy` 经 `LiquidImmersion`/`LiquidProperties`、`phase` 经 `LatentHeat`/`LiquidVapour`/`LiquidProperties` 均被消费，无死字段 | 全仓 getter 引用检索（无 0 命中项） |
| W21 | **超预算只记数量**（**已修复 2026-12-15**）：`budgetLayers` 丢弃超出的层只 `noteDropped` 计数。已改为：被丢弃层的体积按**质量份额**并入保留层（保留层体积之和=cell 体积）；`Budgeted` 新增 `droppedVolume/droppedMoles` 记账并在日志输出；新增单测断言（`LiquidLayerBudgetTest`：kept 体积和=总量、droppedVolume/Moles=15.5、首层增量=15.5×9/30） | `LiquidFieldManager.budgetLayers`、`Budgeted`、`noteDropped`；`LiquidLayerBudgetTest` |
| W22 | **探针诊断看不到"流体方块里的液体"**（**已修复 2026-12-15**）：`logScene` 已增加 ±4 内 `SubstanceLiquidBlockEntity` 扫描并打印体积/摩尔 | `LiquidSceneProbe.logScene` |
| W23 | **破坏水浸方块后液量被放大成满源**（**已修复 2026-12-15**）：转换路径用 `defaultFluidState().createLegacyBlock()`（恒定 `LEVEL=0`），流动 ticker 用 `LiquidVolume.toLevel(volume)`。修复：转换路径按 `toLevel(cell.volume())` 设 `LEVEL`（`Elesora.java`），并让 `SubstanceLiquidBlockEntity.setCell` 同步 `LEVEL`（`syncLevel`，flag 2 免递归）。证据：`LiquidPlaceBreakGameTests.breakingAWetBlockKeepsItsVolumeAsALevel` 由 `volume=0.0625 expectedLevel=7 actualLevel=0` 转为通过；`runGameTestServer` 98/98 required 通过；交互探针日志 `target=Block{elesora:substance}[level=6]`（0.25 体积对应 level 6） | 修复前：`Elesora.java:175-181` vs `LiquidFieldTicker.java:250`；修复后：`Elesora.java` 转换分支 + `SubstanceLiquidBlockEntity.syncLevel()` |
| W24 | **破坏后液体内容没进 BE、也没留在账本**（**已修复 2026-12-15**）：根因是转换出的 `elesora:substance` 块是 `LEVEL=toLevel(volume)` 的非源流水态，原版 `FlowingFluid.tick` 对无相邻源的非源块 `getNewLiquid → 空 → setBlock(AIR)`，BE 里摩尔数随之消失。修复：`SubstanceFlowing.tick` 对非源且 BE cell 非空的块只调用 `spread`，不走原版的删除分支。证据：`LiquidPlaceBreakGameTests.convertedFluidBlockKeepsItsBlockEntityAndMoles`（转换后 1 tick 与 20 tick 均保留 BE 与摩尔）通过；`runGameTestServer` 99/99 required 通过 | 修复前：`FlowingFluid.java:401-417` 删除；修复后：`SubstanceFlowing.java` `tick` 守卫；探针日志 2026-12-15 11:28 曾显示 `cells=[] target=substance[level=6]` 而 BE 扫描为空 |

### 11.2 既有条目的证据扩展（[扩]，不重复计数）

| 目标 | 追加证据 |
|---|---|
| X1（互溶用密度差） | **已修复 2026-12-15**：`polarity_gap` 已加入 `FluidRules.Mixing` 与 `fluid.json`；活度/μ 仍只服务 reservoir 取液（未进入 `miscible`），互溶现按 `Solubility.polarityOf` 归一极性差判定 |
| X4（Java 与 datapack 双份） | 新增两处：蒸发 `EVAPORATION_SCALE/INTERVAL/BUDGET`（`LiquidFieldTicker.java:30-32,86`）、浸没五常数（`LiquidImmersion.java:27-35`） |
| X7（L4 写死桶语义） | 同类写死还有 `FluidRules.DEFAULT_REACTIONS`/`DEFAULT_ANCHORS` 的 water/lava bucket 与密度/色值（`FluidRules.java:14-24`） |
| X16（`Map.copyOf` 顺序） | `LiquidLayers.Layer.amounts` 亦为 `Map.copyOf`（`LiquidLayers.java:89`），下游 `takeLayer` 按该 map 迭代累加 |

### 11.3 未实现清单（按 §10.6 不计入违规统计，但影响"广义含水"完整性）

| # | 缺口 | 证据 |
|---|---|---|
| W15 | 极性/活度驱动的**跨两相分数分配**（萃取）未实现；分相仍靠密度分组 | `DECISIONS` OT8、`DESIGN §16.87`；`LiquidLayers.java:44-50` |
| W16 | 相变未启用（R4）：`LiquidPhaseChange`/`LatentHeat` 仅在 BE 与 ticker 局部调用，未接饱和蒸气压 | `AGENTS §9` |
| W17 | 浸润与孔隙无物理耦合：海绵走 `AbsorbentSpec` 特例，耕地 `moisture` 与 `ContentCell` 无关，植物吸水无路径 | `Wetting.java:17-24`；`ContentCapacity.java:37-41` |
| W18 | 跨账本总审计（liquid+gas+瓶/reservoir+环境）不存在 | liquid 包 audit 0 命中；`ContentLedger` 无校验 |
