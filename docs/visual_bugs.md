# 液体视觉矩阵复核与缺陷清单（2026-12-16）

> 范围：逐帧复核 `run/screenshots/vis_*` 的全部 377 张图（26 组 ours/water 的 t0–t6 序列 + 13 张 standalone），检查 manifest、compare、pairs，并对照 probe 和液体/热力/渲染源码。联系图用于保留每张图的 tick/variant 上下文；表格按场景归组，避免重复列相同问题。
>
> 约束：本轮只审查并修正本报告，不改 Java。图像描述以截图为证；行为结论优先用服务端 manifest 与源码复核。矩阵对照中有大量无效操作或不等量输入，不能把“和原版截图不同”直接当成同条件 A/B 结论。
>
> 设计解释：原版 water、waterlogged、sponge、farmland 的既有结果是系统需要兼容的硬约束；新物质由随机涌现的组成/属性进入这些机制，也可以反过来改变游戏表现。验收目标是 vanilla 基线仍成立、新物质按通用派生属性自然接入，最后玩家看到的结果协调一致。不要把新浸润层当作必须删除的错误，也不要为了保留扩展而全局取消原版行为；交互规则应从通用属性/领域适配得到，不能写死具体物种名单。

## 结论摘要

1. **矩阵的 PLACE 测试无效。** Probe 把物品写进客户端背包，并把交互命中点放在空气格；服务端快照显示水对照始终是水源，自定义侧没有得到目标原版方块。t5 出现的 `form_block` 是热力物化结果，不是 stairs/slab 等放置结果。因此 PLACE 图不能证明放置逻辑对齐。
2. **自定义自由液体的场景存在确定的非原版输运行为。** `LiquidFieldTicker.spread` 在一次 field tick 中遍历六个方向，包含 UP；0.5 cell 一次 tick 就被分散到上下左右邻格。矩阵初始焦点在空气格上方，且空气格 renderer 被跳过，导致截图出现不连续的薄片/空洞。这与原版流体的重力优先扩散和方块液面表现不一致。
3. **含水方块的渲染存在“空腔液体 + 表面浸润层”的有意扩展，但其最小强度会掩盖含量差异。** `LiquidFieldRenderer` 为 contained cell 绘制 void 内液体后，又以 `contained ? 0.6 : 0` 给整个实体形状的外表面设置 wet 下限。stairs、slab、fence、pane、trapdoor 对照里绿色/青色外壳清楚可见。项目文档已将薄浸润层定义为扩展表现，所以这层本身不是无条件的实现 bug；若要求严格 vanilla 外观，它就是明确的视觉差异。更值得修正/明确的是：体积很少时，外壳仍被强制画到 0.6 wet，视觉信号不再反映填充比例。
4. **破坏后的截图看得到部分液体块，但不能证明后续流动对齐。** 自定义释放体积是 0.2/0.4/0.5，而对照是完整 8/8 水源；且 probe 只采 6 tick，源码按粘度延迟原版式 fluid tick。必须先等量、同位置、同支撑条件、跑过真实流体 tick 再比较。
5. **相态处理与储存路径不一致值得单独查。** `FormThermal.tickWorldNow` 遍历 `ContentField`，而流动块的 cell 放在 `SubstanceLiquidBlockEntity`；前者会在特定条件下凝固、后者没有经过同一热处理入口。矩阵样本还未过滤液相，故不能把该现象直接记成液体 renderer 缺陷。
6. **waterlogged 对照并非完整的原版行为控制。** `WaterloggedFluidMixin` 全局取消所有 WATERLOGGED 状态的 `FlowingFluid.tick`，没有限制在账本 cell；自然含水的渲染也会被扫描器改由自定义 renderer 绘制。
7. **海绵/耕地浸润扩展没有出现在这批图里。** 源码能看到 wetting 与吸收路径，但没有证据表明已和原版触液、灌溉逻辑对齐。见 V9–V10。

## 已确认的问题

### V1 — 自由液体 field 扩散包含上行，并在一个 tick 内多向拆分

**证据**

- `LiquidVisualMatrixProbe.putPlaceCell` 在 `focus` 放入体积 0.5 的 cell；`focus = origin.above(1)`，平台在 `origin` 下方一格构建，所以起始液体所在焦点不是平台顶面的落液位置。
- PLACE manifest 的首帧已出现多个相邻 `elesora:substance` cell，包含 `UP` 与 `DOWN`：down 0.2、up 0.12、north 0.072、south 0.0432、west 0.02592、east 0.015552，焦点余量 0.023328，总量 0.5。
- `LiquidFieldTicker.spread` 使用 `Direction.values()`，按序检查六方向；UP 没有被排除，也没有先执行向下重力转移的阶段。
- `LiquidFieldRenderer` 在 `shape.isEmpty()` 时跳过空气格；所以空气中仍有 cell 也不会画出来。生成在实体流体方块中的邻格则呈独立薄片/小液面，见 `vis_*_place_*_t0..t6.png` 与 water 对照。

**结论**

这不是原报告所称的“每个方向都取原始体积的 40%”。循环中每次 `LiquidFieldManager.remove` 后会重新读取/更新当前 cell，因此本例数列是按当前剩余量乘 0.4 得到：0.5 → 0.3 → 0.18 → 0.108 → 0.0648 → 0.03888 → 0.023328。原报告将其写成原始量推导，且声称 DOWN 的 0.2 不在快照里，二者均错误。真正成立的问题是**同一 field tick 六向并行式抽取、允许向上扩散、没有重力优先/液面连续性**，不是质量守恒丢失。

**限制**

PLACE 的场景布置/动作本身无效（见 V4），但 setup 产生的 server-side field 快照与渲染图仍可用于观察自由 cell 扩散和空气格不可见；不能用它判定玩家实际倒液行为。

### V2 — Waterlogged 方块的外壳浸润层不随含量连续变化

**证据**

- `LiquidFieldRenderer` 根据 WATERLOGGED 或 `partial` 进入 contained 分支；在 void boxes 内画液体后，以 `Math.max(Wetting..., contained ? 0.6 : 0.0)` 算 wet，并将原 block 的整个 `shape` 传给 `shell(...)`。
- stairs/slab/fence/pane/trapdoor 等自定义截图可见绿色/青色半透明外壳叠在方块外表面；配对 `_water` 图只有原版块自身纹理和 waterlogged 空腔表现。项目的 `docs/systems/07-materialize.md` 已明确把空腔水与实体浸润视图作为扩展设计，因此“出现外壳”属于预期差异，不单独判为错误。
- `voidBoxes` 只负责液体内部区域，不会限制后续 `shell` 的绘制范围，因此这是 renderer 的实际外表面着色路径，不只是水量较少造成的错觉。
- renderer 把 `Wetting.of(state, capacity, cell.volume())` 与 contained 的常数 0.6 取 max。容量内只要有液体，外壳视觉强度就至少是 0.6；例如 20% 含量的 cell 仍得到 0.6 下限。这会把“少量含水”画成明显浸润，丢失 `Wetting` 本来按占容率递增的视觉区别。

**结论**

内部液面应限于可容纳空间；当前外壳层是项目主动增加的浸润视图，与原版材质必然不同。交给实现者时应按目标分两项：保留扩展语义时，让 wetness 随存液量连续变化并校准为薄层；要实现原版画面 parity 时，关闭或隔离该壳层。不要把整个壳层设计直接删掉而丢失用户指出的浸润扩展。

### V3 — 固态物种进入“液体”矩阵，并可能被热处理固化为 form block

**证据与边界**

- `LiquidVisualMatrixSpecies.choose` 按溶解度/极性挑选样本，没有依据当前温度和压力筛选 `Phase.LIQUID`。
- `FormThermal.tickWorldNow` 会检查 `ContentField` 中的 cell；`solidifyLiquid` 对最大物种做相态判断，若为 SOLID 则移除该物种并放置 form block。截图/manifest 中 PLACE 焦点 t5 的 `form_block` 与 cell 清空相吻合，但它不代表放下了 stairs。
- 邻接流动块的 cell 由 `SubstanceLiquidBlockEntity` 持有；其 ticker 与 `FormThermal` 的 field 遍历不是一个统一相态处理入口。

**结论**

确定的问题是 probe 把未确认液相的材料称为液体样本，PLACE 结果被相变干扰。另有一项待确认的运行逻辑风险：相同物种可能因暂存在 ContentField 或 BE 而获得不同的相变处理机会。现有截图不足以证明“0.023328 m³ 变成了 1 m³”或质量守恒失效：form block 的 composition/体积语义需要按 materialize 设计核算，不能单看 Minecraft 方块占格就断言它代表一立方米同质物料。旧报告中“体积门控必须要求一个方块体积”也不应在没核对原语语义前直接作为修复方案。

## PLACE 矩阵为何不能作为原版对照

### V4 — 放置交互目标是空气，且客户端背包修改不构成服务端放置证据

- `performPlace` 只执行 `minecraft.player.getInventory().setItem(...)`，之后调用 `gameMode.useItemOn`；日志 `result=SUCCESS` 是客户端交互结果，不能替代服务端成功快照。
- `focus = origin.above(1)`，`floor = target.below()` 即 `origin`；probe 清空了 origin 的 y=0..4 空间，石平台实际在 y=-1。`BlockHitResult` 因此命中空气格，不是一个有支撑面的石块。
- PLACE 对照的 server manifest 在 t0–t6 仍是 `minecraft:water[level=0]`；自定义侧多帧仍为空气，另有后续 `form_block`。整组截图未证明 stairs/slab/fence/wall/pane/trapdoor 成功放置，也未测出液体与放置方块的交互。
- `WAIT_SETTLE=3` 在每个序列动作和首帧捕获前执行。t0 是 settle 后状态，不是刚设置完毕的 pristine 初态；manifest 已记录 t0 多 cell 分布，但当前截图/快照没有将这段预先分布与后续玩家放置动作隔离开。
- place 的 case summary 虽然没有 `failed`，但同时有大量 `skipped`（每 tick 仅少数断言真正运行）；“pass”只表示所执行的账本检查通过，不代表服务端放置成功或行为与 vanilla 一致。

**处置**：重做 probe 后再将 PLACE 结论纳入缺陷验证。应从服务端真实玩家物品/交互开始，记录服务端实际 block state、FluidState、field/BE cell，并把 hit 放在目标方块可用面上；初始截图应在动作前立即捕获，另把 settle 后状态标成独立阶段。

### V5 — 水对照与自定义液体不是等量输入

- PLACE 自定义初始 0.5 volume，对照为满格 vanilla water source。
- waterlogged break 自定义 cell 分别约 0.2（stairs）、0.4（slab）、0.5（若干完整含水形状）；原版对照仍是 8/8 source FluidState。
- 两套数值单位及容器语义不同。当前图片可对比材质/渲染外观，不能据此比较流速、释放高度、下落距离、守恒量或“同一水量的形状”。

## BREAK / waterlogged 结论及限制

### V6 — 当前 break 序列不能证明“液体不流”或流动速度错误

截图中破坏 waterlogged stairs 后，自定义侧先变成 `substance[level=6]`（BE cell 约 0.2），原版侧仍可见满 source 水。图像表现差异确实存在，但输入并不等量。矩阵在破坏后仅捕获 t1–t6；`SubstanceFlowing.getTickDelay` 由 flowRate 与 viscosity 缩放，探针选择的高粘度样本可能尚未达到下一次原版 Fluid tick。因此不能把这六帧内没有明显水平/下落流动记成“永不流动”。旧 `docs/work/break-release.md` 也指出该窗口短于部分样本的流体延迟。

另一个值得核验的语义点：原版 vanilla-waterlogged source 被破坏时必须产生原版 source 结果；含 emergent composition 的自定义 cell 应释放实际账本量，再通过空腔容量/通用液体规则与 vanilla 基线建立可比较映射，不应把所有自定义物质硬改成完整水源。当前矩阵的不同体积不能替代这条集成验证。

### V7 — Waterlogged 兼容状态改变了原版 Fluid tick，且 `_water` 不是原版行为控制

manifest 可同时记录 `WATERLOGGED=true` 的 vanilla `FluidState` 和 ContentField cell；这仍不足以证明两份都进入物质账本或同一物质量重复计算，旧报告“质量重复”结论应撤回。但源码确认了两项真实的 vanilla parity 破坏：

- `WaterloggedFluidMixin` 在 `FlowingFluid.tick` HEAD 处只检查 WATERLOGGED 属性，然后无条件 cancel；没有判断当前位置是否有 ContentField cell。自然原版 waterlogged 方块和账本管理的方块都被改写 tick 行为。原版水logged fluid 会进入 `FlowingFluid.spread`，可按 shape 非完整面向外扩散；这个 mixin 使其永远不执行。应在 stairs/trapdoor 开放侧连空气格的条件下，对比 vanilla control 的邻格 FluidState 是否变更。
- `NaturalWaterlogged` 每 20 个 client tick 扫描玩家周围各轴 ±16 格，最多收集 512 格；被标记位置由 `LiquidBlockRendererMixin` 禁掉原版 fluid mesh，再由 `LiquidFieldRenderer.drawNatural` 用项目灰度 still sprite/neutral tint 与 shell 重画。这不是 vanilla 原渲染，因此矩阵 `*_water` 水logged control 不能当逐像素原版对照。扫描有周期、范围和数量上限，刚进范围或超过上限时还可能在原版与自定义 renderer 间切换。

`LiquidFieldManager` 把 WATERLOGGED 位作为自定义 cell 的兼容投影；仍需审计热/火/熔岩、邻接更新、破坏释放及外部流体查询，但不要用“两种 fluid state 表示”直接等同于“重复两份物质”。

## 其他视觉观察（低置信或次要）

### V8 — door_open 与 curated D 样本未成功构建

复看 `vis_door_open_break_oblique_t0..t6` 全组后，先前所称“仍可见绿色液体片”不成立：图中只有方块破坏粒子/背景干扰，没有可辨认的绿色液面。对应 manifest 从 t0 到 t6 均记 `volume=0`、`cells=[]`；debug log 中 scene setup 初始 `stairsBlock=air`，没有证明门方块或 cell 成功设置。此组只能判为 probe 场景构建失败/无效样本，不能据图提出液体泄漏或客户端 stale-payload 缺陷。

另 `vis_d_settled_oblique.png` 的 curated D 样本也不能作为“液体放入 waterlogged stairs”的证据：log 记录 `stairsBlock=air`，等待 stairs 超时 `ABORT ... await=stairs`；manifest 只有 focus `content_display` 的 1 个 cell，图中旁边的台阶外观不代表 stairs 已成功放置并填液。旧报告对 D 的疑问确认属实，但原因证据比“日志没出现填充”更强。

### V9 — 海绵吸液与 vanilla 基线、涌现物质的接合规则尚未厘清

**截图覆盖**

377 张 `vis_*` 中没有 sponge/wet_sponge 场景，所以不能用这批图片评价海绵的外观、湿润壳层或 wet/dry 状态切换。

**源码可确认的实现状态**

- 规则 `binding/absorbent/sponge.json` 的 capacity 为 `1.0`，`SpongeContent.absorb` 将上限 clamp 到 `LiquidVolume.FULL`。如果 `ContentCell.volume=1` 表示一个完整方块体积，则当前物料容量是一个满格 cell；vanilla 海绵处理最多 65 个 source/flowing water block。需要明确项目的 cell/海绵容量映射：若 vanilla water baseline 仍是硬约束，这个数据目前不能表达原版吸收上限；若 1.0 是已归一到原版海绵容量的单位，则需有转换说明和测量证据。
- `LiquidFieldManager.reachable` 只限制每个坐标轴 `abs(delta)<=radius`，即 axis-aligned cube 搜索；返回顺序是 BFS，会先走较少步数的格子，但没有 65 个 fluid block 的吸收上限。对角线位置可在每轴不超过 6 时纳入，曼哈顿距离可大于 6。对于 vanilla water baseline，这是明确的搜索拓扑差异；对于随机涌现的新液体，未来可以用通用扩散/可达属性影响吸收范围，但当前仍是相同固定 cube radius。
- `passable` 把所有 `WATERLOGGED=true` 方块视为可穿过；`SpongeContent.absorb` 也会吸取其中的 ContentField cell 并在 cell 空后清掉 WATERLOGGED。`spongeClearsWaterloggedVoid` 测试明确要求这一结果。vanilla 海绵不会吸收 waterlogged block 内的水。把新物质从复杂含水空腔吸出来可以是扩展，但当前实现未区分原版水基线与其他 emergent cell，也未显示由 species/medium 性质决定的吸收能力；这是需要建模的规则缺口，不是要求放弃扩展。
- `SpongeContent.absorb` 在 sponge 放置/邻居通知路径中调用，但 `LiquidFieldTicker` 把内容加到 absorbent cell 时只调用 `LiquidFieldManager.addBatch`。因此邻格自定义液体流入 sponge 后可能只在账本存储与 shell 浸润中体现，不走 `SpongeContent.absorb` 的 wet block state 更新路径。vanilla water 基线必须维持触液→吸收→wet sponge 的结果；其他涌现液体再由通用吸收/浸润性质决定是否改变海绵状态。
- 规则把 dry、wet sponge 都列为 absorbent，且 `SpongeContent.absorb` 没有按 wet block state 拒绝吸收的守卫。原版湿海绵不会再当干海绵吸水；若这是为了允许存储新 emergent content，应由通用容量/状态规则说明，并保证 vanilla water baseline 不被改变。

**给实现者的判定口径**：不要在运行期写 `if water` 物种特判；要分别证明 vanilla 水源场景仍满足原版 sponge 的触发、可达顺序/范围、上限、waterlogged exclusion、wet-state 更新，再证明新内容通过吸收体的通用属性影响容量/浸润/状态。若新结果改变了原版方块 state，也要能从 ledger 与派生属性追溯原因。

容量归一、吸收自定义含水空腔、吸湿后状态转换都可能是有意扩展；关键缺失是 vanilla baseline 与 emergent branch 的通用耦合规则和逐项证据，避免把扩展层和原版硬约束混为一谈。

### V10 — Farmland 的 Wetting 是状态读取/渲染视图，没有自定义液体到 MOISTURE 的链路证据

- `Wetting.of(state)` 能把 `MOISTURE` 映射成一个递增视觉量（moisture 1..7 → 0.31..0.67）；`WaterloggedWettingGameTests` 只验证此纯函数单调递增。
- `Wetting` 不写 farmland state。全项目除 Wetting、LiquidFieldRenderer 和相关测试外，没有代码读取/写入 `MOISTURE` 的湿度更新路径。原版 `FarmBlock.isNearWater` 与随机 tick 自己管理原版浇灌；自定义液体不是 vanilla `FluidTags.WATER` 时，不会自动成为原版水源。
- `LiquidFieldRenderer` 只遍历网络同步来的 `LiquidFieldPayload.Cell`；单独一个 vanilla farmland 即便 moisture=7，也不会仅因该 blockstate 被加入液体浸润渲染 pass。实际耕地纹理仍按 vanilla blockstate 模型走，Wetting helper 不会单独生成额外的水色表面层。
- 因此当前“farmland wetting extension”最多证明读取已有湿度可计算强度，不能证明自定义液体会浇灌耕地，也不能证明耕地湿润视觉与原版 moisture 纹理准确对齐。矩阵没有 farmland 对照截图；需单独建含 dry / moisture 1..7 / 邻近自定义流体 / 邻近 vanilla 水 / 水移除后衰减与变 dirt 的 probe。

这是用户补充范围后新增的审查项：vanilla 水对耕地的结果应保持可观察一致；涌现液体是否润湿/促进生长应由其通用物性或 medium/domain 规则推导，而不是无条件把所有 ContentCell 转为 MOISTURE。当前代码没有看到这个链接。

### V11 — Synthetic partial-shape 场景不等同于原版可放置/含水行为

矩阵会直接写入若干原版方块状态或 ContentField cell。特别是 carpet/solid 等非 waterloggable 形状，`ContentCapacity.of` 会给其 partial shape 0 容量，但 probe 仍强制写入 0.5 cell；renderer 却把任何 `voidFraction` 在 (0,1) 的形状当 `contained`，画成包覆该物体的液体/浸润壳。这些图证明 renderer 在非法状态下的保护不足，不证明 vanilla carpet/solid 能含水或自然浸润。

### V12 — 若干组画面有实体/粒子污染，影响小目标逐帧判读

截图中焦点旁的白色小方块和背景中的移动深色点在多组多帧出现；它们不是液体本体，白方块疑似 item drop，具体实体类型未从截图确认。probe 的 `buildScene` 清 world block/cell 并重建平台，但场景区域没有清理 ItemEntity/其他实体；破坏序列还会生成 vanilla block drops 与 break particles。这些东西会遮挡 pane、薄液面和小体积液体的轮廓。验证 renderer 时应清理/隔离实体并将 particles 另存，或至少将这些像素从人工视觉结论中排除。

### V13 — ContentDisplay 顶面与 inside 角度无法呈现为中性的自由液体视图

`vis_a_settled_top.png`、`vis_e_settled_top.png` 顶面均为中性灰，侧面有绿/紫层；`vis_b_settled_inside.png` 镜头几乎被 carrier 的整块模型填满，无法观察内部液面。俯视和 inside 的画面结论只能是“content_display carrier 表面/模型压过了分层液面信息”。当前不再断言具体由 glass 顶面遮挡；要判机制须核对模型面、液面 y 和透明层顺序。这个 carrier 没有原版水logged的直接同几何对照，属 presentation test usability 问题。

## 原报告的修订记录

- **原 VB1**：截图确实显示 `form_block` 取代空焦点，但“0.023328 m³ → 1 m³、质量/体积守恒已破坏”未从模型单位语义证明，降为相态选择/不同存储路径的风险项。
- **原 VB2**：数值机制描述错误。每次移动基于更新后的 cell；DOWN 0.2 在 manifest 中。保留“方向遍历含 UP、一个 tick 多向分流、空气 cell 不可见”的确认问题。
- **原 VB3**：“两套可写真相违反不变量”表述不准确。ContentField 与 BE 是两种运行期载体；要查的是迁移/同步/热处理是否维护一致语义。确认 `FormThermal` 覆盖路径不对称，具体相变 bug 需复现。
- **原 VB4**：薄片差异可见，但以不同体积对比且 tick 窗口不足，不能据此判定没有流动或速度不对。
- **原 VB5**：撤回“同时有两份水、质量重复”结论，改为双表示/互操作审计项。
- **原 VB6**：保留顶面层次不可读这一观察，撤回未经验证的玻璃壳遮挡机制；水logged外壳属于设计中的浸润扩展，需校准强度而非直接删掉。
- **原 VB7.1–7.4**：保留 PLACE 无效、目标为空气、等量对照不成立、液相未过滤，作为本轮最重要的测试台缺陷。
- **原 VB7.5**：删去关于子代理质量/视觉判断的过程性描述；它不属于产品问题证据。

## 建议优先级与验证口径

| 优先级 | 项目 | 复核通过标准 |
|---|---|---|
| P0 | 重建 place/break 基础探针 | 服务端确认真实玩家交互和最终 block/fluid/cell 状态；初态、交互时刻、每个 tick 捕获分别标记；避免空气命中和客户端单方加物品 |
| P0 | 自由液体下落与方向规则 | 对齐原版 down-first、可下落时优先下流、水平传播按 slope/water-hole 搜索的结果；同地形逐 tick 验证，不允许无约束向上分摊 |
| P0 | 保留 vanilla waterlogged Fluid tick | 原版水logged stair/trapdoor 在开放面应保留原版 FluidState 更新；只抑制确实由 ledger 接管的状态，并验证天然水logged不受 mod mixin 破坏 |
| P0 | waterlogged 渲染边界与浸润扩展分层 | 空腔液面仅在可容纳空间；浸润层按独立扩展渲染且 wetness 随占容率有可辨变化；若做严格 vanilla 对照，原始 control 不经过自然状态替代 renderer |
| P1 | 定义 vanilla 基线与新物质的容量映射 | vanilla-waterlogged source 破坏仍产生原版 source 结果；新物质按 ledger volume、空腔容量与通用性质释放，不强制映射成水源；A/B 按同一可比量比较 |
| P1 | 统一 field 与 BE 的相态更新语义 | 相同温度、压力、组成的 cell 不因临时载体不同而漏掉/重复相变；验证相变和守恒使用同一物质账本语义 |
| P1 | vanilla waterlogged 互操作审计 | 验证原版 FluidState 兼容位不会被额外消费为第二份质量；火/熔岩、邻接流体更新、破坏、方块形状变化均有确定结果 |
| P1 | 海绵吸液目标与湿态切换 | 自定义“水”等价模式对齐原版半径/路径/近处优先/65 block limit/waterlogged exclusion/触液湿态切换；扩展规则单独标明 |
| P1 | 耕地浸润链路 | 原版 waterlogged/流动水能按 FarmBlock 更新 moisture；自定义液体是否触发灌溉要有明确规则、blockstate 快照和作物生长/干涸验证 |
| P2 | 原生 waterlogged scan 稳定性 | 不依赖每 20 client tick、512 位置截断的近似扫描决定 vanilla 流体是否绘制；进出范围与漏扫时画面不切换 |
| P2 | `content_display` 顶面/inside 视角 | 先定它是调试预览还是游戏内容器，再决定俯视及内部镜头要不要显示分层液面 |

实施顺序应是：保持 vanilla water 的原有硬约束；通过同一套物质/浸润/吸收语义把 emergent liquids 接进这些原版系统；用派生属性决定新液体能否润湿/吸收/灌溉，避免任何具体物种名特判；最后对照同场景的原版基线与新行为，确认视觉和行为结果连贯且账本可追溯。

## 本轮图像覆盖与分组结论

377 张文件按 26 组双版本逐 tick 序列（每组 ours/water 的 t0–t6 共 14 张）加 13 张 standalone 归档；26 组序列和 13 张 standalone 均已纳入联系图逐帧复核。对表面/局部细节另查看了代表性原图。以下按整个截图组概括，避免让 agent 逐张重复做同一判断：

| 截图组 | 逐组观察 | 可用于判断什么 |
|---|---|---|
| `stairs/slab/fence/wall/pane/trapdoor_closed/trapdoor_open_break` | t0 是含水方块，随后破坏粒子叠在绿色自定义液体与蓝色 water 对照上；粒子消散后 ours 多为贴底/低液面，control 仍是满 source 外观 | 可证明量化 level 与外观不同；因 ours/water 初量不同且只有 6 tick，不能判定流速对齐 |
| `air_break` | ours 是空气周围独立绿色片，water 是一个水源并后续下落/流动；初始布局和账本数量不同 | 支持空气 cell 不渲染、自由液体传输/呈现有差异；不能作为等量 A/B |
| `carpet_break/carpet_settled`、`solid_break` | probe 强制把 cell 写入容量为 0 的 partial/solid shape；透明液面包块或嵌入固体 | 是非法状态 renderer 保护不足和 probe 设计问题，不是 carpet/stone 原版含水行为 |
| `door_open_break` | 全 t0–t6 无 cell，照片只见粒子/环境点，manifest 和日志确认 setup 没有有效门/液体 | 无效样本，不能得出 break/flow 结论 |
| `stairs/slab/fence/wall/pane/trapdoor_closed_place` | 全组目标物品未在服务端放置；ours 仍是散液/空气，局部变成 `form_block`；control 先是水源后按场景流动 | 证明 PLACE probe 有误，不证明两边实际放置交互差异 |
| `stairs/slab/fence/pane/trapdoor_open_settled` | 部分形状/含水方块上的 green cell 外壳显著；对照是 vanilla 水logged几何，颜色和表面处理不同 | 支持浸润扩展视觉差异；V2 指出 wet 下限导致填充度不敏感 |
| `a/b/e_settled_oblique`、`a/e_settled_top`、`b_settled_inside` | content_display 承载液层；侧面能看颜色层，顶面灰，inside 镜头被 carrier 占满 | Presentation 问题，非 vanilla waterlogged同几何 A/B |
| `c_settled_side/grazing` | 低角度能看到紫/绿层带和壳面，但没有 water 成对图 | 只能看 custom renderer 自身层序/角度，不能宣称对齐 |
| `d_settled_oblique` | `await stairs` 超时，`stairsBlock=air`；只有一个 content_display cell | 无效样本，不是楼梯含水图 |
| `a_break/e_break/a_flow` | 单张 curated 的 break/流动状态，没有 water 对照；`a_flow` 可看开放 substance block 呈现，不能证明对应原版速度/形状 | 仅定性检查自定义材质/单帧状态 |
| `b_natural_oblique` | 原版 water 周围的 vanilla natural-waterlogged stairs 场景，不是自定义账本液体 | vanilla 对照背景，不是 ours 流动证据；且当前 renderer mixin 会替代 natural waterlogged view |

## 外部版本参考

- [Minecraft Wiki：Waterlogging](https://minecraft.wiki/w/Waterlogging)：waterlogged 方块内部水源、方块破坏保留水源及流体从未封闭面流出的语义。
- [Minecraft Wiki：Flowing water / Sponges](https://minecraft.wiki/w/Flowing_water)：海绵最多吸收 65 格水、按距离吸收、不会从 waterlogged block 吸水。
- [Minecraft Wiki：Farmland](https://minecraft.wiki/w/Farmland) 与 1.21.1 [FarmBlock mappings](https://mappings.dev/1.21.1/net/minecraft/world/level/block/FarmBlock.html)：vanilla 耕地的 `isNearWater`/`randomTick` 路径与 moisture 状态。
- 1.21.1 [FlowingFluid mappings](https://mappings.dev/1.21.1/net/minecraft/world/level/material/FlowingFluid.html)：版本核对 `tick`、`spread`、`spreadToSides`、`getNewLiquid`、`getSpread`、`getSlopeDistance` 方法入口。当前工作区没有 `mc-ai-coding` MCP 工具，因此这里使用项目指定的实际 1.21.1 source mappings，并结合截图和本地实现审查；没有拿邻近版本的类替代。
