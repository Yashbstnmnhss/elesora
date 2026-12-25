# 已确认缺陷清单

> 2026-12-22 新计划入口：液体/流体内核的旧链缺陷按 [流体系统 v1 实施计划](work/fluid-system-v1-plan.md) 整体重写/退场（S5 清理），不再逐项修补旧液体链；Binding 组成、审计口径与逐项判定按 [Binding 修复计划](work/binding-remediation-plan-2026-12-22.md) 与 [世界审计记录](work/bindings-world-audit-2026-12-22.md) 执行。本清单保留作缺陷证据与历史号段；执行前仍须按当前代码复核，已由新计划取代的条目以新计划状态为准（不删除历史记录）。

> 记录时间：2026-12-14
> 二次复核：2026-12-14 下午（跟随 `gradlew test --rerun-tasks` / `runGameTestServer` / `clean build` 复核）
> 清理：2026-12-14 删除已修复的 `content_display`、B4、B5、B6、B7、B8、B9、B10、B12、B13、B15、B16、B18、B20、B21、B22、A1、A2、A3、A4、A5、A6、D1、D3、D4、D5、D6、L1、L2、L4、L5、L6、L7、L9、L11、L12、L13、T1、T2、T3、T4、T5、T6、T7 条目（含 X2/X3/X8/X9/X10/X20/X21/X-MP3 重复项）；更新 X4/X19/X22 的当前行号与状态。
> 说明：只记录已用 `file:line` 或运行日志确认的问题；未提交的推测不写入。已修复条目已从本清单删除。
> 当前已验证：见各条目的运行记录；测试计数随并行改动会过时，执行前重跑 `gradlew test` / `runGameTestServer`。`java.*` 全限定名 3 行（见 X19）。
> 占号（2026-12-16）：W43–W50 保留给液体缺陷 worktree；V8–V12 保留给视觉缺陷 worktree；X26–X30 保留给绑定缺陷 worktree。MVP worktree 不占缺陷号。
> 占号（2026-12-21）：D7–D10 保留给 data-audit worktree（A04/O02 数据层审计）；其它前缀不动。
> 占号（2026-12-21 续）：X33–X34 保留给 A08 X31/X32 复核 worktree；只追加，不改既有编号。
> 占号（2026-12-21 再续）：X35–X36 保留给 A08 X19 复核 worktree；只追加，不改既有编号。
> 占号（2026-12-21 unit-baseline）：A7、D11–D12 用于全量单测 baseline worktree；只追加，不改既有编号。
> 占号（2026-12-21 a08-x11）：D13 用于 X11 复核 worktree；只追加，不改既有编号。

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
| A7 **[新]**（P1，依赖方向基线失败；未修复） | `PackageDependencyBaselineTest.productionReverseEdgesAreARecordedSubset` 报 8 条新反向边 `materialize/* -> content`：`CraftingAllocation`、`CraftingInventoryOutput`、`FoodReturnInventory`、`FormIngredientSource`、`FormUnitCalibration`、`IngredientInventoryBalance`、`InstanceMass`、`PlayerIngestion`（`add: plasma` 新增文件 import `content.ElesoraComponents`）。依赖基线既未登记新例外，也未迁移共享组件，单测 `1318/26failed` 中占 1 条 | `src/test/java/com/agsl/elesora/refactor/PackageDependencyBaselineTest.java:58`；`src/main/java/com/agsl/elesora/materialize/InstanceMass.java:8` 等；`docs/work/unit-test-baseline-244e890.md` |

---

## 四、数据/文档漂移

| # | 问题 | 证据 |
|---|---|---|
| D7 **[新]**（P2，工具漂移；**已修复 2026-12-21**） | `tools/audit-datapack.py` 白名单过期：`contribution` 条目缺 `entities`，把 3 个合法文件报成 unknown keys（假阳性）；且 39 个 binding 类型目录中只有 25 个有白名单，14 个（`absorbent/alloy/count/environment/equipment/field/firework/food/geo_environment/motif/organ/potion/storage/value`）完全不检查键名。`entities` 是已解码并被消费的契约字段：`ContributionSpec.decode` 读取它，`BindingRules` 校验 id，`BindingSolver` 用它匹配实体来源。影响：审计输出误导，且对无白名单类型的拼错键静默放行。`tools/` 被 `.gitignore` 忽略，修复须在主工作副本的本地工具中进行，不在本 worktree 提交 | `D:\AGSLGame\workspace\mc\elesora\tools\audit-datapack.py:29`（`contribution` 白名单无 `entities`）；`binding/ContributionSpec.java:15,45-53`；`binding/BindingRules.java:108-115`；`binding/compile/BindingSolver.java:785,804`；`binding/contribution/heat/{impact_dragon_fireball,impact_fireball,impact_small_fireball}.json`；`docs/work/a04-data-audit.md`；回归测试 `src/test/java/com/agsl/elesora/content/DataContractTest.java`（3/3 通过）。修复 2026-12-21（本地 gitignored 工具）：`contribution` 白名单补 `entities`，并为 14 个无白名单目录补键集合（`absorbent/alloy/count/environment/equipment/field/firework/food/geo_environment/motif/organ/potion/storage/value`）；`python tools/audit-datapack.py` 输出 `unknown keys: none`，39/39 目录有白名单；见 `docs/work/tools-whitelist-fix.md` |
| D8 **[新]**（P1，验证工具破坏范围；未修复） | `tools/smoke-server.ps1` 默认 `-Root` 硬编码主工作副本，运行时无条件删除 `<Root>\run\logs\latest.log`，并在开始与结束时按 `CommandLine -match 'forgeserverdev' -or -match <Root>` 强杀 java 进程。即使传 `-Root` 指向隔离副本，`forgeserverdev` 匹配仍是全局的，会终止其他 agent 的服务器；默认 Root 还会删除主目录日志。并行工作时不可直接运行，不能把未执行写成 smoke 通过。`tools/` 被 `.gitignore` 忽略，修复留在主工作副本本地工具 | `D:\AGSLGame\workspace\mc\elesora\tools\smoke-server.ps1:3,10,12-14,50-52`；`docs/work/a06-tool-safety.md` |
| D9 **[新]**（P2，D7 同类的工具白名单漂移；**已修复 2026-12-21**） | `tools/audit-datapack.py` 的 `container_view` 白名单缺 `fluid_carrier`，把合法数据 `binding/container_view/milk_bucket.json` 报成 unknown key。该字段由 `ContainerViewSpec` 解码、由 `ContainerView` 消费（用于跳过 `"fluid"` reader 的双记账），属契约字段而非错误。当前工作树复跑共 4 个假阳性（`entities`×3 + `fluid_carrier`×1），数据本身零确认缺陷。`tools/` 被 `.gitignore` 忽略，修复留在主工作副本本地工具 | `D:\AGSLGame\workspace\mc\elesora\tools\audit-datapack.py:14`；`binding/view/ContainerViewSpec.java:10,30`；`binding/view/ContainerView.java:77`；`data/elesora/binding/container_view/milk_bucket.json:4`；`docs/work/a04-recheck-working-tree.md`。修复 2026-12-21：`container_view` 白名单补 `fluid_carrier`，`python tools/audit-datapack.py` 输出 `unknown keys: none`；见 `docs/work/tools-whitelist-fix.md` |
| D11 **[新]**（P1，全量单测失败基线：质量模型期望漂移；需强模型/合同裁决） | 全量 `gradlew test` 在干净 `HEAD 244e890` 上为 `1318 tests / 26 failed / 1 skipped`；在 `02d01a5` 上为 `1318 / 17 failed / 1 skipped`，其中 16 条是质量期望常量按旧公式写死：`H1WbConservationDiagnosticsTest`×4（10.0 vs 10.4 等）、`H1WbVariantMassChainTest`×4（28.84 vs 28.28、40.0 vs 43.6 等）、`H1WbAccountancyOwnershipTest`×5（56.0 vs 63.28 等）、`VariantMassTest.heavierVariantWeighsMore`、`H1DropVariantMassTest.variantCoreCountDoesNotChangeMassOrMoles`、`RefactorIdentityConservationTest`（molarMass 不再随 `withVariant(core)` 变化）。当前实现 `ElementMassModel.DEFAULT=(10,2,0.01)` + `ElementMass.mass` 取 `IsotopeGenerator` 的 `variant.coreCount()`；`374fe43 add: plasma` 引入该模型但未更新这些测试。`git diff 374fe43..HEAD -- src/main` 为空证明非本会话引入。普通模型不改这些常量，需实质质量标定/契约决策 | `docs/work/unit-test-baseline-244e890.md`；`substance/element/ElementMassModel.java:9`；`substance/element/ElementMass.java:42-58`；`substance/element/Element.java:54-57`；`binding/CompositionSolver.java:436-446` |
| D12 **[新]**（P2，单测源码断言漂移；**已修复 2026-12-21**） | `H1R7GasFormulaDisplayTest.java:111` 断言 `FormThermal` 源码包含 `FieldManager.absorbGas(level, pos,`，但 `add: plasma` 后 `FormThermal` 已改用 `GasFormula.parse` / 身份路径，该文本不存在。修复：断言改为校验当前身份路径 `absorbGasIdentityExact(pos.getX() + 0.5`（`FormThermal.java:363-364`）并附失败说明；窄跑 `H1R7GasFormulaDisplayTest` 4/4 通过 | `src/test/java/com/agsl/elesora/refactor/H1R7GasFormulaDisplayTest.java:111-112`；`materialize/form/FormThermal.java:363-364`；`docs/work/d12-assertion-fix.md` |
| D13 **[新]**（P2，数据路径规范漂移；**已修复数据部分 2026-12-21**） | `data/elesora/binding/item/minecraft/stone.json` 使用 `minecraft/` 目标命名空间子目录且 JSON 无 `id` 字段，违反 `AGENTS.md` §10"不写 `minecraft/` 目标命名空间目录"。修复：`binding/item/minecraft/stone.json` 迁到 `binding/item/stone.json` 并补 `"id": "minecraft:stone"`；同时 `binding/food/overrides/minecraft/golden_apple.json` 迁到 `binding/food/overrides/golden_apple.json`（原文件已含 `id`）；`RefactorRulePathTest:211,227,212` 更新为新路径。数据目录下 `minecraft/` 命名空间子目录计数 1→0（2 文件迁出）；`RefactorRulePathTest` 11/11、`RefactorRuleSourceSwitch2Test` 5/5、`RefactorRuleResourcesTest` 3/3、`BindingDataShapeTest` 2/2、`DataContractTest` 3/3 全过；`audit-datapack.py` files=374、lookup-table violations none。保留项：`RulesReloadListener.itemIdOf`/`foodOverrideIdOf` 路径推导仍作兼容回退（未删除）；`DESIGN.md:1879-1880` 旧示例仍保留（该文件在主目录有他人未提交改动，未触碰） | `AGENTS.md` §10；`src/main/resources/data/elesora/binding/item/stone.json:1-2`；`src/main/resources/data/elesora/binding/food/overrides/golden_apple.json:1-6`；`src/main/java/com/agsl/elesora/rules/RulesReloadListener.java:454-456,679-691`；`src/test/java/com/agsl/elesora/refactor/RefactorRulePathTest.java:211-212,227`；`docs/work/d13-item-path-fix.md` |
| D10 **[新]**（P2，A08 对 W18 的现状复核；未完整修复） | W18 的"liquid 包 audit 0 命中 / `ContentLedger` 无校验"已过时：`ContentLedger.Audit` 与 `audit(level)` 已聚合 field/block/gas/environment 并提供 `balanced`；`HeatLedger.Report` 覆盖 cells/gas/reservoirs/solids/items/latent/environment。但原范围的**瓶/载体**（`LiquidCarrier` 写入 `CONTENT_CELL`）与 **reservoir** 未进入物种审计，且 `ContentLedger.audit(` 仅被测试调用、运行期与 `/elesora audit` 无统一入口。结论：物种跨账本聚合存在但覆盖不全，**统一总审计仍未完成**；W18 原行保留不改成已修复 | `docs/BUGS.md:252`；`materialize/liquid/ContentLedger.java:41-74`；`materialize/liquid/HeatLedger.java:29`；`materialize/liquid/LiquidCarrier.java:34,45,54,68,70`；`Elesora.java:544-570,887-898,1243`；`docs/work/a08-w18-crosscheck.md` |
| D14 **[新]**（P1，干净 HEAD 启动/GameTest 阻断；未修复） | commit `b72fdb1` 将 `elesora.mixins.json` 的 `package` 改为 `com.agsl.elesora.materialize.liquid.mixin`，但干净 `HEAD 3b0cf4a` 中该目录不存在任何源文件；`mixins` 列出的 5 个类里仅 `WaterloggedFluidMixin.java` 存在于 `presentation/client/mixin`，其余 4 个类名在 `HEAD` 中不存在。`runGameTestServer` 启动即失败：`ClassNotFoundException: com.agsl.elesora.materialize.liquid.mixin.WaterloggedFluidMixin`（`MixinApplyError ... FAILED during PREPARE`），GameTest 0 项执行。主目录未提交改动含 `materialize/liquid/mixin/` 未跟踪文件与配置修改，不能用于干净 HEAD 验证。普通模型未改生产/未提交主目录工作 | `src/main/resources/elesora.mixins.json`；`src/main/java/com/agsl/elesora/presentation/client/mixin/WaterloggedFluidMixin.java`；`docs/work/mixin-config-split.md`；`docs/work/h1-journal-corruption-gametest-blocked.md`；`C:\Users\yang\AppData\Local\Temp\opencode\journal-corruption-gametest.log` |
| D15 **[新]**（P1，D14 后续静态同步；**已修复文档/测试路径 2026-12-22**） | 主树提交 `ef8994d` 已提交完整通用/客户端 mixin 文件与匹配配置，D14 缺失类阻断已解决；但 `RefactorBiologyWaterTest.WATERLOGGED_MIXIN` 仍指向已删除的 `presentation/client/mixin/WaterloggedFluidMixin.java`，且 D14/H1-HANDOFF 仍标未修复。修复：测试路径改为 `materialize/liquid/mixin/WaterloggedFluidMixin.java`；D14 状态与交接同步；旧分支 `fix-mixin-layout-2026-12-22` 不再合并。按新交接要求本次未运行测试，路径修复待用户授权测试后验证 | `docs/work/main-tree-ef8994d-review.md`；`src/test/java/com/agsl/elesora/refactor/RefactorBiologyWaterTest.java:35-36`；`src/main/resources/elesora.mixins.json`；`src/main/resources/elesora.client.mixins.json`；`docs/H1-HANDOFF.md` |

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

当前整体：以最近一次重跑为准（历史记录：`gradlew test --rerun-tasks` 352 通过 / 0 失败；`runGameTestServer` 60/60；`clean build` 成功）。缺失的测试类：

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

| # | 问题 | 证据 |
|---|---|---|
| W50 | **GameTest 共享状态隔离（2026-12-16 修复）**：`docs/BUGS.md §七` 记录的缺陷——GameTest 位于 `src/main/java` 且共享同一 `ServerLevel` 的 SavedData/静态 Store，并行批次（每批 50 个）中一个测试的 `ContentField.clear()`/`CompositionStore.clear()` 会清空其他测试的账本，产生 `convertedFluidBlockKeepsItsBlockEntityAndMoles` 的 `moles 2.0 → 0.0` 假失败。修复：对 54 个跨 tick 或触碰共享 Store 的 GameTest 各赋独立 `serial_*` batch，使其单独成批、串行运行，`clear()` 不再与其他测试并发；并为 `convertedFluidBlockKeepsItsBlockEntityAndMoles` 的自身 cell 加邻位屏障，杜绝跨 tick 扩散造成的重复计数。断言未删未削弱、生产液体行为未改。`runGameTestServer` 连续三次 160/160 required 通过 | `docs/BUGS.md §七`；`LiquidGameTests.java`、`LiquidPlaceBreakGameTests.java`、`SampleCarrierGameTests.java`、`FormMaterializationGameTests.java`、`BindingCompileGameTests.java`、`WaterloggedWettingGameTests.java`、`ContainerStateGameTests.java`、`EnclosureWallGameTests.java` |

---

## 八、已验证正确的部分（不要重做）

- `LiquidCell`/`LiquidField` 已改名为 `ContentCell`/`ContentField`，旧标识符已无。
- 分层是派生视图，不落存档；`LiquidLayers` 按密度分组、排序、体积/摩尔守恒。
- waterlogged 方块形状保留；mixin 抑制原版水；日志 `client waterlogged=true`、`layers=2 tints=[66b0af,9d5357]`。
- 截图 `run/screenshots/liquid_scene_a.png`、`b.png` 证明两层 tint 可见。
- binding 内无 `Random`，采样按上下文哈希；`nonSynthesis` 落盘；`FieldSpec` 拒绝具体元素 key；数提供器只剩 `constant/ref`。
- 液体热账：`ContentCell` 温度、`HeatLedger` 五项（cells/gas/reservoirs/latent/environment）闭合；未加载区块的 BE 液体热由 `LiquidCellArchive` 接管并有 `onLoad`/`reconcile` 对账。
- reservoir：`SectionUnionFind` 分区索引（无数量上限）、`Solubility`（Hildebrand δ 来自元素原语）、`ReservoirHeat` 组成/热/代表位置持久化。
- 构建/测试：以各条目最新记录为准；`gradlew build` 成功，jar 内含 mixin 配置与类。

---

## 九、建议优先级

1. **P0**：无。
2. **P1**：W29（WATERLOGGED 视图驱动原版水/岩浆反应）、W32（我们的液体与原版水/岩浆互不反应）。
3. **P2**：W27（桶取混合 cell 的组成/扣除不一致）。

> 2026-12-15 并行批次已修复：W30/W31/W33/W34/W35/W37/X24 与 V1/V3–V7（提交与测试见 `docs/work/*.md` 及各 merge commit）。`openliquidsreactaftermixing` 在合并后复现一次，重跑 144/144 通过（§七 已知共享 Store 时序问题）。

---

## 十、文档 × 代码逐份交叉核对（2026-12-14，只读核对，未运行测试）

> 核对范围：`docs/` 全部 Markdown（当前 32 份）逐份读过，与 `src/main/java` 比对。权威顺序按 `docs/README.md:9-10,14-23` 与 `REFERENCES.md:4`：`AGENTS.md > ANCHORS.md > DESIGN/BINDINGS/DATAPACK > BUGS.md`。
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
| X4 **[扩]**（**已修复 2026-12-15**） | 同一数值 Java 默认值与 datapack 双份。修复：新增 `substance/serialization/RuleDefaults`（从随包 `data/elesora/rules/*.json` 读取严格 codec 默认值 + 部分 JSON 深合并后解析），`GasRules`/`FluidRules`/`PorosityRules` 删除全部手写 `DEFAULT` 常量与 codec 字面默认值，改为 `RuleDefaults.load`/`withDefaults`，JSON 成为唯一 owner；`fluid.json` 补全 effect 字段（min/max_viscosity、min_light、tinted），`PorosityRules` 新增 `gas_conductivity=0.03` / `conductivity_exponent=1.5` 进 `porosity.json`，`InsulationModel` 改为读 `PorosityRules.Holder.get()`（不再写死）。同时暴露并修正旧测试与 JSON 的漂移（hot tint 13917202、lava effect min_light 12）。测试：单测 383/0、GameTest 104/104；新增 `InsulationModelTest.conductivityCoefficientsComeFromPorosityRules` | 修复前 `GasRules.java:11`、`FluidRules.java:14-37`、`PorosityRules.java:10-13`、`InsulationModel.java:4,12`；修复后 `RuleDefaults.java`、`rules/{gas,fluid,porosity}.json`、`InsulationModel.java`。残留（2026-12-15 复核）：`PropertyRules.java:8-10` 的三个字面默认 `1.2/1.5/2.0` 仍与 `rules/properties.json:2-4` 重复；全仓仍有 85 处 `optionalFieldOf(..., 字面量)` 需逐个判断是否有 datapack 对应 |
| X5 **[扩]**（**已修复 2026-12-15**） | 材质带当身份：`MaterialKey` 身份键由 view 特征拼成且 `Primitive`/`RecipeGraph` 用它决定 Kind。修复：新增 `MaterialIdentity.of(id)` 以组成（`CompositionStore` 规范排序计数，先查 canonical 变体基）优先、缺失时回落到变体组/图节点 id 作为分类身份；`Primitive.singleKindInput`、`RecipeGraph.computeMultiKind`/`witness`、`BindingAudit.multiKind`、`Conservation.kindOf` 全部改用 `MaterialIdentity`；`MaterialKey` 身份键删除食物营养/饱和度、耐久、tag 签名与 soundClass（只保留 tool/group/occlude/hardness 粗分类与 profile/phase 先验），`variantOf`/`identityHash` 改用物品注册 id 稳定哈希。新增单测 `MaterialIdentityTest`（同组成不同名同身份、不同组成不同身份、缺失回落 node）、GameTest `BindingCompileGameTests.materialKeyIgnoresViewFingerprints`（不同耐久/tag 剑同粗分类）；单测 395/0、GameTest 109/109 | 修复前 `MaterialKey.java:34-44,58-64,81-94`、`Primitive.java:64`、`RecipeGraph.java:129,179,195`、`BindingAudit.java:482`、`Conservation.java:1074`；修复后 `MaterialIdentity.java`、`MaterialKey.java`、上述调用点、新增测试 |
| X6 **[新]**（**已修复 2026-12-15**） | 已确认决定"删掉 `mass.json` 的 smelting 常数"，代码仍在用。修复：`rules/mass.json` 删除 `retention`/`fallback_retention`，仅保留 `alpha`/`kappa`；`MassRules` 删除 `retention` 字段与 `retentionOf`；`Elesora.buildRecipeFamilies` 的 `MassFactors.Edge` 不再按配方类型查常数，retention 恢复中性 1.0（矿石 `1−g` 由矿石 bundle 派生，不再走纯常数表）。新增 `MassRulesTest`（断言 mass.json 无 retention 键、vent/enthalpy 分摊正确）；单测 385/0、GameTest 104/104 | 修复前 `rules/mass.json:6`、`MassRules.java:21-22`、`Elesora.java:1096-1098`；修复后 `mass.json`、`MassRules`、`Elesora.buildRecipeFamilies`、`MassRulesTest` |
| X7 **[新]**（**已修复 2026-12-15**） | 水桶/空桶写死在 L4 适配器，而不是由 `use_remainder`/`potion_contents` 派生。修复：`ContainerViewSpec` 解析 `when.predicate.items` 并暴露 `items()`；`ContainerView` 新增 `hasReader`/`itemsForShell`；`LiquidBucketInteraction` 删除 `Items.WATER_BUCKET/BUCKET`、`WATER_ID`、`SoundEvents.BUCKET_*` 与"water"字面量：倒入由 `ContainerView.of(heldId)` + `hasReader("fluid")` + 自身 `CompositionStore` 组合作出，空壳由 `Content.shellId()` 解析，声音读 `FluidRules.sound("bucket_empty"/"bucket_fill")`；装满由 `itemsForShell(shellId,"fluid")` 候选桶按 `CompositionStore` 组成匹配（支持水/岩浆等任意 fluid 容器），reservoir 提取无匹配时回注避免泄漏。新增 GameTest `LiquidPlaceBreakGameTests.bucketInteractionHandlesAnyFluidContainer`（岩浆桶倒入/空桶装回岩浆桶）；单测 385/0、GameTest 105/105 | 修复前 `LiquidBucketInteraction.java:23-40,58,68`；修复后 `LiquidBucketInteraction.java`、`ContainerView.java`、`ContainerViewSpec.java`、新增 GameTest |

### 10.3 P1 数据驱动 / 谓词 / 分层

| # | 问题 | 证据 |
|---|---|---|
| X11 **[新]**（**已修复 2026-12-15**） | "一对象一文件"被破坏：5 个 JSON 是数组，loader 显式支持数组。修复：`binding/conversion/{copper_oxidation,copper_scrape,copper_wax}.json` 拆成 10 个单对象文件（`convert_copper_*`/`scrape_copper_*`/`wax_*`），`binding/reaction/{reaction-concrete_hydration,reaction-infested}.json` 拆成 23 个单对象文件（`hydrate_*_concrete`/`infest_*`）；`RulesReloadListener.decodeAll` 删除数组分支（`loadAll` 死代码一并删除）；全目录 307 个 binding JSON 均非数组（`count/`、`value/` 为标量 provider，其余为对象）、237 个对象 id 无重复；新增 `BindingDataShapeTest` 扫描断言无数组文件且 conversion/reaction 全为单对象；同步修正 `docs/bindings/08-block-conversion.md`、`docs/bindings/README.md`。单测 387/0、GameTest 105/105 | 修复前 `binding/conversion/copper_oxidation.json:1` 等 5 文件、`RulesReloadListener.java:115-120,143-169`；修复后拆分文件、`RulesReloadListener.decodeAll`、`BindingDataShapeTest` |
| X12 **[复核]** | `binding/query` 反向依赖 `materialize`（L3→L4）已消除（`Porosity` 改用 `CompositionStore`）；缓存 key 仍只有 Block | `Porosity.java:50-61` |
| X14 **[新]**（**已修复 2026-12-15**） | generated 数据无 `version` 字段与加载校验（MAPPING U3 要求）。修复：`GeneratedSpec` 增加 `version` 字段与 `VERSION = 1` 常量，decode 强制要求整数 `version`（缺失/非整数报错，经 `decodeAll` WARN）；新增 `mismatchWarning()`，`RulesReloadListener` 加载时对每个 spec 校验并对不匹配打 WARN；`binding/generated/*.json` 4 个文件全部补 `"version": 1`；`docs/bindings/README.md` 示例同步。新增 `GeneratedSpecTest`（缺 version/非整数拒绝、mismatch 警告含版本与期望、随包 4 文件均为当前版本）；单测 390/0、GameTest 105/105 | 修复前 `GeneratedSpec.java:7-18`、`binding/generated/*.json`、`RulesReloadListener.java:666`；修复后 `GeneratedSpec`、4 个 generated JSON、`RulesReloadListener`、`GeneratedSpecTest` |
| X36 **[新]**（P2，A08 复核 X14：修复仍成立、仅计数与行号漂移） | 2026-12-21 复验：7 个 `binding/generated/*.json` 全部 `version=1`（X14 记录时为 4 个，属数据增长）；`GeneratedSpec.java:9,10,17-26,30-35` 的 version 字段、`VERSION=1`、整数强制与 `mismatchWarning()` 仍在；警告调用点由 `RulesReloadListener.java:666` 漂移到 `:785-795`。窄单测 `GeneratedSpecTest` 3/3 通过。不改 X14 原行 | `docs/BUGS.md:152`；`binding/generated/*.json`（7 文件）；`binding/GeneratedSpec.java:9,10,17-26,30-35`；`rules/RulesReloadListener.java:785-795`；`docs/work/a08-x14-crosscheck.md` |
| X24 **[新]** | `preds/` 条件类型与 `AGENTS.md` §10 的扩展清单不一致：已注册 `item/tag/item_id/is_container/is_anchor/target_tag/lacks_tag/block_item`；允许的 `match_block` 未注册；`BindingPrimitives.CONSTRAINT_TYPES` 含 `has_tag` 但无对应 loot condition（anchor 用它会解析失败）；`item/tag/is_container/is_anchor` 在扩展清单之外 | `content/PredicateConditions.java:29-50`；`binding/BindingPrimitives.java:16-27`；`preds/water_not_flammable.json` |

### 10.4 P2 确定性

| # | 问题 | 证据 |
|---|---|---|
| X15 **[复核]**（**已修复 2026-12-15**） | 世界可变 RNG 进入 LootContext，解析失败也会缓存。修复：`Predicates.context` 使用按 target 确定性种子的独立 `RandomSource.create(seed)`，不读 `serverLevel.getRandom()`；`parse` 解析失败只打 WARN 不再写入 `cache`（`Optional.empty` 不再缓存，后续可重试）；新增 `cachedPredicates()`/`cachedParsed(JsonElement)` 包内查询供测试。新增 GameTest `PredicateGameTests.failedPredicateParseIsNotCached`（无效条件解析失败后对应 key 不在缓存、缺失 reference 不匹配）、`randomChanceUsesDeterministicContextRng`（`minecraft:random_chance` 多次测试结果恒定）；单测 392/0、GameTest 108/108 | 修复前 `Predicates.java:151-159`（失败缓存）；修复后 `Predicates.parse/context/cachedPredicates/cachedParsed`、`PredicateGameTests` |
| X16 **[复核]**（**已修复 2026-12-15**） | `Map.copyOf` 顺序未指定，下游按该顺序浮点累加/分配容量。修复：`CompositionData` 新增 `canonicalKey()`（formula + 元素/变体/计数）；`LiquidLayers.Layer` 构造器将 `amounts`/`species` 规范化为按 `canonicalKey` 排序的不可变 `LinkedHashMap`/List（不再 `Map.copyOf`）；`ReservoirHeat.State.species` 规范化排序并保持分数归一，`ReservoirHeat.snapshot` 改 `TreeMap` 不可变视图；复核 `ContentCell` 已用排序 `LinkedHashMap` 规范化、`ContentField.snapshot` 已用 `TreeMap`、`HeatCapacity`/`LiquidFieldTicker` 仅迭代有序 `cell.moles`。新增单测 `LiquidLayersTest.layerAmountsKeepCanonicalOrderIndependentOfInsertion`、`reservoirSpeciesKeepCanonicalOrderAndFractions`；单测 392/0、GameTest 106/106 | 修复前 `LiquidLayers.java:89`、`ReservoirHeat.java:46,58,311`；修复后 `LiquidLayers.Layer`、`ReservoirHeat.State/snapshot`、`CompositionData.canonicalKey`、新增单测 |
| X17 **[复核]**（**已修复 2026-12-15**） | 组成求解缓存 key 漏 axis/continuity/coefficients/providers。修复：`AxisMapHolder`/`ContinuityHolder`/`NumberProviders` 各自新增 `REVISION`（`AtomicLong`，每次 `set`/`clear` 递增并暴露 `revision()`）；`CompositionSolver.solve` 的缓存 key 追加 `:ax{revision}:co{revision}:np{revision}`（系数经 `NumberProviders` 同源覆盖）；新增单测 `CompositionCacheTest.axisContinuityAndProvidersPartitionTheSolveCache`（axis map/continuity/provider 变更各使缓存条目增加，未变更命中）；单测 393/0、GameTest 108/108 | 修复前 `CompositionSolver.java:58-69`；修复后 `CompositionSolver.solve`、`AxisMapHolder`、`ContinuityHolder`、`NumberProviders`、`CompositionCacheTest` |

### 10.5 P2 规范

| # | 问题 | 证据 |
|---|---|---|
| X19 **[复核]** | 非 java 类型全限定名 247 行：`Elesora.java` 120、`LiquidGameTests.java` 60、`BindingDump.java` 7、`ReservoirHeat.java` 6、`LiquidPlaceBreakGameTests.java` 5、`SubstanceLiquidBlock.java` 4、`BindingSanity.java` 4、`RulesReloadListener.java` 4 等；`java.*` 全限定名 3 行：`Elesora.java:1417`、`LiquidPlaceBreakGameTests.java:356,364` | 2026-12-15 重扫 `src/main/java`（排除 import/package 行） |
| X35 **[新]**（P2，A08 复核 X19：统计范围漂移；风格债务仍在） | X19 的绝对数字已不适用于 `src/main/java`：2026-12-21 按同一口径重扫，主源码 563 文件仅 13 行非 java 全限定名、`java.*` 为 0；原条目点名的 `LiquidGameTests.java` 等 GameTest 已迁至 `src/test/java`，测试侧现有 178 行非 java + 66 行 `java.*`（`LiquidGameTests.java` 单独 76 行）。主源码残留：`Elesora.java:198,203,236,239,247,298`（事件 lambda 参数类型）、`FieldState.java:429,437,477`。不改 X19 原行、不宣称已修复，因为测试侧债务仍在 | `docs/BUGS.md:167`；`docs/work/a08-x19-crosscheck.md`；扫描口径 `(net|com|org|javax?)\.[A-Za-z0-9_.]*\.[A-Z]\w*`，排除 import/package；`Elesora.java:198,203,236,239,247,298`；`container/FieldState.java:429,437,477` |
| X22 **[复核]**（**已修复 2026-12-15**） | `debugscene` 用具体方块覆盖区域（内容硬编码；已加 `confirm` 门禁）。修复：新增 `rules/debug_scene.json` + `DebugSceneRules`（floor/wall/air/container/waterlogged/interior_height/wall_height/containers 偏移），由 `RulesReloadListener` 经 `ViewSpecs` 加载并设 Holder；`Elesora.debugScene` 删除 `Blocks.STONE/AIR/OAK_STAIRS` 等具体方块硬编码，按规则解析 `BuiltInRegistries.BLOCK`，容器偏移也由数据给出；保留 preview/`confirm` 门禁。新增单测 `DebugSceneRulesTest`（默认值来自规则 JSON）；既有 GameTest `DebugSceneGateGameTests.previewDoesNotMutateAndConfirmDoes` 通过；单测 397/0、GameTest 109/109 | 修复前 `Elesora.java:1277-1330`；修复后 `DebugSceneRules.java`、`rules/debug_scene.json`、`RulesReloadListener`、`Elesora.debugScene`、`DebugSceneRulesTest` |
| X23 **[新]**（**已修复 2026-12-15**） | 液体面频闪/z-fighting：每个 quad 正反两次发射（共面重复几何），且顶面只抬高 `0.002`。修复：`LiquidFieldRenderer.quad` 只发射一次正向顶点（删除镜像反向 `emit`）；`box` 使用 `SURFACE_OFFSET = 0.006` 统一抬高顶面并将各侧面顶/底同步到同一偏移，避免远距离/掠射角与方块面同深度。新增源码约束单测 `LiquidFieldRendererSourceTest.quadsAreEmittedOnceWithOffsetSurface`（无 `-nx,-ny,-nz` 反向发射、单 emit 路径、存在 SURFACE_OFFSET 及顶面公式）。**客户端 auto-demo 证据（2026-12-15 13:19）**：`$env:ELESORA_LIQUID_SCENE='1'; $env:ELESORA_SCENE_EXIT='1'; $env:ELESORA_QUICKPLAY='新的世界'; gradlew runClient` BUILD SUCCESSFUL 37s；`run/logs/latest.log` 记录 `liquid scene: client cells=36`（13:19:45）→ `screenshot a/b/inside requested` → `after ledger break`/`after flow ticks` → `exit requested`；截图刷新 `run/screenshots/liquid_scene_a.png`(143514B,13:19:45)、`liquid_scene_b.png`(313351B,13:19:46)、`liquid_inside.png`(287498B,13:19:47)、`liquid_break.png`(298823B,13:19:48)、`liquid_natural_break.png`(281048B,13:19:50)，`liquid_scene_b.png` 目视水体 tint 正常、无共面重影；单测 397/0、GameTest 109/109 | 修复前 `LiquidFieldRenderer.java:51,92-139,263-294`；修复后 `LiquidFieldRenderer.quad/box`、新增 `LiquidFieldRendererSourceTest`、客户端 auto-demo 截图/日志 |

### 10.6 不列为违规（已按权威顺序裁决，勿据此改代码）

- `ItemFeatures.java:81-84` 把 nutrition/saturation 当 **profile 先验**：AGENTS §11.12 允许"数据给先验/分类"；只有 X5 的**身份键**部分违规，勿删 profile 先验。
- `DESIGN.md:2577,3042-3047` 要求 `MaterialKey` 加食物特征：与 `ANCHORS.md:368`、AGENTS §4/§11.12、`ONTOLOGY.md:59` 冲突，按权威顺序不采纳为修复依据。
- 文档旧路径/旧状态（`domains/`、`container/view/`、`variants/`、`substances.json`、`world/*.json`、`DATAPACK.md:363`）：属文档漂移，不是代码违规。
- 仅标注“未实现”的提案（发现系统、跨相萃取、结构态 `Da` 判定、activity/μ 模型、`Ponder` 更多场景）：按委托要求不在本轮统计。
- 已核对合规、勿重做：数值提供器只剩 `constant/ref`（`NumberProvider.java:43-48`）；reload listener 已注册（`Elesora.java:100`）；无 `getResourceAsStream`；`SolverStages` 驱动求解（`BindingSolver.java:61`）；催化剂是机理而非标记（`ReactionEngine.java:72-77`）；`jitter()` 已删；`SolventModel` 的 `valence==1/2` 已删（`SolventModel.java:29-41`）。

### 10.7 并行批次发现的新问题（2026-12-15，由整合者编号）

| # | 问题 | 证据 |
|---|---|---|
| W38 | **（已修复 2026-12-19，`b303075`）** `fillLiquidLayersAt`（`/elesora debugscene`、`/elesora liquidlayers`）挑样用纯单质；X1 改为极性判据后纯单质极性恒 0，命令总是输出 `no immiscible element pair`。修复：新增 `LiquidDemoSamples.immisciblePair`，用双元素组成枚举候选并按极性差 + 颜色距离选择；`Elesora` 命令改用该结果并删除 4 个死辅助方法。证据：`LiquidDemoSamplesTest`（3/3，含纯元素极性恒 0 的反例）与 `runGameTestServer` 326/326。 | `Elesora.java:1642`；`LiquidDemoSamples.java`；`docs/work/w38-status-check.md` |
| W39 | `mix` 与 W33 同型双记账：`addBatch` 已把拒绝量记入环境账，`mix` 又把同一部分退还给源 | `LiquidFieldManager.mix`；`docs/work/liquid-manager.md` |
| X25 | `water_not_flammable` 锚点匹配的 `#minecraft:water` 是流体 tag，不是物品 tag → 锚点永不命中；`match_block` 对无物品的方块不可达；`is_container`/`is_anchor` 需 §10 裁决；`ratio/range/phase_is` 仍是无注册的约束词汇 | `preds/water_not_flammable.json`；`docs/work/predicates.md` |

---

## 十一、流体 / 广义含水 / 浸润专项（2026-12-15，只读审查 `materialize/liquid` 全部 58 文件）

> 标记规则同 §十：**[新]** 本节新增；**[扩]** 已有条目证据扩展，**不重复计数**。
> 与 §十 重复的部分已合并到对应 X 条目，不另立 ID。

### 11.1 新增确认（[新]）

> 2026-12-15 复核：W27 仍成立（桶取液先选物种再 `remove(FULL)`）；W25/W26/W28/W36 已修复（见各条）。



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
| W25 **[新]**（**已修复 2026-12-15**：组内两两互溶的贪心地标分组；commit `30c5b58`） | **互溶分组用并查集传递闭包，把两两不互溶的物种并入同一层（P1，设计回归）**：`LiquidLayers.of` 对每对物种做 `miscible`（极性差 ≤ `polarity_gap`）后 `union`，再按 root 分组。但"互溶"是二元关系、不是等价关系；极性 `Solubility.polarityOf = tanh(polarity/polarityScale)` 落在 [0,1]（`polarityScale=1.0`），而 `polarity_gap=0.5`。构造极性 0 / 0.4 / 0.8 的三物种：A~B、B~C 为真，A~C（差 0.8）为假，却被 union 进同一层。`docs/systems/07-materialize.md:272` 原写明"对每组按密度跨度二次切分（避免传递闭包把跨度大的组分进一层）"，BUGS X1 移除 `splitByDensitySpread` 后未补任何替代，问题回归。现有 `LiquidLayersTest.miscibilityUsesThePolarityGap` 只测直接两两，未覆盖链式。修复方向：分组后按相邻极性差再切分，或改用"所有成员两两互溶"的地标分组 | `LiquidLayers.java:60-70`、`159-166`；`Solubility.java:48-51`；`ReservoirRules.java` `Solubility.DEFAULT polarityScale=1.0`；`rules/fluid.json` `polarity_gap=0.5`；`docs/systems/07-materialize.md:272` |
| W26 **[新]**（**已修复 2026-12-15**：反应后批量 sync；commit `9f44dc1`） | **反应改 cell 后未 sync，客户端分层/体积陈旧（P2）**：`LiquidFieldTicker.tick` 的反应段只 `field.put(entry.getKey(), reacted)`，不调 `LiquidFieldManager.sync`；对比 `add`/`spill`/`mix` 均 sync。waterlogged 部分方块不满足 `ContentCapacity.free`，`spread` 在 `!free` 处提前 return，同一 tick 内若只有反应发生，则无其它写入触发 sync → 客户端 `LiquidFieldPayload` 的层/体积仍是反应前的值，直到别的操作写入才刷新。证据：`LiquidFieldTicker.java:58-62` 与其 `spread` 的 `!ContentCapacity.free` 守卫；对照 `LiquidFieldManager.java:109,213,504` | `LiquidFieldTicker.java:58-62`；`LiquidFieldManager.java:109,213,504`；`ContentCapacity.java:48-50` |
| W27 **[新]** | **从混合 cell 用桶取液：给的物种与账本扣除不一致（P2）**：`fill` 遍历 `cell.moles()` 取第一个能匹配容器 id 的物种，却调用 `remove(LiquidVolume.FULL)` 按比例移除整个 cell 的**所有**物种，玩家拿到的只是该单一物种的一满桶。cell 体积 < 1.0 或含多物种时，桶内组成与从账本扣除的组成/数量不符（例如 0.1 体积匹配水桶 + 0.9 体积其它物种 → 得到满水桶、cell 被清空）。证据：`LiquidBucketInteraction.java:105-117`（`remove(FULL)` 在 112 行、与 106 行选中的 `entry` 无数量关联） | `LiquidBucketInteraction.java:105-117` |
| W28 **[新]**（**已修复 2026-12-15**：signature 含 `variantId`；commit `bd0be3c`） | **`ContentCell.canonical` 的 signature 漏掉 variantId（P2）**：`signature` 只用 `elementIndex:count`，不含 `variantId`；而 `CompositionData.canonicalKey()` 与 `LiquidLayers.Layer` 构造器都含 variantId。两个仅 variantId 不同的物种在 `TreeMap` 中 signature 相同，后者覆盖前者 → cell 静默丢物种（构造器入参 2 个物种、`moles().size()` 变 1）。触发条件：同一 cell 持有仅 variantId 不同的两物种（`ContentField.readCell` 会反序列化 variantId，故可达）。证据：`ContentCell.java:92-112` vs `CompositionData.canonicalKey()`、`LiquidLayers.java:20-27` | `ContentCell.java:92-112`；`CompositionData.java:31-38`；`LiquidLayers.java:19-27`；`ContentField.java:70-76` |
| W29 **[新]** | **WATERLOGGED 视图注入原版水流体状态，驱动水/岩浆反应（P1，设计违规）**：`LiquidFieldManager.add` 向有 `WATERLOGGED` 属性的方块加液后把该属性置 true（:143-148），使该格 `getFluidState()` 返回原版水 source（原版 waterlogged 语义，ANCHORS.md:113 确认）。原版 `LiquidBlock.neighborChanged`（1.21.1 mojmap 源码 :143-162，尤其 :150-161）检查相邻 FluidState 是否 `FluidTags.WATER`，据此把岩浆变黑曜石/圆石——与本格液体组成/温度无关。**后果**：同一份我们液体放在 waterlogged 台阶里会触发原版淬冷，放在空气 cell 里不会；视图（WATERLOGGED 标记）成了反应驱动，违反 ONTOLOGY §4/AGENTS §11.3"表现是计算下游"。 | `LiquidFieldManager.java:143-148`；MCP `get_minecraft_source LiquidBlock 1.21.1 :143-162`；`ANCHORS.md:113`；`docs/ONTOLOGY.md:56-71` |
| W30 **[新]** | **放置不完整方块到含水位置：两个 handler 重复处理，容器接不住液体（P2）**：`NeighborNotifyEvent` 分支在 `canHold` 为真时 `return`（让水logged 方块保留 cell），`canHold` 为假才 spill（:198-201）；但 `EntityPlaceEvent` 分支对"非 SubstanceLiquidBlock 且 cell 非空"**无条件** `spill`（:219-228）。净效果：向本模组液体放一个 waterloggable 不完整方块（楼梯/台阶）时，液体被溢走而非像原版那样水浸该方块；无论两事件先后，waterlogged 容器都留不住液体。 | `Elesora.java:169-202`（尤其 :198-201）、`:219-228` |
| W31 **[新]** | **含水方块破坏后的流出路径不转移摩尔/体积，而是按公式重建，破坏守恒（P1）**：破坏 waterlogged 方块时 `NeighborNotifyEvent` 把 cell 转成 `SubstanceLiquidBlock` 并 `setCell(cell)`（保留量，:179-196）。该块非源且 BE cell 非空时 `SubstanceFlowing.tick` 只调原版 `this.spread`（:29-36），而原版 `FlowingFluid.spreadTo` 用 `setBlock` 生成邻居（1.21.1 源码 :245）→ 触发 `SubstanceLiquidBlock.onPlace` → `holder.setContent(neighbour.composition(), …)`（:60-65）→ `setContent` 把 cell 重建为 `atoms(composition.counts())` 摩尔、`fluidAmount()/8` 体积（:114-116），**不是源 cell 的实际摩尔/体积**。两份相同组成、不同量的液体流出后变成相同 cell，R2/R3 失守；`LiquidCellIndex`/`ContentLedger.audit` 统计也随之失真。 | `Elesora.java:179-196`；`SubstanceFlowing.java:29-36`；MCP `get_minecraft_source FlowingFluid :245`；`SubstanceLiquidBlock.java:49-67`；`SubstanceLiquidBlockEntity.java:100-119` |
| W32 **[新]** | **我们的液体与原版水/岩浆彼此不反应（P1，"液体系统 vs 原版"缺口）**：`LiquidReaction` 要求锚点双方都在同一 `ContentCell`（`LiquidReaction.java:24-48` 的 `cell.moles().size()<2` 与 `reactPair`），而自然水/岩浆只作为 `Reservoir` 无限边界存在（`Reservoir.java:27-36` 在 cell 非空时直接返回 null），永不作为 cell 物种 → 锚点永不命中；同时 `SubstanceLiquidBlock` 用 `ModFluids.SUBSTANCE` 流体类型，原版 `LiquidBlock.neighborChanged` 的 `.is(FluidTags.WATER)`（1.21.1 :157）也不匹配。后果：把我们的水/热液体放在自然岩浆旁不会生成黑曜石/圆石，原版水旁也不会互动（除 W29 的 WATERLOGGED 假象与 `LiquidFieldTicker.conduct` 的体传导外无耦合）。 | `LiquidReaction.java:24-48`；`Reservoir.java:27-36`；`SubstanceLiquidBlock.java:17`；MCP `get_minecraft_source LiquidBlock :150-161` |
| W33 **[新]** | **`LiquidCarrier.pour` 把被拒液体双记账，可凭空增殖（P1）**：`LiquidCarrier.pour` 不看 `LiquidFieldManager.add` 的返回值，而是用「目标格体积增量」当已接收量：`accepted = cell(target).volume() - before`，`left = volume - accepted`，再把 `left` 写回 ItemStack（:64-86）。但 `LiquidFieldManager.add`/`addBatch` 已把拒绝量计入 `ContentLedger.addEnvironment`（`LiquidFieldManager.java:104-111`），且私有 `add` 对非 waterlogged 格会把拒绝量继续溢给邻居（:~130-168）——这些邻居接收量也不在 `accepted` 里。净效果：被拒的液体同时「进环境账/进邻居」又「留在样品瓶里」。反复向已满容器倒同一瓶即可凭空复制液体，R3 失守。现有 `SampleCarrierGameTests` 只往空气格（容量=1）倒、无拒绝，故未覆盖。 | `LiquidCarrier.java:64-86`；`LiquidFieldManager.java:104-111,130-168`；`SampleCarrierGameTests.java:56-80`（只测满容量目标） |
| W34 **[新]** | **海绵吸收/样品瓶倾倒仍用摩尔份额分配体积，W2 的"单一体积口径"未贯通（P2）**：`SpongeContent.absorb` 用 `share = species.getValue()/total`（摩尔份额）算 `taken.volume()*share`；`LiquidCarrier.pour` 用 `cell.volume()*entry.getValue()/total`（同样摩尔份额）。而 W2 已把 `spill`/`mix`/`spread` 统一到 `LiquidLayers.volumeShare`（**质量份额**）。同一份多物种 cell，走海绵/样品瓶路径与走溢出/混合/流动路径会得到不同的逐物种体积 → 层体积/密度/浓度随操作路径漂移，违反 W2 的单一真相意图。 | `SpongeContent.java`（`share` 与 `taken.volume()*share` 段）；`LiquidCarrier.java:69`；`LiquidLayers.java:157-158`（`volumeShare` 质量份额）；`docs/BUGS.md` W2 |
| W35 **[新]** | **含水方块破坏→流体方块转换路径未 sync，客户端账本 cell 陈旧（P2）**：`NeighborNotifyEvent` 转换分支（Elesora.java:179-196）执行 `ContentField.put(EMPTY)` + `setBlock(SubstanceLiquidBlock)` + `holder.setCell(cell)`，但**没有** `LiquidFieldManager.sync`（对比 `add`/`spill`/`takeLayer`/`remove`/`restore`/`mix` 全部 sync）。`holder.setCell` 只发 BE 数据更新，客户端 `LiquidFieldState.positions` 仍保留该格的旧 cell；`LiquidBlockRendererMixin.skipVanillaWater` 因 `LiquidFieldState.has(pos)` 为真而跳过/保留旧表现，`LiquidFieldRenderer` 仍按陈旧 payload 画层。后果：破坏含水方块后客户端状态与服务端不一致，直到别的操作触发 sync。 | `Elesora.java:179-196`（无 sync 调用）；`SubstanceLiquidBlockEntity.java:66-80`（`setCell`→`sync()` 仅 BE 包）；`LiquidFieldManager.java:109,213,259,304,342,504`（其它路径均 sync）；`LiquidBlockRendererMixin.java:18-25` |
| W36 **[新]**（**已修复 2026-12-15**：conduct/relax/evaporate 批量 sync，`relax` 仅同步实际变更格；commit `37d561e`） | **ticker 的 conduct/relax/evaporate 改 cell 后均不 sync（P2）**：`LiquidFieldTicker` 的 `evaporate`（:121 `field.put(pos, remaining.withTemperature(...))`）、`relax`（:161）、`conduct`（:225 `field.putAll(current)`）都改变了 cell 的温度乃至组成/体积，但全仓 `LiquidFieldManager.sync` 仅 6 处（`add/spill/takeLayer/remove/restore/mix`）+ `SpongeContent` 2 处，**ticker 内 0 处**。而 `sync` 是客户端 tint/层 payload 的唯一生成点（`LiquidFieldManager.java:454-468` 按 `cell.temperature()` 算 tint）。后果：热传导/环境松弛/蒸发造成的 tint 变化要等到别的操作写 sync 才生效，温度相关表现在无限期陈旧（与 W26 反应、W35 破坏同根：改状态不广播）。 | `LiquidFieldTicker.java:61,121,161,225`；`LiquidFieldManager.java:454-468`；全仓 `sync` 调用点检索（6+2，ticker 0） |
| W37 **[新]** | **私有 `add` 在"上方为空气"时返回 0，静默丢弃残余液体（P1，守恒）**：私有 `add` 遍历 6 个方向溢出后，若 `level.getBlockState(pos.above()).isAir()` 就 `return 0.0`（:167-169），而不是返回 `remaining`。上层 `addBatch` 只在返回值 >0 时才把拒绝量记入 `ContentLedger`（:117-120），因此这条路径丢失的液体**既不进环境账、也不产生气体**，凭空消失。注意 `SPILL_ORDER` 已含 UP，若上方空气格已被填满、其余邻居都不可容纳，则 `remaining>0` 且 `above.isAir()` 成立 → 触发。对照 `spill` 对同类损失明确 `addEnvironment`。现有 `LiquidGameTests.ledgerLiquidDrainsAir` 实为测浸没掉氧，未覆盖此路径。 | `LiquidFieldManager.java:123-171`（尤其 :167-169）与 `:104-121`、`SPILL_ORDER` 定义；对照 `:173-214`（`spill` 的 `addEnvironment`）；`LiquidGameTests.java:480-511` |

| W40 **[新]**（**已修复 2026-12-15**：`mixture()` 每个非零元素至少保留 1 原子、删除空物种，`LiquidLayerTooltip` 复用同一实现；commit `1d0c285`，`test` 486/0、GameTest 147/147） | **微小/空物种 cell 产生"空化学式 + 中性蓝"伪影**：`ContentCell.mixture()` 把元素总量四舍五入为整数并丢弃 <0.5 的项，0.001 摩尔的 cell 得到空 mixture，`LiquidFieldManager.sync` 据此算 tint → 回退中性蓝而化学式为空（即此前报告的"液体莫名出现蓝色部分且化学式为空"）；`ContentCell.canonical()` 还会保留 `CompositionData.EMPTY`（式 `""`、无计数），`LiquidLayers.of` 因而可产出一个只有空式物种、中性蓝色的层，经 codec/`ContentField.readCell` 可达。`LiquidLayerTooltip.mixture` 同样按整数四舍五入。 | `LiquidArtifactGuardTest.smallMoleCellKeepsItsFormula`（:104 失败）、`cellHoldingAnEmptySpeciesNeverLayersIntoAnEmptyFormula`（:111 失败）；`ContentCell.mixture/canonical`；`LiquidFieldManager.sync`；`LiquidLayerTooltip.mixture` |

| W41 **[新]** | `ReservoirHeat.State.composition()` 与 W40 同型的绝对四舍五入：trace-only reservoir 可投影出 `CompositionData.EMPTY`（空式）。由 `cell-mixture-fix` 复核发现，属独立机制，尚未修。 | `ReservoirHeat.State.composition()`；`docs/work/cell-mixture-fix.md` |

| W42 **[新]**（**已修复 2026-12-16**：根因是破坏后原版水 source 仍在、`canHold()` 对水为真而提前返回，cell 滞留并被 `spread` 每方向只搬 40%，剩 `0.009331` 残片。修复：`Elesora` 破坏处理器识别 `plainFluid` 时先清焦点 cell、移除原版流体，把**整份** cell 转成 `SubstanceLiquidBlock` 并由 BE 接收真实 cell，最后 sync 一次；不可替换时改为 spill。水对照矩阵已加：每个序列同时跑 `elesora` 与 `water` 两遍。commit `931f09f`/`61956ae`；单测 487/0、GameTest 148/148） | **破坏不完整含水方块后液体不流出、只留残片，且原版水仍在渲染**：矩阵 `stairs/break` 序列 t0 cell `Ho2Sh2:v0.2`（content_field），t1 起 after 恒为 `v0.009331` 的残片，t5 又出现 `dV=-0.08` 的突降；画面上是几片绿色薄片 + 下方原版水。预期：破坏 waterlogged 方块时整份 cell 一次性流出（或转成流动相），焦点格清零，原版水视图同步清除。`blockBefore` 每 tick 相同是设计（沿用 t0 值），探针并不重新 setup；`blockAfter` 已改为实时状态。验收：与纯水（原版 waterlogged）破坏对照，流动量与消失时序应一致。 | `run/elesora/visual-matrix/manifest.json`（stairs/break t0–t6）；`Elesora.java:166-232`（NeighborNotify / canHold / spill / setCell / sync）；`docs/work/visual-matrix.md` |
| W43 **[新]**（**已修复 2026-12-16**：pour 与 mix 统一走不记账的 `insert` 转移路径，被拒量由调用方只接手一次，不再同时进环境账与源/瓶；红检恢复旧 `addBatch` 路径后 `mixintofulltargetrefundsoncewithoutbookingenvironment failed ... before environmentMoles=78.0 after=80.0`，修复后 652 单测 / 164 GameTest 全过） | 旧 W33 + W39 同型**双记账，可凭空增殖（P1，R3）**：旧 `LiquidCarrier.pour` 用「目标格体积增量」当已接收量，被拒量已由 `LiquidFieldManager.addBatch` 记入 `ContentLedger.addEnvironment` 又留在样品瓶；旧 `LiquidFieldManager.mix` 同样把被拒体积记入环境后又按 `movedVolume - accepted` 退还源格。反复向满容器倾倒/混合即复制液体。修复：`pour` 与 `mix` 均改用 `LiquidFieldManager.insert`（私有 `add`，不写环境账）的返回值决定余量；`mix` 为 `remove → insert → restore(left)`，被拒量只在源格出现一次，并由 `ContentLedger.audit` 闭合核对。 | `LiquidFieldManager.java` 的 `insert`/`mix`；`LiquidCarrier.java:pour`；`LiquidConservationFixGameTests.repeatedPourIntoFullContainerKeepsOneRemainder`（连续 3 次倾倒，瓶内恒 0.5 体积/2.0 摩尔、审计闭合、环境账不变）、`mixIntoFullTargetRefundsOnceWithoutBookingEnvironment`（满目标不变、源格退回全部、审计闭合） |
| W44 **[新]**（**已修复 2026-12-16**：私有 `add` 遍历 6 向溢出后始终返回真实 `remaining`（`96484d7` 已删 `above.isAir() → return 0.0` 分支），余量由调用方接手并在审计中可见；GameTest 164/164） | 旧 W37：**私有 `add` 在「上方为空气」时返回 0，静默丢弃残余液体（P1，守恒）**。上方空气格 cell 已满、其余邻居都不可容纳时 `remaining>0` 且 `above.isAir()` 成立，残余既不进环境账也不产生气体，凭空消失。修复后倾倒路径的残余随 `insert` 余量返回样品瓶，不静默丢液。 | `LiquidFieldManager.java` 私有 `add` / `insert`；`LiquidConservationFixGameTests.pourResidualAboveAirReturnsToBottle`（上方空气 blockstate + 满 cell、五向屏障 → 瓶内保留 0.5/2.0、审计闭合）；既有 `LiquidGameTests.addAboveAirBooksTheRemainder` |
| W45 **[新]**（**已修复 2026-12-16**：`insert` 与 `SpongeContent.absorb` 统一用 `LiquidLayers.volumeShares`（质量份额），`volumeShare` 为唯一 owner；单测 652/0、GameTest 164/164） | 旧 W34：**海绵吸收/样品瓶倾倒按摩尔份额分体积，而 `spill`/`mix`/`spread` 用 `LiquidLayers.volumeShare`（质量份额）**，同一 cell 走不同路径得到不同逐物种体积，浓度/层体积随操作路径漂移。修复：两条路径均改走质量份额 owner，不再写死 `entry.getValue()/total`。 | `SpongeContent.java:absorb`；`LiquidFieldManager.java:insert`；`LiquidLayers.java:volumeShare/volumeShares`；`LiquidConservationTest.massShareSplitConservesVolumeAndMoles`（份额守恒且质量份额≠摩尔份额）、`LiquidConservationFixGameTests.spongeAbsorptionFollowsTheMassShareOwner`（双密度物种吸收后逐物种质量份额与源一致、审计闭合）；既有 `LiquidLayersTest.transferVolumesFollowTheSameMassSharesAsLayers` |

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

### 11.4 液体 × 原版互操作 / 桶取液：本 worktree 保留块 W46–W49（仅追加，不改动既有行）

| # | 问题 | 证据 |
|---|---|---|
| W46 **[新]**（**已修复 2026-12-16**：`LiquidFieldManager.add` 不再把 `WATERLOGGED` 置 true，改为在 cell 进入空腔时清掉原版水视图（`clearWaterlogged`），cell 成为该格唯一 owner；视图不再是反应驱动，与 `10-vanilla-integration.md` VI22/Q13 一致） | **W29**：`add` 曾向 waterloggable 方块加液后写 `WATERLOGGED=true`，使 `getFluidState()` 返回原版水 source；原版 `LiquidBlock.neighborChanged → shouldSpreadLiquid` 在相邻 `FluidState.is(FluidTags.WATER)` 时把岩浆变黑曜石/圆石（1.21.1 mojmap 源码 :143-173，尤其 :157-159），与本格液体的组成/温度无关——表现成了第二真相 | MCP `get_minecraft_source LiquidBlock 1.21.1 mojmap :143-173`；修复前 `LiquidFieldManager.java:168-174`，修复后同段只清理视图；GameTest `VanillaInteropGameTests.waterloggedViewNeverQuenchesNeighbouringLava`（日志 `waterlogged view stayed false, lava Block{minecraft:lava}[level=0]`）；单测 `VanillaInteropSourceTest.ourLiquidNeverInjectsTheVanillaWaterView`；单测 653/0、GameTest 163/163 |
| W47 **[新]**（**已修复 2026-12-16**：新增 `LiquidReaction.reactWithReservoir`，由 `LiquidFieldTicker.tick` 每 tick 驱动；自然流体边界经 `Reservoir.entryAt` + `ReservoirRules.Entry.composition()` 解析为与 cell 物种同构的锚点组成，复用既有 `ReactionAnchor` 的 a/b/ea/rate_scale/max_fraction/vapor 与 `inject`/`cell.remove`；无限侧不消耗，有限侧减少的摩尔=注入气体摩尔；`rules/fluid.json` 追加 `vapor="b"` 锚点覆盖"我们的热液体遇自然水"方向，代码无具体方块/流体/物品名） | **W32**：自然水/岩浆只作为 `Reservoir` 无限边界，永不进入 `ContentCell`；`SubstanceLiquidBlock` 用自有流体类型，原版 tag 不匹配，故两侧互不反应。修复后同一套锚点机制贯穿 cell–cell 与 cell–边界；淬冷由我们自己的 Arrhenius 速率与账本守恒决定，不由 WATERLOGGED 视图决定 | `LiquidReaction.java:67-124,178-186`；`LiquidFieldTicker.java:52-72`；`rules/fluid.json:89-109`；`rules/reservoir.json`；GameTest `VanillaInteropGameTests.naturalLavaReactsThroughTheDataDrivenAnchor`（日志 `consumed 2.0 moles, injected 2.0 gas`）、`naturalWaterReactsThroughTheHotAnchor`（日志 `consumed 0.290092807… moles, injected 0.290092807… gas`）；单测 `VanillaInteropSourceTest.reservoirCouplingHasNoConcreteVanillaNames`/`reactionAnchorsCoverBothVapourDirections`；单测 653/0、GameTest 163/163 |
| W48 **[新]**（**已修复 2026-12-16**：`LiquidFieldManager.takeSpecies` 按质量体积份额只扣除匹配物种（上限 1 桶，volume<1 记部分量），桶用 `ElesoraComponents.CONTENT_CELL` 记录被扣内容，`pour` 优先按记录回注；单测 652/0、GameTest 162/162） | W27：从混合 cell 用桶取液时给的物种与账本扣除不一致（P2）。修复前 `fill` 选第一个匹配容器 id 的物种却 `remove(FULL)` 按比例扣掉**所有**物种，玩家拿单物种满桶、账本全量扣；cell 体积 <1 或含多物种时组成/数量不符 | `LiquidBucketInteraction.fill/pour/record/reservoirSample`；`LiquidFieldManager.takeSpecies`；GameTest `LiquidGameTests.bucketFillDebitsOnlyTheMatchingSpecies`、`bucketFillFromPartialCellRecordsPartialVolume` |
| W49 **[新]**（**已修复 2026-12-16**：`ReservoirHeat.State.composition()` 复用 `ContentCell.mixture` 单一实现（每个非零元素至少 1 原子、丢弃空物种），不再独立绝对四舍五入；单测 652/0、GameTest 162/162） | W41：`ReservoirHeat.State.composition()` 与 W40 同型的绝对四舍五入，trace-only reservoir 可投影出 `CompositionData.EMPTY`（空式），派生视图成为伪身份 | `ReservoirHeat.State.composition()`；`ContentCell.mixture(Map)`（W40 单一 owner）；单测 `ReservoirHeatTest.traceOnlyReservoirKeepsItsFormulaAndAtoms`、`compositionKeepsEveryNonZeroElement` |

---

## 十二、视觉缺陷修复登记（V8–V11，2026-12-16，仅追加）

> 对应 §六 的 V1/V3/V4/V5：占号见文件头预留说明；本节只追加修复记录，不改动原条目。

| # | 问题与修复 | 证据 |
|---|---|---|
| V8 | **（原 V1）俯视只见灰色载体面与一圈彩色边框，分层色不可辨**：`LiquidFieldRenderer.box()` 把顶面钳在 `ceiling - 1e-4`，低于载体面，`ring()` 只抬高 0.0005。修复：顶面改为 `Math.min(ceiling + FILM, bottom + height + offset)`，顶面绘制在载体面之上；层间环由 `LiquidSurfaceColors` 从层 tint 派生并画在该顶面上，俯视即可区分层次；几何只抬面，不写回账本（R6） | `LiquidFieldRendererSourceTest.quadsAreEmittedOnceWithOffsetSurface`（断言新顶面公式）；`gradlew test` 654/0 |
| V9 | **（原 V3）低液量自由 cell 被画成满高方盒**：非 contained 分支用 `consumed / cellVolume` 归一层高，忽略 `cell.volume()/capacity`。修复：在 `onRender` 统一计算 `fill = clamp(cell.volume()/capacity)`，contained 与自由分支共用；自由层 `from/to` 乘 `fill`，0.25 m³ 空气 cell 只画 0.25 高度。容量仍来自 `ContentCapacity`，无写回 | `LiquidFieldRendererSourceTest.quadsAreEmittedOnceWithOffsetSurface`（断言 `from/to` 乘 `fill` 且旧归一式不存在）；`gradlew test` 654/0 |
| V10 | **（原 V4）组成条只有彩色药丸+符号/计数，看不出原子分数、对比弱**：`ClientSegmentBar` BAR 由 8 加到 11，条内显示百分比，窄段与长标签增加图例行（`SegmentLabels.needsLegend/legend` 总是带 `symbol percent%`），文字对比改为 `SegmentLabels.contrastText` 按亮度选深色/白色，段间分隔与顶缘暗线增强边界。颜色仍取 segment tint，无具体元素名 | `SegmentLabelsTest.legendAlwaysShowsTheAtomicFraction/narrowKnownSegmentsRequestALegend/legendTextKeepsContrastOnLightAndDarkSegments`；`gradlew test` 654/0 |
| V11 | **（原 V5）未知元素与已知元素并排显示成 `I?2`（问号内嵌计数）**：`ElementShare.display()` 对未知份额只返回 `?`，`CompositionBar.segments()` 用它作段标签；`SubstanceText.plain()` 对未知份额不再追加 count（剪贴板不再出现 `?2`）；未知段保持灰色整段 + `?`，条内不再附加百分比。修复不依赖具体元素名 | `CompositionBarTest.unknownSegmentIsOnlyAQuestionMark`、`SubstanceTextTest.unknownSharesNeverEmbedTheirCountInTheSymbol`（既有 GameTest `TextComponentGameTests.partiallyKnownCompositionShowsUnknownAsOneGreyQuestionMark` 仍覆盖整条渲染路径）；`gradlew test` 654/0 |

---

## 十三、绑定缺陷 worktree 修复登记（X26–X27）

| # | 问题 | 证据 |
|---|---|---|
| X26 **[已修复 2026-12-16]**（X24） | `preds/` 条件词汇与 `AGENTS.md` §10 不一致。MCP 核对 1.21.1（`LootItemConditionType(MapCodec)`、`RegistryCodecs.homogeneousList`、`LootItemCondition.DIRECT_CODEC`）后收敛为「原版语义 + 5 个已注册扩展叶子」：`BindingPrimitives.PREDICATE_EXTENSIONS` 为唯一扩展清单（item_id/target_tag/lacks_tag/block_item/match_block），`CONSTRAINT_TYPES` 删除无 loot condition 的 `has_tag/ratio/range/phase_is`、补 `block_item`；`Predicates.flatten` 对清单外 `elesora:` 词汇打 WARN 并拒绝（不再静默解析失败）。删除越界的 `is_container`/`is_anchor` loot condition，`binding/exception/{anchor,container_view}.json` 改用 `minecraft:any_of` + `elesora:item_id` 枚举同一物品集（数据驱动，无新选择器语言）。`preds/water_not_flammable.json` 把流体 tag `#minecraft:water` 改为 `elesora:item_id minecraft:water_bucket`，锚点首次真实命中。测试：`PredicateVocabularyTest`、`PredicateDataShapeTest`、`PredicateGameTests.documentedConditionTypesAreRegistered/unsupportedConditionVocabularyIsRejected/waterNotFlammableAnchorHitsItsItem`；单测 653/0、GameTest 164/164 | `BindingPrimitives.java`；`PredicateConditions.java`；`Predicates.flatten`；`preds/water_not_flammable.json`；`binding/exception/{anchor,container_view}.json` |
| X27 **[已修复 2026-12-16]**（X12） | `Porosity` 缓存 key 只有 `Block`，但结果依赖可变的组合/元素表/结构规则/孔隙规则。为 `CompositionStore`、`ElementTableHolder`、`StructureSpec.Holder`、`PorosityRules.Holder` 各加单调 `REVISION`（在 `put`/`clear`/`set` 递增），key 改为 `block + 四个 revision`；仍是 L3 内部查询（`CompositionStore` 未换成 materialize 依赖），无 L3→L4 反向依赖。测试：`PorosityCacheGameTests.porosityCachePartitionsByInputRevisions`（命中/分区/清空）、`CompositionStoreRevisionTest`（组合变更推进 revision）；单测 653/0、GameTest 164/164 | `binding/query/Porosity.java`；`binding/query/CompositionStore.java`；`substance/element/ElementTableHolder.java`；`binding/StructureSpec.java`；`binding/PorosityRules.java` |

> 遗留设计决策：exception 的容器/锚点集合改为物品 id 枚举（快照），新增 `binding/container_view` 或 `binding/anchor` 条目时需同步这两个 exception 文件；或日后由 §10 裁决引入「binding 事实叶子」以消除该快照。

## 十四、有限液体修复与验证（2026-12-16）

| 编号 | 确认的问题与处理 | 复核入口 |
|---|---|---|
| W51 | 支撑消失后先向周围分散，空中留下薄片。现在先向下转交，水平分流受源格库存限制。 | `LiquidFieldTicker.java:259`，`fallingCellMovesDownWithoutFloatingNeighbours`。客户端 `vis_air_break_oblique_t6.png` 从 7 格降至 1 格，原位置剩余体积从 0.023328 变为 0。 |
| W52 | 放置探针只切客户端手持物，楼梯场景服务端仍是空气。改用服务端玩家放置，替换有限液体时按空隙保留并溢流。 | `LiquidVisualMatrixProbe.java:689`，`SubstanceLiquidBlock.java:50`。新版 `vis_stairs_place_oblique_t6.png` 记录楼梯内 0.25 格。六组放置场景的最大体积与 mol 偏差从 0.20 降到 0。 |
| W53 | 分层与分液对介质和溶质的归属不同，整瓶抽取跨层。共用相分配和组分体积估算，抽取以选中相为限。 | `PhaseDistribution.java:70`，`LiquidFieldManager.java:270`，`PhaseDistributionTest`。 |
| W54 | 向部分容量方块倾倒会遗失余液，混温计入被拒部分，扩散错扣其他组分。现在保存桶中余量，按接收量计算热容，逐物种扣减。 | `LiquidBucketInteraction.java:99`，`ContentCell.java:172`，`SubstanceLiquidBlockEntity.java:184`，`diffusionConservesEachSpecies`，`bucketInteractionHandlesAnyFluidContainer`。 |
| W17 补充 | 海绵现可吸取液体方块库存和热量。耕地按介质比例、温度和距离取得临时水源，撤源后取消。尚未实现植物耗水。 | `SpongeContent.java:24`，`ContentField.java:36`，`spongeDrainsFiniteBlockWithHeat`，`irrigationFollowsTheMediumAndEndsWhenRemoved`。 |
| W55 | 天然储层补给同比缩放所有组分，投料随补给增减。现在仅交换绑定介质，天然熔液按逐组分体积接收投料。 | `ReservoirHeat.java:196`，`Reservoir.java:99`，`rechargeExchangesOnlyBoundMediumEvenWhenItIsNotDominant`，`meltRetainsAddedSpeciesAtReservoirTemperature`。 |
| W56 | 液相合成耗尽限制反应物时跳过反应，同种反应物可能只扣一份，按式子回读气体会丢变体。现在按带符号系数求进度并核对元素与变体，汽化直接传组成。 | `LiquidReaction.java:167`，`GasSubstance.canonical`，`ContentCellTest`。本次只接入液相保留产物通道，跨系统通量审计仍需另行核对。 |
| W57 | 2026-12-17 修复。封闭槽中上层 0.5 格热液下落时，下层仍为 0.25 格、300 K。已有液体方块现在先按剩余容量接收，水平相邻液格按实际体积找平，按热容混温。场向液体方块转移时保留超量部分。 | `SubstanceFlowing.java:60`、`LiquidFieldTicker.java:249`、`SubstanceLiquidBlockEntity.java:103`。修复前 `build/merge-red.log` 记录下落失败。修复后 `finiteCellsJoinAndDrain` 验证汇合、找平、打开出口再下落和逐物种计量，`fallingFieldRetainsExcessAboveFullLiquid` 验证余量与温度。见 `build/merge-verified.log`，185 个必过 GameTest 通过。测试直接执行流体更新，未验证客户端连续画面。 |

本轮 `build runGameTestServer` 通过，单测 684 个，必过 GameTest 183 个。客户端使用隔离存档，`build/liquid-reviewed/elesora/visual-matrix/manifest.json` 含 58 组、377 张截图，831 项通过、744 项跳过、0 项失败。偏差指探针采样区内报告值，不证明任意世界或任意反应都守恒。

## 绑定与物化复验（2026-12-17）

| 编号 | 复现与处理 | 证据 |
| --- | --- | --- |
| X31 | 种子 0 的铁、金、下界合金锭原先同为 `LO`。粗金属投影指向空标签，矿石以材料分类代替具体矿物，合金求解未采用组分计数。现按物理族统一粗金属和锭，保留脉石及矿物元素，并按合金输入求和约分。绑定快照版本升至 30。 | `Elesora.java:1915`、`Primitive.java:124`、`BindingSolver.java:538`、`Conservation.java:592`、`MassLedger.java:135`，用 `metalsKeepTheirIdentityAcrossForms` 验证。 |
| X32 | 骨粉、干海带及黏液球压缩前后可能丢失元素。现检查正反配方是否精确互逆，排除多候选槽和歧义来源，刷新配方时清除旧分类。锻造模板不计入装备材料。 | `RecipeGraph.java:41,110`、`SubstanceGroups.java:54`、`Conservation.java:281`，用 `reversiblePackingPreservesComposition` 遍历当前配方。 |
| X33 **[新]**（P2，A08 复核：证据锚点漂移；结论仍成立） | X31/X32 的修复结论仍由测试支撑，但原 `file:line` 已不再逐行对应：`Elesora.java:1915` 现为 `if (player == null)`，`MassLedger.java:135` 为 `}`，`SubstanceGroups.java:54` 为 `}`，`Conservation.java:281` 为 `int adjusted;`。当前可用锚点：快照版本在 `binding/query/BindingSavedData.java:36`（`SCHEMA = 30`），可逆压缩入口在 `binding/RecipeGraph.java:110`，矿源入口在 `binding/Primitive.java:124`。窄单测 `H1WbMaterialIdentityTest` 4/4 通过；两个 GameTest 验证点 `FormBindingGameTests.java:52,70` 包含在 329/329 全过基线内。不改动 X31/X32 原行、不重编号 | `docs/BUGS.md:307-309`；`src/test/java/com/agsl/elesora/binding/compile/H1WbMaterialIdentityTest.java:64`；`src/test/java/com/agsl/elesora/binding/FormBindingGameTests.java:52,70`；`binding/query/BindingSavedData.java:36`；`binding/RecipeGraph.java:110`；`docs/work/a08-x31x32-crosscheck.md` |
| W58 | 微量凝华和整格凝固可凭空增减物质。现在库存不足、混合物或非整单位液体暂不生成整块。正向反应按伙伴计量系数扣除，逆向释放失败不替换主体。 | `FormThermal.java:267,337`、`FormReaction.java:221,442,562,624`，用 `liquidSolidifiesIntoFormAndConservesLedger`、`gasDepositsIntoFormAndConservesLedger`、`reversePartnerReleaseConservesMassHeatAndBudget` 验证。 |

2026-12-17 复验使用 `build/merge-support.log` 和 `build/support-smoke/run/logs/latest.log`。单测 709 个，必过 GameTest 187 个。种子 0 检查 1245 条组成，种子 3854815890466530797 检查 1244 条，两次均为 `partViolations=0`、`elementViolations=0`、`ledgerError=0`、`mismatch=0`。独立的逐配方质量分类仍各有 2 条增重，两次均有 14 个来源未解析，不能据此认定全配方守恒。保留矿物和脉石元素后，两个种子分别有 20 和 19 个长式提示。
