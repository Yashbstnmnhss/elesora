# 决策记录（讨论中）

> 状态：`已定` / `提案` / `待定`。
> 只记录讨论结论，不代表已实现；实现以 `DATAPACK.md` 的基线为准。

## 设计哲学（已定）

以 [DESIGN §0](../DESIGN.md) 的原版优先、原语组合涌现、稳定边界内程序式生成为共同准则。望远镜是复用原版特殊用途的示例，具体视觉增强仍是候选，先查原版是否已经满足需求。详见 [MC 接入](../MC_INTEGRATION.md)。

<a id="review-questions"></a>
## 2026-12-17 设计讨论队列（标明已定范围）

保留既有 M1–M7、OT、RX、VI 决策。以下选项影响实现范围，未获得确认前只准备样例、测试设计与接口讨论。

1. **染料去向，方向已定**。实际染入普通羊毛的可分离染料，应能在合适条件下洗回溶剂。扩展到实际物种留存和回收。留存率、吸附模型、存储方式和无可靠输入时的兼容细节待验证。见 [C1–C3](../BINDINGS.md#color-review)。
2. **计量范围**。建议先让有限容器内的明确物种参与定量反应，再扩到世界液体。若先覆盖所有世界格，需要先给自然来源、跨区块交接与残量找到守恒路径。两种方案都不能用一格等于一摩尔作默认换算。见 [Q1–Q3](07-materialize.md#inventory-review)。
3. **原版浸润**。建议先保持原版耕地的湿润反馈，作物实际吸收另立有库存的过程。若希望湿润本身持续耗水，要明确蒸发、排水、吸收各自的去向及玩家可观察反馈。
4. **旧存档**。沿用规则改动不自动改写旧世界的原则。需讨论无旧版读取器时的兼容方式，建议先保留原始快照、提供只读差异报告，确认后另存迁移副本。禁止将不兼容直接解释成可重建。迁移成本和支持版本范围待定。

5. **程序式烹饪，方向已定**。食物与合金、武器共用程序式生成、动态分配和原语组合。原版成品与行为作为约束和对照。厨具交互、首版工艺和数值映射为提案，见 [02](02-food.md)。F3 只说明原版加工边如何分类，不能推定一切加热都改变化学身份。F5 统一可返还外壳。F7 以当前版本是否确实具有可放置和分次消耗行为为准，旧清单中的南瓜派不再作为方块食物判据。F4、F6 不借此自动定案。

## 生物 / 植物 / 作物

2026-12-18：用户确认作物可同时支持自然授粉与人工授粉；二者应走同一兼容、遗传及守恒规则。以原版作物为入口、遗传状态与化学库存分离、逐步扩展品系的方案见 [育种设计](18-crop-breeding.md)。人工交互物品、遗传算子、数值、真实物质输入和新物种判据仍为提案，必须经版本查证与验收，不代表已经实现。

| ID | 结论 | 状态 |
|---|---|---|
| B1 | 刷怪蛋 ignore，不进 binding，不生成 | 已定 |
| B2 | 实体 biomass 只读、不存储；实体没有元素组成 | 已定 |
| B3 | mob conversion 只讨论**生物物质掉落**变化；无机掉落（红石/萤石/药水）不进生物系统 | 已定 |
| B4 | 生物物质 = `backbone`（链）× `environment`（环境）× `organ`（器官）；**器官即官能团**，不再保留独立 functional 轴；器官的 tag 仅作内部实现 | 已定 |
| B5 | 动物器官先做 4 大类：`fibrous` 毛/丝/羽、`hide` 皮/膜、`skeletal` 骨/甲、`flesh` 肉/内脏；`toxic`/`gel`/`membrane` 作为修饰 tag | 已定 |
| B10 | tooltip **不显示官能/类群 tag**；Shift 只显示 `器官 · 环境` | 已定 |
| B11 | mob conversion **不做质量账**：实体没有组成原语，只记录 drops 变化与 `conversions` 条目；不追求实体级守恒，只要不打破全局守恒 | 已定 |
| B12 | `entity_trace` 更名为中性的 `trace`；实际元素由器官 tag 决定 | 已定 |
| B13 | 生物环境 = `category` + 维度（从原版数据推导）；`mobs/<id>.json` 只覆盖例外 | 已定 |
| B14 | `backbone` 数量（small/medium/large = 1/2/3）按实体/物品体量（hitbox 或 tag）派生 | 已定 |
| B15 | 每个 biomass 物品恰好命中一个器官（审计强制） | 已定 |
| B16 | 凡明显来自生物的实体掉落都进 biology 来源链：能命中器官的按器官，其余记 `trace`；无机掉落（红石/萤石/药水等）不进（见 B3） | 已定 |
| B17 | 侵染痕迹不区分物种，只表示“有生物痕迹” | 已定 |
| B18 | 直接农作物属于 biology 的子子系统（植物器官）；加工后的食物（奶/蜂蜜/蛋等）归 food | 已定 |
| B6 | 环境是**组成因子**（role + count），不是纯 observable；aquatic→solvent、nether→thermal | 已定 |
| B7 | 植物同模型，器官轴：`root/stem/wood/leaf/fruit/seed/flower`；真菌独立 `kingdom=fungus`（器官仍用 stem/fruit） | 已定 |
| B8 | 植物环境用显式数据字段（aquatic/arid/cold/nether/end），不从群系推导 | 已定 |
| B9 | 痕迹复用类群元素（蠹虫=skeletal/chitin），不单独造 trace 元素 | 提案 |
| C1 | 生长 = `seed + soil + medium → produce + byproduct`；介质（空气/水/养分）**算输入**，从而保住“计数不超” | 已定 |
| C2 | 骨粉 = 纯催化剂：只推进阶段、被消耗，**不改变作物组成** | 已定（骨粉是否带同位素标记、是否来自耕地，以后再议） |
| C3 | 堆肥 = 分解关系 + `mineral` 介质：`7×organic + mineral → bone_meal`，支撑 ⊆ 有机物 ∪ 矿物 | 已定 |
| C4 | 堆肥桶是方块，组成由配方 7 台阶推导；8 个 level 是 blockstate 属性，不是元素 | 已定（堆肥桶属原版反应容器，改行为需另议） |
| C5 | 生长/堆肥概率走 `values/` number provider；堆肥成员优先从 `ComposterBlock.COMPOSTABLES` 生成，JSON 只覆盖 | 已定 |
| C6 | 作物 blockstate 阶段不参与组成 | 已定 |
| C7 | 原先“同器官同环境 → 同式、物种只是器官/环境/王国视图”仅保留为历史材料分类近似，不能决定生物物种、品系、基因型或化学身份；器官、环境和王国只提供材料生成的约束/先验。实际组成由世界求解和可追溯物质状态决定 | 已修订；育种模型见 [18](18-crop-breeding.md) |
| C8 | 树场与作物共用同一条生长关系（sapling → log + leaves，苹果为副产物） | 已定 |
| C9 | 堆肥桶是原版反应容器；是否改其行为（事件/BlockEntity/mixin）单独讨论，默认不改 | 押后 |
| L1 | 分层：A 纯描述（当前）→ B 最小内容（新增载体物品）→ C 行为层（改原版方块）；默认先 A，C 默认关闭 | 已定 |
| L2 | 新增物品只做“加法”：走现有 `sources/reactions/tags/recipes`，不改原版类 | 提案 |

## 食物（下一轮讨论）

| ID | 议题 | 状态 |
|---|---|---|
| F1 | 营养与饱和度是两个量：营养 observable + 单独 `values/food_saturation` | 已定 |
| F2 | 食用效果从 `DataComponents.FOOD` 的 `effects` 生成（原版 effect 数据）；元素 tag 只用于 toxic/antidote | 已定 |
| F3 | 烹饪沿用 `RecipeGraph`（smelting）；烹饪**不是 `VARIANT`**，它改变组成，得到独立物质（STATE 标记） | 已定 |
| F4 | 金苹果/金胡萝卜：`COMPOSITE`（涂层）还是 `STATE` | 待定 |
| F5 | 炖菜/牛奶/蜂蜜瓶：`CONTENT`（shell ⊕ content，返还容器） | 已定 |
| F6 | eat time / 堆叠数：observable 还是 property | 待定 |
| F0 | 食物讨论暂缓解除（2026-12-14 已拷问 F1–F5）；F4/F6 保留待定 | 已定 |
| F7 | 方块食物（按放置与分次消耗行为识别）只走 block properties，不进 food 系统 | 已定 |
| F8 | 食用效果的概率保留原版 `probability` 作为权重 | 已定 |
| F9 | 营养/饱和度是 observable，不是组成；不额外加“营养元素” | 已定 |
| F10 | 毒/解药用 `toxic`/`antidote` tag 拮抗 | 已定 |

| ID | 结论 | 状态 |
|---|---|---|
| P1 | 药水物品 = `COMPOSITE(容器, 内容物)`；容器与内容可分离 | 已定 |
| P2 | 内容物 = `MIXTURE`：溶剂/骨架/官能/修饰按**比例**记录，不是化合物、不固定配比 | 已定 |
| P3 | 物品式 = 容器支撑 ∪ 混合物支撑；混合物组分并集 ⊆ 原料并集 | 已定 |
| P4 | duration 由骨架比例、amplifier 由官能比例决定；浓度 observable 与组成预测互校 | 提案 |
| P5 | 喷溅/滞留 = 容器+内容+推进/气溶胶；药水箭 = 箭+内容物（无瓶） | 提案 |
| P6 | 混合物用整数 `parts` 配比，归一化；`duration ∝ 骨架`、`amplifier ∝ 官能` | 提案 |
| P7 | 效果由 `tag→effect` 规则预测，并与 `Potion` 注册表做一致性审计 | 提案 |
| P8 | 反转 = 替换官能组分，替换元素由反转剂输入提供 | 提案 |
| P9 | 键 `(potionId, form)`，新增 `PotionBinding`，不改核心 `CompositionStore` | 提案 |
| P10 | 配比用整数 `parts` 并归一化；内层内容物身份 = `Bundle`（混合体系 = 无键多组分），`Formulation` 只作 `medium/actives` 的 domain 投影，不另存 | 已定 |
| P11 | 浓度由 `parts` 派生（视图），不独立存储 | 已定 |
| P12 | 反转 = 替换官能组分（P8 延续）：反转剂提供替换用的官能组分；不保留原官能加标记（标记不是组分，会成第二真相） | 已定 |
| P13 | tooltip 默认只显示摘要，Shift 显示混合物配比（与 FMT2 一致） | 已定 |
| P14 | 效果预测 + 与原版 `Potion` 注册表的一致性审计作为验收项；偏差只 WARN，不拒绝加载——原版药水只是可能组合的子集，我们鼓励更大的组合空间 | 已定 |
| P15 | 药水箭时长由 `parts` 归一化自然得到（`count: 8` 进数据），不写特判乘子 | 已定 |
| P16 | 烈焰粉是燃料，不是药水组分；其消耗可计入酿造台热账，不进入药水组成 | 已定 |
| P17 | 官能 tag → 效果映射放 datapack（`rules/potion_content.json` 或 `binding/conversion__`），代码只读标签 | 已定 |

## 烟花

| ID | 结论 | 状态 |
|---|---|---|
| FW1 | 星 = `COMPOSITE(火药, 染料, 形状修饰)`；火箭 = `COMPOSITE(纸, 火药, 星)` | 提案 |
| FW2 | 颜色/褪色走 `Tint` observable，不造颜色元素 | 提案 |
| FW3 | flight 由火药 parts 约束的 metadata，非元素 | 提案 |
| FW4 | 花型程序化：参数（symmetry/energy/cohesion/dispersion/layers/colors/trail）→ 生成器（sphere/ring/star/burst/spiral/shell） | 提案 |
| FW5 | seed = 组成哈希，保证同组成同花型 | 已定 |
| FW6 | 原版 5 花型作为预设，模组形状物品通过 tag 参与 | 提案 |
| FW7 | 服务端算 `(shape, params, seed)` 并同步，客户端只渲染 | 已定 |
| FW8 | 花型 = 原版 5 预设 + 程序化生成器（先做 sphere/ring/star/burst） | 已定 |
| FW9 | 参数先 4 个（symmetry/energy/cohesion/colors），按需扩展 | 已定 |
| FW10 | 粒子上限走 config 标量：默认 `rays×layers ≤ 64`、`layers ≤ 3`、`colors ≤ 8` | 已定 |
| FW11 | 烟花用 item 级组成 + observable，不引入 `(item, data)` 键 | 已定 |
| FW12 | `trail`/`twinkle` 是 observable，由钻石/萤石 tag 派生 | 已定 |
| FW13 | `flight` 是 metadata，由火药 parts 经 `values/` 映射约束 | 已定 |

## 矿物 / 金属材料（硬约束）

| ID | 结论 | 状态 |
|---|---|---|
| M1 | 矿物/金属材料要加**地质环境**因子：生成环境（主岩/深度/维度/热）参与组成，与生物 `environment` 同构 | 已定 |
| M2 | 质量必须服从**原版硬约束**：金工具/武器“耐久低、效率高”等不能被子系统推翻；组成要能解释（并由审计校验）原版数值 | 已定 |
| M3 | 下界合金是游戏内**合金**，按合金（固定配比混合物）建模，不按普通配方拼装 | 已定 |
| M4 | 原版已有的“阶段式/片段式科学内容”是硬约束：铜氧化 4 态、铁砧 3 段、合金化流程，关系必须保留阶段顺序，不得压平 | 已定 |
| M5 | 储存方块（9 锭 ↔ 1 块）是数量关系（VARIANT），不是形状/提取；不得让求解器在环里选边 | 已定 |
| M6 | 数值一致性审计：组成推导出的耐久/速度/防御等，与原版 `Tier`/`ArmorMaterial`/组件值对照，偏差进 review | 已定（2026-12-14 确认） |
| M7 | 合金身份 = `Bundle`/`Formulation`（固定配比、组分身份保留）；`STATE` 只用于同一物质的化学状态；不新增 `ALLOY` 原语。熔融合金与溶液同构，真正合金也走混合体系 | 已定 |
| M8 | 纹饰颜色是 tint 视图（沿用现有 color 处理）；纹饰材料元素进组成 | 已定 |
| M9 | 档位影响 `MassFactor`：按材料密度派生，同体积不同材料质量不同 | 已定 |
| M10 | 附魔不进 binding 组成；归附魔子系统（结构缺陷视图） | 已定 |
| M11 | 修复 bonus 走 `values/repair_bonus` | 已定 |
| M12 | 地质环境从 worldgen 数据生成，JSON 只覆盖例外 | 已定 |
| M13 | 存储方块单向关系“块 = 锭 × 9”，禁止反向求解成环 | 已定 |

## 气体 / Materialize

| ID | 结论 | 状态 |
|---|---|---|
| G1 | 气体用稀疏 1 格节点模拟，`GasBody`（连通分量）是逻辑/渲染的整体 | 已实现 |
| G2 | 无风；只有扩散、浮力、压力 | 已实现 |
| G3 | 压力 `P = amount·R·T/volume`（`R` 取 `thermodynamics.json` 的 `gas_constant`），高压向低压传质 | 已实现 |
| G4 | 碰撞按 `getCollisionShape`：门/玻璃/台阶按形状阻挡 | 已实现 |
| G5 | 密封区不逸散；未密封气团每 tick 2% 进入大气 | 已实现 |
| G6 | 无时间衰减（`particleDecay=0`）；低于阈值只隐藏，不删质量 | 已实现 |
| G7 | 多气体颜色按质量加权混合 | 已实现 |
| G8 | 高压/轻气对实体施加限幅推力 | 已实现 |
| G9 | 相变、真空、破口喷流、元素组成 → 下一版 | 待定 |
| G10 | `gas burst`：高压节点簇，快速膨胀并对实体施力 | 已实现 |
| G11 | 粒子 alpha 可配（`gasRenderAlpha`），并随浓度/密度变化 | 已实现 |
| G12 | 逸散只在开放边界按暴露面发生；密封区不 vent | 已实现 |
| G13 | 密封判定：门/活板门/栅栏门看 `open`，台阶/楼梯/栅栏视为可漏 | 已实现 |
| G14 | 超扫描预算 = `LARGE`（大型储层），不 vent；只有真实逃逸点才 `OPEN` | 已实现 |
| G15 | 碰撞：**任何碰撞形状**都算墙（门开=无碰撞可通），先保证气体不穿容器；面级气密留后续 | 已实现 |
| G16 | 节点保存 `parts`（color→质量），扩散按组分进行；真空/节流/双气三个实验通过 | 已实现 |
| G17 | 粒子改为自定义 `GasParticle`（generic sprite + ARGB alpha），不再用 `ENTITY_EFFECT` | 已实现 |
| G18 | `throttle_cooling` 控制节流温降；默认 0.5 | 已实现 |
| G19 | `GasCompartmentGraph`：按 conductance 分舱，共用壁/嵌套/开门合并；命令 `/elesora gas rooms` | 已实现 |
| G20 | 每舱接 `ThermoSystem`（volume/T/P/contents），`P=Σamount·R·T/volume` | 已实现 |
| G21 | `GasContact` 快照：面积/压强/温度/表面材质/parts，供反应动力学 | 已实现 |
| G22 | 质量衰减新键 `gasMassDecay=0`；旧 `particleDecay` 不再读取 | 已实现 |
| G23 | 粒子位置夹取在自由格内、尺度上限 0.72，避免越过 debug 框/容器壁 | 已实现 |
| G24 | 不完整方块按面覆盖部分通过；门/活板门/栅栏门按 `open` 开关 | 已实现 |
| G25 | `gasAtmosphereVent` 默认 true：未密封才缓慢逸散，密封不 vent | 已实现 |
| G26 | 扩散速度乘气体迁移率（密度）与环境温度；节点预算 `gasNodeBudget=4096`；裁剪只丢最稀薄节点，不再搬到新注入点（修复老气体消失/变色） | 已实现 |
| G27 | 扩散系数改为 `(T/300)^1.5 / √(density/0.5)`；浮力相对 `atmosphere_density` | 已实现（垂直 ×0.6 后被 G40 取代） |
| G28 | 实体力改为节点级局部力（压力>1.6 + 开放边，限幅 0.015），不再整团推 | 已实现 |
| G29 | 气体写入 `GasSavedData`，每 200 tick/停服保存；save/load 测试通过 | 已实现 |
| G30 | debug 只画 body 包围盒 + 文本，不再为每个节点画格子 | 已实现 |
| G31 | debug 线框改为 HUD 文本；粒子带浮力漂移速度 | 已实现 |
| G32 | `GasDynamicsTest`：轻气质心上升、重气质心下降、中性气仍扩散 | 已实现 |
| G33 | 节点速度场 + 平流（压力/浮力驱动，阻尼，质量沿主轴搬运） | 已实现 |
| G34 | 客户端 gas haze：雾色/雾距离随附近气体变化 | 已实现 |
| G35 | HUD 显示 total gas + 按质量排序的 body 摘要，不再画世界线框 | 已实现 |
| G36 | 压力只在 `P>1` 时膨胀；近邻 body 合并（bbox gap≤2.5），修复碎片化 | 已实现 |
| G37 | 客户端 gas haze（雾色/雾距随局部浓度） | 已实现 |
| G38 | `GasVolumeRenderer`：服务端同步 96 个附近节点，客户端径向柔光 billboard 体积渲染 | 已实现 |
| G39 | 压力仅 `P>1` 生效；body bbox≤2.5 合并，修复碎片化 | 已实现 |
| G40 | 扩散各向同性（去掉垂直 ×0.6 偏置），湍流 `turbulence` 负责无梯度横向搅拌 | 已实现 |
| G41 | 卷吸 `entrainment`：横向质量流 ∝ 竖直速度，羽流越升越宽 | 已实现 |
| G42 | 浮力随稀释衰减（有效密度→大气），避免一直加速拉成高柱；H₂ +8.7 格 / CO₂ −6.7 格 | 已实现 |
| G43 | 开放边界稀疏化 + 临界浓度加速消散（`boundary_vent_rate/critical_amount`），开放气团最终消失，密封区不流失 | 已实现 |
| G44 | 体积渲染改用原版营火烟 sprite `big_smoke_0..11`，按格子哈希选帧 + 抖动；客户端 alpha/size 逐帧指数平滑，消除频闪 | 已实现 |
| G45 | 气体参考表 `GasReference` 仅用于 `/elesora gas species` 与 `/elesora gas compare` 调试，不参与物理、不新增注册表 | 已实现 |

## 显示 / 化学式

| ID | 结论 | 状态 |
|---|---|---|
| FMT1 | 化学式表示随 domain profile 细化：大计数（有机链）如何显示、是否分组/压缩/下标，留到 scale 落地后再定 | 待定 |
| FMT2 | tooltip 默认只显示“可读摘要”，完整式/配比放 Shift 或引导书 | 提案 |

## 液体 / Materialize（2026-12-13）

| ID | 结论 | 状态 |
|---|---|---|
| LQ1 | 液体原语只有 `volume + n_i`；分层是 `LiquidLayers` 派生视图，不落存档、不参与身份 | 已实现 |
| LQ2 | 互溶判据 = 极性差 ≤ `mixing.polarity_gap`（密度只决定层序）；反应锚按相邻层界面触发 | 已实现（2026-12-15 由密度改极性） |
| LQ3 | `mix` 只转移，不再 `stack`；不互溶液体同格后自然派生分层 | 已实现 |
| LQ4 | 方块放入液体触发 `spill`，挤不下记环境损失并 debug 记录 | 已实现 |
| LQ5 | 固体内容容量 = φ（`PorosityRules`，由结构+组成涌现）；opaque 方块 φ=0 | 已实现 |
| LQ6 | 海绵 = 高容量固体 content，数据 `binding/absorbent/<id>.json`；吸/挤守恒 | 已实现 |
| LQ7 | 通用载体 = `elesora:compound_sample`（`COMPOSITION` 组件）；`vial` 不再进入新路径 | 已实现 |
| LQ8 | 分层取液按点击局部 Y 选层，量不足按层序继续取 | 已实现 |
| LQ9 | reservoir 惰性读取：自然水/岩浆按世界纯相读，不逐格记账 | 已实现 |
| LQ10 | reservoir 容量/回灌/取液扣热已实现（LQ16–LQ19）；“围起来转有限系统（A2/A3）”仍押后 | 部分实现 |
| LQ11 | 温度进 `ContentCell`，随 cell 存档；旧存档缺省 300K | 已实现 |
| LQ12 | 热容 = mass × 相态系数 × (1 + energy_scale × 元素能焓)；cell 热容 = Σ n_i·c_i | 已实现 |
| LQ13 | 混合温度按热容加权；`add/remove/takeLayer/mix/spill` 保留温度 | 已实现 |
| LQ14 | cell 温度每 tick 向环境温度松弛；`LiquidProperties` 用 cell 温度决定 hot 档 | 已实现 |
| LQ15 | 相邻 cell 按 `C_a·C_b/(C_a+C_b)` 交换热量，`Σ C·T` 守恒；`HeatRules.conduction` 可调 | 已实现 |
| LQ16 | reservoir 存 `heat/volume/base_volume/base_temperature/heat_capacity/recharge`；取液扣热、传导扣/加热 | 已实现 |
| LQ17 | reservoir 每 tick 按 `recharge` 把 volume/温度拉回 base；参数进 `rules/reservoir.json` | 已实现 |
| LQ18 | reservoir 状态按连通体（有界 BFS + large 兜底）分 key，取液/传导只影响该体 | 已实现 |
| LQ19 | `HeatLedger` 汇总 cells/gas/reservoirs/latent；相变加减 latent | 已实现 |
| LQ20 | 相变前后 `balanceSensible` 把 cells+gas 的变化写回 latent，`HeatLedger` 总账守恒；gas 热按 species 级 `HeatCapacity(..., "gas")` 计算 | 已实现 |
| LQ21 | reservoir 状态存可变 `CompositionData`；取液缩放计数，注入按体积混合；只影响连通体 | 已实现 |
| LQ22 | reservoir 组成为 species 级 `Map<CompositionData,Double>`；取液按 `DOMINANT/POLAR/NONPOLAR` 选择性扣 species | 已实现 |
| LQ23 | `POLAR/NONPOLAR` 走 `Solubility`（tanh 归一极性 + 内聚惩罚 + `exp(−ΔG/RT)`）；系数进 `rules/reservoir.json` | 已实现 |
| LQ35 | 选择性取液打分 = `fraction × solubility(medium)`；极性介质/非极性介质各自一套 | 已实现 |
| LQ36 | 介质极性 = `(Σ fraction_i·p_norm_i + target)/2`；主导组分在 POLAR/NONPOLAR 中被排除 | 已实现 |
| LQ37 | 活度系数：`χ_ij = interaction·(p_i−p_j)²`，`γ_i = exp(Σ_j χ_ij·x_j²)`，打分 `x_i·s_i/γ_i` | 已实现 |
| LQ38 | `pairs` 覆盖匹配顺序：`a_species/b_species`（period/group，跨种子稳定）→ `a/b`（element 计数表）→ `a_formula/b_formula` | 已实现 |
| LQ39 | `ReservoirHeat.representatives` 写入 `SavedData`（`representative` 字段），重启后无需首次访问即可 prune | 已实现 |
| LQ40 | 分区 flood 用 section 坐标 ±1 步进 + 16×16 共享面检测（两侧都要有流体）；索引改为 `SectionUnionFind`（每维度每 fluid），按 section 打戳，无数量上限 | 已实现 |
| LQ41 | χ 有温度依赖：`χ(T) = χ·(chi_temperature/T + chi_entropy)`，焓项 1/T + 熵项常数；`chi_temperature`/`chi_entropy` 进 datapack | 已实现 |
| LQ42 | `SpeciesKey` 用 period/group/variant/count 描述元素，运行时按当前 `ElementTable` 解析，datapack 不再绑定世界种子索引 | 已实现 |
| LQ43 | 三元项 `ternary·Σ_{j<k}(p_i−p_j)(p_i−p_k)x_jx_k`，默认 0（关闭时行为不变），<3 组分不生效 | 已实现 |
| LQ44 | 旧存档缺 `representative` 时 `load` 从 key 反推（anchor 反序列化 / `body:` 取 section 基址）；body key 判定失败先扫 section 找真实流体点再回写 | 已实现 |
| LQ45 | χ 默认由 Hildebrand 推导：`δ_e = sqrt(cohesion·energy / (10+2·cohesion))`（无权重），`χ_ij = V·(Δδ)²/(R·T)`；`molar_volume=0` 退回极性式；`pairs` 仅作 anchor | 已实现 |
| LQ51 | `ReservoirRules.warnings` 在 reload 时对只用元素索引/ formula 的 `pairs` 条目打 WARN，提示改用 `a_species`/`b_species` | 已实现 |
| LQ46 | `SpeciesKey` 同槽位歧义用二分匹配（增广路）代替组合枚举，无 64 候选上限 | 已实现 |
| LQ47 | `LiquidCellArchive` 按位置存 BE 液体 `C·T`；`report` 只对未加载区块计入，`onRemove` 清除 | 已实现 |
| LQ48 | `SectionUnionFind` 索引按 section 打戳（`STALE_TICKS`），位置缓存也带时间戳；只有方块变更/启动全量失效，ticker 不再每 20 tick 清空 | 已实现 |
| LQ49 | 档案对账：`onLoad` 覆盖本格数值；`reconcile` 每 200 tick 删除「已加载但无 BE」条目并修正不一致值 | 已实现 |
| LQ50 | `floodCount()/resetFloodCount()` 为测试暴露 flood 次数；`bodyIndexIsReusedWithinStaleTicks` 证明窗口内复用、`clear()` 后重算 | 已实现 |
| LQ52 | 索引失效：`BlockEvent.NeighborNotifyEvent` + 每 section 内容哈希（缓存命中前校验）+ `STALE_TICKS=20` | 已实现 |
| LQ24 | `PhaseResolver` 按 body 温度 + 取样点本地气压给 species 标相；`extractLiquid/Gas/Solid` 分开入口 | 已实现 |
| LQ25 | 相态过滤的默认入口仍用标准压力；`Reservoir.extract*` 注入 body 平均压力 | 已实现 |
| LQ26 | `ReservoirBody` 缓存成员/bbox；平均压力 = avg(gasP + column_pressure·depth)，`column_pressure` 进 data | 已实现 |
| LQ27 | 超预算 body 先按 16³ 分区收集，再用有界 flood（≤64 分区）+ 并查集合并成逻辑体，key = `fluid\|body:<root>`；分区只是索引，状态按合并体共享 | 已实现 |
| LQ28 | `ReservoirBody` 缓存每 20 tick 清一次（另有方块放置/破坏/启动时清空），避免流体流动后 key 过期 | 已实现 |
| LQ29 | `HeatLedger` 增加 `environment` 项；环境松弛/回灌按 `−Δ(C·T)` 入账，一次 tick 总量守恒 | 已实现 |
| LQ30 | `cells` 覆盖 `ContentField` + 已加载 `SubstanceLiquidBlockEntity`（`LiquidCellIndex`）；未加载区块不计 | 已实现 |
| LQ31 | 入液混合权重乘摩尔数（`C_species × moles`）；`equalize` 传入来源温度 | 已实现 |
| LQ32 | `ReservoirHeat` 每 key 记代表位置；`prune` 校验流体是否仍在（未加载跳过），消失则移除状态并把残余 `heat` 记入 `environment` | 已实现 |
| LQ33 | `spread` 的液体→真实流体交接在同一 tick 内完成（`setCell`），BE 缺失/亚原子份用 `restore` 退回 | 已实现 |
| LQ34 | `ContentCapacity.of` 对 `SubstanceLiquidBlock` 返回 0，禁止格子账本与 BE 内容重复记同一格 | 已实现 |

## 展示 / Ponder（2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| PD1 | 文本展示分三层：① `translatable` + 派生参数 + `Style`（颜色取 palette 规则、hover 读数、click 开详情）；② 自定义 `Component` 可实现（`Component` 是接口），但 `ComponentContents.type()` 需要 `MapCodec+id`，自定义 contents 无 codec，**不得进网络/NBT/存档**；③ `TooltipComponent`/`ClientTooltipComponent` 是 NeoForge 官方扩展点，画组成条/层色块/`?` 的正路 | 已实现 v1（① 除“click 开详情”外落地；② 未使用；③ `CompositionBar` + `ClientCompositionBar`） |
| PD2 | 服务端只发原语数据，富文本客户端拼；未知字段显示 `?`。符合 R6（渲染只读）与"视图不得成为第二真相" | 已实现 v1（`ElementTablePayload` 发元素表原语；`BindingSnapshotPayload.Entry.counts` 发组成计数；颜色/文本客户端算） |
| PD3 | Ponder 定位 = **机制展示**（可选 presentation 方向），不是内容答案源；只讲判据、边界条件和操作，绝不讲具体产物或本存档组成，避免与发现系统剧透冲突 | 提案 |
| PD4 | Ponder 1.21.1 依赖坐标 `net.createmod.ponder:Ponder-NeoForge-1.21.1:${ponder_version}`，maven `https://maven.createmod.net`；Create 6.0 起为独立库、随 Create jar 发。场景 = 目标组件 + NBT schematic + `PonderStoryBoard`；schematic 打包进 jar，**不能 `/reload`**，按客户端展示资产处理（AGENTS §7 允许 client assets） | 已实现（`ponder_version=1.0.69`，compileOnly + localRuntime；schematic `assets/elesora/ponder/layered_liquids.nbt`） |
| PD5 | 已核实 API：`PonderIndex.addPlugin(PonderPlugin)`；`PonderPlugin` 钩子 `registerScenes/registerTags/registerSharedText/onPonderLevelRestore/indexExclusions`；`SceneBuilder` 的 `title/addInstruction/idle/rotateCameraY/关键帧`；`OverlayInstructions.showText/showOutlineWithText/showLine`；`WorldInstructions.modifyBlockEntityNBT/modifyBlockEntity/setBlock`。→ 可在场景内注入 `ContentCell` 快照，驱动 `LiquidFieldRenderer` 画出派生层 | 已核实（1.0.69 jar `javap` 复核）；`registerScenes` 已接，`layered_liquids` 场景已实现 |
| PD6 | Ponder 必须软依赖：`neoforge.mods.toml` 声明 optional dependency + compat 类隔离，仅 `ModList.isLoaded("ponder")` 为真时反射加载，避免 `NoClassDefFoundError` | 已实现（optional `ponder` 依赖；`PonderCompat` 先判 `ModList`，未加载不触碰 Ponder 类） |
| PD7 | 待定三项：① 入口挂 `ContentDisplayBlock` 还是 `compound_sample`；② 场景快照用固定演示数据（推荐——教学讲规律不讲本存档答案）还是当前世界 SavedData；③ PD6 的软依赖边界是否认可 | 已定：① `content_display`（新增同 id BlockItem）；② 固定演示；③ 软依赖边界采纳 |
| PD8 | 元素表同步：`ElementTablePayload` 在登录/`/reload` 发完整 `ElementTable`（含 symbol/key/tags/轴/同位素）；客户端 `ElementTableState` 单例；`ElebookScreen` 优先用同步表，缺失才按种子本地重算 | 已实现 |
| PD9 | 组成条：`CompositionBar implements TooltipComponent` 由 `RenderTooltipEvent.GatherComponents` 注入（无 mixin），`ClientCompositionBar` 画按原子分数分段的色条；未知元素段灰色 + `?`；组成来源优先栈上 `COMPOSITION`，否则用快照 `counts` | 已实现 |
| PD10 | 点击动作：v1 用 `ClickEvent.Action.COPY_TO_CLIPBOARD` 复制纯 ASCII 式子；"点击打开详情页"需要独立详情界面，押后到 elebook 整合 | 已实现（copy）/ 押后（open） |
| PD11 | 详情行：质量/体积/熔点/沸点显示 1 位小数，hover 显示 4 位原始值；相态用 palette 相色，缺失显示 `?`；未绑定但带 `COMPOSITION` 的载体（`compound_sample`）也显示式子与组成条 | 已实现 |
| PD12 | 液体分层色块：`LiquidLayerChips` 作为 `TooltipComponent`，由 `LiquidLayerTooltip.of(ElementTable, ContentCell)` 经 `LiquidLayers` 生成（按层体积占比、层主导物种 tint、密度降序）；只在按住 Shift 的 tooltip 出现，不画世界内色条 | 已实现 |
| PD13 | 客户端可复现证据：`ELESORA_TEXT_SCENE=1` 用真实 tooltip 管线渲染式子/组成条/层块并截图 `text_scene.png`；`ELESORA_LIQUID_SCENE=1` 截图 `liquid_scene_a/b.png`；`ELESORA_SCENE_EXIT=1` 自动退出。仅客户端、环境变量开启，不进存档/网络 | 已实现 |
| PD14 | 首个 Ponder 机制场景 `elesora:layered_liquids`：入口 `elesora:content_display`（新增 BlockItem），schematic 9×5×9 玻璃槽 + 棕色/青色两层；`showBasePlate` 只显示 y=0 底板，必须 `showSection` 才显示槽体；`PonderScene.begin()` 会重置兴趣点，固定在场景指令里设置 | 已实现 |
| PD15 | GameTest 隔离：`ambientRelaxConservesLedger` 会累加 `run/world` 里持久化的 `LiquidCellArchive` 残留热（可达 1e21），导致浮点比较恒等；测试前 `LiquidCellIndex.clear()` + `LiquidCellArchive.clear(level)`，并新增清理入口 | 已实现（隔离修复） |
| PD16 | 组成形式 → 渲染模式统一：`SubstanceView.Form` 判定 `COMPOUND / MIXTURE / COMPOSITE`；`SegmentBar` 统一分段条，`ClientSegmentBar` 一套渲染；条顺序 COMPOUND=`CompositionBar`，MIXTURE=`LiquidLayerChips→CompositionBar`，COMPOSITE=`PartsBar→CompositionBar`；单元素不画条；详情页用原版 tooltip 背景并显示形式标签 | 已实现 |
| PD17 | 真实载体数据：新增 `elesora:content_cell` DataComponent（`ContentCell.CODEC` + `STREAM_CODEC`），`compound_sample` 取样/倒回携带 volume/species moles/temperature；tooltip 层条用真实 cell；`DetailsHint` → `TooltipClickHandler` → `SubstanceDetailsScreen`，详情页复用原版 tooltip 管线与背景 | 已实现 |
| PD18 | Ponder 第二场景与标签：`sample_carrier`（`compound_sample` 入口，复用 `layered_liquids` schematic）讲样本保存/倒回；`elesora:fluids` 标签 `addToIndex`、`addTagToComponent` 绑定两个入口；`ELESORA_PONDER_SAMPLE` / `ELESORA_PONDER_INDEX` / `ELESORA_PONDER_TAG` 可复现截图 | 已实现 |
| PD19 | 载体统一：`LiquidCarrier.pour(level,pos,stack)` 主路径只读 `content_cell`；旧 composition-only 栈在倒回时迁移成 `ContentCell`；`VialItem`/`CompoundSampleItem` 共用该入口；`SubstanceLiquidBlock.pickupBlock` 同步写 `content_cell`；新增 GameTest `legacyCompositionStackMigratesOnPour` 与 `legacyVialUseOnMigratesAndPours`（直接调 `VialItem.useOn`） | 已实现 |
| PD20 | 标签关联条目收口：`TagBuilder.item(elebook, true, false)` 只设图标不设 main item，`addTagToComponent` 只绑定 `content_display` / `compound_sample`；`ponder_tag.png` 恰好两个条目 | 已实现 |
| PD21 | Ponder 多场景与排序：`content_display` 下新增 `content_cell_contract`（cell=V+moles+T、bar 是视图），`orderAfter(elesora:layered_liquids)`；`ELESORA_PONDER_INDEX` 日志输出 `content_display -> [layered_liquids, content_cell_contract]` 验证顺序 | 已实现 |
| PD22 | 章节/封面调研：Ponder 1.0.69 `PonderChapter.of(ResourceLocation)` 返回 `null`，`PonderChapterRegistry.addChapter` 包私有，`PonderIndex` 无章节访问；不伪造 API，改用 `PonderTag` + `StoryBoardEntry.orderAfter` 分组/排序 | 暂缓（等 Ponder 升级后重新评估；不引入反射/内部 API） |
| PD23 | demo 干净截图：`ProbeOptions` 在探针内临时关闭 `advancedItemTooltips`，退出前恢复；`SampleTooltipProbe` / `PonderSceneProbe` / `TextSceneProbe` 共用；`indexExclusions` 只保留 `elesora` 条目 | 已实现 |
| PD24 | 第四个机制场景 `sample_round_trip`（`compound_sample`，`orderAfter(elesora:sample_carrier)`）：样本往返恢复物种、密度分组重建层序；`ELESORA_PONDER_ROUNDTRIP` 用 `mouseScrolled(+1)` 翻到第二场景并截图 | 已实现 |


> 2026-12-14 第二轮：文本层 v1 与 Ponder 软依赖已实现（PD1/PD2/PD4–PD6/PD8–PD11）；Ponder 场景绑定后续已实现（PD14/PD18/PD21/PD24）。

## 模糊点统一处理（核心引擎，2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| OT1 | `Phase` 词汇是原语，某格/某物质的相赋值由 `T/P/规则` 派生（`PhaseResolver` 是视图），消除 §4 与 `PhaseResolver` 的表面冲突 | 已定 |
| OT2 | `COMPOSITE` 的角色属于身份原语；`Formulation` 的 `medium/actives` 角色由摩尔分数派生。两者不得混用 | 已定 |
| OT3 | 命名约定（`ONTOLOGY.md` §7）是评审约定，不自动强制；架构测试落地后升级为硬约束 | 已定 |
| OT4 | 大气来源起步 = 模型 A（无限汇、无组成）；接口为模型 B（每存档生成组成）预留。对应 `BINDINGS.md §14` 开放问题 3 | 已定 |
| OT5 | 化学反应在物质级求解；family 只是视图/规则复用，不作为反应身份。对应开放问题 4 | 已定 |
| OT6 | 约束违反默认 `flag`（记录并打标签，如 `nonSynthesis`），不静默 `reject`；解析失败/身份破坏等硬错误才拒绝。对应开放问题 5 | 已定 |
| OT7 | `generated` 的唯一路径 = `data/elesora/binding/generated/`（AGENTS §10：binding 下的 type 前缀，不新增顶层目录）；`DATAPACK.md`/`bindings/README.md` 的旧路径需同步 | 已定 |
| OT8 | 活度模型沿用 regular-solution 形式：`ΔG_mix = RT·Σ x ln x + Ω·x(1−x)`，`Ω` 由极性差派生。二元判据：spinodal `Ω = RT/(2x(1−x))`（临界 `Ω_c = 2RT`）；binodal 由 `μ_i` 相等求解（对称情形 `ln(x/(1−x)) + Ω(1−2x)/RT = 0`）。`ΔG_mix > 0` 只称“倾向分相”，不称 binodal | 提案（数学已核对：Atlas of Engineering《Common Tangents and Phase-Equilibrium Free Energy》，`g''=1/(x(1−x))−2χ`、`x±=(1±√(1−2/χ))/2`、临界 `χ=2`） |

> 2026-12-14 第三轮：OT1–OT7 由既有规则/文档直接确定；OT8 是提案。剩余不可确定项已集中为主对话中的问题清单（属性轴、反向模型、容差、两套压力模型、`S_mix` owner、`generated` 文档同步、`ONTOLOGY.md` 并入 `AGENTS.md` 与否）。

| ID | 结论 | 状态 |
|---|---|---|
| OT9 | 压力的唯一真相 = 热力学标准（`ThermoRules.gasConstant`，`rules/thermodynamics.json`）。`GasRules` 不再有 `pressureScale` 字段，气体引擎（`GasGrid`/`GasCompartmentGraph`）与 `ThermoSystem` 一律直接读 `ThermoHolder.get().gasConstant()`；`rules/gas.json` 只留 `ambient_pressure` 边界条件 | 已实现 |
| OT10 | `S_mix`/`μ` 的归属 = 方案 B：L0 只出纯算子（理想混合熵、活度修正、`μ_i`、`ΔG_mix`、Gibbs–Duhem 一致性）；L1 给 `x_i` 与“无键多组分才适用”并缓存；L2/L4 只消费 `Δμ` | 已定 |
| OT11 | 属性轴先最小集 `density/opacity/lubricity`，按实际消费者需要再扩展，不一次加满 | 已定 |
| OT12 | 反向模型两种都可接受；默认线性加权 + 少量阈值（文档既有倾向），不作为硬约束 | 已定 |
| OT13 | 容差：默认统一相对百分比，允许按维度覆盖（两种方案的并集） | 已定（若本意不是并集请纠正） |
| OT14 | 文档同步：`generated` 路径统一为 `binding/generated/`；`AGENTS.md §4` 增加指向 `ONTOLOGY.md` 的引用，不整篇并入 | 已定 |

## 待落地子系统计划（2026-12-15 重排）

> 重排依据（可核对）：`BUGS.md` 抬头记 373 单测/0、70 GameTest/70、clean build 成功；一至四节 P0/P1 已清空；`A1–A4`、`T1–T7`、`L1–L13`、`D1–D6` 均已修复删除。因此本表不再从"修缺陷"起步，而是先清 `BUGS.md §十` 的 16 条现存活项（X 系列），再进未实现子系统。
> 顺序原则：先消除双真相（`ONTOLOGY` §5），再补结构前提，最后做玩法层。

| 阶段 | 内容 | 为何在此位置 | 验收 |
|---|---|---|---|
| 0a | `X-MP1` 质量三条路径统一、`X5` `MaterialKey` 写组成、`X7` 水桶/奶桶写 L4 | 三处都是"同一事实多 owner"，会让后续所有守恒与配方校验失真 | `MassAudit` 单一入口；`bind_audit` 无 `ledgerError`；GameTest 断言质量＝账本值 |
| 0b（已完成 2026-12-15） | ~~`X1` 分相判据从密度差改成极性差（`fluid.json`）、建 `ReactionEnvironment` 接口~~ → 均已修复：`Miscibility` 只用极性差；`container/ReactionEnvironment.java` 已建，`ThermoSystem` 实现它，`ReactionContext` 通过接口取环境 | 二者分别是 §16.87 分液与 L2.5 容器实现的前置 | 已达成 |
| 0c | `X4`/`X14` Java 默认值与 datapack 双份 + `generated` 版本字段；`X15`/`X16`/`X17`/`X19` 确定性与风格 | 双真相与确定性是 R1/R3/`AGENTS §8.5` 的硬约束 | 同值不再两处；`version` 校验 WARN；顺序无关测试通过 |
| 1 | 分液/萃取两相分数分配（`DESIGN §16.87`，依赖 0b） | 你定的核心玩法，且解锁"移出产物→反应继续" | 取层前后 Σn 闭合；产物积累停住的反应排液后恢复 |
| 2 | 结构匹配器（子图同构 / motif M1–M4） | 记法 `@缩写` 与发现"M1–M4 单元"的共同前提；无它记法只能半功能 | 给定图与模式返回匹配/不匹配/部分匹配；同构判定有测试 |
| 3 | `Form`（material × form：锭/粉/块/瓶） | 物化缺 Form，`AGENTS §9` 列为未实现 | 3–4 个 form 由数据驱动，不新增注册表 |
| 4 | 容器状态持久化（`CT2`/`CT7`：BlockEntity + SavedData，身份=内部空间） | 分液/萃取要有"房间"可记忆 | 重扫失败才丢弃；重进世界状态不丢 |
| 5 | 发现系统 v1（`DV8`：察觉 + 辨认 + 手册；`DV2` 记法 `09-notation.md`） | 依赖 2（匹配）与 0b（可观察现象） | 观察→标注→手册闭环；未知显示 `?` |
| 6 | atmosphere 模型 B、药水/食物/烟花/生物/植物（以数据为主） | 内容层，不阻塞物理核心 | 每系统审计行 + `bind_audit` 不回退 |
| 7 | 附魔 `EN1–EN7`、命名 `NM1–NM8` 收尾 | 已定但非阻塞 | 投影与保留原版效果并存 |

> `MECHANICS_BINDING.md` 的 P1–P9 是**数据覆盖子计划**（Light/Breaking/Redstone/Sound/Oxidation 如何约束 binding），服务于上表 0c 与 6，不另立主线；两者冲突时以本表排序为准。
> deferred 项（相变、气体体积份额、atmosphere B 之前的身、研究点货币、真实流体、新 GUI）不在本表内，需要时先改 `DECISIONS.md`。

## 反应（L2，2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| RX1 | 同一反应物集合匹配多个通道时，转化量按 `rate` 归一化分配（各通道份额 = rate / Σrate） | 已定 |
| RX2 | 每 tick 转化量 = `rate × dt × 可用量`，受最小配平量与库存限制，不凭空消耗 | 已定 |
| RX3 | 勒夏特列的 `Q` 用活度 `a_i = x_i·γ_i`（气体分压除以标准压力）；与 `μ` 模型同一套（OT8/OT10） | 已定 |
| RX4 | 催化剂是封装概念，不是新原语、不设专用槽位；由机制从表面材料/溶解物种/酶等派生，净方程不含催化剂 | 已定 |
| RX5 | 守恒校验容差 = 每维绝对容差 + 统一相对容差兜底（与 OT13 一致） | 已定 |
| RX6 | 反应在容器/工作站与世界方块两处都发生；世界方块走同一引擎的开放边界模式 | 已定 |
| RX7 | 产率以摩尔记录，质量由摩尔数派生 | 已定 |
| RX8 | `μ_e` 与 pH 都是派生量：`pH = −log a_H+` 由 `μ` 模型投影，不另立原语（§15.3 已移除 standard pH） | 已定 |
| RX9 | 不设通道上限；性能靠预算/缓存/降频处理，不做通道截断。组合爆炸风险由运行期预算监控 | 已定（有性能风险，需观测） |
| RX10 | 液体反应锚点（`FluidRules.ReactionAnchor`）是**非热力学淬冷事件**：只按 Arrhenius（`ea`）驱动速率，`fraction = clamp(rate × rate_scale, 0, max_fraction)`，不做 ΔG 门控/活度商 Q（化学反应的 ΔG/Q 归 `ReactionEngine`）；产物只汽化 `vapor` 侧（默认 `a`）为同组成气相，另一侧只作接触/热源不消耗；`ea/rate_scale/max_fraction/vapor` 进 `fluid.json` | 已定 |

## 容器 / enclosure（L2.5，2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| CT1 | enclosure 身份 = 内部空间（bbox + interior 格集）；壁面方块变化不改 id（修正 `DESIGN §16.66` 的“边界方块哈希”提案） | 已定 |
| CT2 | 单格容器用 BlockEntity，多格房间用指纹 + `SavedData`；两者产出同一个 `ThermoSystem` | 已定 |
| CT3 | `ContainerKind` 的物理属性搬进 JSON（`kinds` + `blocks` 映射），删除 `purpose` 文案字段 | 已定 |
| CT4 | 破裂由壁材属性决定：部分方块可破（如玻璃类）、部分不可破（如高抗爆方块）；属性进数据，默认温和 | 已定 |
| CT5 | 槽位 = 同一 `Bundle` 的角色分区（input/fuel/output 等），不是独立账本 | 已定 |
| CT6 | 允许改原版容器行为；前提是 binding 已从配方推导，先数据化再改行为，控制破坏面 | 已定（方向，未实现） |
| CT7 | enclosure 状态保留到重扫失败才丢弃，并打日志 | 已定 |
| CT8 | 泄漏通量由 P 差驱动：`dm/dt ∝ A_leak·(P−P_amb)/√T` | 已定 |

## 发现（L5，2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| DV1 | 仪器优先复用原版物品；只有真正的新原语概念才新增物品（温度计/压强表已加入） | 已定 |
| DV2 | 阶段②“标注”语言：A 输入式（token 列表，编译为谓词）+ B 渲染式（Component，不序列化）；完整规格见 `docs/systems/09-notation.md` | 已定（NT1–NT10） |
| DV3 | 阶段③ 允许扫描残留/前后状态差，不强制慢反应 | 已定 |
| DV4 | 预测面板定位 = 工程应用（类似工业流程），不是解密游戏；`?` 只用于未测定字段，以可用性为先 | 已定 |
| DV5 | 多人共享押后；方向为可共享发现，命名甚至可投票 | 押后 |
| DV6 | 误标**不惩罚**：标注是玩家自己的记录，不做对错判定（修正 `DESIGN #10` 的“乱标惩罚”） | 已定 |
| DV7 | 发现只给信息，不门控配方/权限 | 已定 |
| DV8 | v1 范围 = ① 察觉 + ② 辨认 + 手册 | 已定 |
| NT1 | 字形先原版 Unicode，后换自定义 bitmap font | 已定 |
| NT2 | 二维结构预览 v1 就做 | 已定 |
| NT3 | `~`（构型未知）显示为灰色斜体（MC 无波浪下划线） | 已定 |
| NT4 | tooltip 默认摘要，Shift 展开（与 FMT2 一致） | 已定 |
| NT5 | 规范文本 = ASCII token 文本；唯一真相是 token 列表 | 已定 |
| NT6 | `P/N/Z` 复用现有 affinity 轴 | 已定 |
| NT7 | 未解锁 token 显示可配置（锁定剪影 / 完全隐藏） | 已定 |
| NT8 | 编辑器 = 文本行 + 调色板 | 已定 |
| NT9 | `@name` 缩写 = datapack 定义 + 玩家自定义 | 已定 |
| NT10 | 记法 v1 用途 = 发现日志 + 玩家命名 | 已定 |

## 附魔（2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| EN1 | 附魔数值由缺陷轴投影；原版数值只作兼容锚点，冲突时记日志不静默覆盖 | 已定 |
| EN2 | 效果 → 属性映射进 datapack，代码只读 | 已定 |
| EN3 | 缺陷/结构轴先做最小集：晶性/纯度/晶格序 | 已定 |
| EN4 | 先只读：不改原版附魔台行为，先做 tooltip/审计 | 已定 |
| EN5 | 附魔容量由结构派生（`f(晶性, 纯度, 晶格序)`） | 已定 |
| EN6 | 保留原版附魔效果 + 附加我们的投影信息 | 已定 |
| EN7 | 铁砧合并/砂轮祛魔沿用原版代价 + 熵记录，不另建能量账 | 已定 |

## 命名（2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| NM1 | 名字由种子生成（现状保留），同种子可复现 | 已定 |
| NM2 | 玩家可重命名，包括官能团/motif 等特征命名；覆盖存盘，底层身份不变 | 已定 |
| NM3 | 原版物品保留原版名；我们的式/组成放 tooltip | 已定 |
| NM4 | 语言支持单独立项：不同语言性质不同，可能同时涉及 assets 与 datapack；默认英语 | 待定 |
| NM5 | 物态后缀的启动预建图成本**接受**：每个世界创建时决定一次 | 已定 |
| NM6 | 音缀过滤：所有语言的真实不雅/歧义词进 `forbidden` 表 | 已定 |
| NM7 | 元素符号冲突重采样后缀（符号只是视图） | 已定 |
| NM8 | 生成名不落盘（由种子重算）；只有玩家改名覆盖进存档 | 已定 |

## 世界生成（worldgen，2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| WG1 | 元素表在 worldgen 前生成/读取；worldgen 与 gameplay 用同一份 | 已定 |
| WG2 | 矿物放置用原版 ore feature + 我们的 configured feature 数据，不重写世界生成 | 已定 |
| WG3 | 矿石组成 = `(1−g)·脉石 + g·矿物`，品位由世界规则求解 | 已定 |
| WG4 | 维度/群系用原版数据 + 物理常数投影，不新增维度 | 已定 |
| WG5 | 原版结构不动；战利品组成由 binding 解释 | 已定 |
| WG6 | worldgen 与 gameplay 读同一 `SavedData` 快照 | 已定 |
| WG7 | worldgen 的 datapack 文件用标准 `data/elesora/worldgen/`，视为平台数据；三件套规则只管 `binding/rules/preds` | 已定 |
| WG8 | 矿物方块及其物品处理归 materialize 系统，worldgen 只负责放置 | 已定 |

## 持久化 / 网络（2026-12-14）

| ID | 结论 | 状态 |
|---|---|---|
| PS1 | `SavedData` 存全部权威状态（元素表快照、bindings、液体/气体场、热账、发现进度、容器状态）；派生量一律不存 | 已定 |
| PS2 | schema 不匹配 → 保留旧快照 + WARN，不自动 reset；用显式命令重建 | 已定 |
| PS3 | 版本哈希 = `SCHEMA` + 元素表 seed + datapack 内容哈希 + recipe 指纹 | 已定 |
| PS4 | 客户端同步时机 = 登录 / `reload` / 需要时；客户端只读 | 已定 |
| PS5 | 不允许客户端→服务端写状态；客户端只发输入意图（点击/使用） | 已定 |
| PS6 | 存档格式 = `SavedData` + codec（NBT），不自造文件格式 | 已定 |
| PS7 | 开发期不写迁移：schema 变更用显式命令重建 | 已定 |
| PS8 | `setDirty` 在变更时标记，不每 tick 写盘 | 已定 |

## 液体容量口径（W9，2026-12-15）

| ID | 结论 | 状态 |
|---|---|---|
| CAP1 | 能装我们液体的方块只限四类：① 有 `WATERLOGGED` 属性的方块（容量=`FULL × voidFraction`）；② 空气/可替换（`FULL`）；③ 吸收体 `AbsorbentSpec`（其 capacity）；④ 满立方体固体（`Porosity.of(state)`）。非 waterloggable 的非满形状（炼药锅/漏斗/门/地毯/铁轨/草/雪层等）容量=0，因为其内容归原版方块实体或薄装饰，不纳入液体账本（既有测试 `partialBlockCategoriesBehaveByKind` 已固化，归类 SOLID） | 已定 |
| CAP2 | 浸润 wetness 由容量派生：`Wetting.of(state, capacity, storedVolume) = storedVolume / capacity`；无容量时才回退原版内禀视图（moisture/wet sponge/waterlogged 兼容） | 已定 |

## 规则数据单一 owner（X4，2026-12-15）

| ID | 结论 | 状态 |
|---|---|---|
| RD1 | `rules/*.json` 是物理/表现常数的唯一 owner；`GasRules`/`FluidRules`/`PorosityRules` 的 `DEFAULT` 与 codec 缺省由 `RuleDefaults` 从随包同份 JSON 解析/深合并得到，Java 不写字面默认值；运行期仍由 `RulesReloadListener` 经 `ResourceManager` 加载并支持 `/reload` | 已定 |
| RD2 | `InsulationModel` 的多孔导热系数（`gas_conductivity`、`conductivity_exponent`）归 `rules/porosity.json` → `PorosityRules`，代码只读 Holder | 已定 |
| RD3 | `binding/generated/*.json` 必须带整数 `version`，当前 `GeneratedSpec.VERSION = 1`；加载时逐条校验，不匹配仅 WARN（不回溯旧世界）；生成语义变化时递增版本 | 已定 |
| RD4 | 质量唯一入口为 `MassAudit.resolveMass(id, volumeMass)`：有账本用账本值，否则用体积质量；审计先核对 `massPathsAgree`（不一致计 `ledgerError`），再归类 `multiYield`/`convention`；`MassLedger.solve()` 求解前清空旧账本 | 已定 |

## 物化 Form（2026-12-15）

| ID | 结论 | 状态 |
|---|---|---|
| FM1 | `Form` 是 L4 materialize 的形态分类 / codec 视图，不是新的化学身份原语；`material × form × structure` 中的 `form` 只是物化对象模板的几何/放置描述。词表、放置方式、匹配约束放 `rules/forms.json`，谓词复用 `preds/`；`Form` 不重复拥有体积/质量（仍归 `binding/volume` + `VolumeModel` / `VoxelShape` / `MassLedger`） | 已实现（2026-12-15） |
| FM2 | 最终手持 Form：`raw / nugget / dust / gem / ingot / plate / rod / brick / shard`；最终方块 Form：`block / slab / stairs / wall / pillar / pane / bars / fence / fence_gate / door / trapdoor / cluster / carpet`。`brick` 独立 Form、`shard` 纳入 v1、`raw` 取代 `lump`、`nugget` 替代 `granule`、`gem` 表示手持晶体（微观晶型仍 `StructureKind.SINGLE_CRYSTAL`）；命名按原版词缀；`bud` 暂缓，木质 `log/wood/stem/hyphae` 不进通用词表 | 已实现（规则词表 + 贴图 + 通用物品/方块模板 + 模型/tint，2026-12-15） |
| FM3 | binding 必须完全对齐：编译期按 `rules/forms.json` 计算每个绑定目标的 form 投影并进入快照/审计；`form_unknown`/`form_violation` 是派生审计量；`binding/domain/form.json` 仍是 `relation: form` 关系视图，`binding/volume/*.json` 仍是体积数值唯一 owner；快照 schema/版本按 PS2/PS3 处理 | 已实现（2026-12-15） |
| FM4 | `carpet` 是薄层方块形态，不绑定羊毛、不做材质/结构名单查表；原版 `#minecraft:wool`→`block`、`#minecraft:wool_carpets`→`carpet`，组成仍可相同；未来材料可行性用派生谓词，不在 forms.json 写具体材质白名单 | 已实现（规则/投影，2026-12-15） |
| FM5 | `vial` 不再作为独立物品；Ponder 引用改原版空瓶 `minecraft:glass_bottle`，hover/tooltip 仍读栈上原组成数据，不改原版瓶子行为；容器/器皿/工具（含 `crucible`、`article`）不进入固相 Form 词表 | 已实现（2026-12-15） |
| FM6 | 现有 `SubstanceView.Form` 计划改名 `CompositionForm`，避免与物理 `Form` 撞名；实现完成后从 `AGENTS.md §9` / deferred 清单删除 materialize Form 未实现记录 | 已实现（2026-12-15；含通用 Form 物品/方块模板与模型/tint 接线） |
| FM7 | A 投影：material + form 的方块属性是只读派生视图（`FormProperties`），公式系数/形态修正/可行性约束进 `rules/form_properties.json`；不写 blockstate、不落盘；`FormBlockBehavior` 在 `FormBlocks` 覆盖硬度/爆炸抗性/摩擦/声音/发光 getter，无 BE 回退静态属性；`FormMaterializer` 物化前检查 `formValid` | 已实现（2026-12-15） |
| FM8 | B 相变：`FormBlockEntity` 存 `composition + temperature`（状态原语），物品热用条件组件 `elesora:heat`（量化、仅高于环境存在、冷却删除）；`FormThermal` 从 `PhaseResolver` 派生相态，非固相时把 Form 物化为 liquid ContentCell 或 gas，潜热/显热写 `HeatLedger`；`FormBlock` ticker 按 `rules/form_kinetics.json` 间隔松弛/相变，不误触发常温方块 | 已实现（2026-12-15） |
| FM9 | B 反应：`FormReaction` 把 BE composition 与邻近气体交给 `ReactionEngine`，只接受非 phase、速率>0、原子守恒且组成变化的通道；吸收气体后由 `productAtoms` 派生新 `CompositionData` 更新 BE（不改 blockstate），ΔG 经 `FormHeat.exchange` 记账；参数进 `rules/form_kinetics.json` | 已实现（2026-12-15） |
| FM10 | D 形变：`rules/form_conversions.json` 的 `units` 是 Form 数量/换算唯一 owner（与 `binding/volume` 物理体积分开）；`conversions` 按 `id/input/output/station` 数据化；`FormConversion` 只做同 material 的 Form/数量变换并保留组成/热量；`ModRecipes` 注册 `elesora:form_conversion` 特殊合成配方，`CraftingComposition` 不覆盖已带 composition 的结果 | 已实现（2026-12-15） |
| FM11 | 特殊性质：`rules/form_capabilities.json` 用派生标量阈值定义 `conductive/explosive/flammable/thermal_conductor/structural` 能力；`FormElectrical`/`FormExplosive` 是通用行为（衰减/能量派生爆炸），不写 TNT/红石物品特判；原版逻辑组件仍留 domain/assembly | 已实现（2026-12-15；capability 通用层与爆炸/导电行为，原版 TNT/红石适配器后续） |
| FM12 | 渲染/交互修复（2026-12-15）：`FormTint` 返回不透明 ARGB32（修复所有带 tint 的 Form 物品全透明）；door/trapdoor 模型 cutout；模型生成器深合并 `display`（修复 wall/fence/stairs/trapdoor 手持与 GUI 变换）；贴图亮度拉伸；fence/wall/pane/bars/gate Form 自定义连接与 gate 开关；`FormNames` 动态名称 + `FormTooltip` 性质行；`FormProperties` 增加 phase 与 `max_conductivity/max_hardness` 约束（非固相/不适合玻璃的材料不物化） | 已实现（2026-12-15） |

## 工作站 / 热与结构（2026-12-15）

> 来源：工作站理论讨论。`CT1`–`CT8` 是既有的容器/enclosure 结论；本表只记录新增或细化的部分。

| ID | 结论 | 状态 |
|---|---|---|
| WS1 | 交换分三类：质量边界、热边界、功（能量通道 `kinetic/electrical/radiant/acoustic`）。工作站只声明“允许哪类交换、速率多少”，不定义反应 | 已定 |
| WS2 | 工作站三分：**Container**（有内部体积、能存 `n_i`）、**Processor**（不存物质，只施加功/热/表面，如铁砧、砂轮、切石机）、**Hybrid**（两者兼有，如熔炉、炼药台）。Processor 不创建 `ThermoSystem`；铁砧现有的 `SEALED + volume 8` 是范畴错误 | 已定 |
| WS3 | 槽位是同一系统内的角色分区（沿用 `CT5`），不是外部端口；固相槽中的物品各为独立相/隔间，不与炉膛气体合并成一个 `n_i`；每个物理连通的体积对应一个 chamber | 已定（细化 CT5） |
| WS4 | 燃料是方块内的固相；燃烧是系统内的相间转移（放热 + 产气进 chamber），不是外部输入 | 已定 |
| WS5 | 温度按相保存：气相、每个固相物品、可选的壁各自有 `T`，相间传热；允许据此替换原版烹饪判据（`CT6`） | 已定 |
| WS6 | 固相温度用 ItemStack 的**条件** DataComponent `elesora:heat { temperature }`（具体规则 owner 见 FM8）；不进入 binding 身份（`ONTOLOGY.md` ③ 状态原语） | 已定（由 FM8 承载，2026-12-15） |
| WS7 | 组件只存温度；任何传热/合并/相变都在瞬时计算 `E = C·T`，避免热容变化时能量凭空跳变 | 已定 |
| WS8 | 温度算子：合并 `T = (C₁T₁+C₂T₂)/(C₁+C₂)`；拆分保持 `T`；转移保持 `T` 并把 `ΔE` 入账；冷却 `T(t) = T_amb + (T₀−T_amb)e^(−kt)`；相变钉 `T` 并走潜热 | 已定 |
| WS9 | 物品变换成另一物品：带 `T`，并把 `ΔE = (C_out−C_in)·T` 记入 chamber（无 chamber 则 environment），越界夹紧并 WARN，不静默丢能量；相变走能量式 | 已定 |
| WS10 | 传热系数 `k = U·A`：`A = 6·V^(2/3)`（`VolumeModel`）；`k_solid` 由元素 `cohesion/energy` 派生；`φ` 走 `PorosityRules`；`k_eff` 复用 `InsulationModel`；`h` 按介质（水淬系数更高）；系数进 `rules/heat.json`、`rules/fluid.json` | 已定 |
| WS11 | 成核速率取形状 `J = J₀·exp(−B/(ΔT²·T))`，`B` 由 `GraphDescriptors` 派生；`Da = |dT/dt|/J`；不冒称经典成核理论 | 已定 |
| WS12 | 结构态分两种：**材料结构**（生成期，属 identity，binding 编译期）与**加工结构**（淬火/退火结果，属实例视图组件，存最终枚举不存历史）。后者不进入身份，否则违反 `AGENTS.md` §11.8 运行期只读快照 | 已定 |
| WS13 | enclosure id 取几何 `origin + bbox + cellSize`；门开关/换墙不改 id（细化 `CT1` 的“内部格集”部分：内部格集是可变状态，不进 id） | 已定 |
| WS14 | 房间分裂/合并守恒：分裂按体积比例分 `n_i` 且保持 `T`；合并求和 `n/V`，`T` 按 `C` 加权，`P` 重算 | 已定 |
| WS15 | 几何变化时旧状态迁移：新旧内部区域有交集则迁移，无交集则 vent 到父环境并审计，绝不静默删除 | 已定 |
| WS16 | 环境是嵌套树：每层只定义与父层的边界并拥有自己的状态，反应读最内层；状态 owner：物品→ItemStack 组件，单格容器→BlockEntity，多方块→`SavedData[enclosureId]`，开放世界→`FieldManager` | 已定 |
| WS17 | 壁是一个有热容的相：整个 enclosure 一个 `T_wall`，`C_wall = Σ` 边界方块热容（按壁材组成求和），`T_wall` 与 `enclosureId` 一起持久化；逐方块壁温度留待后续 | 已定（2026-12-15；满足 `DESIGN.md` §16.66“预热时间 ∝ C_wall”） |
| WS18 | 容器自身的升级**不通过新注册方块**实现：升级由方块物品上的 DataComponent 承载（具体组件 id 待定），放置时写入 BlockEntity、破坏时写回物品；未放置时物品是 owner，已放置时 BE 是 owner。`ContainerKind` 数据化为 `ContainerSpec`，升级是 modifier 列表（`add/mul/min/max`），`effective = fold(base, modifiers)` | 已定（2026-12-15） |
| WS19 | `Da` 在 `T = T_m/3`（TTT 鼻尖，由 `d/dT[(T_m−T)²T]=0` 得出，与 `B`/`J₀` 无关）穿过时取一次并写结构枚举；机械生产者直接写结构并锁定，`T > T_m` 重熔后清除；分类阈值进 `rules/heat.json` | 已定（2026-12-15） |
| WS20 | 升级 modifier 的 v1 作用面：只允许数值边界（`strength/tMax/热阻/leak/tempFactor`）与容量（`volume/slots`）；功通道其次；`boundary`/`kind` 等结构身份不允许由升级改变 | 已定（2026-12-15） |
| WS21 | 安装方式 = **合成台**：原版 JSON 配方 + 既有 `onCrafted` 钩子；钩子先**整体复制容器输入的全部组件**，再把由其他输入材料属性算出的 spec patch 合并进输出栈；不引入 `upgrade id`/升级物品这类抽象。拆卸方式未定 | 已定（合成路径，2026-12-15） |
| WS22 | 升级外观**只叠加、不替换模型**：外框/叠加层从 `VoxelShape` 并集生成（不按 bbox），剔除相邻 AABB 的内部共享边；颜色 = material 颜色，由客户端用同步的元素表 + counts 计算（`SubstanceTint`/`ElementColor`），不新增 palette、不在服务端算色落盘；工作面板面对应的面由数据声明后排除 | 已定（外框与配色，2026-12-15） |
| WS23 | 外观退化与面板识别：单 AABB 画框；2–8 AABB 画并集轮廓（剔除内部共享边）；> 8 只 tint。面板面：有 `FACING`/`HORIZONTAL_FACING` 用属性，否则读数据显式 `faces`，都没有则不排除 | 已定（2026-12-15） |
| WS24 | 集总热容的适用性用 `Bi = h·L_c/k_solid`（`L_c = V/A`）作运行时守卫；`Bi > 0.1` 时 WARN（或把大件拆成核心/表面两节点），不静默假设均温 | 提案（方法论依据：COMSOL/UTSA/清华 OCW 讲义，2026-12-15） |
| WS25 | `Da` 判据是 CCT 临界冷却速率的近似（单点取 TTT 鼻尖 `T_m/3`），不是精确 Avrami/JMAK 转变分数；文档与代码命名不得冒称 Avrami 或精确 CCT | 提案（方法论依据：Avrami/JMAK 与 CCT 资料，2026-12-15） |
## 固相 material 固化（2026-12-15 追加）

| ID | 结论 | 状态 |
|---|---|---|
| FM13 | 固相热账本扩展：`FormBlockIndex`/`FormBlockArchive` 统计已加载/未加载 Form 方块 `C_solid·T`，`HeatLedger.Report` 增加 `solids`/`items` 账目；物品热 tick 对玩家背包与 `ItemEntity` 冷却并把差额记入 `environment`，物品过热超过相态阈值时转入 liquid/gas 并闭合总账 | 已实现 |
| FM14 | 反向相变：`FormThermal.solidifyLiquid`/`depositGas` 将低温 liquid/gas 物化为固相 Form，受 `solidify_interval_ticks`/`solidify_budget` 与 `FormProperties.formValid` 约束 | 已实现 |
| FM15 | 加工结构态：`elesora:structure` 组件 + `FormBlockEntity` 持久化；`Da = |dT/dt| / J`，`J = J₀·exp(−B/(ΔT²·T))`，B 由 `GraphDescriptors` 派生；穿过 `T_m/3` 时按 `rules/heat.json` 阈值分类，`T>T_m` 重熔清除，结构参与 `PorosityRules` 与导热投影 | 已实现 |
| FM16 | 热物性与 enclosure：`FormProperties` 输出 `k_solid`/结构感知 `φ`/`InsulationModel` `k_eff`；`InsulationModel` 提供 `surfaceArea/conductance/characteristicLength/biotNumber/lumpedValid`；`EnclosureThermal.wallHeatCapacity` 按边界方块组成求和；`ThermoSystem` 支持壁热容/壁温与壁内换热 | 已实现 |
| FM17 | enclosure 壁状态持久化：`Enclosure.geometryKey` 使用 origin+bbox+cellSize；`EnclosureWallSavedData` 按几何键保存 `T_wall/C_wall`，`EnclosureThermal.loadWall/saveWall` 与 `ContainerResolver.reactorSystem(ServerLevel,...)` 接线 | 已实现 |
| FM18 | 固相多相反应：`FormReaction` 支持固-气/固-固/固-液，表面催化、孔隙比表面/扩散预算、反应进度/方向与逆反应组成持久化、催化位点占用/失活/恢复；逆反应按 `StoichEntry` 化学计量向多邻接气/液/固相回吐伙伴并闭合热账 | 已实现 |
| FM19 | 相变潜热平台与 R4：`FormBlockEntity` 持久化 `phaseChangeProgress/target`，相变期间温度钉在 `T_m/T_b` 并按显热差累积潜热；密封 enclosure 中气相分压达到 `LiquidVapour.saturationPressure` 时禁止固→气相变并保持热账 | 已实现 |
| FM20 | 能力红石接线：爆炸型 Form 受 `neighborChanged` 红石信号触发 `FormExplosive.detonate`；导电型 Form 通过 `isSignalSource/getSignal` 以 `FormElectrical.transmit` 逐格衰减发射 | 已实现 |
| FM21 | Form 物理投影统一：`FormPhysical` 用 `VolumeModel`（含 `binding/volume/form_*.json` 精确 ID）+ `FormConversion.units` + `CompoundMetrics.mass` 计算 `volume/mass/density/volumeOfUnits`；22 个 Form 满足 `volume = units / 2073600` | 已实现 |

## 守恒政策奠基（2026-12-16）

| ID | 结论 | 状态 |
|---|---|---|
| CV1 | 三层分离：**不变量**（代码，不可关：支撑⊆输入、计数不增、Σn 闭合、能量账）/ **守恒政策**（datapack：亏空分摊、容差、违规处理）/ **玩法旋钮**（config：预算、速率、渲染）。守恒参数一律不进 config（`AGENTS.md` §7）。 | 提案 |
| CV2 | 新增 `rules/conservation.json` 作为守恒政策唯一 owner：`mode: strict\|compensating\|free`；`open_system: { atmosphere_intake, vent_fraction(α), energy_equivalent(κ) }`；`tolerances: { mass, element, moles }`；`on_violation: flag\|reject\|tag`（默认 flag，`OT6`）；`per_recipe_type` 覆盖。`MassRules.alpha/kappa`、`mass_audit_*`、液体环境账容差全部并入，不再各自为政。 | 提案 |
| CV3 | 单一读取点 `ConservationPolicy.Holder`；求解器、液体、气体、审计只读它，不写各自的 `if`。唯一汇 = 环境账（`ContentLedger`/`HeatLedger.environment`），禁止静默丢量。 | 提案 |
| CV4 | 审计即验收：每批输出 `field + BE + gas + items + environment = 常数`；不守恒条目带原因（vent / latent / nonSynthesis / 数学误差）。 | 提案 |
| CV5 | 政策进快照版本哈希，规则变更不回溯旧世界（`AGENTS.md` §11.2）。 | 提案 |

## 原版集成（mixin / 替换 / 事件拦截，2026-12-16）

> 详细清单与记录契约见 `docs/systems/10-vanilla-integration.md`。这里只放决策本身。

| ID | 结论 | 状态 |
|---|---|---|
| VI1 | 能用 NeoForge 事件/数据扩展解决，就不写 mixin；mixin 是最后手段 | 已定（`DESIGN.md` §13.5） |
| VI2 | 必须 mixin 的原版容器（熔炉、炼药台等）要有独立 config 开关；关闭后退化为只读，核心循环仍可用炼药锅/铁砧跑通 | 已定（`DESIGN.md` §13.5） |
| VI3 | mixin 使用低优先级、避让常见方法名 | 已定（`DESIGN.md` §13.5） |
| VI4 | 所有注入在 `10-vanilla-integration.md` 登记；`elesora.mixins.json` 条目集合 = M 表；删条目保留 ID | 提案 |
| VI5 | 禁止 `@Overwrite`；`@Redirect`/`@ModifyArg` 只改参数、不改返回值/控制流；核心不变量方法只允许 `@Inject(HEAD/RETURN, cancellable)` 并写回退 | 提案 |
| VI6 | 客户端 mixin 只进 `client` 列表；公共 mixin 不得 import 客户端类，也不放 `presentation/client` 包 | 提案 |
| VI7 | 行为型 mixin 读 config；关闭时 handler 不 `cancel`（或恢复原版渲染） | 提案 |
| VI8 | mixin 默认只作用于我们的 cell/方块；影响原版方块（自然含水等）需在 DECISIONS 明确批准，并有 vanilla parity 测试 | 提案 |
| VI9 | 覆盖 `minecraft` 命名空间数据必须在 D 表登记；不允许静默覆盖 | 提案 |
| VI10 | 每个 S/E 条目必须有 `file:line` 与测试证据；客户端视觉用视觉矩阵截图，服务端用 GameTest/smoke | 提案 |
| VI11 | **总原则**：原版行为是硬约束；涌现的新物质按自身属性接入，并反过来影响原版系统；目标是交互结果自然一致，不是把原版规则机械复制成第二套 | 已定（2026-12-16 讨论） |
| VI12 | 接入面优先用原版/NeoForge 接口（`FluidType`/`FluidState`/`BlockState` 属性/tag/`DataComponent`/capability/事件）；同一规则不得在旁路重写 | 已定 |
| VI13 | 反馈由派生属性（组成/温度/压力/相态/密度/粘度/极性…）驱动，禁止“看到 X 就判 Y”的特判 | 已定（`AGENTS.md` §11.3） |
| VI14 | 标为“覆盖”的条目必须有 DECISIONS 批准与 vanilla parity 测试；标为“复制”的条目必须修掉，或证明原版接口不足并先扩展接口 | 提案 |
| VI15 | ~~硬约束清单按系统逐项确认~~ 被 VI16 取代：没有“一律不可改”的原版清单 | 已改 |
| VI16 | 原版是 anchor：默认遵从原版物质机制；当原版与我们的公理矛盾/冲突时允许适当更改（如给物品加固相温度这样的 mix），但必须登记、给出公理依据、说明作用域并留回退 | 已定（2026-12-16 讨论） |
| VI17 | 原版流体并入新系统：原版水、岩浆（溶液即熔液）、牛奶等最终按我们推导出的液体系统（溶解/互溶/分层/反应）适配，原版流体不是永久外部边界；桥接范围见 VI18 | 已定（方向） |
| VI18 | 桥接范围：全部并入（水/岩浆/牛奶等）；桥接完成前保留全局 `WaterloggedFluidMixin`，桥接完成后删除 | 已定 |
| VI19 | `FluidState` 暴露：`ContentCell`/BE 为唯一真相；`FluidState` 只带 `LEVEL` 与流体类型；组成/温度/压力走 capability/组件，不写进 blockstate | 已定 |
| VI20 | 不给 `elesora:substance` 打 `#minecraft:water`（会把所有组成标成水）；JEI 用插件/物品层，水语义用数据映射（如 `elesora:water_like`） | 已定 |
| VI21 | 改原版行为的例外流程：登记（§4 + DECISIONS）+ 公理依据 + vanilla parity 测试或说明 + config 开关/回退 | 已定 |
| VI22 | waterlogged owner：我们 cell 是唯一 owner；容量=空腔；进入时清掉原版水；渲染层隐藏原版水（Q9=B） | 已定 |
| VI23 | 浸没分工：`FluidType` 管有 `FluidState` 的路径，`LiquidImmersion` 只管账本格；两侧读同一份规则，不各写常数 | 已定 |
| VI24 | 桶/容器：原版桶交原版；`LiquidBucketInteraction` 只处理原版不处理的容器（数据驱动 `ContainerView`），不为原版桶抢先 cancel | 已定 |
| VI25 | 过渡 mixin 开关默认开；桥接完成后删除整个 mixin（VI18） | 已定 |
| VI26 | mixin priority 显式 `1000`（默认），不抢优先级；调整需查 Mixin 文档并记录理由 | 已定 |
| VI27 | `WaterloggedFluidMixin` 移到 `materialize/liquid/mixin`（公共）；`LiquidBlockRendererMixin` 留在 `presentation/client/mixin` | 已定 |
| VI28 | Form 方块族保留 VI-S4 一条，另以 `@Override` 全表审计代替逐类 12 条 | 已定 |
| VI29 | R 类挂钩留在 §4.4 同一文档；超过 20 条再拆 `presentation` 文档并保留 ID | 已定 |
| VI30 | 温度是所有物态物质的通用属性（都有当前温度并吸放热）；给原版 `ItemStack` 增加温度是 VI16 的一个例外候选，实现方式待定 | 已定（概念） |
| VI31 | `SubstanceFlowing.tick` 保留对原版 tick 的覆盖，登记为必要过渡；桥接后复核能否并回 | 已定 |
| VI32 | 原版容器 mixin 默认不做；先用事件/能力；真要做时按 VI2 的开关流程 | 已定 |

## 2026-12-22 流体系统 v1 与 Binding 修复（已定，实施见 work 计划）

> 实施细节、切片顺序与验收见 [fluid-system-v1-plan.md](../work/fluid-system-v1-plan.md) 与 [binding-remediation-plan-2026-12-22.md](../work/binding-remediation-plan-2026-12-22.md)。以下只记已锁定结论；与旧条目冲突时以本节及新计划为准。

| ID | 结论 | 状态 |
|---|---|---|
| FL1 | 新世界默认有限水模式；自然海洋按世界规则初始化有限库存；旧世界警告/拒绝，不迁移、不为旧流体账写迁移 | 已定 |
| FL2 | 权威状态只存逐物种量 `n_i` + 温度/焓；体积/密度/相/压力/颜色/层高全部派生；禁止整数化 `mixture()` 参与物理 | 已定 |
| FL3 | 主水由绑定/世界求解器按元素性质原语选出每世界唯一主 water anchor；额外 water-like 数量由数据上限控制；广义含水由相组成派生能力 | 已定 |
| FL4 | 有限新世界来源格 `source=满格`；flowing 是体积/水位投影，不重复计量；每个位置最终是可反应/互溶/分层的 cell | 已定 |
| FL5 | 单 owner：`ChunkLiquidStore` 持有托管格；方块/`FluidState`/`WATERLOGGED` 只是投影；跨区块用持久 journal + 单事务；pending 是持有者不是环境损失 | 已定 |
| FL6 | 相平衡统一用元素原语派生模型（数据可校准覆盖），支持互溶/分层/溶解/饱和/析出；旧 `polarity_gap`/`medium_fraction`/`equilibrium_ratio` 并行启发式废弃；未建模/失败返回 `Unevaluated` 不静默给收益 | 已定 |
| FL7 | 微量阈值用绝对量+摩尔分数双阈值与滞回；冻结只冻结模拟/显示，不删除物种、不离开守恒账 | 已定 |
| FL8 | 部分固体用 ItemStack 组件 `FluidSolidContent`、原版方块 `SolidResidualStore`、自有 Form 残余 BE；v1 两者都做 | 已定 |
| FL9 | 压力/破裂只对 `Enclosure` 密封空间，强度取 `ContainerSpec` 或最弱围壁；超压失效并释放内容到邻格/pending，不做爆炸伤害 | 已定 |
| FL10 | v1 只做原版水循环必需最小反应模板（水/熔岩/灭火/产汽）；完整反应目录、旧世界迁移、真实可压缩性、食物/药水全闭环不纳入 v1 | 已定 |
| FL11 | 旧液体链在 S5 退场/删除，旧液体审计只作证据；每切片独立 worktree、独立测试(单测/GameTest/客户端证据)与对账后合入 | 已定 |
| BR1 | Binding 身份新增通用 open trait 容器（key → typed value），与 `ElementCount` 并列，参与合并/守恒/转化/审计逐维度比较；不写死具体 key 或物品名 | 已定 |
| BR2 | 颜色/木种/物种/熟化等走 trait/variant 维度；16 色染料共享统一基体 + RGB/颜色 trait，按来源损耗转化并传播到染色物品；木种同式+物种维度；石头/土壤/地质变种需组成或维度区分 | 已定 |
| BR3 | `exact` 域：基体组成相同，允许 trait 维度差异；同群成员必须自洽不漂移；`root` = 初始自然来源；自引用配方（输出∈输入）推导/选根/环检测忽略 | 已定 |
| BR4 | 同式多出质量进入显式未表现组分/杂质池；质量 ≥ 元素式纯质量，多出部分须由池/trait/部件解释，否则审计 `unrepresented_mass` | 已定 |
| BR5 | 审计口径：`long` 豁免 COMPOSITE/CONTENT/STATE/VARIANT 与矿石，仅基本 FORM/EXTRACT/普通 SUBSTANCE；`multiYield` 降为信息，loss 允许、仅 gain 报错；`mass_invalid` 不用固定 10000 阈值；`opaque` 仅不可获得/不可合成/作弊/创造模式且显式忽略；无据/仅合成物品用合法 `unknown` verdict 不填默认元素 | 已定 |
| BR6 | 生物/实体掉落全部归生物/实体系统；花/蘑菇/树苗归生物，作物/种子归作物；生物桶 content 取实体生物组成；汤/炖菜统一 CONTENT 取食谱；药水计入各自辅料/药水内容；tipped_arrow = arrow + 药水 | 已定 |
| BR7 | 烧制/烹饪应有转化差异且不得增重；生熟不得共享泛化式；潜影盒为壳+箱复合物/容器；infested 方块不是加 O 化学 STATE；92 项通用 SUBSTANCE 必须逐项区分来源/约束 | 已定 |
| BR8 | 铜族当前逻辑保留为正确基准（物理 VARIANT、氧化 STATE 开系统加空气元素、蜡封 COMPOSITE 加 honeycomb）；仅合成且无据者可创造栏显示 `?`、实际获得时惰性求解 | 已定 |
