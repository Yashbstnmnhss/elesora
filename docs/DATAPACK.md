# Datapack 设计（改革指导）

`rules/fluid.json` 的 reactions 条目可设 `reservoir_only: true`，仅允许有限库存与无限储层接触时触发。缺省 false 允许两种场景。旧包若靠排列顺序屏蔽反向通道，需显式标出仅供储层的通道。

实施时使用[重构手册的 D1–D7 数据清单](REFACTOR.md#datapack-migration)。R07–R19 逐步替换读取与发布职责，保持现行资源路径。

> 状态：设计定稿；部分已实施，实施状态以代码与 `BUGS.md` 为准（§13 是 2026-12-11 的历史快照）。
> 适用范围：`src/main/resources/data/elesora/` 下全部自定义数据。
> 关联：`docs/DESIGN.md`（§16.80–16.86 绑定派生）、`docs/PRINCIPLES.md`（约束密度/退化性）。

---

## 本轮数据边界（实施提案）

<a id="rule-pipeline"></a>
### 数据分区与重载设计 · 2026-12-17

新工作按本文开头的三类入口与 §14 的现行布局执行。§3 的每概念顶层目录方案、§10–11 的旧迁移与删除清单只作历史记录，不能据此新建目录或删文件。以下是改造提案，未修改实际加载器。

#### 一条需求应该放在哪里

本次统计 src/main/resources/data/elesora 下的 JSON，preds 1 份、rules 34 份、binding 371 份，后者有 39 个直接子目录。下面按用途归类，无需搬动文件。recipe、tags、loot_table 等原版资源沿用各自入口。Java 包按职责分，数据按作者需要覆盖的最小单元分，两者无需一一对应。

| 作者要改变什么 | 已有入口 | 处理时机 |
|---|---|---|
| 哪些目标符合条件 | preds，沿用 condition 组合、嵌套 reference 与已有叶子 | 加载时检查引用，依赖标签的判定等该代标签就绪 |
| 哪条规律适用于所有目标 | rules 下的 thermodynamics、kinetics、heat、fluid、forms、palette、solver 等单例 | 统一解码、校验单位与取值，按影响范围选择版本 |
| 证据来自哪里、如何约束 | binding 下的 generated、source、observable、anchor、projection、variant、item、exception | 编译为关系、硬约束、偏好和优先级，记录规则来源 |
| 如何取参数与划分材料 | binding 下的 value、count、axis、field、class、volume、ore、alloy | 编译时解析提供器和分类，区分件数与连续量 |
| 什么设备能执行何种操作 | binding 下的 container、container_content、container_view、absorbent、medium、conversion、reaction | 编译能力与可用路径，运行时再核对当前余量和边界 |
| 如何解释同一份材料 | binding 下的 role、domain、food、equipment、potion、firework 等 | 领域投影只读结果，不能覆盖实例库存 |
| 世界已经决定什么、玩家还剩多少 | 世界绑定快照与对应载体各自保存 | 两者都不进 datapack。运行预算和表现开关留 config |

**已有实例**。binding/anchor/water_not_flammable.json 的 require 引用 preds/water_not_flammable.json。后者组合物品条件和标签排除。两个文件可以同名，因为一个提供约束，一个提供条件。引用能解析只证明连线成立，还须验证该锚点是否命中、有无反例及最终效果。资源路径、JSON 内业务 id、目标物品 id、谓词引用名要分开诊断。

**新增玩法示例**。若让某类多孔材料参与洗脱，先检查既有 absorbent、medium、role 和基础规则能否表达接触与容量。可复用的目标资格提到 preds。通用的交换规律写成纯函数，已有参数优先复用。仅当现有类型无法表达某种独立关系时，才在 binding 下新增一个类型及其 decoder。实际吸附量跟随该实例。禁止为每对织物和溶剂存一张回收率表，也不假定现有 decoder 已支持可逆交换。

#### 加载器建议拆分

RulesReloadListener 已有 prepare、等待屏障、应用阶段，以及 RulesSnapshot 和 ViewSpecs。当前 loadTree 按资源路径有序选择资源栈最后一项，另有单独扫描 container、observable、axis、food 等目录的路径。应用时逐项更新 Holder，部分检查在更新后执行。优先消除重复读取、错误定位不足和半更新风险。以下名称是 rules 包内的候选拆分，无需新增注册表。

| 职责 | 建议输入和输出 | 关键约束 |
|---|---|---|
| RulesReloadListener | 生命周期回调 → 调度一次候选构建与发布 | 保留现有平台入口，移出各领域逐文件解析 |
| RuleResources | 资源栈 → 有序有效资源及来源 | 保留命名空间、完整相对路径、覆盖来源。先核对每类当前覆盖或累加语义，不能一律改成最后一项 |
| 现有 Spec / Rules 与分组解码函数 | 有效资源 → 类型化候选和诊断 | 共用路径裁剪、错误收集和排序。特有字段与默认值由类型拥有。每个条目只有一个权威解码结果 |
| RuleValidation | 候选、引用、标签与配方证据 → 可发布结果或拒绝原因 | 检查缺失引用、环、重复业务键、非有限值、非法单位、冲突和无匹配。诊断带路径、字段、目标及引用链 |
| RulesSnapshot 与各系统 Holder | 验证通过的不可变分组 → 同代只读视图 | 既有 Holder 逐步改为读取同一已发布版本的对应切片。避免在每个 Holder 另存一份独立可变真相 |
| binding/compile 与 query | 指定规则代、世界输入、原版证据 → 世界绑定快照 | 编译器不读未发布的全局临时值。运行查询只读该世界选定版本，快照缺失有明确降级 |

#### 重载、失败与旧世界

1. **准备**。固定本次有效资源和来源，构造候选。解码时不调用旧 Holder 取新规则的依赖。引用按类型与完整路径解析，循环报出整条路径。按原版证据就绪时机补做验证，不能把暂时缺失的标签当成空集合。
2. **验证**。必要单例损坏、被引用项缺失、硬约束无解或单位不合法时拒绝对应候选整代，保留旧代。初次启动无旧代时给出具体失败原因，禁止发布半份数据。可选且无人引用的展示项可以 WARN 并使用明确的默认展示。不可悄悄削弱硬约束。
3. **发布**。先完成所有可能失败的构造。由同一个发布点切换不可变引用，一次操作开始时捕获一次版本，末尾版本改变则重新验证或零写入退出。依赖缓存按版本失效，通知在成功后发送。过渡期间逐项 set 仍存在时不得宣称具备原子发布。
4. **分开处理版本**。所有路径都参与 reload。文字、配色变化只刷新展示。影响身份的规则变更产生新候选，已有世界继续使用已固定的身份与所需参数，不能把新规则混入旧身份。未固定的动态过程参数只在明确兼容时用于下一次操作。缺少旧参数且无法恢复时暂停相关写入，先报告迁移需求。旧世界新增目标若依赖未保存的旧规则，保持未知直至明确迁移。
5. **核对指纹覆盖**。当前 hashResources 对 elesora 命名空间内有效 JSON 的路径和原始字节做摘要，BindingSavedData.fingerprint 另合入种子、schema、配方图和 configSalt。纯格式变化可能改变摘要，其他命名空间参与解码的资源也要检查是否被覆盖。建议保留资源摘要供诊断，另按实际依赖计算身份、过程和表现的兼容性。规范化时排序对象键，保留有语义的数组顺序。摘要不等于可恢复的历史快照。

#### 最小验收集

| 输入变化 | 必查结果 |
|---|---|
| 同路径被高优先级包覆盖，再移除覆盖 | 可定位生效来源，撤包后恢复，无重复条目 |
| 不同目录同文件名、不同命名空间同路径 | 按类型和完整资源键区分，业务键冲突明确报告 |
| 嵌套谓词 A → B → A，或引用已删除的项目 | 输出引用链，旧代仍完整可用 |
| 只改颜色、只改规则空白、只改一个硬约束 | 分别检查显示变化、语义稳定和新旧世界隔离 |
| 发布前故意使最后一个必要分组失败 | 所有读者仍见上一代，缓存和客户端版本不前进 |
| 含非默认变体的组成保存再加载 | BindingSavedData 当前组成条目只读写 element 与 count。先确认该路径是否接收变体，再测逐项等价。若可丢失，升级 schema 并明确旧档缺省含义，禁止推测旧变体 |

第一步只做扫描路径清单与上述测试，第二步提取无行为变化的资源读取，第三步才调整验证和发布。每步比较有效资源键、规则数量、阶段命中与同种子快照。不要在同一改动里搬数据目录、换存档格式和改变求解结果。

程序式料理、合金和武器共用现有三类数据入口。输入资格用 preds，基础物理参数用 rules，领域约束、来源、角色和适配用 binding 下的类型。新增类型要有 decoder、引用检查、重载与错误证据。原版批量观测沿用 binding/generated。本文不新增可直接复制的未实现 JSON 键。

允许声明候选条件、设备能力、工艺偏好和适用边界。禁止给每一道菜列最终分子式、每种武器列固定最优材料、从颜色值指定可回收物种。世界求解结果由版本化快照决定；实际份量来自运行时持有者；名称、营养、饱和度和材质表现按各自规则投影。配置只负责运行开关与预算。测试夹具中的具体数量不能复制成玩法常量。

## 0. 目的

把"绑定"从**代码里的启发式**搬回**datapack 数据**，并让数据的组织方式与 Minecraft 原生 datapack 完全一致：

- 可被 `/reload` 重载；
- 可被其他 datapack/模组**覆盖或合并**；
- 一对象一文件，便于 diff、局部覆盖、按需启用；
- 代码里不出现任何具体物品/方块/物质名。

---

## 1. 官方 datapack 硬规则（Minecraft Wiki）

| 规则 | 内容 |
|---|---|
| 数据路径 | `data/<namespace>/<registry>/<path>.json`；`<path>` 可含 `/` |
| 标签路径 | `data/<namespace>/tags/<registry>/<path>.json` |
| 一对象一文件 | 官方注册表（`recipe`、`loot_table`、`advancement`、`predicate`、`item_modifier`…）都是**每对象一文件**，不是单文件大杂烩 |
| 覆盖 | 同一路径，**后加载的包覆盖先前的** |
| 标签合并 | `replace:false`（默认）→ 与低优先级**追加合并**；`replace:true` → 完全替换 |
| 标签嵌套 | `#namespace:tag`，可递归；循环引用报错 |
| 可选条目 | `{"id":"x","required":false}`，缺了不报错（跨模组友好） |
| `/reload` | 只重载 tags/loot_table/recipe/advancement/predicate/item_modifier/function/structure；**自定义 registry 必须注册 reload listener** |

结论：**凡是"游戏数据"，一律放进 `data/`；凡是"用户可调标量"，才放 `config/`。**
`getResourceAsStream("/data/...")` 属于伪 datapack，必须消灭。

---

## 2. 现状与问题

| 维度 | 现状 | 官方做法 | 处理 |
|---|---|---|---|
| 单/多文件 | `binding/axes.json`、`biology.json`、`objects.json`… 单文件 | 一对象一文件 | 拆成目录 |
| 子目录 | `binding/items/`、`projections/`、`anchors/` 已是目录，其余是单文件 | 目录 = 一个 registry | 统一为目录 |
| 数据加载 | `AnchorHolder`/`SubstanceGroups` 用 `getResourceAsStream` | `ResourceManager` + reload | 改为 reload |
| 锚点 | `binding/anchors/*.json`（只校验）+ `sources.json`（真正生效）两套 | 单一来源 | 合一 |
| 标签 | `tags/item/state/copper.json`（已死） | 标签是跨包扩展主手段 | 删除并重建 |
| config | `Config.java` 少量标量 | — | 保持，边界见 §8 |

---

## 3. 目标布局（模板 A：每概念一个 registry 目录）

> 2026-12-15 注：现行布局为 `binding/<type>/<id>.json`（`AGENTS.md` §10）。下面的顶层 registry 树是历史方案，保留作记录，不作为迁移目标。

```
data/elesora/
  axes/<id>.json
  niches/<id>.json
  objects/<id>.json
  observables/<id>.json
  properties/<id>.json
  roles/<id>.json
  volumes/<id>.json
  ores/<id>.json
  biology/<id>.json
  continuity/<id>.json
  anchors/<id>.json
  contribution/<type>/<id>.json
  projections/<id>.json
  variants/<id>.json
  values/<id>.json
  counts/<id>.json
  binding/generated/<id>.json
  items/<namespace>/<path>.json
  rules/<id>.json
  world/<id>.json
  tags/item/variant/physical/<id>.json
  tags/item/variant/chemical/<id>.json
```

- 每个目录就是一个"registry"：`elesora:<registry>/<id>`。
- `items/` 沿用 `items/<namespace>/<path>.json`，标识符 = `namespace:path`。
- `data/elesora/binding/` 仍在实际使用（`binding/<type>/<id>.json`，`<type>` 为子目录）；`AGENTS.md` §10 与本文件一致。`binding/generated/` 按 `DECISIONS.md` OT7 保留在 binding 下。

---

## 4. Registry 规格

### 4.1 `variants/<id>.json`（物理/化学变体，新）

```json
{
  "kind": "physical",
  "base": "minecraft:copper_ingot",
  "members": ["#elesora:variant/physical/copper"]
}
```

```json
{
  "kind": "chemical",
  "base": "minecraft:copper_block",
  "members": ["#elesora:variant/chemical/copper"]
}
```

- `kind`：`physical`（= 基体，别名）或 `chemical`（独立物质，不并入基体）。
- `base`：基体 id；`base` 自身不参与派生（物理变体直接取基体组成）。
- `members`：id 列表，可含 `#tag`。用 tag 时，其他包可 `replace:false` 追加。

对应标签：

```json
// data/elesora/tags/item/variant/physical/copper.json
{ "replace": false, "values": [
    "minecraft:copper_block",
    "minecraft:cut_copper",
    "minecraft:chiseled_copper",
    "minecraft:copper_grate"
] }
```

### 4.2 `anchors/<id>.json`（唯一锚点来源）

沿用现有 `AnchorSpec`（`mode: hard|soft`，`require` 为谓词对象），补充 `origin`：

```json
{
  "origin": "boss",
  "mode": "hard",
  "require": { "type": "elesora:item_id", "id": "minecraft:nether_star" }
}
```

- 删除 `sources.json` 与 `AnchorHolder`；`Primitive.ANCHOR` 从 reload 快照读取。

### 4.3 其余 registry

`axes/niches/objects/observables/properties/roles/volumes/ores/biology/continuity/contribution/<type>/projections/items`
**沿用现有 codec，仅把"单文件"拆成"目录 + 一对象一文件"**。字段不变，减少迁移风险。

### 4.4 统一格式（借鉴 blockstates / models / predicates 的语义，不照搬）

只借鉴三点语义：

- **blockstates**：一个文件对应一个对象（路径即默认 id）。
- **models**：引用/覆盖的思想（`id` 自描述、可被其他包覆盖）。
- **predicates**：条件直接用**原版 predicate 格式**（`type` + `all_of/any_of/inverted`），不另造选择器语言。

**键值规则字段**

```json
{
  "id": "minecraft:furnace",        // 可选；缺失则用路径派生（namespace:path）
  "ids": ["minecraft:furnace"],     // 可选；多目标
  "tags": ["#c:..."] ,              // 可选；标签目标
  "when": { "type": "minecraft:match_block", "blocks": "#minecraft:anvils" },
  "kind": "FURNACE",
  "conductance": 0.8
}
```

**规则**

1. 路径 = 默认 id；`id` 覆盖；`ids`/`tags` 多目标；`when` 是原版 predicate。
2. 缺失 `id/ids/tags` → 用路径派生（`containers/minecraft/furnace.json` → `minecraft:furnace`）。
3. `when` 不匹配则不应用；**只有 `when` 时**作为条件规则，在查询时惰性匹配。
4. 标签目标在 `TagsUpdatedEvent` 之后惰性解析。
5. **禁止 `main.json`**；单例也写成 `<registry>/default.json`。
6. **禁止把多个对象塞进一个数组**；每个对象一个文件。
7. **原版已有数据用 `binding/generated/<id>.json` 生成**，JSON 只 replace / 新增特例：
   ```json
   { "source": "block/light", "type": "elesora:light" }
   ```
   代码实现 `source`；生成只填充未被同目标 JSON 覆盖的项。不光是 light（hardness/friction/food 组件同理）。

> 不实现 blockstate 的 `variants` 状态矩阵，也不实现 model 的 `parent` 链；需要时再按 predicate 语义扩展。
> 这条同时适用于 containers、variants、anchors、items、values、counts、axes、observables、volumes、ores…

### 4.5 `rules/forms.json`（物化 Form，2026-12-15 对齐）

- 位置：`data/elesora/rules/forms.json`，全局单例；不新增顶层目录、不在 `binding/` 下另建 Form 定义（binding 只负责消费与对齐）。
- 概念等级：`Form` 是 L4 materialize 的形态分类 / codec 视图，不是化学身份原语；见 `ONTOLOGY.md §3.1` 与 `DECISIONS.md` FM1–FM6。
- 词表：手持 `raw / nugget / dust / gem / ingot / plate / rod / brick / shard`；方块 `block / slab / stairs / wall / pillar / pane / bars / fence / fence_gate / door / trapdoor / cluster / carpet`。`vial`/`crucible` 不进入固相 Form；`bud` 暂缓；木质 `log/wood/stem/hyphae` 不进通用词表。
- 形态声明草案：

```json
{
  "forms": [
    {
      "id": "elesora:ingot",
      "placement": "item",
      "when": { "condition": "elesora:target_tag", "tag": "#c:ingots" }
    },
    {
      "id": "elesora:carpet",
      "placement": "block",
      "when": { "condition": "elesora:target_tag", "tag": "#minecraft:wool_carpets" }
    }
  ]
}
```

- 字段：
  - `id`：Form 词条 id；
  - `placement`：`item` 或 `block`；
  - `when`：复用 `preds/` 原版 predicate 语义与 `elesora:` 叶子条件，匹配目标物品/方块；不另造选择器语言；
  - `requires`（可选，后续）：材料可行性约束，必须是可派生谓词，不得写具体材质/物品白名单，也不得查表决定结构态；
  - **禁止**在 forms.json 写 `volume`/`mass` 数值：体积仍归 `binding/volume/*.json` + `VolumeModel`，方块体积归 `VoxelShape`，质量归 `MassLedger`。
- 匹配确定性与审计：
  - 列表按声明顺序匹配，首个命中生效；重复 id/缺少 when/未知 placement 加载时 WARN 并跳过该条；`elesora:block_item` 叶子匹配方块物品，用于兜底 `elesora:block`；
  - binding 编译期把 form 投影写入绑定快照；`BindingDump`/`BindingAudit` 输出 form 与 `form_unknown`/`form_violation`（均为派生审计量，不写回物质身份）；`placement=block` 命中非方块物品计 `form_violation`；
  - 快照 payload 增加 form 字段；`BindingSavedData` 不新增 form 持久列（form 由编译期投影派生）；schema/版本处理仍按 PS2/PS3；
  - `RulesReloadListener` 加载 `forms.json`，`/reload` 必须覆盖；实现落点 `binding/form/{FormRules,FormRulesHolder,FormProjection}`，启动日志 `forms: 22 entries`。
  - 2026-12-15 已实现：22 个 form 词条（手持 9 + 方块 13）；`BindingAudit` 对全量物品输出 `formUnknown`/`formViolation`（软约束清单固定，`formViolation=0`）；`SubstanceView.Form` 已改名 `CompositionForm`；`elesora:vial` 已移除；`tools/generate_form_textures.py` 从原版 textures 生成灰度 Form 贴图（item 10 + block 10），`tools/generate_form_models.py` 生成 13 blockstate / 43 方块模型 / 22 物品模型；9 个 `elesora:form_*` 手持物品与 13 个 `elesora:form_*` 方块（`FormBlockItem` + `FormBlockEntity` + `FormTint`）已实现。
- 现有 `binding/domain/form.json` 的 `relation: form` 继续是“组成不变、体积变”的关系视图；它不充当 Form 原语，也不作为 form 词表 owner。
- 现有 `binding/volume/*.json` 是具体体积数值的唯一 owner；forms 匹配规则与 volume 标签对齐（如 `#c:ingots`、`#c:dusts`、`#c:gems`、`#c:nuggets`、`#c:plates`、`#c:rods`、`#c:raw_materials`），但不复制数字。
- `carpet` 是薄层方块形态：`#minecraft:wool` → `block`、`#minecraft:wool_carpets` → `carpet`（同材质组成仍由 `binding/domain/wool.json` 管理）；不写“羊毛专属”，不新增结构查表。
- `vial` 删除为独立物品；Ponder 引用改原版空瓶 `minecraft:glass_bottle`，hover/tooltip 仍读栈上组成数据，不改原版瓶子行为。
- 现有 `SubstanceView.Form` 计划改名 `CompositionForm`，避免与物理 `Form` 撞名。

### 4.6 `rules/form_*.json`：Form 属性 / 动力学 / 换算 / 能力（2026-12-15 已实现）

- `data/elesora/rules/form_properties.json`：`base` 公式系数/上下限 + `forms` 22 个形态修正；由 `FormPropertiesRules.CODEC` 加载，`RuleDefaults` 合并，`RulesReloadListener` 启动覆盖，`/reload` 覆盖，日志 `form properties: ... form profiles`。`FormProperties.formValid` 要求世界温度包络（`PhaseEnvelopeHolder` min/max）两端都为 `Phase.SOLID`、满足 profile 与 `forms.json` 的 `requires`。
- `data/elesora/rules/forms.json`：22 条 Form 规则（`id/placement/when` + 可选 `requires`）；`requires` 仅接受材料派生属性谓词（`elesora:material_property` 与组合子），拒绝物品白名单；`FormRules`/`PropertyPredicate` 加载校验，非法条目 WARN 并跳过。pane/bars/pillar/carpet/gem/ingot/plate/rod/brick/shard 的可行性约束已从 profile 迁入 `requires`。
- `data/elesora/rules/form_kinetics.json`：`relax_interval_ticks`、`reaction_interval_ticks`、`solidify_interval_ticks`、`solidify_budget`、`reaction_radius`、`reaction_moles`、`reaction_heat_scale`、`reaction_progress_rate`、`reverse_rate_scale`、`catalyst_min_porosity`、`specific_surface_scale`、`diffusion_penalty`、`reaction_budget`、`diffusion_gradient_budget`、`catalyst { occupancy_limit, deactivation_rate, recovery_rate }`；由 `FormKineticsRules` 加载。
- `data/elesora/rules/heat.json`：新增 `biot_max` 与 `nucleation { prefactor, barrier_scale, amorphous_da, polycrystal_da }`，用于 WS24 Bi 守卫与 WS11/WS19 结构态判定。
- `data/elesora/rules/form_conversions.json`：`units`（22 项，canonical material 单位）与有序 `conversions`（`id`、`input`、`output`、`station`）；由 `FormConversionRules` 加载。已与 `VolumeModel` 物理体积按 `S=2073600` 统一：`volume = units / S`；例如 `block=2073600`、`ingot=230400`、`nugget=25600`、`plate=76800`、`slab=1036800`（1 block→2 slabs）。
- `data/elesora/binding/volume/form_*.json`：9 个手持 Form 物品的精确 ID 体积映射（`form_nugget/shard/ingot/dust/raw/gem/brick/plate/rod`）；`VolumeModel` 精确 ID 优先于 tag/方块体积与 fallback，方块 Form 体积仍由 `VoxelShape` 提供；`FormPhysical` 提供 `mass/volume/density/volumeOfUnits/conservesMass/conservesVolume` 统一投影。
- `data/elesora/rules/form_capabilities.json`：`electrical.max_attenuation`、`explosive.radius_base/radius_energy_scale/radius_max` 与 `capabilities` 阈值（`conductive`/`explosive`/`flammable`/`thermal_conductor`/`structural`）；由 `FormCapabilitiesRules` 加载，日志 `form capabilities: ... entries`。
- 配方：`data/elesora/recipe/form_conversion.json` 使用 `type: elesora:form_conversion`（`ModRecipes.FORM_CONVERSION` / `FormConversionRecipe`），在合成格中按输入 Form 物品的动态 `composition` 物化目标 Form，不写固定物品输出。

---

## 5. 谓词与约束（直接采用 Wiki `predicate` 格式）

`type` 可直接写 `minecraft:` 原版名；binding 只新增少量 `elesora:` 类型，组合子完全复用原版：

```json
{ "condition": "minecraft:all_of", "terms": [
    { "condition": "elesora:target_tag", "tag": "minecraft:logs" },
    { "condition": "minecraft:inverted", "term": { "condition": "elesora:block_item" } },
    { "condition": "elesora:lacks_tag", "tag": "minecraft:volatile" }
] }
```

| 类型 | 含义 | 对应 Wiki |
|---|---|---|
| `item_id` | 精确 id | `items` |
| `target_tag` / `lacks_tag` | 目标命中/不命中标签 | `match_*` + tag |
| `block_item` | 目标物品是否为方块物品（`BlockItem`） | 组件事实谓词 |
| `match_block` | 方块 id / 标签（`AGENTS.md` §10 允许；**尚未注册**，见 `BUGS.md` X24） | 原版 `match_block` |
| `all_of` / `any_of` / `inverted` | 组合（`elesora:not` 在解析时映射为 `inverted`） | 原版 `all_of` / `any_of` / `inverted` |

> `has_tag` / `ratio` / `range` / `phase_is` 是 binding 约束词汇（`BindingPrimitives.CONSTRAINT_TYPES`），不是已注册的 loot condition；anchor 谓词只能使用已注册类型。

投影来源（`BindingPrimitives.PROJECTION_TYPES`）：
`item_tag` / `block_tag` / `component` / `recipe` / `block_property` / `world_fact`。

---

## 5.1 数值提供器（Number Provider 类比）

1.21.1 没有 `number_provider` 注册表；我们的 provider 只保留当前数据用到的两种形式，字段与原版一致，升级到 `context_float_provider` / `context_int_provider` 时可直接换注册表，不动数据：

```
data/elesora/binding/value/<id>.json   // double
data/elesora/binding/count/<id>.json   // int
```

```json
1.0                                   // 常量
"elesora:values/mass_ore"             // 字符串 = 引用另一个 provider
{ "type": "constant", "value": 2 }    // 显式常量
{ "type": "ref", "id": "elesora:values/mass_ore" }
```

已删除未被任何数据使用的 `uniform` / `weighted_list` / `add` / `mul` / `sub` / `div` / `min` / `max` / `avg` / `clamp` / `round` / `floor` / `ceil` / `conditional` / `number_dispatcher`：需要时按原版语义补回，不留死分支。

- 确定性：provider 解析只依赖数据与引用链，不做随机；需要“同物品恒定但非唯一”的取值时用 `seed = hash(itemId + salt + providerId)`。
- `salt` 由调用方传入（质量/丰度/扰动各自独立）。
- `config/` 只放全局标量/开关，具体物品/分组系数一律进 `binding/value/`、`binding/count/`。

### 示例

```json
// binding/value/mass_ore.json —— 矿石质量因子
{ "type": "constant", "value": 1.0 }
```

```json
// binding/value/chemical_delta.json —— 化学变体的扰动强度
{ "type": "constant", "value": 1 }
```

```json
// binding/count/sticks_per_log.json —— 引用另一个 provider
{ "type": "ref", "id": "elesora:counts/planks_per_log" }
```

条件分派器（`number_dispatcher`）已删除；需要时按原版 context provider 语义补回，数据不预写死分支。

### 与 config 的边界

- `config/` 只放**全局标量/开关**（如 `FORMULA_ELEMENT_CAP`、`BINDING_DETAIL`）。
- 具体"这个物品/这组物品的系数"一律进 `binding/value/`、`binding/count/`，可被 datapack 覆盖。

---

## 6. Binding 原语（规则原子）

| 原语 | 语义 | 组成来源 | 守恒行为 |
|---|---|---|---|
| `SUBSTANCE` | 世界/掉落的基础物质 | loot / world | 自身成立 |
| `EXTRACT` | 收缩派生（矿→锭、原木→木板） | 单类输入 | 支撑 ⊆ 输入，计数不增，质量可减 |
| `FORM` | 同物质换形（纯材料/塑形） | 单类输入 | 完全相等（Preserve） |
| `COMPOSITE` | 多部件装配（剑、信标） | ≥2 类输入 | 组成 = 构件并集 |
| `CONTENT` | 容器（桶/药水） | shell + 内容物 | 支撑 = shell ∪ content |
| `ANCHOR` | 外部锚点（Boss/交易/实体掉落） | datapack 声明 | 不派生 |
| `VARIANT` | **物理**变体（铁砧三态、切制铜） | 基体 | = 基体（别名） |
| `STATE` | **化学**变体（风化/氧化/涂蜡） | 基体 + 变化 | 独立物质，不并入基体 |
| `UNSOURCED` | 证据不足 | 无 | 不编造，只打标 |

关系边：`primary`（真实配方）/ `secondary`（状态变换 + `witness`）/ 单位换算环（SCC 池化）/ Preserve（同类短路）。

---

## 7. 考虑维度（决策矩阵）

| 维度 | 要回答的问题 | 落在哪 |
|---|---|---|
| 证据来源 | 配方？掉落？世界？实体？交易？无？ | `projections/` `anchors/` |
| 变化类型 | 物理（守恒）还是化学（变形）？ | `variants.kind` |
| 组合度 | 单物质还是多部件装配？ | `Primitive` 分派 |
| 守恒 | 支撑 ⊆ 输入？计数不超？质量不增？ | 硬律（代码） |
| 相态 | 固/液/气/等离子？ | `properties/` |
| 质量/体积 | 几何兜底还是账本派生？ | `world/` + 账本 |
| 身份 | 由关系还是材质带？ | 关系优先，材质带只作代理 |
| 有效退化性 | 是否塌缩成同一解？ | 审计 / `PRINCIPLES` |
| 数据位置 | config / datapack / code？ | 见 §8 |
| 覆盖与合并 | 能否被其他包扩展/覆盖？ | `replace` / tag 合并 |
| 显示 | 式长、构件、⚠ 标记？ | 显示层（cap/parts） |

---

## 8. config 与 datapack 的边界

| 内容 | 位置 | 例子 |
|---|---|---|
| 用户可调标量/开关 | `config/elesora-*.toml`（`Config.java`） | `FORMULA_ELEMENT_CAP`、`BINDING_DETAIL`、粒子预算 |
| 游戏身份与关系数据 | `data/elesora/**` | 变体组、锚点、投影、质量/体积规则 |
| 算法与不变量 | Java | SCC、混合、归一化、守恒检查 |

**禁止**：在 Java 里硬编码具体 id；在 config 里写"哪个物品属于哪个物质"。

---

## 9. Reload 与标签时序（关键）

1. **注册**：`RulesReloadListener` 必须通过 NeoForge 的 `AddReloadListenerEvent` 注册，否则 `/reload` 不会重载自定义数据。
2. **标签时序**：资源 reload 阶段，item tag 尚未绑定。`variants` 的 `#tag` 成员解析放在 **`TagsUpdatedEvent` 之后**（或在 solve 时用 `BuiltInRegistries.ITEM.getTag` 惰性解析），不要在 reload 阶段直接查 tag。
3. **快照**：reload 产物放进不可变 `Snapshot`，`/elesora audit` 与启动流程都从同一快照读，避免"两次判定不一致"。

---

## 10. 迁移步骤（每步 build + smoke 验收）

| 阶段 | 动作 | 验收 |
|---|---|---|
| P0 | 确认 `RulesReloadListener` 已注册；建立 `Snapshot` 骨架 | `/reload` 日志出现加载条目 |
| P1 | 把 `binding/*.json` 拆到 `data/elesora/<registry>/<id>.json`，改 `loadAll` 路径 | 1244 覆盖率不变，audit 数值不回退 |
| P2 | 锚点合一：`sources.json` → `anchors/*.json`，删 `AnchorHolder` | `unsourced` 不变，anchor 仍生效 |
| P3 | 变体：`variants/<id>.json` + `tags/item/variant/**`，删 `substances.json`、`state/copper.json` | 铜物理族相等、化学态独立、anvil 三态相等 |
| P3.5 | 数值提供器：`values/`、`counts/` 读取器 + 确定性采样；散落系数改引用 | 同一物品多次运行数值完全一致 |
| P4 | 逐概念把单文件拆成一对象一文件（axes/objects/…） | 每拆一类跑一次 smoke |
| P5 | `shape()` 的容器/生材料/anchor/纯度特判迁入 `Primitive` | `shape` 只按 cap 裁；mismatch 下降 |

> 权限备注：package 重布局需要移动/删除文件；已确认 shell 具备该能力（见会话中的权限修复）。

---

## 11. 删除清单

| 文件/类 | 处置 |
|---|---|
| `data/elesora/binding/sources.json` | 内容并入 `anchors/*.json`，删除 |
| `data/elesora/binding/substances.json` | 改为 `variants/*.json`，删除 |
| `data/elesora/tags/item/state/copper.json` | 已无读取，删除 |
| `AnchorHolder.java` | 删除，改由快照提供 anchors |
| `SubstanceGroups.java` | 重命名/并入变体 registry 读取器 |

---

## 12. 验收标准

- `data/elesora/` 下无 `getResourceAsStream` 读取路径。
- `/reload` 后变体/锚点/规则生效（日志可证）。
- 标签可被外部包 `replace:false` 追加（用一个测试包验证）。
- `binding audit`：`long=0 noParts=0 ledgerError=0`，`parts mismatch` 收敛，`tests 166/0`。
- 物理变体严格相等，化学变体严格独立（`DESIGN §16.86`）。
- 数值全部经由 `values/`、`counts/` 解析；同一物品的随机项由 seed 确定，可复现。
- 代码中不存在具体物品/物质/元素名。

---

## 13. 实施状态（2026-12-11）

> 历史快照：下表记录的是一次后续被回退的布局（顶层 registry 目录、`binding/` 移除）。当前代码以 `data/elesora/binding/<type>/` 承载规则，与 `AGENTS.md` §10 一致；`rules/` 承载全局规则。基线数值也可能已过时，勿当作现行验收值。

| 阶段 | 状态 | 证据 |
|---|---|---|
| P0 reload 注册 | ✅ | `Elesora.java:100` `AddReloadListenerEvent.addListener(RulesReloadListener.INSTANCE)` |
| P1 `binding/` 迁移 | ⚠ 后被回退 | 当时 `binding/` 被移除；现行代码为 `binding/<type>/<id>.json`（见上注） |
| P2 锚点合一 | ✅ | `Anchors` 读 reload 快照；`AnchorHolder.java`、`sources.json` 已删；`5 anchors` |
| P3 变体 registry | ✅ | `variants/*.json` + `tags/item/variant/**`；`SubstanceGroups` 读快照；`3 variants` |
| P3.5 数值提供器 | ✅ | `NumberProvider`/`NumberProviders` + `Coefficients` + `values/ counts/`；`12 values, 6 counts`；MassAudit/VolumeModel/MassLedger/MassFactor/FeatureAllocator/Conservation/ItemFeatures 已接线；`NumberProviderTest`/`MassAuditThresholdTest`/`CoefficientsTest` |
| P4 一对象一文件 | ✅ | `main.json` 数量 = 0；`axes`(5+mdl)、`observables`(7)、`volumes`(1+8)、`ores`(6)、`niches`(9)、`containers`(15) 全部拆开 |
| P5 `shape()` 收敛 | ✅ | 容器/生材料/anchor/纯度四处已迁入 `Primitive.reshape/capOf`；`shape` 只做 cap |

**当前基线**

```
number providers loaded: 12 values, 6 counts
block properties: 1060 blocks
reactions: 64 entries
roles: 6 entries
media: 6 entries
conversions: 38 entries
sources: 18 items
atmospheres: 3 dimensions
binding rules loaded: 8 projections, 5 anchors, 152 contributions, 7 observables, 35 variants, 15 containers
binding properties: 1060 blocks (gravity=23, waterloggable=337, lowFriction=4)
binding contributions: {elesora:acoustic=9, elesora:electrical=39, elesora:heat=6, elesora:light=98}
binding acoustic: 45 blocks e.g. [amethyst_cluster=0.9, anvil=0.7, black_wool=0.9]
binding electrical: 46 blocks e.g. [acacia_button=15.0, acacia_pressure_plate=15.0]
binding conversions: 178 relations in 38 groups, kinds={physical=8, hydration=3, oxidation=3,
  scrape=3, coating=4, coverage=6, phase=3, growth=1, infection=1, cooling=4, drying=2}, missing=0 []
binding mismatch: 0 e.g. []
white_concrete: STATE EANOwAnInOnWEeSh  (= powder EANOwAnInOnWEe + 介质元素 Sh)
wet_sponge: STATE Ow2Ar2Ye2Sh2  ≠ sponge Ow2Ar2Ye2
mud: STATE E2Ow2On2Sh2  ≠ dirt E2Ow2On3
infested_stone: STATE SR2On3Ye2  (= stone R2On3Ye2 + entity trace S)
farmland: VARIANT E2Ow2On3  = dirt_path = dirt
binding audit: items=1221 long=0 noParts=0 massTagged=110
               multiYield=89 convention=21 ledgerError=0 unsourced=0
tests: 166/0
```

**已完成的数据格式**

- 路径 = 默认 id；`binding/container/minecraft/furnace.json` → `minecraft:furnace`。
- 文件内可写 `id` 覆盖；支持 `ids` / `tags` 多目标（`loadContainers` 已实现）。
- 单例写 `default.json`，全局规则在 `rules/`（`rules/ambient.json`、`rules/biology.json`、`rules/continuity.json`、`rules/mass.json`、`rules/objects.json`、`rules/properties.json`）。
- 集合按 entry 拆开：`binding/axis/cohesion.json`、`binding/observable/phase.json`、`binding/volume/ingots.json`、`binding/ore/ingots.json`。
- 变体成员用标签：`tags/item/variant/{physical,chemical}/<id>.json`。
- 来源声明：`binding/source/<origin>.json`（`{ "id", "origin", "items": [...] }`），只声明 provenance，不参与组成。
- 介质与角色：`binding/role/<role>.json`（`tag` 或 `property+order`）、`binding/medium/<medium>.json`（`{ "id", "role" }`）；`binding.medium` 包。

**已支持 / 未完成**

- 已支持：路径=id、`id`/`ids`/`tags`；`when` 直接用原版 predicate（`all_of/any_of/inverted` + `elesora:item_id/target_tag/lacks_tag/block_item`；`match_block` 待注册，见 `BUGS.md` X24）。
- 已支持：`MassAudit` 的 5% / 25% 阈值由 `values/mass_audit_conserved.json`、`values/mass_audit_tolerance.json` 经 `NumberProviders` 解析；`MassAuditThresholdTest` 证明同一物品多次解析一致，数据缺失时回落到默认值。
- 已支持：`contribution/<type>/<id>.json` 一贡献一文件；`outputs` 支持数字或 number provider（`HeatContributionTest.outputsSupportNumberProviders` 验证确定性）。
- 已支持：原版光级由 `binding/generated/block_light.json` 从 `BlockState.getLightEmission()` 生成（当前 98 light + 6 heat = 155；含 `block/acoustic`、`block/electrical` 生成与 JSON 覆盖）；JSON light 仅用于覆盖/特例。该模式适用于 hardness/friction/food 组件等。
- 已支持：`binding/generated/block_properties.json` 从 `Block` 生成 1060 个方块的 hardness/blast/friction/gravity/waterloggable/opacity/sound；`binding/block_property/<ns>/<path>.json` 覆盖特例（soul_sand friction）；`binding/generated/block_acoustic.json`、`binding/generated/block_electrical.json` 生成对应 contribution；`binding/atmosphere/` 提供 3 个维度环境；`binding/reaction/` 提供 64 条铜氧化/涂层/泥土/海绵/混凝土/侵染增量。
- 已支持：`binding/reaction/` 64 条已**消费**：铜块/切制/锁孔/格栅/门/活板门/灯泡的风化链 + 涂蜡、泥土覆盖、海绵与 16 色混凝土水合、7 种侵染；`exposed D2UEr3Ry2`、`weathered-cut DU2Er3`、`oxidized-cut DU3Er3`、`white_concrete STATE EANOwAnInOnWEeSh`、`infested_stone STATE SR2On3Ye2`；`binding/role/` 6 条 + `binding/medium/` 6 条：介质→角色→元素选择，替代原先的 medium→tag 占位。
- 已支持：acoustic/electrical 特例（wool/sculk/carpet/snow、redstone_wire/torch/lever/repeater/sensor）与 friction 特例（soul_sand/honey/slime/soul_soil，`lowFriction=4`）；标签覆盖由生成器展开（`#minecraft:wool`）。
- 已支持：审计输出 `binding contributions: {acoustic=9, electrical=39, heat=6, light=98}`、`binding acoustic: 45 blocks`、`binding electrical: 46 blocks`，acoustic/electrical 已由审计实际消费。
- 已支持：`conversions/` 38 组 / 178 条关系（`Block_conversion`）：氧化/刮除/涂蜡（9 形 × 4 态）、铁砧、冰/水/霜冰、混凝土（16 色）、去皮（log/wood/stem/hyphae/bamboo 21 条）、土草菌丝、耕地/路径、菌岩、海绵、岩浆+水、侵染、骨粉长高；`to` 必须是具体方块，`from` 可为 `#tag`，加载时校验 `missing=0`。
- 已支持：`reactions/` 64 条；`variants/` 35 组；`wet_sponge` 经 `hydration` 介质分化（`Ow2Ar2Ye2Sh2` ≠ `sponge Ow2Ar2Ye2`）；STATE 不再被 cap 裁掉（审计将 STATE 计入长度额度）。
- 已支持：reaction 产物自动判原语：`kind=coating → COMPOSITE`（组合物），其余 → `STATE`；因此 `waxed_copper_block` 是 `COMPOSITE D2Er3AnRy2`，`white_concrete` 是 `STATE EANOwAnInOnWEeSh`（不再被 SUBSTANCE 的 cap=3 截断）；`normalise` 保证 `limit >= 元素种类数`。
- 已支持：`roles/<role>.json` 声明角色如何选元素：`tag`（`coating→insulating`、`inert→inert`、`entity_trace→skeletal`）或 `property+order`（`hydration→affinity max`、`solvent→cohesion min`、`oxidizer→reactivity max`）；`media/<medium>.json` 只写 `{ "id", "role" }`。代码在 `binding.medium` 包（`RoleSpec/RoleHolder/MediumSpec/MediumHolder`）。
- 已支持：7 种 `infested_*` 由 `reactions/infested.json` 表达：`base + entity_trace`，`STATE` 且带骨骼痕迹元素（`infested_stone STATE SR2On3Ye2`）；不再是 relation-only。
- 已支持：`stripped_*_wood`（8）与 `stripped_*_hyphae`（2）为对应 wood/hyphae 的 physical variant（`physical_<family>_wood.json`），公式一致（`Do3Ur3Ar2`）。
- 已支持：`farmland`/`dirt_path` 为 `dirt` 的 physical variant（`physical_tilled_dirt.json`），`expandGroups` 会懒解析 base 组成，二者公式与 `dirt` 一致（`E2Ow2On3`）。
- 已支持：包按概念逐步改组（每次一组）：`binding.medium`（role/medium）、`binding.conversion`（ConversionSpec/Holder）、`binding.source`（SourceSpec/Holder）。
- 已支持：`sources/` 18 个 item 的**来源声明**（world/structure/interaction/tilled），只补 provenance、不改组成；技术方块（`structure_void`、`vault`、`trial_spawner`）加入 `#elesora:binding_ignored`。审计 `unsourced` 21 → 0（items 1224 → 1221）。
- 已支持：多输入物品的组成支撑补全：`recordParts`（及早退分支 `partsAware`）把全部输入部件的元素并入输出（支撑 = 输入支撑并集），并在求解结束后用 `repairSupport` 再补一次；池化（`poolFamilies`）不再用缺少成员输入的合并式覆盖成员。`binding mismatch` 11 → 0（含 `honey_bottle`：`EANDoWEtEeNe` 已含 honey 的 E/A）。
- 概念区分（见 `docs/bindings/08-block-conversion.md` §4）：组合物（assembly，`COMPOSITE`，部件可分离）/ 化合物（compound，固定配比）/ 混合物（mixture，配比可变）；后两者由 `STATE` + reaction medium 表达，`physical` 转化不自动生成 variants（关系不是传递闭包，会成环）。
- 已支持：审计会消费并输出 `binding properties: 1060 blocks (gravity=23, waterloggable=337, lowFriction=4)`，证明生成属性被实际读取。
- 已支持：`Coefficients.value/count` 统一解析；`VolumeModel`（`volume_min`，回退值统一取 `binding/volume/default.json`）、`MassLedger`（`mass_convergence`/`mass_min`）、`MassFactorHolder`（`mass_factor_default`）、`FeatureAllocator`（`atoms_max`/`allocation_axes`/`allocation_scale`）、`Conservation`（`atoms_max`/`atoms_min`/`composite_budget_cap`/`composite_budget_scale`）、`ItemFeatures`（`yield_scale`）已接线；`CoefficientsTest` 验证回退/覆盖/确定性。
- 已验证：外部最小 datapack 用 `replace:false` 向 `#elesora:variant/physical/copper` 追加 `minecraft:lightning_rod`，其 primitive 由 `EXTRACT` 变 `VARIANT`、式由 `D3Er4Ry3` 变 `D3Er4`；移除探针后恢复原值。
- 明确不采用：blockstate 的 `variants` 状态矩阵、model 的 `parent` 链（按需再以 predicate 语义扩展）。
- **DATAPACK.md 实施完成**。下一步不是继续拆数据，而是补齐大 JSON（binding 内容）：用 `variants`/`anchors`/`contribution`/`values` 等现有结构把绑定数据补全。

---

## 14. 现行布局（2026-12-17 与代码核对）

**规格目标**（`AGENTS.md` §10）是三层：

```
data/elesora/
  preds/<id>.json            # 原版 predicate 语义 + elesora: 扩展条件
  rules/<id>.json            # 全局基础规则单例
  binding/<type>/<id>.json   # 类型化规则；<type> 是 binding/ 下的子目录
```

**代码实际读取**的布局与上面一致（R19 清理后按源码与磁盘核对）：

```
data/elesora/
  rules/*.json               # ambient/assets/biology/continuity/debug_scene/enchant/equipment/
                             # extraction/fluid/form_capabilities/form_conversions/form_kinetics/
                             # form_properties/forms/gas/heat/isotopes/kinetics/languages/
                             # markov_en/mass/material_classes/naming/notation/objects/palette/
                             # periodic_law/porosity/potion_content/properties/reservoir/solver/
                             # tags/thermodynamics；lang/<code>.json 按 languages.codes() 读取
  binding/<type>/<id>.json   # absorbent/alloy/anchor/atmosphere/axis/block_property/class/
                             # container/container_content/container_view/contribution/conversion/
                             # count/domain/environment/equipment/exception/field/firework/food/
                             # generated/geo_environment/item/medium/motif/niche/observable/ore/
                             # organ/potion/projection/reaction/role/source/storage/structure/
                             # value/variant/volume
  preds/<id>.json            # water_not_flammable.json
  tags/ lang/ loot_table/ recipe/ structure/   # 原版 registry / 资源，沿用各自入口
```

读取入口（与 `RulesReloadListener` 一致）：

- `RuleResources.collect` / `collectByNamespace` / `get` 是唯一资源收集入口；`loadTree`、`loadProviders`、`loadPredicates` 与各专用扫描都经它选择资源栈末项。加载器内直接 `listResourceStacks`、栈底 `getFirst()`、`getResourceAsStream` 已无残留。
- `decodeAll(tree, type, decoder, reporter)` 统一解码 `binding/<type>/`；无诊断的三参数重载仍由 R09/R10 等价测试经反射调用，保留。
- 发布阶段由 `RulePublication` 单点切换；`LootTagCollector`、食物 observable/override、缓存与通知在成功发布后刷新，撤包后按新代重建，无旧代残留。
- `rules/notation.json` 由 `NotationRulesReloadListener` 读取，`rules/assets.json` 由 `RulesReloadListener` 读取且文件存在；后者缺失时回退空表且不 WARN 的行为仍待补。
- `value`/`count` 目录承担 number provider（`binding/value`、`binding/count`）；其余 registry 同在 `binding/<type>/` 子目录下，文件不是扁平前缀命名。

现行验证清单（测试位于 `src/test/java/com/agsl/elesora/refactor/`）：

| 任务 | 测试 | 覆盖 |
|---|---|---|
| R04 | `RefactorDataShapeTest` | 三类资源键（preds/rules/binding）磁盘存在、可解码、被直接引用三者分离 |
| R07 | `RefactorRulePathTest` | 各扫描目录、栈末选择、撤包回退、坏 JSON、命名空间与子目录键 |
| R08 | `RefactorRuleResourcesTest` | `RuleResources` 各入口与旧收集等价、排序与完整路径 |
| R09 | `RefactorRuleSourceSwitchTest` | preds/rules/value/count 路径转换与嵌套 provider |
| R10 | `RefactorRuleSourceSwitch2Test` | observable/item/ore/tree 与通用解码差分 |
| R11 | `RefactorRuleSourceSwitch3Test` | D5–D7 批次有效条目单一解码、撤包无残留 |
| R12 | `RefactorSnapshotMovementTest` | 记录字段与构造/发布顺序逐项一致 |
| R16 | `RefactorCommitPointTest` | 版本不匹配拒绝与零写入 |
| R19 | `RefactorDeadScanCleanupTest` | 被删标识无残留；现行扫描分支仍被引用；三类键与磁盘一致 |

上表中 `RefactorSnapshotMovementTest.listenerReloadRegionUnchanged` 仍按 R12 前的 1049 行与哈希基线断言，R18 扩展发布路径后未随改；该失败属前置遗留，R19 未改生产代码迁就它。

验证以当前命令输出为准；旧 smoke 数字（preds/reactions/conversions）仅作历史记录。

液体介质使用 `rules/extraction.json` 的 `medium_fraction` 判定，`distribution_exponent` 只改变溶质亲和力权重，设为 0 时按介质体积平分浓度。未携带液体账本的容器按 `rules/reservoir.json` 的 `composition` 关联初温，已有账本保留实测温度。熔体与常温溶液共用这些规则。

`rules/reservoir.json` 的每个边界可选 `irrigation_radius`（水平格数，省略即不灌溉）。按该条目的绑定组成匹配有限液体，沿用 `medium_fraction` 和 `rules/fluid.json` 的 `phase.hot_temperature`。重载后下一次液体更新会重新评估区域。

手持 Form 投料复用 `rules/form_kinetics.json` 的 `reaction_moles` 和绑定体积。溶液、熔液共享 `rules/reservoir.json` 的 `solubility` 与活度参数。分液时不跨层补满样品瓶。


### finish 辅料推导

在 binding/domain 下使用 relation=finish，给出 base、members。显式 parts 沿用原逻辑。省略 parts 时，每个成员需要唯一单产出双槽 crafting 配方，两槽均为单候选且恰好一份基底，另一份独立辅料。secondary 见证须指向基底。自引用、余物或缺失组成不产生推导凭据。可参考 candle.json。reload 后已有物品的输入序列必须与新投影一致才允许拆分。
