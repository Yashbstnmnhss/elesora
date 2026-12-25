# docs/work 索引

> 本目录是审计、设计分析与实施记录，不是代码权威。执行前以 `AGENTS.md`、当前代码与最新计划为准；文档中的历史进度可能被并行改动覆盖。
> 新增记录按主题放入下表对应分组；新计划应在标题下写明状态、基线与前置分析。

## 当前有效计划与数据（先看）

- [fluid-system-v1-plan.md](fluid-system-v1-plan.md) — 流体系统 v1 实施计划（S0–S5）；当前流体/液体主线。
- [fluid-system-rethink.md](fluid-system-rethink.md) — 流体系统重构前置分析与架构提案；实施以 v1 计划为准。
- [binding-remediation-plan-2026-12-22.md](binding-remediation-plan-2026-12-22.md) — Binding 系统修复计划（阶段 0–4）；当前绑定/审计主线。
- [bindings-world-audit-2026-12-22.md](bindings-world-audit-2026-12-22.md) — Binding 世界审计记录与待核对项。
- [binding-item-review-2026-12-22.tsv](binding-item-review-2026-12-22.tsv) — 旧世界逐物品工作清单（1333 项）。
- [binding-item-review-seed-418292.tsv](binding-item-review-seed-418292.tsv) — 新世界种子 418292 逐物品工作清单（1333 项）。
- [binding-item-review.py](binding-item-review.py) — 由 dump/review 生成逐物品清单的脚本。

## Binding / 领域审计

- [binding-drops.md](binding-drops.md) — binding drops（biology 来源链）工作报告
- [biology-domain-audit.md](biology-domain-audit.md) — G11 审计：生物 domain 资源、运行期消费者与测试
- [bone-meal-compost-audit.md](bone-meal-compost-audit.md) — G29 审计：骨粉的原版消耗与未建模去向
- [crop-vanilla-behavior.md](crop-vanilla-behavior.md) — G20 证据：作物与耕地的 1.21.1 原版行为
- [elebook-status-audit.md](elebook-status-audit.md) — G19 审计：elebook 现状（已实现 vs 提案）
- [food-matrix-audit.md](food-matrix-audit.md) — G01 审计：食物系统功能矩阵
- [form-resource-reference-audit.md](form-resource-reference-audit.md) — H09 审计：Form 资源族的完整引用图
- [identity-variant-fixture-triage.md](identity-variant-fixture-triage.md) — 身份/单位失败定位：世界质量快照变体越界（2026-12-21）
- [n04-biology-drop-bindings-audit.md](n04-biology-drop-bindings-audit.md) — 普通模型静态审计：NEXT/N04 生物掉落 bindings —— 烈焰棒与旋风棒的 predicate、domain、约束、编译与快照链（2026-12-22）
- [n05-ore-raw-ingot-constraints-audit.md](n05-ore-raw-ingot-constraints-audit.md) — 普通模型静态审计：NEXT/N05 铜、铁、金矿石 / 深板岩矿石 / 粗矿 / 锭约束核对（2026-12-22）
- [n06-dye-recipe-classification-audit.md](n06-dye-recipe-classification-audit.md) — 普通模型静态审计：NEXT/N06 染色信息、原版染色入口与配方分类（2026-12-22）
- [n07-food-potion-firework-display-audit.md](n07-food-potion-firework-display-audit.md) — 普通模型静态审计：NEXT/N07 食物、药水、烟花实例展示（2026-12-22）
- [ore-solver-trace.md](ore-solver-trace.md) — C01 证据：矿→金属配方约束通过求解器的追踪
- [plant-c7-audit.md](plant-c7-audit.md) — G28 审计：旧 C7「同器官同环境同式」投影的现存依赖
- [predicates.md](predicates.md) — predicates（X24）工作报告

## 流体 / 气体 / 液体 / H1 证据

- [break-release.md](break-release.md) — Break release work report
- [cell-mixture-fix.md](cell-mixture-fix.md) — Cell mixture fix work report
- [compile-fix-immersion-tests.md](compile-fix-immersion-tests.md) — 编译修复：浸没测试迁移到 FluidType/mixin 路径
- [container-playable-mvp.md](container-playable-mvp.md) — Container playable sample deposit/withdraw MVP
- [container-state-audit.md](container-state-audit.md) — E06 审计：容器状态持久化——代码事实与文档漂移
- [g-e01-gas-state-audit.md](g-e01-gas-state-audit.md) — 普通模型静态审计：G-E01 气体状态、规则、持久化与生产调用者（2026-12-22）
- [g-e02-g-e16-gauge-audit.md](g-e02-g-e16-gauge-audit.md) — 普通模型静态审计：G-E02 / G-E16 仪表读取、同步与客户端显示链路（2026-12-22）
- [g-e03-gas-species-identity-audit.md](g-e03-gas-species-identity-audit.md) — 普通模型静态审计：G-E03 气体物种身份、结构哈希、变体、名称与颜色流转（2026-12-22）
- [g-e04-gas-transport-audit.md](g-e04-gas-transport-audit.md) — 普通模型静态审计：G-E04 气体扩散、湍流、平流、浮力、节点预算与拒收（2026-12-22）
- [g-e05-gas-thermal-audit.md](g-e05-gas-thermal-audit.md) — 普通模型静态审计：G-E05 气体温度松弛、热容混合、节流近似、显热与环境账（2026-12-22）
- [g-e06-gas-boundary-enclosure-audit.md](g-e06-gas-boundary-enclosure-audit.md) — 普通模型静态审计：G-E06 原版容器/孔隙/方块开口/密封与加载边界调用链（2026-12-22）
- [g-e07-gauge-describe-locale.md](g-e07-gauge-describe-locale.md) — 普通模型任务：G-E07 仪表右键描述本地化（2026-12-22）
- [g-e08-gas-liquid-exchange-identity-audit.md](g-e08-gas-liquid-exchange-identity-audit.md) — 普通模型静态审计：G-E08 反应、冷凝与液气交换的身份/读取/扣减入口（2026-12-22）
- [g-e09-partial-pressure-comparison-plan.md](g-e09-partial-pressure-comparison-plan.md) — 普通模型验收案：G-E09 分压对照与单节点核对（待用户授权后执行）
- [g-e11-gas-render-audit.md](g-e11-gas-render-audit.md) — 普通模型静态审计：G-E11 气体粒子、云、雾与颜色相对真实组分/温度/压力的只读关系（2026-12-22）
- [g-e12-gas-traversal-cost-audit.md](g-e12-gas-traversal-cost-audit.md) — 普通模型静态审计：G-E12 气场遍历、邻接查询、同步与可配置预算的静态成本（2026-12-22）
- [g-e13-gas-heat-source-temp-audit.md](g-e13-gas-heat-source-temp-audit.md) — 普通模型静态审计：G-E13 热交换、节点混合与扩散/平流源温逐行符号核对（2026-12-22）
- [g-e14-free-volume-node-creation-audit.md](g-e14-free-volume-node-creation-audit.md) — 普通模型静态审计：G-E14 新节点自由体积刷新、节点创建时机与气液占据（2026-12-22）
- [g-e17-gauge-observation-plan.md](g-e17-gauge-observation-plan.md) — 普通模型验收案：G-E17 压力表/温度计观察（待用户授权后执行）
- [g-e18-liquid-evaporation-audit.md](g-e18-liquid-evaporation-audit.md) — 普通模型静态审计：G-E18 `LiquidFieldTicker.evaporate` 与 `LiquidPhaseChange.vaporize` 的源、温度、潜热和气体接收路径（2026-12-22）
- [g-e19-gas-relaxation-insulation-audit.md](g-e19-gas-relaxation-insulation-audit.md) — 普通模型静态审计：G-E19 `FieldState.gasRelaxation`、隔热标签、扫描预算、缓存与方块变化失效（2026-12-22）
- [g-e20-liquids-heating-gauges-inventory.md](g-e20-liquids-heating-gauges-inventory.md) — 普通模型只读盘点：G-E20 可实际获得的有限液体、升温方式与仪表交互（2026-12-22）
- [g-e21-checkpoint-transaction-audit.md](g-e21-checkpoint-transaction-audit.md) — 普通模型静态审计：G-E21 `FluidCheckpoint.transact` 与液场蒸发、气体候选提交、潜热写入的先后（2026-12-22）
- [g-e22-campfire-furnace-heat-audit.md](g-e22-campfire-furnace-heat-audit.md) — 普通模型静态审计：G-E22 `CampfireBlock`/`AbstractFurnaceBlock` 已点燃状态与 heat contribution 规则（2026-12-22）
- [g-e23-enclosure-wall-ownership-audit.md](g-e23-enclosure-wall-ownership-audit.md) — 普通模型静态审计：G-E23 `EnclosureThermal` 内部格/墙面几何与 `EnclosureWallSavedData` 共享墙、增删、未加载边界及墙体热容归属（2026-12-22）
- [gas-capacity-expectation-fix.md](gas-capacity-expectation-fix.md) — 剩余 GameTest 失败定位：气体混温期望与热容 owner（2026-12-21）
- [h1-checkpoint-inner-v2.md](h1-checkpoint-inner-v2.md) — H1 普通模型任务：FluidCheckpoint 版本 2 内部损坏边界测试（2026-12-22）
- [h1-checkpoint-migration-edge.md](h1-checkpoint-migration-edge.md) — H1 普通模型任务：FluidCheckpoint 迁移与损坏边界补充（2026-12-22）
- [h1-exchange-plan-edge-test.md](h1-exchange-plan-edge-test.md) — H1 普通模型任务：PlayerFluidExchange.plan 历史边界测试（2026-12-22）
- [h1-extraction-phase-distribution.md](h1-extraction-phase-distribution.md) — H1 普通模型任务：ExtractionReactionTest 真实 PhaseDistribution 集成案例（2026-12-22）
- [h1-gassaved-ionization.md](h1-gassaved-ionization.md) — H1 普通模型任务：GasSavedData 电离字段往返与非法状态测试（2026-12-22）
- [h1-inventory-transfer-tests.md](h1-inventory-transfer-tests.md) — H1 普通模型任务：InventoryTransferTest 边界补充（2026-12-22）
- [h1-journal-ack-bounds.md](h1-journal-ack-bounds.md) — H1 普通模型任务：LiquidJournal 确认边界测试（2026-12-22）
- [h1-journal-commit-reject-test.md](h1-journal-commit-reject-test.md) — H1 普通模型任务：LiquidJournal.commit 非法输入拒绝测试（2026-12-22）
- [h1-journal-corrupt-prefix-truncated-tail.md](h1-journal-corrupt-prefix-truncated-tail.md) — H1 普通模型任务：LiquidJournal 损坏前缀 + 截断尾帧多格组合（2026-12-22）
- [h1-journal-corruption-gametest-blocked.md](h1-journal-corruption-gametest-blocked.md) — H1 普通模型任务：LiquidJournal 损坏前缀 + 截断尾帧对应 GameTest 尝试（2026-12-22）
- [h1-journal-frame-budget-test.md](h1-journal-frame-budget-test.md) — H1 普通模型任务：LiquidJournal 单帧成员预算边界测试（2026-12-22）
- [h1-journal-header-bounds.md](h1-journal-header-bounds.md) — H1 普通模型任务：LiquidJournal 帧头结构边界测试（2026-12-22）
- [h1-ledger-persistence-edge.md](h1-ledger-persistence-edge.md) — H1 普通模型任务：HeatLedger / ContentLedger 符号往返与 Audit 边界测试（2026-12-22）
- [h1-phasechange-debited.md](h1-phasechange-debited.md) — H1 普通模型任务：LiquidPhaseChange.debited 实际扣量核对测试（2026-12-22）
- [h1-reservoir-state-edge.md](h1-reservoir-state-edge.md) — H1 普通模型任务：ReservoirHeat.State 归一化/守卫与 backfill 非法键测试（2026-12-22）
- [l01-native-liquid-migration-audit.md](l01-native-liquid-migration-audit.md) — 普通模型静态审计：NEXT/L01 原版源格与流水迁移到 ContentField 的调用链（2026-12-22）
- [l11-l12-entity-boat-mixin-audit.md](l11-l12-entity-boat-mixin-audit.md) — 普通模型静态审计：L11/L12 实体游泳与船只 mixin 调用链（2026-12-22）
- [liquid-behavior-tests.md](liquid-behavior-tests.md) — Liquid behavior tests work report
- [liquid-layers.md](liquid-layers.md) — Liquid layers work report
- [liquid-manager.md](liquid-manager.md) — liquid-manager 修复报告
- [liquid-test-coverage-matrix.md](liquid-test-coverage-matrix.md) — D10 覆盖矩阵：液体批量、联合结算与守恒测试
- [liquid-ticker.md](liquid-ticker.md) — liquid-ticker 修复报告
- [liquid-write-callback-timing.md](liquid-write-callback-timing.md) — D34 时序表：液体写入、移除与回调入口
- [n01-restoration-holder-evidence.md](n01-restoration-holder-evidence.md) — 普通模型静态审计：NEXT/N01 恢复与持有者证据表（2026-12-22）
- [n02-vanilla-compat-entry-audit.md](n02-vanilla-compat-entry-audit.md) — 普通模型静态审计：NEXT/N02 原版兼容入口清单与低风险修补核查（2026-12-22）
- [n03-liquid-view-chinese-audit.md](n03-liquid-view-chinese-audit.md) — 普通模型审计：NEXT/N03 液体客户端视图、原版水渲染对照与中文显示（2026-12-22）
- [persistence-participants-audit.md](persistence-participants-audit.md) — F07 审计：单次流体/热量操作的保存参与者
- [reservoir-heat-flow-audit.md](reservoir-heat-flow-audit.md) — D25 审计：储层热松弛的热量流
- [s01-gas-source-map-audit.md](s01-gas-source-map-audit.md) — 普通模型静态审计：NEXT/S01 气体 engine → presentation、仪表与网络的压力/分压/温度来源（2026-12-22）
- [thermo-wiring-audit.md](thermo-wiring-audit.md) — B12 审计：PhaseResolver / FreeEnergy / ThermoRules 调用链
- [vanilla-interop.md](vanilla-interop.md) — vanilla-interop work report
- [visual-analysis.md](visual-analysis.md) — Visual matrix offline analysis
- [visual-matrix.md](visual-matrix.md) — Liquid visual matrix

## 工程 / 基线 / 工具 / 历史记录

- [a04-data-audit.md](a04-data-audit.md) — A04 / O02 · 数据层审计（工作记录 2026-12-21）
- [a04-recheck-clean-head.md](a04-recheck-clean-head.md) — A04 复跑：干净 HEAD `9c3d9fc` 数据审计（2026-12-21）
- [a04-recheck-working-tree.md](a04-recheck-working-tree.md) — A04 复跑：主目录当前工作树（含未提交液体改动）2026-12-21
- [a06-tool-safety.md](a06-tool-safety.md) — A06 / O01 · 验证工具破坏范围盘点（2026-12-21）
- [a08-w18-crosscheck.md](a08-w18-crosscheck.md) — A08 · 复核 BUGS W18「跨账本总审计不存在」（2026-12-21）
- [a08-w45-crosscheck.md](a08-w45-crosscheck.md) — A08 · 复核 BUGS W45（海绵/倾倒统一质量份额）2026-12-21
- [a08-w48-crosscheck.md](a08-w48-crosscheck.md) — A08 · 复核 BUGS W48（桶取液按物种扣除并记录部分量）2026-12-21
- [a08-w56-crosscheck.md](a08-w56-crosscheck.md) — A08 · 复核 BUGS W56（液相反应计量与变体保留）2026-12-21
- [a08-w58-crosscheck.md](a08-w58-crosscheck.md) — A08 · 复核 BUGS W58（凝华/凝固/逆向释放守恒）2026-12-21
- [a08-x11-crosscheck.md](a08-x11-crosscheck.md) — A08 · 复核 BUGS X11「一对象一文件」2026-12-21
- [a08-x14-crosscheck.md](a08-x14-crosscheck.md) — A08 · 复核 BUGS X14（generated 版本校验）2026-12-21
- [a08-x15-crosscheck.md](a08-x15-crosscheck.md) — A08 · 复核 BUGS X15（谓词确定性 RNG / 失败解析不缓存）2026-12-21
- [a08-x16-crosscheck.md](a08-x16-crosscheck.md) — A08 · 复核 BUGS X16（规范排序 / 确定性）2026-12-21
- [a08-x17-crosscheck.md](a08-x17-crosscheck.md) — A08 · 复核 BUGS X17（组成求解缓存 key 含 revision）2026-12-21
- [a08-x19-crosscheck.md](a08-x19-crosscheck.md) — A08 · 复核 BUGS X19（全限定名）2026-12-21
- [a08-x22-crosscheck.md](a08-x22-crosscheck.md) — A08 · 复核 BUGS X22（debugscene 数据驱动）2026-12-21
- [a08-x23-crosscheck.md](a08-x23-crosscheck.md) — A08 · 复核 BUGS X23（液体面频闪/z-fighting 源码约束）2026-12-21
- [a08-x26-crosscheck.md](a08-x26-crosscheck.md) — A08 · 复核 BUGS X26（谓词扩展词汇收敛）2026-12-21
- [a08-x27-crosscheck.md](a08-x27-crosscheck.md) — A08 · 复核 BUGS X27（Porosity 缓存分区）2026-12-21
- [a08-x31x32-crosscheck.md](a08-x31x32-crosscheck.md) — A08 · 复核 BUGS X31/X32（身份与可逆压缩）2026-12-21
- [client-visuals.md](client-visuals.md) — Client visuals work report
- [command-invalid-args-audit.md](command-invalid-args-audit.md) — H06 审计：命令权限与无效参数的现状
- [commands-audit.md](commands-audit.md) — H05 命令盘点：COMMANDS.md 与实际注册
- [d02-coverage-and-gametest-baseline.md](d02-coverage-and-gametest-baseline.md) — D02 覆盖核查 + GameTest 基线（2026-12-21）
- [d12-assertion-fix.md](d12-assertion-fix.md) — D12 修复：H1R7GasFormulaDisplayTest 源码断言更新（2026-12-21）
- [d13-item-path-fix.md](d13-item-path-fix.md) — D13 修复：binding 数据迁出 `minecraft/` 命名空间目录（2026-12-21）
- [d27-anchor-failure-repro.md](d27-anchor-failure-repro.md) — D27 证据：retainedProductStallsAndResumesAfterDrain 锚点缺失复现
- [datapack-reference-audit.md](datapack-reference-audit.md) — C13 排查：datapack 引用/codec 字段错误审计
- [f08-world-restore-experiment.md](f08-world-restore-experiment.md) — F08 证据：隔离世界正常重启与新旧文件组合
- [f12-v1-server-migration.md](f12-v1-server-migration.md) — F12 证据：隔离服务端读取版本 1 主档并重启
- [isolated-tool-trial.md](isolated-tool-trial.md) — A07 隔离试运行证据：audit-coverage.ps1
- [main-tree-ef8994d-review.md](main-tree-ef8994d-review.md) — 主树提交 ef8994d 盘点与静态遗留修复（2026-12-22）
- [merged-baseline-snapshot-verification.md](merged-baseline-snapshot-verification.md) — 合并基线快照验证（主目录未提交改动，2026-12-21）
- [merged-baseline-verify-2.md](merged-baseline-verify-2.md) — 合并基线快照验证 2（主目录未提交改动，2026-12-22）
- [mixin-config-split.md](mixin-config-split.md) — mixin 配置拆分修复启动崩溃
- [o03-vanilla-evidence.md](o03-vanilla-evidence.md) — O03 · 原版 1.21.1 证据索引（2026-12-21）
- [orphan-texture-cleanup.md](orphan-texture-cleanup.md) — H10 清理：两张无引用贴图
- [partial-drop-reaction-spec.md](partial-drop-reaction-spec.md) — F04 规格：多 tick 部分反应的可验证反例（只写规格，不实现）
- [test-execution-checklist.md](test-execution-checklist.md) — A02 测试执行清单（本机实测，2026-12-19）
- [tool-safety-audit.md](tool-safety-audit.md) — A06 审计：smoke / 恢复 / 视觉工具的删文件与进程作用范围
- [tools-whitelist-fix.md](tools-whitelist-fix.md) — 本地审计工具白名单修复（D7/D9，2026-12-21）
- [unit-test-baseline-244e890.md](unit-test-baseline-244e890.md) — 全量单测基线（HEAD 244e890，2026-12-21）
- [unit-verify-02d01a5.md](unit-verify-02d01a5.md) — 单测复核 02d01a5（2026-12-21）
- [v02-domain-badge-item-icon.md](v02-domain-badge-item-icon.md) — 普通模型任务：NEXT/V02 食物/药水/烟花图标改为原版物品渲染（2026-12-22）
- [vanilla-1-21-1-evidence.md](vanilla-1-21-1-evidence.md) — A03 首批 1.21.1 原版证据索引
- [w38-status-check.md](w38-status-check.md) — A08 核对：BUGS.md W38（liquidlayers 挑样）现状
- [workstation-mvp.md](workstation-mvp.md) — workstation-mvp design note

## 约定

- 新计划放本目录根部，状态行写明：实施计划 / 已完成 / 仅审计未改代码 / 历史；并在 `docs/README.md` 与 `docs/systems/DECISIONS.md` 登记结论。
- 记录不改写他人已有结论；发现代码与文档不符时追加证据与日期，不静默改写历史。
- 涉及旧液体链的审计只作证据，不再逐项修复；按 `fluid-system-v1-plan.md` 切片退场。
- 涉及 binding 审计的结果按 `binding-remediation-plan-2026-12-22.md` 分类；审计只读结论不代表已修复。
