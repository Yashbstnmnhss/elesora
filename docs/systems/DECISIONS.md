# 决策记录（讨论中）

> 状态：`已定` / `提案` / `待定`。
> 只记录讨论结论，不代表已实现；实现以 `DATAPACK.md` 的基线为准。

## 生物 / 植物 / 作物

| ID | 结论 | 状态 |
|---|---|---|
| B1 | 刷怪蛋 ignore，不进 binding，不生成 | 已定 |
| B2 | 实体 biomass 只读、不存储；实体没有元素组成 | 已定 |
| B3 | mob conversion 只讨论**生物物质掉落**变化；无机掉落（红石/萤石/药水）不进生物系统 | 已定 |
| B4 | 生物物质 = `backbone`（链）× `environment`（环境）× `organ`（器官）；**器官即官能团**，不再保留独立 functional 轴；器官的 tag 仅作内部实现 | 已定 |
| B5 | 动物器官先做 4 大类：`fibrous` 毛/丝/羽、`hide` 皮/膜、`skeletal` 骨/甲、`flesh` 肉/内脏；`toxic`/`gel`/`membrane` 作为修饰 tag | 已定 |
| B10 | tooltip **不显示官能/类群 tag**；Shift 只显示 `器官 · 环境` | 已定 |
| B6 | 环境是**组成因子**（role + count），不是纯 observable；aquatic→solvent、nether→thermal | 已定 |
| B7 | 植物同模型，器官轴：`root/stem/wood/leaf/fruit/seed/flower`；真菌独立 `kingdom=fungus`（器官仍用 stem/fruit） | 已定 |
| B8 | 植物环境用显式数据字段（aquatic/arid/cold/nether/end），不从群系推导 | 提案 |
| B9 | 痕迹复用类群元素（蠹虫=skeletal/chitin），不单独造 trace 元素 | 提案 |
| C1 | 生长 = `seed + soil + medium → produce + byproduct`；介质（空气/水/养分）**算输入**，从而保住“计数不超” | 提案 |
| C2 | 骨粉 = 纯催化剂：只推进阶段、被消耗，**不改变作物组成** | 提案 |
| C3 | 堆肥 = 分解关系 + `mineral` 介质：`7×organic + mineral → bone_meal`，支撑 ⊆ 有机物 ∪ 矿物 | 提案 |
| C4 | 堆肥桶是方块，组成由配方 7 台阶推导；8 个 level 是 blockstate 属性，不是元素 | 提案 |
| C5 | 生长/堆肥概率走 `values/` number provider；堆肥成员优先从 `ComposterBlock.COMPOSTABLES` 生成，JSON 只覆盖 | 提案 |
| L1 | 分层：A 纯描述（当前）→ B 最小内容（新增载体物品）→ C 行为层（改原版方块）；默认先 A | 待定 |
| L2 | 新增物品只做“加法”：走现有 `sources/reactions/tags/recipes`，不改原版类 | 提案 |

## 食物（下一轮讨论）

| ID | 议题 | 状态 |
|---|---|---|
| F1 | 营养/饱和度是一个 `edible` 双权重，还是两个 observable | 待定 |
| F2 | 食物效果映射到元素 tag（toxic/antidote）还是 effect registry | 待定 |
| F3 | 烹饪沿用 `RecipeGraph`（smelting），还是新增 `cooking/` 关系（热/失水） | 待定 |
| F4 | 金苹果/金胡萝卜：`COMPOSITE`（涂层）还是 `STATE` | 待定 |
| F5 | 炖菜/牛奶/蜂蜜瓶：`COMPOSITE` 还是 `CONTENT`（返还容器） | 待定 |
| F6 | eat time / 堆叠数：observable 还是 property | 待定 |
| F0 | 食物讨论**暂缓**，先进入酿造；F1–F6 保留待定 | 已定 |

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

## 烟花

| ID | 结论 | 状态 |
|---|---|---|
| FW1 | 星 = `COMPOSITE(火药, 染料, 形状修饰)`；火箭 = `COMPOSITE(纸, 火药, 星)` | 提案 |
| FW2 | 颜色/褪色走 `Tint` observable，不造颜色元素 | 提案 |
| FW3 | flight 由火药 parts 约束的 metadata，非元素 | 提案 |
| FW4 | 花型程序化：参数（symmetry/energy/cohesion/dispersion/layers/colors/trail）→ 生成器（sphere/ring/star/burst/spiral/shell） | 提案 |
| FW5 | seed = 组成哈希，保证同组成同花型 | 提案 |
| FW6 | 原版 5 花型作为预设，模组形状物品通过 tag 参与 | 提案 |
| FW7 | 服务端算 `(shape, params, seed)` 并同步，客户端只渲染 | 提案 |

## 矿物 / 金属材料（硬约束）

| ID | 结论 | 状态 |
|---|---|---|
| M1 | 矿物/金属材料要加**地质环境**因子：生成环境（主岩/深度/维度/热）参与组成，与生物 `environment` 同构 | 已定 |
| M2 | 质量必须服从**原版硬约束**：金工具/武器“耐久低、效率高”等不能被子系统推翻；组成要能解释（并由审计校验）原版数值 | 已定 |
| M3 | 下界合金是游戏内**合金**，按合金（固定配比混合物）建模，不按普通配方拼装 | 已定 |
| M4 | 原版已有的“阶段式/片段式科学内容”是硬约束：铜氧化 4 态、铁砧 3 段、合金化流程，关系必须保留阶段顺序，不得压平 | 已定 |
| M5 | 储存方块（9 锭 ↔ 1 块）是数量关系（VARIANT），不是形状/提取；不得让求解器在环里选边 | 已定 |
| M6 | 数值一致性审计：组成推导出的耐久/速度/防御等，与原版 `Tier`/`ArmorMaterial`/组件值对照，偏差进 review | 提案 |

## 气体 / Materialize

| ID | 结论 | 状态 |
|---|---|---|
| G1 | 气体用稀疏 1 格节点模拟，`GasBody`（连通分量）是逻辑/渲染的整体 | 已实现 |
| G2 | 无风；只有扩散、浮力、压力 | 已实现 |
| G3 | 压力 `P = amount·T/300/volume`，高压向低压传质 | 已实现 |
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
| G18 | `gasThrottleCooling` 控制节流温降；默认 0.5 | 已实现 |
| G19 | `GasCompartmentGraph`：按 conductance 分舱，共用壁/嵌套/开门合并；命令 `/elesora gas rooms` | 已实现 |
| G20 | 每舱接 `ThermoSystem`（volume/T/P/contents），`P=Σamount·T/300/volume` | 已实现 |
| G21 | `GasContact` 快照：面积/压强/温度/表面材质/parts，供反应动力学 | 已实现 |
| G22 | 质量衰减新键 `gasMassDecay=0`；旧 `particleDecay` 不再读取 | 已实现 |
| G23 | 粒子位置夹取在自由格内、尺度上限 0.72，避免越过 debug 框/容器壁 | 已实现 |
| G24 | 不完整方块按面覆盖部分通过；门/活板门/栅栏门按 `open` 开关 | 已实现 |
| G25 | `gasAtmosphereVent` 默认 true：未密封才缓慢逸散，密封不 vent | 已实现 |
| G26 | 扩散速度乘气体迁移率（密度）与环境温度；节点预算 `gasNodeBudget=4096`；裁剪只丢最稀薄节点，不再搬到新注入点（修复老气体消失/变色） | 已实现 |
| G27 | 扩散系数改为 `(T/300)^1.5 / √(density/0.5)`，垂直扩散 ×0.6；浮力相对 `gasAtmosphereDensity` | 已实现 |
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
| G40 | 扩散各向同性（去掉垂直 ×0.6 偏置），湍流 `gasTurbulence` 负责无梯度横向搅拌 | 已实现 |
| G41 | 卷吸 `gasEntrainment`：横向质量流 ∝ 竖直速度，羽流越升越宽 | 已实现 |
| G42 | 浮力随稀释衰减（有效密度→大气），避免一直加速拉成高柱；H₂ +8.7 格 / CO₂ −6.7 格 | 已实现 |
| G43 | 开放边界稀疏化 + 临界浓度加速消散（`gasBoundaryVentRate/gasCriticalAmount`），开放气团最终消失，密封区不流失 | 已实现 |
| G44 | 体积渲染改用原版营火烟 sprite `big_smoke_0..11`，按格子哈希选帧 + 抖动；客户端 alpha/size 逐帧指数平滑，消除频闪 | 已实现 |
| G45 | 气体参考表 `GasReference` 仅用于 `/elesora gas species` 与 `/elesora gas compare` 调试，不参与物理、不新增注册表 | 已实现 |

## 显示 / 化学式

| ID | 结论 | 状态 |
|---|---|---|
| FMT1 | 化学式表示随 domain profile 细化：大计数（有机链）如何显示、是否分组/压缩/下标，留到 scale 落地后再定 | 待定 |
| FMT2 | tooltip 默认只显示“可读摘要”，完整式/配比放 Shift 或引导书 | 提案 |
