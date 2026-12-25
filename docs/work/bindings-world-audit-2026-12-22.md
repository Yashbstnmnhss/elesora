# Binding 世界审计记录

状态：进行中，未完成逐项审查。数据来自 2026-12-22 的现有 `run/world`，世界种子为 `-6965781350570155693`。服务端日志显示加载了已有的 1232 项组成快照，因此这不是新世界的重新求解结果，也不能说明最新规则已回溯该存档。

启动时原计划使用隔离的测试目录，但 Gradle 启动配置仍使用了 `run`。服务器打开并写入了现有 `run/world`，刷新了 `run/elesora` 审计文件；由于启动会话的标准输入已关闭，核对进程父子关系后强制停止服务器。此次未验证正常关服或存档完整性。

## 全量导出

随后在 `build/bindings-audit-isolated` 独立项目副本中以种子 `418292` 创建了新世界，确认游戏目录及世界属于副本；导出完成后因 Gradle 没有转发控制台输入而中断测试进程，未验证该测试世界的正常关服。新世界的逐物品工作清单为 `binding-item-review-seed-418292.tsv`，包含 1333 个原版物品；1228 项通过基本字段一致性检查，105 项 opaque 且未进入审计。原先漏审的 7 个桶物品现均进入审计。另有 19 条编译期守恒关系 unresolved、1 个 `ledgerError`、283 个 formUnknown；各数字需要逐项追踪，不能当成已完成或全部都是缺陷。

`run/elesora/bind_dump.tsv` 有 1361 行物品结果，其中 129 行 opaque；这包括被忽略的物品，不应一律当作缺陷。启动日志的 1225/1225 覆盖率只针对求解器统计中的非忽略物品，不证明所有物品的组成合理。`run/elesora/bind_review.tsv` 包含 1225 个审计条目，1 个标记为 `ledgerError`、91 个为 `multiYield`、23 个为 `convention`；这些分类需要逐项分析，不能直接等价为错误数。日志还报告 277 个 `formUnknown`，应区分不适用的物品和真实缺失。

逐物品工作清单见 `binding-item-review-2026-12-22.tsv`：覆盖该次导出中的 1333 个 `minecraft:` 物品，逐行保留公式、来源、部件和自动审计结果。`policy_checked` 仅表示核对了显式忽略标签，`biology_rule_checked` 仅表示核对了器官规则中的直接 id，`component_path_checked` 仅表示检查了组件相关代码路径，均不代表最终验收；其余为 `pending`。自动审计的 `ok` 不代表已经人工判定合理；111 项不在旧自动审计表中，必须单独解释。该清单仅覆盖默认物品栈，组件变体需额外检查。初始清单生成方式：`python docs/work/binding-item-review.py run/elesora/bind_dump.tsv run/elesora/bind_review.tsv <新输出文件>`，生成器不会覆盖现有审查结果。

逐行机械核对对照了该次 `bind_dump.tsv` 与 `bind_audit.tsv` 的公式和质量、非 opaque 物品的非空公式与正质量，以及审计的部件不匹配标志。1333 项中 1222 项通过这些基本一致性检查，104 项为 opaque 且不在旧审计表，7 项非 opaque 但不在旧审计表。此检查未验证组成是否合理、元素变体与结构身份、实例组件、来源、配方守恒或随机涌现，不能称为完成全部物品审计。

## 待核对的例子

| 目标 | 当前快照现象 | 后续核对 |
|---|---|---|
| `minecraft:blaze_rod`、`minecraft:breeze_rod` | 同为 `L2Do2Ar2`，均为 `SUBSTANCE` | 分别追踪掉落来源、可观测约束、求解与快照；同式本身不能证明错误 |
| `minecraft:beef`、`minecraft:rotten_flesh` | 同为 `UOEr` | 核对 biology 器官、来源环境与快照生成时机；不能仅凭名称硬编码差异 |
| `minecraft:stone`、`minecraft:cobblestone`、`minecraft:andesite` | 当前组成相同 | 核对配方及世界来源证据，区分允许的继承与过度合并 |
| `minecraft:diorite`、`minecraft:granite` | 是具有不同组成的 `COMPOSITE` | 核对配方见证及天然方块与配方组成的关系 |
| `minecraft:green_terracotta` | `ledgerError`，材料质量 47.92，审计配方估算 64.80 | 核对染色配方、返还及未分配辅料；不能强改物质质量 |
| `minecraft:iron_sword` | `COMPOSITE`，导出 head、handle | 核对来源、部件和实际配方槽，不以非空字段作为完成证明 |
| `minecraft:firework_star` | 默认物品导出为 `OPAQUE` | 核对忽略策略及带实际组件的烟花之星；默认栈不能覆盖全部组件实例 |
| `minecraft:potion` | `CONTENT`，含 shell 和 potion_base 视图 | 核对实际药水组件及效果变体；默认栈不能覆盖全部药水 |

## 已发现的审计和确定性缺陷

- 容器组成比较原先忽略元素变体，无法正确识别变体不同或同元素多变体的情况；应逐变体比较。
- 生物来源实体经 `Set.copyOf` 保存后无有序遍历保证，而生成逻辑使用第一个实体；多来源物品的选取可能不确定。排序只能修复确定性，不证明第一个实体是正确的生物来源模型。
- opaque 导出行缺少最后的 form 列，导致 TSV 行列数不一致。
- `GeneratedSources.sourceEntity` 只取第一个来源实体的分类，未带入维度或实体特征；多来源实体的差异会被压成一个来源。`BiologyAuditTest` 当前明确将烈焰棒排除出已配置器官，因此不能把这两个棒的同式直接归因于器官配方。二者的新世界约束链和实际求解结果仍需运行验证。
- 容器解析先于启发式 `unobtainable` 过滤，但旧审计在解析前跳过 `BindingSolver.ignored`，导致 7 个本次导出中可解析的桶内容视图不在审计表内。审计入口已改为按照实际解析结果判断；新世界运行回归仍待执行。
- `binding/source` 声明此前既未阻止 `unobtainable` 过滤，也未接入世界来源阶段；已修改共用来源判断并添加单元测试，尚未验证全量重编译及旧世界迁移。
- 直接 id 匹配的 25 项器官规则已记录到逐物品清单，其中 `minecraft:elytra` 在旧世界导出为 opaque；标签命中、求解阶段与实际实例语义仍需核对。器官 `modifiers` 当前仅见于数据校验，尚未找到其进入 `Biomass.of` 生成结果的路径，不能声称毒性等差异已经绑定。
- `FireworkServer.snapshot` 按物品 id 查询静态 `CompositionStore` 与 `PartLedger`，没有接收具体物品栈；因此不能据此证明不同烟花组件实例分别得到正确绑定或效果。需进一步追踪实际合成和发射路径。
- `PotionView` 原把所有没有药水效果的变体汇总为 `water`，没有组成证据支持该名称；已改为 `no_effects`，这是效果数量的只读统计，不代表具体药水的化学组成已接入。
- 药水 `formulation` 原按每个条目重复读取整份配方中同一成分的总比例，当同一成分出现多次或分属不同角色时会错误分配介质和活性组分。已改为按各条目份数分别汇总和归一化，并以重复成分及跨角色案例回归。
- 六个实体桶使用 `binding/container_view/entity_bucket.json` 的 `item` 读取器；在该新世界它们都得到相同的桶内容公式。当前内容读取以物品路径选择内容规则，找不到规则时回退到通用内容，未证明真实活体或其库存已进入 binding。不得把相同公式作为实体等价或实例库存守恒的证据。

## 尚未完成

逐项审查全部原版物品；用独立新世界验证编译和种子行为；区分旧快照问题与当前求解器问题；检查生物来源多义性、地质关联、食物、装备、烟花和药水的实际组件变体；修复并回归质量账及其他缺陷；完整构建和服务端 smoke。`mc-ai-coding` MCP 在本次会话不可用，不以其他版本 API 推测替代。

## 2026-12-25 Stage 0 修复与隔离验证

新建隔离服务端目录 build/binding-stage0-final-_v0pl3m3，seed=418292，直接使用当前 Gradle 编译产物启动，未使用原 run/world。服务端成功导出、执行 stop 并报告所有维度存盘，退出码 0。

- dump 1362 行、review/audit 各 1244 行、sanity 105 行；四个 TSV 字段数均校验通过。review 中 ok=1231、unknown=12、long=1；opaque=118（含全部 80 个原版刷怪蛋），ledgerError=0、mismatch=0。
- multiYield=89、convention=37 为诊断信息；massTagged=0；sanity 剩余 thin_composite=94 / content_parts=11，未出现 mass_invalid。unknown 的原因 acquisition-not-indexed 表示获取路径未被当前索引识别，不是不可获得的证明。
- 根追踪样例：hay_block→wheat、slime_block→slime_ball、blue_ice→ice；移除 sugar 自根，但 sugar、honey bottle、部分木板等仍无唯一可信根。必须结合后续真实组成、容器返还及 trait/domain 规则修复，不能任意挑一个父节点。
- 12 项 UNKNOWN 原因有据可查，其中 bundle、dragon_breath、elytra、enchanted_book、firework_star、written_book 等仍需补真实获取/组成证据；目前只修正审计状态，未改变运行时 Binding.opaque 的语义，也未实现惰性求解。
- 精确范围回归 23 tests / 0 failures（BindingAuditPolicyTest、RootTraceTest、MassAuditThresholdTest、H1WbConservationDiagnosticsTest、RecipeGraphTest、BindingDumpTest）。全量 build 在测试阶段再次出现已有质量模型与数据契约漂移（H1WbVariantMassChainTest 4、VariantMassTest、H1WbMaterialIdentityTest、FieldRulesTest）；这些已在 2026-12-21/22 基线记录，停止该轮长时间全量测试，未报告全量通过。未修改液体或其他系统。
- Stage 0 审计基础已验证；尚不能视为整个 Binding 修复验收完成。后续 Stage 1 trait、Stage 2 杂质池、Stage 3 推导及数据修复、Stage 4 全量回归仍待实施。
