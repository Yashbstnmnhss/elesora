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
