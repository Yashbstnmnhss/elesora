# AGENTS.md

## 0. 项目

- Elesora，NeoForge 1.21.1，Java 21，main 包 `com.agsl.elesora`。
- 设计总纲：`docs/DESIGN.md`；系统与包边界：`docs/ARCHITECTURE.md`；分系统文档：`docs/systems/`。
- 代码里不写注释。

## 1. 先查资料，不猜

涉及 Minecraft / NeoForge 的 API、注册、datapack、日志，先用 `mc-ai-coding` MCP，不凭记忆：

| 场景 | 工具 |
|---|---|
| 版本/文档 | `list_neoforge_versions` `list_forge_versions` `search_neoforge_docs` `get_neoforge_doc_summary` `get_forge_doc_full` |
| 崩溃/日志 | `analyze_log` |
| 数据包/资源 | `validate_bp_json` `validate_addon_manifest` `list_knowledge_resources` `read_knowledge_resource` |

查到的结论才写进代码；版本不匹配时按实际版本，不拿邻版顶替。

## 2. 分层与依赖

```
L0 热力学/动力学（公理）      thermo, reaction/kinetics 的参数
L1 物质表达                  substance（element/compound/bundle/descriptor/name）
L2 转化                      reaction（通道、机理、催化）
L2.5 执行环境                container（ReactionEnvironment + 工作站适配 + enclosure）
L3 融合                      binding（compile/query/domain）
L4 物化                      materialize（form/phase/gas/device）
L5 发现与命名                discovery
平台                         platform（入口、config、network、command、presentation）
```

- 依赖只能向下；`reaction` 只依赖 `ReactionEnvironment` 接口，不认识具体方块。
- `presentation` 只读，服务端包不得 import client。
- NeoForge `DeferredRegister` 只出现在 `content`。
- datapack 解析只在 `rules` 与各系统的 `*Spec`/`*Rules` codec；运行期只读 Holder。

## 3. 不变量（始终成立）

- R1 压力是派生量：`P_i = n_i·R·T/V_free`，`P = ΣP_i`；不存 P。
- R2 分压可加；同组成同物质合并为一个 `n_i`。
- R3 质量守恒；开放边界逸散是唯一汇（衰减），其余每步可追溯。
- R4 密封容器受饱和蒸气压约束（相变接入后生效）；当前未启用相变。
- R5 通量由势差驱动（ΔP/Δμ），不写“某气体跑得快”的特判。
- R6 渲染只读；粒子/云/雾不得写回账本。

## 4. 原语 vs 视图

- 原语：`Element`、`ElementCount`（组成）、`MoleculeGraph/Compound`、`Bundle`、`Phase`、`T/P/V/n_i`。
- 视图：式子、family、质量/密度/熔沸点/颜色、溶液/合金/食物/药水（Formulation）、Assembly、缺陷、命名。
- 视图可以缓存，但不得成为第二真相；身份只由原语决定。
- 概念等级判定（原语/状态原语/派生封装/codec 视图/domain 投影）见 `docs/ONTOLOGY.md`；派生量不落盘。

## 5. Bindings

- `compile`：世界初始化/reload 求解，产物是快照。
- `query`：运行期只读。
- `domain`：领域投影 + 视图 + 薄适配器；动植物、食物、药水、装备、合金、附魔、烟花都是 domain，不是并列引擎。
- 新增领域 = 新目录 + datapack JSON，不改引擎。

## 6. 物化

- `materialize` 负责“相态在世界中的体现”：气、液、固、Form（锭/粉/块/瓶）、相变后的新物质。
- gas 属 materialize；内部抽象为 `engine`（输运/守恒）与 `presentation`（云/粒子/方块形态），互不越界。
- 新物质进入世界只通过物化（material × form），不写特判配方。

## 7. 数据

- datapack：`data/elesora/<type>/<id>.json`，一对象一文件，路径即 id；加载器统一在 `rules`；Holder 每系统一个；`/reload` 必须全覆盖。
- 规则（物理常数、领域投影、anchors）进 datapack；config 只留运行时开关（预算、衰减、渲染 alpha）。
- 禁止同一数值同时存在于 config 与 datapack。

## 8. 工作方式

1. 小步：一次只做一个可验证切片；重构提交不改行为。
2. 证据：`gradlew build` + 测试 + `tools/smoke-server.ps1`；涉及渲染时跑客户端 auto-demo 并给截图/日志。
3. 迁移：包移动与逻辑改动分开；每阶段 `git grep` 检查依赖方向。
4. 清理：删除死代码、未用 import、全限定名；不写注释；不留“临时”命令。
5. 确定性：集合遍历有序，采样用上下文哈希，禁止顺序随机。
6. 性能：节点/物种有预算，缓存按 tick 失效，不逐帧分配大对象。
7. 不新增注册表/物种表：物质身份来自元素表与绑定；需要新数据时先问“是不是已有原语的视图”。

## 9. 已知边界

- 相变未启用（`phaseOf` 接口保留）。
- 气体体积份额 `v` 目前只归一记录，尚未参与压力/输运。
- 发现系统、materialize 的 Form、容器状态持久化尚未实现。

## 10. 数据驱动铁律（长期有效，不许只做一半）

数据层只有三件套，任何新需求都往这里放，不另开新机制、不另开新目录：

| 层 | 位置 | 语义 |
|---|---|---|
| 谓词 | `data/elesora/preds/<id>.json` | 原版 predicate 语义：`condition` 键 + `all_of` / `any_of` / `inverted` / `reference`（`name`）；我们只**扩展**条件类型（`elesora:item_id` / `has_tag` / `lacks_tag` / `match_block`），不另造选择器语言 |
| 基础规则 | `data/elesora/rules/<id>.json` | 全局单例（thermo/kinetics/naming/gas/ambient/mass/properties/biology/objects/continuity/palette/assets/solver） |
| 类型化规则 | `data/elesora/binding/<type>/<id>.json` | 一个 `binding/` 目录装所有 per-target 规则；`<type>` 是 `binding/` 下的子目录，目录名即类型前缀（projection/anchor/variant/domain/container/container_view/conversion/reaction/role/medium/source/contribution/generated/...） |

- 新增概念 = 新类型子目录 + 新 decoder；**不新增顶层目录**。
- 不写 `minecraft/` 目标命名空间目录：目标 id 写在 JSON 的 `id`/`ids`/`tags` 里。
- 同一机制必须贯穿到底：谓词可复用、引用可嵌套、报错有 WARN；不许某处 JSON 化、某处又写 `if`。
- config 只放运行时标量；身份/关系/组成/表现一律进 datapack。
- 旧目录迁移完后必须删除，不留两套真相。

## 11. 设计总纲摘要（长期记忆，详细见 docs/DESIGN.md）

1. **规律恒定，显现随机**：元素表/数值/命名/特例落点每存档由种子生成；周期律形状、公式结构、算子原语、守恒律恒定。
2. **静态规则进 datapack，动态结果进 SavedData**；规则变更不回溯旧世界（版本哈希 + 快照）。
3. **一切表现是计算的下游**：颜色/气泡/放热/沉淀/毒性都由绑定与热力学算出，禁止"看到 X 就判 Y"的特判；代码零具体物品/方块/元素名。
4. **原语最小集 = Relation / Constraint / Preference + Priority**；tag/配方/组件/锚点/覆盖只是这些原语的 codec 视图。
5. **谓词用原版语义**：`condition` + `all_of` / `any_of` / `inverted` / `reference`；叶子优先复用原版类（`ItemPredicate`、方块/实体 predicate），只扩展确实缺的类型（`elesora:item_id/has_tag/match_block`）。
6. **数值提供器对齐原版**：`values/`、`counts/` 的 `type` 与原版 context provider 同构；只保留仍在用的类型，不留死分支。
7. **守恒三律**：支撑 ⊆ 输入、每种元素计数不增、质量不增；不守恒不改数值硬凑，打 `nonSynthesis` 标签。
8. **绑定是世界编译期的一次求解**，运行期只读快照；结果确定性（有序遍历 + 上下文哈希，禁止顺序随机流）。
9. **身份只由原语决定**：组成（元素计数）、图结构、结构态；名称/颜色/相态图标/图案是视图，可缓存但不得成为第二真相。
10. **物化 = material × form**：`Assembly` 部件（head/handle/shell/content/mixture/bulk），`shell ⊕ content` 由 `use_remainder`/`potion_contents` 推导，不写名单。
11. **结构态**（非晶/多晶/单晶/颗粒/纤维）由冷却速率与成核速率之比判定，不查表。
12. **改设计先改文档**：`docs/DESIGN.md`（总纲）→ `docs/BINDINGS.md` / `docs/DATAPACK.md`（分系统）→ 再动代码。

## 12. 物质概念（写死，不许混用）

三种身份，判定是**可计算谓词**，不是存储字段：

| 概念 | 构成 | 身份 | 守恒/分离 |
|---|---|---|---|
| **化合物**（含**单质**，广义） | 元素按固定配比成键；单质是 `fractions = {自身:1}` 且图连通的退化情形 | 组成 + 结构哈希（同组成不同结构 = 不同物质） | 按计量守恒；断键才算分离 |
| **组合物**（装配，`COMPOSITE`） | 有角色的部件集合（`head/handle/shell/content/bulk/mixture`） | 部件列表 + 角色；`parts ⊆ formula`，Σparts = 式 | 部件**可分离**；工具可拆、容器可倒空 |
| **混合物**（`Bundle` / `Formulation`） | 多组分**无键**，分数归一 `Σf = 1`；每个组分自带相态 | 组分集合 + 分数 | 分离 = `Bundle` 的逆运算（按相/溶解度/沸点拆）；质量按分数加权 |

- 单质 ≠ 第四类：它只是化合物的退化，代码里不建第二套模型。
- 是否混合物 = `fractions.size() > 1`；是否稳定 = `ΔG_mix < 0`；是否分相 = `ΔG_mix > 0`（binodal）——全部**派生**，不写 `isMixture` 字段。
- 矿石 = `(1−g)·脉石 + g·矿物`；合金/溶液/熔液/食物/药水统一为 `Formulation`（`medium + actives + state + responses`）。
- 随机性与数据边界：数据只给**约束/先验/分类**（predicate、profile、phase、`primitive` kind），**不得写最终组成**（`formula`/元素计数）；组成由世界种子 + 求解器确定性采样得到。唯一允许写死组成的是：`anchor`（世界事实）、`item` 显式覆盖、玩家覆盖。数据里出现“答案”就是把涌现性换成查表。
