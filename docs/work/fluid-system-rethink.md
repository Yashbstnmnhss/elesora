# 流体系统重构提案：先建立自洽的液体内核，再接管原版兼容

状态：只读调查 + 架构提案，不是已实现方案。后续已锁定的决策与切片实施计划见 `docs/work/fluid-system-v1-plan.md`。基线 `HEAD 42ee08c`。未修改生产代码、数据、存档格式或测试；按用户暂停要求未运行测试/客户端/游戏。目标是把 `docs/UNIFIED-MATTER-PLAN.md` 的四个流体要求落成一个可验证的内核：①广义含水与水的派生语义；②互溶/分层/反应/溶解的同一物理逻辑与正确渲染；③可审计的守恒和持有者设计；④与原版机制的单一 owner 共存策略。

## 1. 结论：当前难点是模型冲突，不是 bug 数量

继续在 `ContentField` / `LiquidFieldManager` / `SubstanceLiquidBlockEntity` / `NativeLiquidBridge` / `Reservoir` / `InfiniteWaterSupply` 上追加补丁，会把冲突越修越深。当前实现实际同时存在五套“真相”和四套“近似物理”：

1. **持有者分裂**：同一空间位置可能由 `ContentField`（维度 `FluidCheckpoint` 内的 `cells`）、`SubstanceLiquidBlockEntity`（区块方块实体自己的 `cell`）、旧 `ReservoirHeat`（按连通体的体积/热量份额）、原版 `LiquidBlock`/`FluidState`、`WATERLOGGED` 方块状态、容器/物品组件分别持有或投影。`FluidCheckpoint` 虽然把 field/reservoir/gas/heat/environment 放进同一个维度 `SavedData`（`materialize/FluidCheckpoint.java:20-76`），但 `SubstanceLiquidBlockEntity` 在区块文件里（`SubstanceLiquidBlockEntity.java:42-81`），容器状态在 `ContainerStateSavedData`，原版方块状态又在区块里。跨文件没有统一提交点，只能靠 `LiquidJournal`、receipts、扫描、pending/displaced 队列和 bridge 分支互相补漏（`ContentField.java:73-77`、`NativeLiquidBridge.java:57-148`、`LiquidFieldManager.java:373-436`），这就是大量守恒/复制/丢失 bug 的结构性来源。
2. **状态原语自相矛盾**：`ContentCell` 同时把 `volume` 和 `moles` 当权威存储（`ContentCell.java:20-23`），但体积并非由组成推导：`add` 只按总容量截断，`remove(volume)` 按总体积比例扣所有物种，`remove(amounts)` 和 `remove(species, amount)` 按总摩尔比例改体积，反应 `project` 直接保持原体积不变（`ContentCell.java:143-195, 210-280`；`LiquidReaction.java:409-411`）。于是 `V` 与 `Σn_i·v_i` 可以任意漂移；温度/热容、层高、浓度、搬运量都建立在两个不一致的状态上。
3. **“互溶/分层/溶解/反应”不是同一个热力学模型**：
   - `LiquidLayers.miscible` 只是极性差全局阈值 `polarity_gap=0.5` 的贪心两两分组（`LiquidLayers.java:57-82, 154-162`），不是温度/组成相关的相稳定判据；`PhaseDistribution.distribute` 用 `log(volume)+exponent*log(solubility/activity)` 的人工分配公式，再用 `extraction.json` 的 `medium_fraction=0.2`、`distribution_exponent=1.0`、`equilibrium_ratio=2.0` 调行为（`PhaseDistribution.java:70-160`）。没有共同的 Gibbs 能/化学势，互溶、分配系数、溶解度各自一套启发式。
   - `Solubility.accepts` 只是“当前溶解量 × γ ≤ 总量 × s(T,p)”的放行检查（`Solubility.java:15-34`）；`LiquidFieldManager.dissolve` 先尝试加入再回滚检查（`:49-87`），没有从固相库存扣减、没有饱和析出、没有固相/液相共同的平衡求解。
   - `LiquidReaction` 只读 `fluid.json` 的成对 anchor（目前是水/熔岩），`coefficients={A:-1,B:-1,product:+1}`，而 `product` 只是把 A、B 的 counts 拼起来（`LiquidReaction.java:191-268, 419-425`）。这是特定配对规则的“拼接产物”，不是带通道、计量、条件、焓和产物相态的一般反应；产物去向也没有统一到持有者事务。
4. **广义含水被写死成“恰好单物种水”**：
   - `LiquidEntitySupport.anchoredWater` 要求 `cell.moles().size()==1` 且包含水 anchor（`:38-50`）；`ContentField.irrigates` 要求某个物种的 counts 与 `water_bucket` 完整相等，且占比达到 `mediumFraction`（`:119-130`）；`InfiniteWaterSupply` 处处要求 `moles().size()==1 && containsKey(water)`（`:40-51, 236-267`）；`LiquidFieldPayload.water` 是单一布尔（`LiquidFieldManager.java:780-782`），渲染器据此决定是否用群系水色。
   - 结果是水加一点盐/糖/药水就不是水：不灌溉、不提供水面、不参与游泳/船，渲染也不走水色；同时 `SubstanceFluidType.canSwim/canDrownIn/supportsBoating` 对所有自有液体返回全局 `FluidRules.can_swim/can_drown`（`SubstanceFluidType.java:103-114`、`fluid.json:28-29`），酸液/岩浆状液体反而按水的全局规则呼吸/游泳。`LiquidImmersion`、`LiquidEntityMixin` 又各自走一条路径。
5. **原版兼容层把“投影”和“真相”绑在一起**：`ContentCapacity.of` 只要方块有 `WATERLOGGED` 属性就按空腔给容量（`ContentCapacity.java:27-29`），但 `containedVoid`、`passable`、`WaterloggedFluidMixin`、`NaturalWaterlogged`、渲染拦截都依赖 `WATERLOGGED==true`（`ContentCapacity.java:65-72`、`LiquidFieldManager.java:143-146, 616-620`）；`clearWaterlogged` 把兼容状态改成 false 后，同一格库存仍在 field 里，但可达性/渲染/原版行为已经变了。`NativeLiquidBridge` 只把原版 source 流体按连通体迁成有限格（且只处理完整加载、有限预算、同区块或 legacy 可归属的体），其余原版流水保留，形成“原版视图 + 有限库存 + 旧储层 + 无限补给”并存，必须靠各种 `nativeOwned`、receipt、扫描和抢占规则防止重复导入（`NativeLiquidBridge.java:167-376`、`docs/systems/07-materialize.md:139-205`）。这正是“问题太多”的来源：每加一个原版交互都要判断它面对的是哪套 owner。
6. **渲染读的是派生近似而非同一物理状态**：`LiquidFieldManager.sendPlayerSnapshot` 用 `LiquidLayers`/`budgetLayers` 生成只含 `height+tint` 的层（`LiquidFieldManager.java:748-783`），物理性质多处用 `cell.mixture()` 把元素量四舍五入成至少 1 个原子的整数计数（`ContentCell.java:306-320`、`LiquidProperties.java:39-65`）；`LiquidFieldRenderer` 固定 alpha `0.55/0.75/0.78`、固定侧面 shade、16³ 空腔采样（`LiquidFieldRenderer.java:43-55, 636`）。加上 `budgetLayers` 把被隐藏层的体积按质量并入保留层（`LiquidFieldManager.java:644-688`），显示层高和逻辑层体积并没有共同保证；客户端只是只读仍然无法弥补输入模型不一致。

**建议**：把旧链标记为过渡/冻结（不再扩功能），另建一个纯计算、单 owner、事务化的液体内核；原版兼容只在边界做投影/适配，不再让原版方块状态参与库存真相。

## 2. 目标模型

### 2.1 唯一状态与派生量

**权威状态**：一个液体持有者保存 `FluidContent`：

```text
species: Map<SpeciesKey, Amount(n_i)>     // 元素/变体/结构身份，精确分数或高精度有理数/双精度统一口径
temperature: T (或 enthalpy H)            // 显式热状态，与 n_i 同一事务移动
```

不再把 `volume` 与 `moles` 作为两个独立权威字段。体积、质量、密度、相分层、颜色、粘度、蒸气压全部是派生：

- `V(n,T,P) = Σ n_i · v_i(T,P) + V_excess(x,T,P)`；v1 采用明确的 `v_i(T,P)` 加和模型（`v_i` 归 `rules`/世界快照），`V_excess` 是可选的后续项；`V` 是几何约束/视图，不是另一份账。
- 质量由物种元素计数/世界质量标定派生；能量由 `H(n,T)` 或 `T`+热容派生；压力对气体按已有 R1 派生。
- 所有转移只搬 `n_i`（和 `H`/`T`）；接受量受目标 `V_derived ≤ capacity` 约束，拒绝量留在源。反应改变 `n_i` 后 `V`、`T`（通过反应焓）自动一致，不再手工 `project` 一个旧体积。

**显示/统计不得使用整数化 `mixture()` 参与物理**：颜色、tooltip、相图取自派生视图可以截断/汇总；守恒、密度、传质、相平衡只用 `n_i` 和模型输出。`ContentCell.mixture()` 这类“把 0.001 mol 放大为 1 个原子”的结果只能留在 UI，不可再进入 `LiquidProperties`/`Solubility`/`PhaseResolver` 的物理判断。

### 2.2 统一的相平衡（互溶/分层/溶解/萃取）

建立 `LiquidEquilibrium.solve(n, T, P, rules) -> List<PhaseAllocation>`，所有相行为走同一个模型：

- **Gibbs/化学势**：每个物种有标准化学势 `μ_i^0(T,P)`（由元素/式子/相态规则/世界快照给出），混合相有 `RT Σ n_i ln x_i + G^E(x,T)`；现有 `Solubility` 的 Hildebrand/χ/Margules 交互参数是 `G^E` 的来源，不再同时维护 `polarity_gap`、`Solubility.accepts`、`PhaseDistribution.distribute` 三套判据。
- **相数/分层**：对给定的少量物种（v1 明确支持纯物质、二元、最多三元的可审计模型），最小化总 Gibbs 能/稳定性判据得到 1 个或多个液相；不同密度只决定显示和取出口的上下顺序，不决定互溶。`Miscibility.miscible` 变为派生查询（同一稳定相内是否相容），不是独立规则。
- **溶解/析出**：固体/液体接触时，平衡条件 `μ_i^液相 = μ_i^固相` 决定饱和浓度；饱和后多余部分转入固相持有者，未饱和时从固相库存按计量溶解。`LiquidFieldManager.dissolve` 的“尝试加入再 `accepts` 回滚”改为“先规划固相减少 + 液相增加 + 热量 + 体积约束，再提交”。不能再出现“可溶解但无固相来源/析出无去向”的半边账。
- **萃取/分配**：同一物种可以按化学势分到两个液相，`PhaseDistribution` 的输出就是平衡解，不再用人工 `distribution_exponent` 与 `medium_fraction` 造分配。旧参数只可作为数据先验进入活度模型；如果模型无法求解/超出支持物种数，必须显式返回 `Unevaluated/Approximate` 并拒绝依赖该结果的收益操作，而不是静默用旧启发式。
- **反应**：反应是独立的 `ReactionChannel`（反应物/产物物种、逐元素变体计量、条件、速率/平衡常数、焓变、允许的产物相态），由数据/世界规则声明，不再由 `product(A+B)` 拼接。反应和相平衡在同一步按固定顺序/收敛规则耦合：先按当前相/接触面积求可进行量，再解相平衡，再复核守恒；迭代次数和回退状态明确，不能出现顺序依赖或部分写入。反应产物按相态投到液体/气体/固体持有者，未成功接收的产物不生成（产物与消耗同一事务）。
- **热力学量**：相变/溶解/混合/反应的热效应统一进入焓收支；与环境的热交换是显式边界事务，不再用 `HeatLedger.environment` 作为差额兜底。

### 2.3 “广义含水”是派生视图，不是标签或布尔

用世界快照的水 anchor 物种 `W` 定义派生 `AqueousView.of(phase)`：

- `x_W`、水活度 `a_W = γ_W · x_W`（来自同一 `G^E`）、连续介质是否为水相、水量/浓度、盐度/溶质、温度/密度/粘度/酸碱性等物性。
- `aqueous` 判定用数据驱动的阈值/条件（如 `a_W ≥ aqueous_min` 且液相且温度在适用范围，阈值归 datapack），不写死物种名/物品名，不把“颜色像水”当水，也不把 `W` 混入所有物种。
- 纯水是 `x_W=1` 的退化情形，不是单独机制；盐水/糖水/药水溶液/汤的连续水相都可为 `AqueousView`，而油层、熔融金属、熔岩不是水相。
- 原版/玩法行为只问派生能力：灌溉（水活度/温度/量阈值，而非 `mediumFraction` 比率）、浸没/窒息/游泳/浮船（由相密度/粘度/可呼吸性/水活度等物性规则决定，不能全局 `can_swim=true`）、灭火、混凝土硬化、海绵吸收、红石/气泡柱等逐个走能力查询。具体阈值先由用户/强模型确认，不把“含水”自动等同于“可饮用”或“可灌溉”。

## 3. 守恒、持有者与事务

### 3.1 一个位置只有一个空间 owner

- 新增单一时空账本（建议 `LiquidWorld`，按维度或区域/区块 section 存稀疏 `pos -> FluidContent`），它拥有所有 `MANAGED` 位置的液体；`SubstanceLiquidBlockEntity` 不再持有 `cell`（如仍需 BE，只做投影/能力读取）；`Reservoir` 旧数据只作为 `LEGACY` 只读/迁移档案，绝不与新账本同时收费；原版 `FluidState`/`LiquidBlock`/`WATERLOGGED` 只是投影。
- 每个位置有明确状态：`NATIVE`（原版方块/流体仍是 owner，账本无条目）、`MANAGED`（账本唯一 owner，方块/流体状态由账本重建）、`LEGACY`（旧储层档案冻结，需显式迁移）。不允许“field 有条目 + BE 有 cell + 原版 source 同时存在”。跨 owner 转移必须显式迁移/事务，不能靠“先写一边再补另一边”。
- 几何容量由 `LiquidGeometry`（方块形状空腔/孔隙/材料吸收能力）计算，与 `WATERLOGGED` 布尔值解耦。`WATERLOGGED` 只是兼容投影：纯水/水相容内容可以保持原版 `true` 以换取原版水行为，非水液体不得用 `true` 冒充；渲染/碰撞/通行查询读 owner 账本与几何，不读布尔值猜测有没有液体。

### 3.2 事务与守恒不变量

- 所有操作先经纯函数 `plan`：输入源/目标内容、容量、几何接触、相平衡/反应/相变模型、参数；输出逐物种 `Δn`、左右温度/焓、体积约束、拒绝量、明确的外部源/汇（如有）。规划失败不写任何状态。
- `commit` 在同一 owner 内一次应用全部参与格；涉及多个持有者（容器物品、实体、区块 BE）时，优先在同一服务端事务边界提交；跨文件/跨维度恢复协议不能靠内存回滚宣称完成，仍需强模型定义 WAL/快照/幂等恢复。v1 可以规定“同一事务不跨不同持久化持有者”，需要跨越时拆成有 pending owner 的两笔明确转移，pending 是持有者而非 `environment` 垃圾箱。
- **守恒审计**：
  - 每物种/每元素变体：`Σ before = Σ after + 明确 sink`（开放边界/环境供给必须有事件、位置、原因、数量、事务 ID）；禁止把未接收余量写进 `ContentLedger.environment` 后继续运行，除非规则明确批准该开放边界；
  - 反应另查逐元素/变体计量原子账和焓账；相平衡查各相合计 = 总量；
  - 体积只是派生，`V(n,T)` 与几何容量在 commit 前校验；`mixture()` 等整数化只用于显示；
  - 旧 `ReservoirHeat` 不得周期 recharges/自动补差；旧余额与未能分配的差额保留为有身份的 `LEGACY` 余额，迁移是一笔可恢复的显式交易；
  - 自然世界生成/无限水/创造模式补给是外部供给，按玩家选择的策略记 `SourceReceipt`，不藏在环境差里。
- 该设计与 `UNIFIED-MATTER-PLAN` 的“每一转移有源/目的/量/能量/版本、未知不等于零、禁止补偿账”一致；也直接消除 `ContentCell` 体积漂移、`LiquidTransfer` 的部分回滚、`budgetLayers` 视觉层改逻辑体积等类型问题。

## 4. 与原版机制共存

### 4.1 边界原则

1. **未激活区域保持原版**：`NATIVE` 位置仍由原版方块/流体负责，不创建账本；首次真实交互/邻接/放置/流动触发一次性迁移（世界状态 → 一个有限 `FluidContent`，按世界快照水 anchor/当前方块 level 得到体积和物种；旧 `LEGACY` 先扣旧余额再迁移），成功后位置变为 `MANAGED` 并移除/投影原版源。大面积海洋不逐格扫描，采用区块/区域惰性激活或紧凑未激活表示，加载边界不强制加载。
2. **托管区域不使用原版扩散/无限生成**：`MANAGED` 位置的 `FluidState`/`LiquidBlock` 是投影，原版 `FlowingFluid` 不得再写库存；需要原版流体表现时通过 `Level.getFluidState` 投影/单一 `elesora:substance` 流体类型（属性按相派生），不把 `#minecraft:water` 标签贴给所有物质（保持 VI20 决策）。
3. **边界不混合 owner**：托管格邻接未迁移原版源/流水时，要么在预算内把该连通体一起迁移，要么拒绝本次跨边界写入/流动，保留原版不动；不得让原版流水和有限库存同时作为来源或重复初始化。
4. **无限水/自然海洋策略待玩家选择**：候选 A 保留原版无限水，但只在实际创建事件发生时按世界快照记外部供给；候选 B 有限水（一格一份源），自然生成按世界快照初始化；候选 C 配置模式。任何模式都不允许旧的周期 recharge 暗中补账，也不允许从每个原版源方块重复导入同一旧储层。
5. **旧 `Reservoir` 退出活跃路径**：先冻结为 `LEGACY` 只读档案（保留体积、物种、热量、代表位置、未解释差额），迁移按显式清单/日志执行；新世界不再创建旧储层。若短期无法迁移，旧储层位置按 `LEGACY` 边界拒绝与托管区域的隐式交换，而不是同时写两套账。

### 4.2 原版适配方式

优先用原版/NeoForge 接口和集中适配层，而不是把规则复制进每个 mixin：

| 原版机制 | 目标数据来源 | 共存做法（v1 优先级） |
|---|---|---|
| `FluidState`/`LiquidBlock` 流动、流体高度、船/实体浸没、声音/雾/渲染 | `LiquidWorld` + 派生相/物性 | `MANAGED` 位置投影 `FluidState`（可保留原版水外观/属性查询）或自定义 `elesora:substance` 流体类型；原版流体 tick 不再写托管格；实体/船/渲染通过固定接口读取投影，属性按相派生 |
| 水桶/空桶/瓶子/炼药锅/滴石 | 容器/物品持有者 + 相性质 | 沿用 `ContainerView`/交互事件，读写真实 `FluidContent`；一次装/倒/取样是事务；纯水且形状/容量匹配才映射原版水桶外观；不因颜色/名称猜库存 |
| `WATERLOGGED` 方块空腔 | `LiquidGeometry` 空腔容量 + `MANAGED` cell | 容量/通行/渲染读几何与账本；`WATERLOGGED` 仅作兼容投影（纯水/符合水相容规则时 true，否则 false）；自然未托管水logged仍走原版，首次交互迁移 |
| 农田灌溉/耕地湿度 | `AqueousView` 水活度/温度/量 | `FarmlandWaterManager` ticket 由含水相位置生成，移除/相变时撤销；不按完整水 counts 相等或固定 `mediumFraction` |
| 游泳/溺水/船/气泡柱/红石/灭火 | 相物性（密度/粘度/水活度/可呼吸性/腐蚀性等） | 取消全局 `canSwim/canDrown`；由位置相属性驱动 `FluidType`/实体适配；具体行为阈值归规则数据 |
| 混凝土硬化、海绵吸收、熔岩遇水、泥巴、滴水石、钓鱼等 | 相身份/属性 + 接触反应/吸收模型 | 每个入口写成薄适配器，先查 owner/相模型，再走事务；未建模的交互明确保持原版或未管理，不做半边扣账 |
| 原版配方/酿造/药水/牛奶/汤 | 容器/物品库存与配方结算 | 后续接入统一内容模型；在未接入前保留原版物品语义并标未知，不从默认 binding 伪造库存 |
| 世界存档/区块卸载/放置/活塞/爆炸 | `LiquidWorld` owner + 投影重建 | `MANAGED` 位置账本权威，载入时重建方块/流体投影并与存档核对；未托管区域原版权威；放置挤液/破坏掉落先规划容量和去向，拒绝则不改，pending 是持有者非损失 |

关键验收：纯水在未托管区域与原版行为一致；首次触碰后变为单一 owner；托管后的水/盐水/混合液不再触发原版扩散或无限水偷偷造物；所有原版入口若读取/写入液体，都能追溯到同一个持有者和同一套相物性。

## 5. 渲染与客户端边界

- 服务端只发送由权威 `FluidContent` 派生出的只读 `LiquidView`：每相体积/高度分数、物种/相态摘要、物性（密度/粘度/光学颜色/透明度/发光）、`AqueousView` 标记、版本号。客户端不反推组成、不写回、不从 `budget` 改变逻辑体积。
- 渲染器按相的实际体积与密度顺序堆叠，使用统一的光学模型决定颜色/透明度/水群系色调：只有 `AqueousView` 为真且光学模型表明水连续介质的相才叠加水色/水纹理；混合液颜色来自相组成/吸收，不从“颜色等于水”推断。水面高度、侧面/底面剔除、光照/环境遮蔽、粒子都从同一视图派生；低画质只降低细节/采样，不改变层高和库存。
- 显示预算可以在 payload 聚合/标注 `+N`，但不得像当前 `budgetLayers` 那样把未显示层的体积并入可见层当作真实层体积；物理层和 UI 预算必须分开。客户端半透明/多相纹理、窄屏 tooltip、多人同步在用户解除暂停后按视觉矩阵截图验证。

## 6. 建议的分期与小步验证

**不要先重写整个 MC 接入层**。先做纯内核与单 owner 切片，每期都有守恒/手算/游戏验证门槛（当前暂停测试，先写方案和待执行案例）：

- **P0 决策冻结**：用户/强模型确定水策略（无限/有限/模式）、相平衡 v1 支持范围（纯/二元/三元、是否允许近似回退）、跨持久化持有者事务边界、原版适配优先级；冻结旧链新功能，只保留迁移所需修复。
- **P1 纯计算内核**（无 MC 世界依赖）：`FluidContent(n_i,T)`、`VolumeModel`、`EnthalpyModel`、`Equilibrium`（互溶/分层/饱和/析出）、`ReactionChannel`、`AqueousView`。先做手算可验证的二元/三元案例和随机属性测试：每步逐元素/变体守恒、焓守恒、两相合计=总量、温度变化与饱和曲线一致；不引入旧的 `polarity_gap`、`equilibrium_ratio`、`medium_fraction` 三套阈值。
- **P2 单空间账本 + 基础输运**：`LiquidWorld`（MANAGED/NATIVE/LEGACY、几何容量与 WATERLOGGED 解耦）、重力/水位找平/接触面积、单一 plan/commit、只读投影到原版流体/方块；先只做“有限水池 + 桶装/倒 + 两格找平 + 拆支撑下落”，逐物种、体积、热量对账；旧 `ContentField`/`BE`/`Reservoir` 不参与。
- **P3 广义含水与核心原版适配**：`AqueousView` 接入灌溉、游泳/溺水/船、混凝土、海绵、灭火、水桶/炼药锅、waterlogged 投影；做成原版对照清单和开关，逐项验收“纯水/盐水/油/熔岩”行为；不把 `#minecraft:water` 贴给全部物质。
- **P4 反应/溶解/相变闭环**：固液部分溶解-饱和-析出、二元分层-萃取、水/熔岩/燃烧代表反应、气液蒸发/凝结，统一走 P1 模型与 P2 事务；旧储层/旧档迁移和新有限/无限水策略在此显式接入。
- **P5 容器/物品/食物药水与恢复协议**：牛奶/药水/汤/碗瓶壳与内容、食物/药水实例、跨区块/容器/实体/断电恢复；按 `UNIFIED-MATTER-PLAN` U2–U8 与强模型分工。

首个纵向验收建议：**石槽/玻璃槽中的水 + 可溶盐 + 不互溶油**。执行：倒入两份液体→密度/相平衡分层→投入盐观察部分溶解到饱和/析出→从点击高度取上层/下层→桶/瓶取样倒回→放置方块挤占→灌溉/游泳/船/混凝土接触→保存/重载；每一步核对逐物种 mol、元素变体、体积派生值、温度/焓、owner 唯一性和无外部补差（或明确记录外部供给）。这比继续修单个流动/渲染 bug 更能证明流体系统成立。

## 7. 需要用户/强模型先决定的事项

1. **水策略**：原版无限水与自然海洋采用 A（保留但记外部供给）/ B（有限化）/ C（可配置）哪一种？自然生成水体的初始量/粒度按世界规则如何定？
2. **“广义含水”判定**：哪些行为以水活度/水摩尔分数/相连续介质判定？灌溉、游泳、灭火、混凝土、饮用/药效是否都按同一 `AqueousView`，阈值放哪个 data 规则？
3. **相平衡 v1 范围**：是否接受“只对已声明/已建模的二元/三元体系求解，超范围明确拒绝或标 unknown”，而不是用启发式硬算全部混合物？旧 `polarity_gap`/`equilibrium_ratio`/`medium_fraction` 是否废弃？
4. **跨持有者事务**：是否接受 v1 “同一事务不跨持久化持有者 + pending 持有者”，以及 `LiquidWorld` 维度/区域存储 + 投影重建作为主方案？跨区块/实体/容器/真实断电恢复仍交强模型。
5. **原版适配优先级与例外**：是否允许为 `FluidState` 投影、`Level.getFluidState`/实体/农田/水logged 等入口增加集中 mixin/事件，同时保持“未托管区域原版不动、托管区域单一 owner”？哪些原版机制 v1 可以明确标记“暂未管理”而不做半边耦合？
6. **旧存档**：旧 `Reservoir`/`ContentField`/`SubstanceLiquidBlockEntity` 余额是否按“冻结只读档案 + 显式迁移日志”处理？迁移前允许拒绝跨边界交换吗？

在这些问题确认前，不建议继续改旧流体链的行为；可先做 P1 纯模型草案和现有调用链静态审计，避免又出现“一边修守恒、一边在旧桥接上新增 owner”。
