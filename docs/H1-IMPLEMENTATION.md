# H1 实施与返工交接

本页接续 [第一份交接单](H1-HANDOFF.md)。原单保留为改动前的证据，以下以实际工作区和本轮测试为准。主计划见 [REFACTOR](REFACTOR.md)。

## 已决定的身份规则

- 元素计量键是 ElementVariantKey(elementIndex, variantId)。每个物种的整数计数按键合并、排序，使用精确整数加法。不做最大公因数约分，单原子和双原子要区分。编译期部件比例约分另有语义，不可复用到真实库存。
- SpeciesIdentity 包含规范计数和可选的分子结构指纹。未知与已知不同，0 是允许的已知哈希。两个仅有组成的旧样本只能按当前可知的组成比较。没有证据时禁止补猜结构。已有 Compound 的入口使用 CompositionData.of(compound)，保留其结构哈希。物态、颜色、名称、计量单位和余量不进入分子键。固体的结构态继续由材料状态层区分，当前指纹不描述冷却史。
- CompositionData 的 equals、hashCode、canonicalKey 使用同一物种身份。displayOrderKey 保留以式子为先的展示顺序，只能排序。MaterialIdentity.ofSpecies 用于已知物种，of(ResourceLocation) 仍只知道世界绑定的计数或原有回退关系，不能靠物品 id 猜分子图。空计数的合成气体没有真实物种，保留原来区分合成外观的语义。
- 纯转移按完整物种核对。化学反应按元素及变体分别配平。ContentCell.atomMoles() 对每个键累加计数乘以物种 mol，不取整。mixture() 仅产生整数性质视图，微量可能显示为一个计数，不能写回物种库存。示例中轻 X₂ 1 mol、重 X₂ 2 mol 分别给出 2 和 4 mol 原子。重 X₂ 0.001 mol 给出 0.002 mol 原子。
- 整数系数收支要求精确相等。小规模 double 测试用 mol，推荐绝对误差 1e-12 加相对误差 1e-9 乘输入与输出绝对值的较大者。不能用误差阈值清除小额库存。无法确定结构的锚点不得任选同组成的已知异构体参与反应。

## 已改动的边界和兼容性

| 边界 | 这轮落点 | 仍需验证 |
|---|---|---|
| H1-1 | BindingSavedData 的 counts 条目对非主变体写 variant。旧键缺失按旧格式主变体约定读取，显式负值与非整数拒绝 | 旧文件曾丢失的变体不可恢复。缺键无法区分曾经丢失和本来就是主变体。加载异常在更外层是否被捕获并触发重建须用副本验证 |
| H1-2 | Compound → CompositionData → ContentCell 的 JSON、流和手写 NBT，液格、储层、气体、蒸发与冷凝携带可选 structure_hash | 既有 CompositionStore 本身仍存计数。凡只接收 List<ElementCount> 的入口均不具备自动恢复结构的能力。发现系统的 CompoundIdentity 和其他载荷仍需检查 |
| H1-3 | 变体键用于液体原子量、反应配平、合金与部件汇总、支撑修复和带计数列表的归一化 | Conservation 的元素级候选估计与配方概率仍有整数索引。逐处区分统计与最终输出，不得直接全局替换 Map<Integer,...> |

BindingSavedData 保持 schema 30，避免仅新增可选字段就使 schema 参与的指纹失效。schema 29 样例只证明可解析和重新写出，不表示服务器认为其可直接应用。旧存档在首次试用前保留完整副本。失败时停止该副本写入，保留日志和异常标签，恢复原版程序与对应的原副本。旧程序不能安全读写已带结构或变体的新档。

自定义网络注册版本改为 3。流中旧格式非负长度仍可读。带结构时写入条目数的按位取反、一个 long 和条目，后续字段顺序不变。客户端和服务端同时升级。不要将网络协议版本误改为绑定快照 schema。

## 给普通模型的任务单

复制以下内容即可。按依赖逐个执行，先核对其他工作区改动是否已完成同一项。严禁拿旧文件覆盖新工作。一次只改本行范围，每项独立报告测试和剩余问题。

| 顺序 | 任务 | 入口与动作 | 通过标准 |
|---|---|---|---|
| 1 | 返工 R03 纯测试 | BindingSeedBaselineTest.rows 只作为元素生成可重复性测试。移除手造 Binding.of、伪造 direct、用元素条目数当部件数、用摩尔质量当每件量的输出。缺少来源时显式 unknown | 注入两条不同阶段、同摩尔质量不同件量的夹具，报告不能混淆。保留原固定种子和样品集合 |
| 2 | 返工 R03 世界测试 | RefactorBindingBaselineGameTests 保留单快照读一致性检查，另用两个独立临时世界重复同一种子，再换第二个种子。每次清楚记录是否加载缓存、规则与配方指纹、编译阶段真实命中。读取 PartLedger、CompositionStore 和实际质量投影 | 至少四份实际编译输出。稳定排序后同种子比较，跨种子只检查硬约束。没有阶段证据就标未知，不能把所有非 opaque 标 direct。不得清玩家存档或共享运行中 Store |
| 3 | 补 R05 外层验证 | 在副本中测试 schema 30 无 variant、显式非主变体、schema 29、坏字段和过期指纹。跟踪 Elesora 初始化的 seedMatches、matches、apply、reset、capture | 记录旧文件是否被重建或覆盖。若坏档被吞掉并自动重建，交 H1，禁止简单提高 schema |
| 4 | 补 R06 实际载体 | RefactorIdentityConservationTest 已覆盖分子图、液格和双 codec，无需重复。新增实际取样、放置、破坏、重连、储层保存和相变前后对照。用同式异构、同组成不同式子、未知和已知 0 混装 | 逐物种 mol 与逐变体原子 mol 都能核对。改名不增种类，未知不冒充已知。不能用 mixture() 充作精确库存 |
| 5 | 配方和物化边界 | 对 Conservation.mixture、候选覆盖率、ReactionDelta、FormReaction、FormThermal 逐一追踪计数来源。标出哪些是估计，哪些路径产生真实库存。优先使用已有 identity，不重建图 | 每次只修一个已经证明丢失身份的入口。给含非主变体的合金与复合部件做真实求解前后对照。没有唯一结构来源时保持未知 |
| 6 | 气相与查询 | 对 GasGrid 的 formula 分组、分压、collectGas 和冷凝选取做同式不同图对照。区分按式子汇总读数与按物种扣量。检查 DiscoverySavedData 及所有手写 counts 的 NBT | 聚合显示可合计，指定一个物种时不能扣另一个。改变分压模型或需要新结构匹配规则时先交最小反例 |
| 7 | R07–R13、R30–R32 接续 | 先核对当前 RuleResources 与 RefactorRulePathTest，避免对提取前的源码字符串做过时断言。保留 PortionMath 与 atomMoles 两处变化。其余按 REFACTOR 原顺序 | 无新逆向依赖，不把旧缺陷期望当作正向验收。合并后完整重跑 build 和 GameTest |

**升级范围**。旧档无法区分两种必要身份、结构指纹冲突或身份参数无法恢复交 H1。真实双写或失败后重复扣量交 H2。多通道共享预算的顺序依赖交 H3。每项交接给出实际输入、首个丢失点、前后数量、测试名和可复现命令。
