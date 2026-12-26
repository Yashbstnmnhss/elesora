# Binding 系统修复计划（2026-12-22）

依据：`binding-item-review-seed-418292.tsv` 与逐项问询结论。范围仅限 binding 与 binding 审计；不修改无关系统实现。原则沿用 `AGENTS.md`：小步切片、数据进 datapack、代码零具体物品名、确定性有序遍历、不写注释、每步可验证。

## 已确认的判定口径

- 正确基准：铜族（物理 VARIANT、氧化 STATE 开系统加空气元素、蜡封 COMPOSITE 加 honeycomb、copper_bulb 复合物）。
- 守恒：只可少不可多；loss 允许；multiYield 产率差异只是信息，gain（超出输入）才是错误。
- `long`：组成物/复合物可复杂；仅基本物品受 2–3 元素限制；豁免 COMPOSITE / CONTENT / STATE / VARIANT 与矿石。
- `exact` 域：基体组成相同，允许 trait 维度差异；同群成员必须自洽，不得随机漂移。
- 自引用配方（输出出现在输入中）：无法推导，RecipeGraph 推导/选根/换检测直接忽略。
- `root`：初始自然来源，不选环内方块形态、不被排序第一的标签候选污染。
- `opaque`：仅不可获得/不可合成/作弊/创造模式物品；显式忽略，不依赖启发式；spawn_egg、command_block_minecart 及命令/结构/屏障/light/spawner/trial_spawner/vault 等保持 opaque；bundle、dragon_breath、elytra、enchanted_book、firework_star、pottery_sherd、banner_pattern、written_book 等应解析。
- 无证据/仅合成物品：可推导则推导；无据标 `unknown`（合法 verdict），不填默认元素；创造栏显示 `?`，实际获得时惰性求解。
- 同式不同质量：多出部分视为未表现组分/杂质，显式建池；质量应 >= 按元素计的纯质量。
- 维度：新增通用 open trait 容器（key → typed value），与 ElementCount 并列，参与合并、守恒、转化与审计逐维度比较。
- 染料/颜色：16 色共享统一基体 + 显式颜色 trait；原料带颜色 trait，染色转化传播目标颜色 trait 并守恒；其他染色物品继承基材组成 + 目标颜色 trait。
- 容器：shell | content（特殊组合物）；生物桶 content 取实体生物组成；汤/炖菜统一 CONTENT，content 取食物/食谱；药水计入各自辅料/药水内容；tipped_arrow = arrow + 药水。
- 子系统归属：生物/实体掉落全部归生物/实体；花/蘑菇/树苗归生物；作物/种子归作物；木种由生物子系统给物种 trait（同式+物种维度）；石头/土壤/地质变种需组成或维度区分。
- 烧制/烹饪：应有转化差异且不得增重。
- 生熟/腐肉/蜘蛛眼/墨囊等不得共享泛化 OLT；92 项通用 SUBSTANCE 不得共享默认 E2Er2At2。
- 潜影盒：壳 + 箱复合物/容器，颜色维度；infested 方块不是加 O 化学 STATE。
- `mass_invalid` 固定 10000 阈值错误，应相对/形态感知；form 仅方块/形态物品要求。
- 仅合成/未知物品可在快照中标 `unknown`，不阻塞合法审计。

## 阶段 0：审计口径先行（第一批）

目标：先让 `bind_audit.tsv` / `bind_review.tsv` / `bind_dump.tsv` / `bind_sanity.tsv` 的判定可信，不改求解行为。

1. `long` 重做
   - 审计与 dump 使用同一 primitive 口径，移除 `Primitive.of(id,3)` 与 dump budget 12 的错位。
   - 豁免 COMPOSITE / CONTENT / STATE / VARIANT 与矿石（bundle/矿物来源判定）；仅 FORM / EXTRACT / 普通 SUBSTANCE 基本物品检查 2–3 元素上限。
   - 为回归测试覆盖 hanging_sign（复合物不报 long）、concrete（非基本）、iron_ore（矿石豁免）、基本木板超限示例。
2. `multiYield` 降级
   - 产率差异与 loss 仅写 flags/原因信息，不再作为 verdict。
   - 仅 gain（输出质量 > 输入）作为守恒错误；保留现有容差配置。
3. 自引用配方过滤
   - RecipeGraph 推导、换检测、root、yield/edgeInfo 忽略输出∈输入的自引用边。
   - 回归：armor_trim_smithing_template、netherite_upgrade_smithing_template、iron_chestplate 不再产生 convention/伪 smithing root。
4. `root` = 初始自然来源
   - 修复单位换算环选根（wheat/hay_block、sugar/sugar_cane、honey_block/honey_bottle、slime_ball/slime_block、木板/chest_boat/木制工具方块）。
   - 选根优先自然来源与非方块形态；标签多候选选与实际组成/材料一致者，不取排序第一 bamboo。
   - 修复跨物质误挂（sugar/cake/fermented_spider_eye → honey_bottle；writable_book → ink_sac 等）。
5. `opaque` 显式化
   - 用 datapack 规则/标签显式声明不可获得、作弊、创造模式物品；启发式仅兜底并输出原因。
   - spawn_egg、command_block_minecart、air/barrier/命令/结构/debug_stick/knowledge_book/light/spawner/trial_spawner/vault 等保留 opaque。
   - 确保可合成/可掉落物品（bundle、dragon_breath、elytra、enchanted_book、firework_star、pottery_sherd、banner_pattern、written_book）进入审计。
6. `unknown` 合法 verdict
   - 增加 `unknown`（无证据/仅合成未确定），不算错也不算 ok；dump 增加对应状态/原因字段。
   - 明确 `UNSOURCED` 与 `unknown` 的边界，不填默认元素。
7. 质量审计阈值
   - 移除绝对 mass>10000；改为相对/形态/体积感知，blue_ice=81×ice 合法。
   - 明确负值/零/无体积/增重等真正错误。
8. 测试与文档
   - 补 BindingAudit / BindingDump / BindingSanity / RecipeGraph / Root 单元测试；更新 `docs/BINDINGS.md` 审计章节与 `docs/work/bindings-world-audit-2026-12-22.md` 记录。

## 阶段 1：Trait/variant 维度底座

目标：颜色、木种、熟化、物种等不再挤进元素式，也不只当只读 view。

1. 数据模型
   - 在 binding 身份中新增通用 open trait 容器（key → typed value），由各 domain/数据解析器校验与编解码，引擎不写死具体 key 或物品名。
   - Binding 相等/哈希/合并/快照逐 trait 比较；`BindingSavedData` / `BindingSnapshotPayload` 序列化，schema 升级；旧世界遵循指纹/版本语义，不静默混用旧身份。
2. 编译与传播
   - `exact` / `form` / `view` / `EXTRACT` / `FORM` 传播 trait；域声明允许/要求哪些 trait 差异。
   - `COMPOSITE` / `CONTENT` 部件各自 trait 合并；`Bundle` 混合支持 trait 份额。
   - reaction/转化规则可声明 trait 的输入与产出，使颜色/状态守恒且可审计；支持染色等跨基材 trait 传播。
   - `density`/质量账本与 trait 解耦；trait 不冒充元素计入 element 守恒，但参与身份与转化守恒。
3. 审计与展示
   - 逐 trait 比较（exact 域、容器 shell+content、部件一致性）；输出 trait 列/原因。
   - tooltip/装配视图展示颜色、木种、状态等 trait（只读渲染，不写回账本）。
4. 测试
   - trait 编解码往返、快照稳定性、exact 域、Bundle 合并、染色传播、旧快照隔离。

### 阶段 1 已验证切片（2026-12-25）

- typed identity、schema 31 快照/网络、RGB 向量和 exact 约束已接入。配方传播仅在世界编译期运行，基于 all-candidates EQUAL 证据逐维度迭代，不改元素式；数据规则声明可传播配方类型。
- 独立新世界 seed 418292：61 项相关回归通过，配方传播 89 次身份更新；1232 个冻结身份中 132 个含木种、208 个含 RGB。橡木板/楼梯/半砖/船均为 oak，桦木板/楼梯为 birch，竹板为 bamboo；多来源木棍和箱子未确定木种。白/红羊毛同元素计数而 RGB 不同。dump 1362 项、opaque 118、unknown 12、mismatch 0。
- 后续收尾：物理变体与已接受的 exact/form/view 基体关系共同参加迭代；dump 新增 trait JSON 和逐维度诊断。69 项相关测试通过，隔离新世界及原地重启均成功；1362 行 trait 输出全部相同，冻结快照文件 SHA-256 不变。木棍/箱子明确为 wood_species=incompatible，红/白羊毛公式相同、RGB 不同。
- 尚未完成：部件与 CONTENT 逐角色 trait、Bundle 按明确质量/物质的量/计数权重混合、染色/反应映射、运行期按栈身份及完整 tooltip。上述验证不等于阶段 1 或全项目完成。

### 2026-12-25 后续：组件/混合、生物/作物/食物实测

- `BindingPart` 从冻结的 PartLedger 槽位与 BindingIdentity 派生逐角色组件身份及数量，显式区分见证与确定来源；网络版本 6、详情提示和 TSV `part_identities` 接入。`Bundle.mixTraits` 按明确物理基准调用逐维度运算，合金明确计数份额；缺可信质量/物质的量报告缺失，不对一般 family fraction 擅自解释或对 RGB 做任意颜料平均。
- 生物器官规则扩展到动物、植物、真菌，生成 organ/environment 与明确来源种属 trait；不把捕食者/掉落者误认为物种。作物种子、根、茎、果实拥有物种和器官维度。食品热配方只从一致已知来源脱去器官数据显式声明的 labile role；三种炖菜由真实配方槽位合成内容，四种鱼桶使用对应源生物，冻结前收拢已证明 shell+content。虫蚀石材移除加元素假化学反应，保留基体和携带实体 trait。已声明合金为非基本混合物，排除误报 long。
- 同 seed 418292 的当前调查：`binding-consistency-checkpoint-2026-12-25.csv`，可用 `python tools/binding-consistency-audit.py <elesora输出目录> --baseline <基线目录> --out <输出目录>` 重跑。1362 项，1232 ok、118 opaque、12 unknown、0 long、0 mismatch；重点检查 117 pass、11 fail、11 unknown、11 review。作物 12/12、食物 22/22、木种 13/13、生物专项 2/2、完整性 3/3；相较第一轮 622 物品公式变化、319 trait 变化。
- 尚未闭环：颜色基体/染料与蜡烛共同质量、tipped_arrow、蜂蜜与药水添加剂、炭/砖热转化、其他未知物品和默认 SUBSTANCE 团簇，以及阶段 2 未表现组分池。运行期栈级身份和真正的跨基材染色反应仍需完成；不能把默认快照部件身份当作玩家实际配方。现有回归为选择性测试与隔离服务器验证，未声称全项目 build 已通过。


### 2026-12-25 容器/热加工后续验收

- 蜂蜜块为 4 份真实蜂蜜而非 4 个玻璃瓶；蜂蜜瓶壳与内容分离。喷溅/滞留药水分别解析火药与龙息内容，药箭按 8 支箭与 1 份药水配方证明 payload 的 1/8 份额。龙息自然交互来源显式声明。`BindingPart` 支持整数分母，网络版本 7；尚未把任意运行时 potion stack identity 接入公共物质数据。
- 修复数据包指纹：对合法资源目录、跨命名空间配方/loot/tag 与叠加 tag 内容进行稳定哈希，不再吞掉非法空目录错误；读失败时不继续伪装为相同指纹。
- 热加工按所有真实热配方候选的组织 `labile_roles` 同意才能导出精确剩余元素，木材与木炭不再同式。质量采用全部合法候选的最小模型保留质量上限，而不是平均导致较轻原料增重；这仍是模型估计，阶段 2 需独立单位校准和显式剩余质量池。温带组织湿度回归测试同步。木炭 BNO2/65.49，橡木 B2NO2/80.86；生牛肉 B2OL/6.58，熟牛肉 BOL/5.04。
- 隔离世界 `build/binding-thermal-mass-l44wbf_7`，seed 418292，1362 项，1233 ok、118 opaque、11 unknown、0 mismatch，内容、生物、作物、食品、木制品专项通过。同 seed 重启公式/trait/部件 identity 及快照字节稳定；扩展质量比较发现 7 个矿石质量漂移（copper_ore、deepslate_copper_ore、lapis_ore、deepslate_lapis_ore、redstone_ore、deepslate_redstone_ore、nether_gold_ore），因此重启整体仍不算通过。见 CSV 的 restart_mass_identity 行。需修复矿石 bundle 各组分的冻结质量来源，而非放宽断言。`tools/binding-isolated-run.py` 现在把质量纳入重启比较。
- 未闭环：染料/混凝土粉末/蜡烛的公共基体和来源约束、砖烧制（粘土需可信矿物/挥发角色）、矿石重启质量、各未知物品及默认 SUBSTANCE 大簇、阶段 2 显式质量池和完整回归。保持缺证据为未知，禁止添加虚构元素。完整逐项 CSV 位于隔离世界 csv-reload 目录。


### 2026-12-25 种子研究复验、矿石冻结与结构物品覆盖

- 旧 7 矿石重启质量漂移已修。`OreView` 独立采样 RNG 由 world seed + 完整矿石 ID 导出，固定参考空间原点；遍历真实配方所有备选，矿物候选不一致保留拒绝。采样不推进游戏随机流。`BundleComponentStore` 与 schema 32 归档同时持久化非物品族组分的精确元素/variant 计数及 bundle 权重，包含未解组分，不在重启时重新生成；schema 31 原档保留，须显式迁移。独立新世界/重启复验均通过。
- `tools/binding-reproducibility-audit.py` 对独立隔离 world 的最终 TSV 和 snapshot SHA256 做行对行可复现性对照。418292 两个新世界 1362 行 formula、mass、traits、parts、root、primitive、phase、variant counts 全同，归档 SHA256 同；418293 重启亦全同，1233 个双边已解析物品全变式、1050 个实际元素/variant counts 变化、1024 个质量变化。报告 `build/binding-seed-reproducibility-2026-12-25/summary.json` 与 `seed-comparison.csv`（本轮结构图案/书本更新前的实验版本）。下一轮新数据/代码后应再跑多种子；不将两种 seed 通过等同于所有 seed 均无缺陷。
- 依据原版 trial chambers 的 flow/guster/scrape pot NBT 和 end city ship 的 Elytra 标记补充结构来源；23 陶片同基体、各有独立 pattern trait，鞘翅纳入膜组织。签署/附魔书继承对应的书本装配、材料与单位质量，`preserve_assembly` 的 exact 域必须有解析出的完整部件，不允许把复合物缩成普通单一物质；状态仅标识载体类别，具体文本/附魔仍是运行时 stack 数据。药水旧测试更新为分别核查三种壳和明确添加剂。
- 最新 `build/binding-book-assembly-ery092hz`：1362 项，1239 ok、118 opaque、5 unknown、0 long、0 mismatch，CSV 140 pass（含重启检查）/6 fail/5 unknown/11 review。全部 1362 项重启 formula、mass、traits、part_identities 0 变动且归档字节全同。余 6 fail 是染色的 5 项与砖烧制，未知 bundle（1.21.1 experimental datapack 才有真实配方）、firework_star（特殊配方/动态配方组分）、globe_banner_pattern（交易）、elesora:compound_sample（动态物质栈）、elesora:elebook（手册）。
- 完整 build 首轮出现旧 potion/material 关系契约、variant mass、FieldRules 等错误，随后挂起已终止本次构建；药水旧测试已修并通过，不宣称全 build 通过。进一步发现精炼金属的部分单条 raw→ingot 公式输入不支持输出（例如 raw_copper NNd2→copper_ingot NOl2），现有 union support 无法发现，须按配方候选逐项检查，不可用随意元素修补。`Primitive.rawShape` 的字符串 hash 选元素也应审计：元素应由世界性质和可信来源约束导出，而非固定索引 hash。后续优先矿物/精炼来源、显式质量池与逐配方支持检查，再按计划染色/砖/未知物品/大簇及运行时栈和全回归。


### 2026-12-25 22:03 地质谱系、玩法生态位与逐配方审计

- 依 `DECISIONS WG3 / UNIFIED-MATTER-PLAN §3.1 / PRINCIPLES §0–2`：删除 `Primitive.rawShape` 根据物品名 hash 强选元素的伪差异。`MineralLineage` 读取真实 smelting/blasting 槽、采样掉落及当前 seed 物性约束，原矿使用现有 projection 明确先验求解，精炼物保留每个原矿输入都支持的精确 variant/count；不同观测不能因省力同解而合并（等价观测允许局部重合）。矿石表示按 WG3 品位权重对实际矿物/粗矿和脉石作有界整数化，仅为代表式，独立保存 bundle 份额，尚非真实运行时库存。矿物与粗矿、相态、来源不再用强制相同配方族解释。10 精炼、3 粗矿、19 矿石成功；无未解谱系，3 粗矿/锭组成不同且符合逐配方 variant/count，无模型增重。未分配的冶炼余量不能宣称已经释放或可回收。
- `NicheSpec.observed_capability` 由 datapack 的 `fuel`/`tool` 生态位规则声明，使用实际燃料表与原版 Tier 修复材料观测，求解时筛选满足现有 `min` 的候选，而非指定元素 ID 或编造功能。两个 seed 均 4 项矿物玩法验证通过（煤 fuel，钻石、铁、金 tool）；现有 niche 诊断报告 9 种功能均有材料覆盖，但不代表所有实际玩法已经完成。418292 示例：原铁 OlAk→Ol（金属），原金 BAk2→Ak2，原铜 B2Et→Et；煤 M，钻石 N2Os3。先验与可观测的功能条件共同作用，种子改变实际解。`BindingSavedData` 指纹加 `COMPILER_REVISION`（算法变更必须改变身份指纹），不覆盖旧归档。
- `RecipeSupportAudit` 独立逐配方（非 self-reference）实际 variant 支持。每槽候选交集再跨槽并集才是 GUARANTEED，原全 recipe union 不能证明所有备选。`bind_recipe_support.tsv` / `binding-recipe-support.csv` 保留每条规则来源、缺失及未知、单槽精炼 exact_retention、观察到的功能生态位；有明确外部 reaction 的额外输入待核实，不直接当作守恒通过。418292 1240 条中 1184 guaranteed、44 union_only、12 unsupported；418293 1182/44/14。此为元素支持和单槽矿物计数的审计，非全量数量/能量证明。新增 `variant_counts` 明确 index:variant:count，保留旧 counts 兼容字段。矿物专项 11/11、玩法4/4，两 seed 均过。
- 最新隔离 `build/binding-mineral-niches-dhnes9i_`（418292）及 `binding-mineral-niches-repeat-9wog0n_m`（独立同种重建）、`binding-mineral-niches-alternate-hfllbru9`（418293）。1362 项，1239 ok、118 opaque、5 unknown，0 long、0 mismatch，same-seed 独立重建与重启全字段及归档 SHA256 一致；两种 seed 1239 个解析项不同式，1067 实际元素/variant counts 变化，1032 质量变化；对照 `build/binding-seed-reproducibility-mineral-2026-12-25/summary.json` 与 `seed-comparison.csv`。最新 checkpoint 157 pass（含同世界重启）/6 fail/5 unknown/12 review，另一 seed 155 pass/7 fail/5 unknown/12 review（重启单独通过）。矿物/玩法真实测试已过，但更多严格配方审计揭示了额外缺口。专项测试 `MineralLineageTest`、`OreSolverTraceTest`、`BindingAuditPolicyTest`、`H1WbSnapshotStabilityTest` 已在各切片通过；完整 build 此轮未通过/未重跑。
- 下一步以 BR4/U2 为准：独立证明 per-unit moles（实际 `IngredientInventory` 或 `WorldFormUnits` 校准，不从最终 unitMass 除 molarMass 反推再自证），计算显式未表征质量池/赤字；记录未知质量与有证据的开放边界释放，不把模型 mass/grade 当实际数量。当前严格 unsupported 的实际来源含多种染料（如 lapis→blue_dye、sea_pickle→lime_dye、lily→white_dye）、sugar_cane→sugar、bamboo→stick、vine→mossy、map cloning；查真实配方、颜色和生物 role 后共同求解来源与基体，不从错误 formula 删元素来美化。glazed/潜影盒、砖/粘土、默认大簇、未知物品、实际实例栈与全回归仍待验收。`OreView.collect` 后期统计须区别冻结的品位与重算观察值，防止研究报告把两者混淆。

## 阶段 2：未表现组分/杂质池

1. Binding/组成视图与质量账本增加显式“未表现组分/杂质”池分量。
2. 审计：记录质量 > 元素组成/体积/形态纯质量下限时，若有显式池/trait/部件解释则允许，否则报 `unrepresented_mass`；质量 < 纯元素下限报错。
3. 反应/开放边界可将池作为有记账的释放/逸散通道，不允许未知质量凭空消失。
4. 测试：同式不同质量解释、守恒、开放释放、旧快照缺省语义。

## 阶段 3：错误数据与求解修复（按类切片）

### 3.1 确定性叶子错误
- 蜂蜜：honey_bottle 保留蜂蜜组成，不丢失为 glass_bottle 同式；修 root 自指/环。
- 炖菜/汤：统一 CONTENT，content 由食谱食材组成，移除自引用。
- 生物桶：content 取实体生物组成，不引用桶物品自身。
- 药水：splash 计 gunpowder、lingering 计 dragon_breath，内容来自 potion/brewing；tipped_arrow 为 arrow+药水。
- 潜影盒：壳+箱复合物/容器，补 exact/颜色域。
- infested_*：移除加 O 的 STATE，改生物/实体携带表达。
- 烧制/烹饪：charcoal 等有转化组成与不增重；生熟差异；sponge/brick 等复核失重。
- 蜡烛：颜色 trait 统一，修染料来源污染。
- glazed_terracotta：重新求解，非简单等于 terracotta。
- form：仅方块/形态物品要求并补数据。
- 92 项通用 SUBSTANCE：逐项给出来源/领域约束或锚点，不再共享默认式。

### 3.2 子系统集成（只动 binding 接口与数据）
- 生物/实体：肉、腐肉、眼球、墨囊、slime、骨、羽毛、膜、鳞、blaze/breeze rod、gunpowder、pearl、tear、prismarine、nautilus、heart、honeycomb、leather、egg 等按物种/器官 trait 求组成。
- 植物/作物：花/蘑菇/树苗生物子系统，作物/种子作物子系统，携带颜色/物种 trait。
- 木种与地质/土壤：物种/岩种 trait 区分，pure form 继承；修 root。
- 染料/颜色：统一基体 + RGB/颜色 trait，修复 16 色质量/公式/产率一致性；随后验证 wool、carpet、concrete_powder、candle、banner、bed 等 exact/染色域。
- 修复后复核：white/red/cyan wool 与 carpet 一致，brown/green concrete_powder 一致，candle 16 色一致。

## 阶段 4：全量验证与验收

1. 单元测试 + `gradlew build` + 服务端 smoke。
2. 在隔离新世界重新生成 dump/review/sanity，逐类核对：
   - 所有已知错误项消失或得到正确 verdict/原因。
   - long 只剩真正基本物品超限；multiYield 降级；convention 只剩合法等价换算或归零。
   - ledgerError 清零；unrepresented_mass/gain 仅真实错误；unknown 仅无据物品。
   - opaque 名单与显式忽略规则一致。
   - 木种/颜色/物种/生熟/容器/药水/烧制回归样例逐项核对。
3. `git grep` 检查依赖方向、无硬编码物品名、无注释、无未使用代码。
4. 更新 `docs/BINDINGS.md`、`docs/DESIGN.md`、审计记录与覆盖登记。

## 验收不变量

- 任何新概念走 `preds/`、`rules/`、`binding/<type>/` 三件套，不新增顶层目录。
- 代码零具体物品/元素名；规则进 datapack；config 只留运行时标量。
- 快照是编译期一次求解、运行期只读；规则变更不静默回溯旧世界。
- 所有集合遍历有序，采样上下文哈希，审计结果确定性可复现。
