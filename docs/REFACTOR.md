# Elesora 重构实施手册

状态为待实施。以 2026-12-17 工作区为基线，类名标有“拟”或出现在目标树的新条目均为提案。本文只安排重构，不宣称已修复缺陷。确认缺陷仍登记到 [BUGS](BUGS.md)。设计依据见[总纲](DESIGN.md)、[分层](ARCHITECTURE.md#partition)、[数据边界](DATAPACK.md#rule-pipeline)和[玩法反例](PLAYABILITY.md)。

## 0. 交给模型的方法

**默认全部 R 任务由普通模型执行。** 从 R01 开始，按编号做最稳妥。每行只做一个切片。写有“逐个”的行按列出的类、数据批次或场景拆成独立子任务。只要前置通过就可单独领取。表中前置是代码依赖，同一文件同时只能有一个写入者。编号不替代 [L01–L28 玩法任务](SYSTEM_REVIEW.md)，玩法任务保留原前置。

可直接复制以下任务说明，替换尖括号。

> 执行 docs/REFACTOR.md 的 <编号及子项>。只读本行、前置产物、相关包契约和 AGENTS.md。先用 git status 和 git diff 区分已有改动，再确认入口及调用点。只改本行范围，复用已有等价实现，保留外部 id、原版交互和存档语义。先补能区分正确与错误的样例，再实现，给出实际测试命令、结果、未覆盖项和改动文件。若出现 H1–H3 触发条件，提交最小反例并停在该边界，继续独立任务。禁止顺手改平衡、改配方或清理无关文件。

任务类型 **测** 只补证据，**移** 只移动类和引用，**拆** 提取实现但输出等价，**改** 明确允许指定的行为变化，**清** 只删已证明无引用的旧入口。代码移动、行为变化、格式迁移分别提交。每行均须通过末尾通用验收，表内给出额外断言。先查已有测试，测试名均省略 .java。

## 1. 目标包与类的所有权

基路径为 src/main/java/com/agsl/elesora。下图只列此次涉及的边界，省略的包原地保留。先明确职责，再按任务移动，禁止一次性执行整棵包树重命名。

```text
rules/
  RulesReloadListener                     平台回调、调度、失败返回
  RuleResources                           拟，收集有效资源与覆盖来源
  RuleValidation                          拟，跨类型引用与诊断
  RulesSnapshot                           拟，从监听器内嵌记录提取
  RulePublication                         拟，持有当前已发布规则代
thermo/
  FreeEnergy, PhaseResolver               保留数值计算，逐步外移物质遍历
substance/
  element/ElementTable, WorldTableFactory  元素世界输入
  element/isotope/IsotopeVariants         拟迁入纯生成部分
  compound/ElementCount                   元素及变体计数
  amount/PortionMath                      拟，仅在两处实际复用时提取
reaction/                                 计量、动力学、通道
container/
  ReactionEnvironment                     低层可见的环境接口
  ContainerStateBlockEntity               实际容器状态，保留存储归属
  ContainerCarrierTransfer                交互入口，逐步移出液格细节
binding/
  compile/BindingSolver, BindingCompile    规则求解与编译上下文
  compile/Conservation, MassLedger         编译审计，不能代替运行时库存
  query/BindingSavedData, CompositionStore 存档与已编译数据
  query/BindingView                       拟，只读查询及快照版本
  domain/                                 领域响应，逐个接入已有子包
  domain/food/FoodSystem                  食物可观察量与领域投影
materialize/
  liquid/ContentCell, ContentField         单元值与世界持有者
  liquid/LiquidFieldTicker                 世界调度、变化集合
  liquid/LiquidReaction, LiquidLayers      液相反应适配与分层
  liquid/CarrierExchange                  拟，容器与液格的协调
  gas/, form/                             保留各自物化职责
platform/network/BindingSnapshotPayload    协议编码与解码
presentation/
  client/LiquidFieldState                 客户端已接收状态
  client/LiquidFieldRenderer              只读绘制
  text/FormNames                          形态名称展示
```

**依赖规则**。rules 是装配入口，各系统继续拥有自己的 Spec、Rules 和只读 Holder。若 Holder 直接 import 高层发布器会形成回环，使用装配端传入的只读切片提供者，或将不可变输入显式传给计算。平台负责接线。L1 不认识 binding，L0 不遍历 Compound，reaction 只见 ReactionEnvironment。ContainerBlock 等具体方块属于外层适配职责，即使过渡期包名未变也不得被纯计算引用。content 仍独占 DeferredRegister。保留已有公共 API、资源标识和序列化字段直到专门迁移通过。

### 共同抽象的契约

| 计算边界 | 真正输入和输出 | 普通模型可实现的范围 | 不可引入 |
|---|---|---|---|
| BindingView | 世界和绑定版本固定后，以目标 id 查询已编译身份、部件、来源，缺失显式返回未知 | 先包装现有查询，集合不可写，按版本失效 | 查询时调用求解器、重新采样、缓存另一份可写库存 |
| PortionMath | 同单位的非负数量、请求份额和容量 → 接受量、源余量、未满足请求 | 只做有限数校验、比例分份与末份余量，物种键由调用方提供 | 从 Bundle 分数猜总量、把件数当 mol、按显示精度截断库存 |
| 接触判定 | 现有方块或槽适配器读取权限、可达层、容量 → 可操作部分与拒绝原因 | 先保留各自函数，洗脱和取样都需要时再提取纯判定 | 在底层识别物品名、跨墙访问底层 |
| 过程投影 | 固定输入、边界、温度、时长 → 带单位的候选差量 | 纯搬运、吸附、热交换、计量反应各保留独立算子 | 所有过程共用万能反应类、强制总 mol 守恒 |
| CarrierExchange | 源和目标版本、候选差量 → 未接管、拒绝或已提交 | 仅已有可靠写入边界的单次操作。未接管可回原版，拒绝零写入，成功不可再次扣料 | 用全局事务表代替原有库存、先掉落实物再尝试撤销 |
| 展示摘要 | 已提交结果、可见权限与版本 → 名称、纹理、颜色和读数 | 复用现有载荷，只有证明字段不足才变更协议 | 将渲染缓存持久化为物质身份 |

## 2. 普通模型任务单

### A. 建立可比较的基线

| 编号 | 前置 | 操作范围 | 通过条件 |
|---|---|---|---|
| R01 测 | 无 | 记录 Java 21、Gradle 任务、分支和已有改动。跑既有测试，保存报告及跳过原因 | 已有失败与本次新增失败可分辨，使用隔离测试世界 |
| R02 测 | R01 | 在 src/test 下对生产源码统计跨包 import 与全限定引用，测试文件单列。按类对记录已有逆向边 | 人工加入一条模拟逆向引用可被识别。已有例外只允许减少，client 与注册边界单独检查 |
| R03 测 | R01 | 复用 BindingReportTest、BindingResolutionTest 和 L02，固定两个种子、同一套规则与配方，记录阶段命中、未知项、组成、部件和每件量 | 同种子重跑一致，包含铁、金、下界合金、原矿、锭和容器壳样本，允许报告已有差异 |
| R04 测 | R01 | 扩展 BindingDataShapeTest，记录三类有效资源键及每类实际被消费的键，资源包覆盖另测 | 能区分磁盘存在、已解码、已引用三种情况。不得将仓库文件数硬编码为运行限制 |
| R05 测 | R03 | 给 BindingSavedData 的 compositions、parts、roots 各做保存、加载、再保存。包含默认变体、同元素非默认变体和旧 schema | 对比字段语义和未知值。若变体不能进入该路径则证明入口限制，能进入且丢失才交 H1 |
| R06 测 | R01 | 复用 CompositionDataTest、VariantMassTest、ConservationTest 与 L03、L04，分开验证同式异构、同色异源、旧栈缺量、原矿夹杂 | 相同颜色不合并身份，转移按物种，反应按元素含变体，无法表示的场景给最小反例 |

<a id="datapack-migration"></a>
### B. 加载器拆分与 datapack 迁移

**第一轮不改任何有效资源路径。** 基线为 preds 1、rules 34、binding 371 份 JSON。39 个 binding 子目录按下表逐批迁移读取职责。数字是当前仓库磁盘计数，外部包覆盖后另算。每批只切换一个读取入口，原有专用解码器保留到等价验证通过。

| 批次 | binding 子目录及文件数 | 核对内容 |
|---|---|---|
| D1 | value 14、count 5、axis 6、volume 18、field 3 | 提供器 id 前缀、整数与连续量、嵌套路径、单位 |
| D2 | observable 7、anchor 5、projection 8、variant 37、item 1、exception 3 | 资源键与目标键分开，覆盖优先级、硬约束、同目标多证据 |
| D3 | generated 8、source 4、contribution 17、class 2、structure 4、motif 4 | 生成来源、引用闭合、重复贡献与结构角色 |
| D4 | ore 6、alloy 1、storage 1、geo_environment 2、environment 6、niche 9、organ 4 | 宿主与夹杂、地质和生物环境分开，不能合并同名子路径 |
| D5 | container 16、container_content 10、container_view 6、absorbent 1、medium 6、atmosphere 3 | 容量、壳与内容、可达边界、视图不重复持有量 |
| D6 | conversion 41、reaction 64、role 10、domain 17、block_property 4 | 输入输出方向、部件角色、反应系数、跨类型引用 |
| D7 | equipment 4、food 1、potion 2、firework 11 | 子路径尤其 food/overrides、生成观测与手工覆盖顺序、领域投影 |

**逐批迁移步骤**。先列出实际读取点、path 到逻辑 id 的转换、叠包策略、排序和异常处理。用同一套有效资源对新旧实现做测试侧差分，只让一个实现向运行时发布。键、值、命中顺序、来源和诊断对齐后切换消费者，最后删无引用旧读取分支。不得因目录存在就假设已接入，发现无消费者先核对生成器和文档。未实现的 decoder 单列行为任务，不能在等价重构中顺便激活。

| 编号 | 前置 | 操作范围 | 通过条件 |
|---|---|---|---|
| R07 测 | R04 | 对 RulesReloadListener 的 loadTree、loadProviders、loadPredicates 和专用扫描逐类建立路径清单 | 两包同路径、撤包、同名不同命名空间、子目录重名与坏 JSON 都有基线 |
| R08 拆 | R07 | 提取 rules/RuleResources，仅移动打开资源、来源记录与稳定遍历，暂不统一各类覆盖策略 | 同输入下每类选择的资源及顺序一致，异常仍带完整路径 |
| R09 拆 | R08 | 逐个接 preds、rules 单例，后接 D1。保留 binding/value 到 values、binding/count 到 counts 的现有逻辑键转换 | water_not_flammable 引用可解析，单例默认值、嵌套 provider 与缺项行为一致 |
| R10 拆 | R09 | 逐批 D2、D3、D4，定位 loadObservables、loadItems、loadMineralRules 及通用树解码。原版 recipe 和 loot 证据保留独立来源 | 每批 R03、R04 差分通过，同一贡献不累计两遍 |
| R11 拆 | R10 | 逐批 D5、D6、D7，优先核对 loadContainers、loadFoodOverrides 和通用解码的交集 | 同一有效条目仅有一个权威解码结果。容器和食物覆盖结果与基线相同 |
| R12 移 | R11 | 将监听器内嵌 RulesSnapshot、ViewSpecs 等必要记录逐个迁到 rules 包内，保留构造顺序及可见性最小化 | 编译通过，字段逐项一致，不改变发布顺序或引入第二个快照 |
| R13 拆 | R12 | 提取 RuleValidation，在测试中收集缺引用、环、重复业务键、非法单位和非有限数，先不改变失败策略 | 输出资源路径、字段、目标和完整引用链。标签未就绪与空匹配分开 |
| R14 改 | R13 | 必要规则错误改为整代拒绝，未引用可选表现项 WARN 降级。把会导致拒绝的检查移到发布前 | 坏包首次启动有明确失败，运行中坏包保留旧代，移除坏包可恢复。先完成测试再启用 |
| R15 拆 | R14 | 给各组 Holder 逐组接入只读切片提供者，测试中构造完整候选。现有 get 调用保持，准备过程显式传参 | prepare 不读取上一代临时值，原有 set 只有装配端可调用。不要在分组迁移中声称已原子切换 |
| R16 改 | R15 | 用 RulePublication 单点切换已验证的完整代。一次操作捕获一次版本，通知、缓存失效放在成功之后 | 最后一个分组失败时没有新代可见，重载夹在读写之间时零写入或重新验证，不能证明则 H2 |
| R17 测 | R16、R05 | 对 hashResources、BindingSavedData.fingerprint、配方图做输入矩阵。分别改空白、配色、标签、其他命名空间证据和身份约束 | 记录原始摘要与实际语义差异。不得据摘要变化直接重写旧世界 |
| R18 改 | R17 | 将版本输入从加载器传到存档边界。先保留原 hash 算法与旧档读取，再按已验证的依赖分开表现和身份失效策略 | 纯展示变更不改旧绑定，新增世界使用新候选。缺旧参数时明确不可恢复，涉及旧档解释转 H1 |
| R19 清 | R18 | 删除已被替代且静态与运行证据都确认无引用的扫描分支，更新 DATAPACK 的现行布局与测试清单 | 不删原版 recipe、tags、loot_table 等资源。撤包后无残留，R04 再跑 |

**确需改路径时的独立迁移**。仅在有实际冲突时另开一项。给出旧资源键、目标资源键、业务 id、全部引用者、生成脚本与外部包影响。先测新旧同存时不会相加，原子更新仓库资源、谓词 reference、生成器、测试和说明。对外部包给出转换表，无法兼容时明确拒绝并保留旧代。迁移完成删除旧路径和旧读取器。没有冲突就保持路径。新概念只能使用现有三类入口，禁止新增顶层目录或在目标命名空间铺设文件。

### C. 消除依赖环，分开编译与查询

| 编号 | 前置 | 操作范围 | 通过条件 |
|---|---|---|---|
| R20 拆 | R02、R03 | 在 binding/isotope/IsotopeVariants 分开纯函数、变体值类型和上层规则读取，调用方显式传入所需参数 | 相同种子、元素、参数产生相同顺序和质量。无现成依赖时跳过提取 |
| R21 移 | R20 | 移动纯生成部分至 substance/element/isotope，同步 ElementTable、ElementTableGenerator 和全限定引用 | 不改散列输入、数值与序列化。git grep 查不到这两类到 binding/isotope 的旧边 |
| R22 拆 | R02、R03 | 将 WorldTableFactory 读取 FieldSpec.Holder.biasFor 的动作上移到初始化调用者，传入不可变偏置 | 缺省偏置和指定偏置各跑两次，R03 无变化。substance 不再引用 FieldSpec |
| R23 拆 | R02、R06 | 逐个处理 TermContext、FreeEnergy、PhaseResolver、PropertyCalculator。先在原地分离数值函数与 Compound、ElementTable 遍历 | 每次只改一个入口。覆盖空输入、单组分、临界边界和原有浮点误差，不重排求和 |
| R24 移 | R23 | 逐个将遍历与组装适配移到 substance 对应子包。thermo 只收原始数值和自身定义的参数 | R02 验证该组逆向引用减少，无依靠全限定名绕过的引用 |
| R25 测 | R03 | 跟踪 BindingCompile.begin/end、BindingSolver.resolve、CompositionSolver 和 CompositionStore 的读写调用者。区分建世、重载、查询、诊断 | 逐入口记录是否重新求解。编译异常后 active 状态复位，不在生产代码留下临时命令 |
| R26 拆 | R25、R18 | 在 binding/query 复用或提取 BindingView。编译端构造只读数据，CompositionStore 的 put、clear 保留给原有构建和恢复入口 | 查询未命中明确返回未知，不能写回空组成。切换世界和版本不串值，嵌套集合不可修改 |
| R27 改 | R26 | 首先迁 Porosity 的运行期查询，再逐个迁诊断与领域调用者。编译阶段依赖求解的分支继续走编译上下文 | 重复查询不增加求解计数，重载后缓存失效。BindingAudit、BindingDump 的离线求解与在线查询有明确区别 |
| R28 拆 | R27、R06 | 将 BindingAudit、BindingDump 对 BindingSnapshotPayload 的用途逐个改为读取同一只读摘要。编码留 platform/network | BindingSnapshotPayloadTest 通过，字段、排序、数值与旧输出等价，binding 不 import 网络载荷 |
| R29 测 | R27 | 扩展 L07、L08。逐条核对原矿到锭、可逆压缩、合金和部件返还的证据来源及残量 | 能区分目标金属连续性和整件同式。硬约束互斥、同式不同结构丢失才交 H1，不按名字补硬编码 |

### D. 共同计量与世界执行

| 编号 | 前置 | 操作范围 | 通过条件 |
|---|---|---|---|
| R30 测 | R06 | 盘点 ContentCell.add、remove、removeFraction、ContentCarrier、ContainerCarrierTransfer.apply 的单位、截断、余量和写入者 | 建立源、目标、环境三列。覆盖空、半满、恰满、超量、非法输入，区分请求量与实收量 |
| R31 拆 | R30 | 复用或提取 PortionMath。先在两个现有分份调用者做等价测试，没有第二处就保留私有纯函数 | 同单位 q、请求 r、容量 c 均有限非负时取 min(q,r,c)，余量归源，末份按剩余量取。多组分纯等比例转移共享同一比例，不能逐种截断改变配比 |
| R32 测 | R31 | 给 ContentLedger.Audit 补测试侧物种、元素及边界收支表，保持原总 mol 快速检查 | A 等量误换 B 必须被查出，2A+B→A₂B 的总 mol 改变可通过元素检查。环境缺物种信息时标证据不足 |
| R33 拆 | R32 | 从 ContainerCarrierTransfer.apply 提取读取、试算与提交三段。原接口保留交互返回值、权限和壳返还语义 | 满仓不吞物，部分接收不丢余量，未接管才允许原版继续。先验证原有行为，不夹带修复 |
| R34 移 | R33 | 将依赖 ContentField 的协调移至 materialize/liquid/CarrierExchange，给容器侧留只描述可用量及接收结果的契约，由外层接线 | L2.5 契约不 import L4。ContainerBlock 和旧入口不再各自重复写液格，存档归属不变 |
| R35 改 | R34 | 在已有安全提交点核对源、目标和规则版本。对桶、手动、漏斗逐个补拒绝与重复触发测试 | 争最后一份仅一方得到，失败零变更。同步回调可重入、跨区块或崩溃恢复无法证明时只开只读路径并交 H2 |
| R36 测 | R32 | 比较 LiquidLayers、Miscibility 和真实取样路径。构造等平均极性但分层不同的输入 | 确认是否访问不可达层。纯粗筛与最终决策分开记录，不把阈值当共存解 |
| R37 改 | R36、R35 | 仅对已复现的跨层取样问题，按已有分层结果限制可达量，先取单层，明确允许后才继续下一层 | 上层耗尽、换密度顺序、空层与容量不足均测试。需新相平衡算法时交 H3 |
| R38 测 | R32 | 在 LiquidReaction.advance、LiquidFieldTicker 的导热、松弛、蒸发、铺展、反应各阶段取测试侧差额 | 调换遍历顺序与镜像布局，区分物理边界差异和数值顺序偏差。保留错误发生的首个阶段 |
| R39 拆 | R38 | 逐个分离已有反应计量、输入适配和结果投影。整数 ReactionEnvironment.contents 保持兼容，分数 mol 从带单位的实际库存读取 | 3 mol A、2 mol B 按 2A+B→A₂B 最多推进 1.5 mol。加入产物容量限制需另开行为切片，耦合争用交 H3 |
| R40 测 | R32 | 对气相、密封容器与有限液体的交接跑 L24，对照 HeatLedger、ContentLedger 和实际持有者 | 分压按自由体积派生，热量来源清楚，未启用相变不冒充已支持饱和约束 |

### E. 把现有玩法工作接到新边界

以下各行逐个执行已有 L 任务，复用 [十系统实验](MC_INTEGRATION.md#play-guide)和 [L 任务原验收](SYSTEM_REVIEW.md)。先用一条真实路径证明接口合理，再推广。每个新增功能与重构拆开评审。没有对应的实际入口时先做只读对照，不新增命令假装交互成功。

| 编号 | 前置 | 入口和执行顺序 | 额外验收 |
|---|---|---|---|
| R41 改 | R27、R35 | L09–L13。先做真实染色输入与返还，再做放置和破坏，最后接单容器洗脱 | 用 PLAYABILITY 的四个洗涤夹具，旧栈未知不回收。手动与快捷取出都只能结算一次 |
| R42 改 | R41 | L14–L18。FoodSystem 只投影营养。容器负责实收、移交、分份，热量由已有热过程处理 | 900 单位收支表逐步相符，壳不计营养，未完成进食不重复结算，原版炉具保留经验与燃料 |
| R43 改 | R29、R35、R39 | L19–L20。先记录每件矿物与脉石，再接熔液、合金、工具各部件和形态转换 | 同种基材跨形态保持来源。换柄不重抽刃材，升级与拆解无重复回收 |
| R44 改 | R35、R37 | L21。按单瓶、多瓶、药箭顺序接入剂量分配，保持效果投影与物种收支分开 | 一份输入不能在多瓶重复入账，剩余与返瓶可核对 |
| R45 改 | R27、R35 | L22–L23。分别迁生物采集、作物、堆肥、含水、耕地、海绵、桶。按 VI18–VI25 逐项核对原版所有权 | 雨天、撤源、破坏、湿海绵转移、旧栈无库存均有对照。缺可靠写入端就保持原版 |
| R46 拆 | R28、R35 | 将 LiquidProperties 的着色调用和 FormItem、FormBlockItem、FormBlockBehavior 的命名依赖逐个隔离。保留 codec 兼容读取 | 同样品显示不变，属性求解可在独立服务端运行。旧载荷仍能读取，动态状态无颜色回写 |
| R47 改 | R46 | L25–L27。逐个核对 LiquidFieldState、LiquidFieldRenderer、织物、料理、装备、烟花、Ponder、符记、发现和命令帮助 | 同色异源、低画质、换世界、重复预览与无权限对照。取样、倒空、层变化无旧缓存残留 |
| R48 清 | R19、R21、R22、R24、R28、R40–R47 | 删除无引用旧适配与临时桥接，核对源代码、资源引用、反射入口、存档兼容、生成脚本和文档 | 旧档读取器只有在迁移政策允许时才可删。逐条收紧 R02，保留尚未解决的例外与原因 |
| R49 测 | R48 | 执行 L28 完整回归，按包更新 ARCHITECTURE、DATAPACK 和已确认缺陷状态 | 对应 R01–R06 给出前后差分，所有跳过项都列明。未实现的玩法与未迁移的旧档不能标完成 |

<a id="expert"></a>
## 3. 强模型专单

**不预派整个模块。** 以下三类只在普通任务给出可复现反例后启用。一次只处理一个冲突，交付后由原任务继续。缺少引用、写错字段、接口拼接、样例扩充、单一数据错误、常规移动和报告整理留给普通模型。

| 专单 | 触发与最小输入 | 强模型必须交付 | 交还条件 |
|---|---|---|---|
| H1 身份与旧档 | R05、R06、R18、R29。给两份必须区分却合并的样品、最小冲突规则或旧档片段、前后字段、实际误差 | 定义等价键、角色和缺值语义，说明哪些旧信息不可恢复。需要改 schema 时给出旧读、新写、迁移失败与回退方案，只实现最小核心 | 两样品分开，等价样品仍可合并，旧值不捏造，旧档副本读写回归通过。普通模型批量迁移消费者 |
| H2 唯一提交 | R16、R35、R41、R45。给写入双方、回调时序、触发次数、最后成功写入点及失败后的实物状态 | 明确谁拥有提交权、如何防重入，画成功、拒绝、重试、恢复四条时序。必要时设计最小持久恢复记录，不能保证则明确禁用范围 | 故障注入覆盖首次写入前、两端之间、通知前和重载后，无双扣或复制。普通模型沿用同一模式接剩余目标 |
| H3 耦合数值 | R37–R40。给物种、单位、边界、时间步、竞争通道及改变顺序后的差量 | 给出容量与计量共同约束、误差界、迭代预算、失败降级和手算样例。只实现共享数值核心 | 无负库存、元素与热量收支可核对，换序及缩小步长在约定误差内，不收敛不会部分支付。普通模型补领域夹具和性能测试 |

**升级模板**。编号与调用点 → 可独立运行的最小输入 → 预期不变量 → 实际差量或调用顺序 → 已排除的普通错误 → 需要决定的唯一问题。无需把整个仓库和历史对话交给强模型。

## 4. 验收、回退与交接

- 每个切片先跑相关单测，再跑项目要求的构建、测试和冒烟。涉及世界状态跑 GameTest。游戏内共享 SavedData 的测试沿用已有隔离安排，不能清空其他测试的全局状态。涉及 MC 或 NeoForge API 先按 AGENTS.md 用 mc-ai-coding 核对 1.21.1。
- 以下命令在项目根目录逐条执行，保存每条退出状态和报告。先确认 Java 21 与对应 Gradle 任务存在。示例过滤器按任务替换。不要让失败被下一条成功命令掩盖。

```powershell
git status --short
git diff --check
java -version
.\gradlew.bat tasks --all
.\gradlew.bat test --tests "*BindingDataShapeTest" --console=plain
.\gradlew.bat test --console=plain
.\gradlew.bat build --console=plain
.\gradlew.bat runGameTestServer --console=plain
```

- 冒烟用 tools/smoke-server.ps1。脚本会删除 latest.log 并停止匹配的 Java 进程，包括命令行含 forgeserverdev 的进程。先保存日志并确认没有玩家世界或其他工作进程受影响。只在隔离环境运行，显式传当前根目录。检查日志与实际启动结果，不能只看退出码。
- 客户端视觉切片在独立测试世界运行 auto-demo。先核对当前场景入口和环境变量，再使用 runClient。记录场景、种子、视点、操作序列、服务端差量、日志与截图路径。液体至少覆盖静置、注入、稳定、取样、倒空，不能以旧截图代替当前运行。
- 纯移动和提取失败时只撤本切片，恢复原调用者，保留失败测试。数据切换失败继续用旧代，保留失败资源与日志。存档迁移只在副本验证，保留原档与旧版本信息，回退时用匹配版本读取原副本。不要用旧程序直接覆盖已迁移档。
- 交接记录至少含任务号及子项、所用基线、改动路径、前置证据、实际测试与失败数、尚未验证范围、回退点、下一可领编号。每轮只更新已有任务记录，不另建第二份缺陷清单。
