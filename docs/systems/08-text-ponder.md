# 08 · 文本展示与 Ponder（v1）

> 本轮视觉调整：普通组成保留基础横条，装配部件以角色条目而非比例表示，液体使用依真实层次自下而上绘制的紧凑截面；图例从上层到下层排序，窄到无法容纳截面时回退横条。标签按字体宽度换行，行数受限并提示未展示数量；窄界面限制条宽，未知项不伪造百分比。Shift 与详情入口沿用已有行为。

> 食物、药水、烟花的 Shift 摘要是轻量类别标记与一行或两行文案：食物从当前栈的原版组件读取营养与恢复的饱和度；药水计数当前栈的全部效果并保留原版效果文字；烟花展示已同步的类型级绑定预览，不能当作当前烟火之星的具体状态。药水栈不使用默认物品的绑定组成与质量冒充实例数据。烟花空快照也会发送，避免 reload 后残留旧视图。部件来源带完整命名空间时使用对应注册物品名称，无法解析才显示原始 ID。以上均为只读投影。

> 用户指定食物、药水、烟花的类别图标使用原版物品实际渲染，并允许本轮直接检查本地 1.21.1 源码。代码通过 `GuiGraphics.renderItem` 渲染当前物品栈，缩放时保存并恢复矩阵；资源包、物品模型和栈组件继续由原版解析。烟花主色与渐变色来自实例组件，按爆炸分别显示；食物的食用时间、效果概率与返还物也读取实例组件。此轮最终改动尚未完成实机截图验证。

> 当前栈带食物或实例烟花组件时，不把类型级默认绑定作为当前库存。若存在明确的组成或内容组件仍可读取。烟花类型级快照继续单独标注为绑定预览。以上门控同样用于详情页。原版食物/烟花合成事件不再从输入的加权简式生成一个未经数量结算的输出 `COMPOSITION`；此禁用不等同于实现了守恒提交，原版合成的材料账本仍未闭合。

> 物品确有 `CONTENT_CELL` 时，Shift 展示按身份分开的库存条目、模型 mol、体积和温度；同式不同身份按序号分开，小量以有效数字显示。长列表截断并报余项。详情页采用与 hover 相同的药水静态绑定门控；材料结构和温度仅展示栈上实际组件。原版药水没有内容账本时不反推其物种；程序式食物尚无实例级原料账本。

> 本轮窄屏验证：隔离客户端使用 640×480 窗口、GUI 缩放 2，查看 `build/tooltip-visual-check-01/run/screenshots/sample_tooltip.png` 和 `sample_details.png`；测试栈是手工附加两种 `CONTENT_CELL` 物种的原版药水，仅为演示夹具。单人实机和组件编解码测试不能证明多人同步；独立服务端、两名客户端、库存移动与 reload 的对照仍未完成。

> 待完成：烟花当前物品组件中的花色、形状和飞行时间专属图形；药水真实内容账本与默认壳体的分开显示；食品程序式原料、烹饪阶段与特殊效果的实例同步；其余领域专属布局；资源包、长译名、多语言、极窄窗口及多人 reload 的实际验证。这些不能以默认绑定假装实例真相，缺少服务端契约时只显示已有数据。

> 领域摘要实机检查：在隔离副本 `build/tooltip-visual-check-01` 的单人世界查看 `domain_food.png`、`domain_potion.png` 和 `domain_firework.png`。面包和火箭使用原版默认栈，迅捷药水由演示探针构造；火箭的类型级绑定投影由该世界服务端同步。截图为中文、默认 GUI 缩放和 Shift 展开状态，不能代替窄屏、多效果或多人网络验收。

> 为避免装备展开提示在小窗口溢出，Shift 层保留组成、质量、体积、相态及实际液体状态；熔点、沸点与完整部件内容移至详情页。装配和液体分层可同时显示，不互相覆盖。详情页在物品缺少显式组成组件时使用已同步的绑定快照，不猜测或创建物质身份。

> 物品含 `FINISH_ASSEMBLY` 时，部件视图优先取该栈记录的基底和表层，而不是静态绑定推测；两者仅显示已有组成和角色，不把视图相加作为新库存。没有动态部件时才使用已有绑定快照。缺少领域专用数据时保留基础显示，不根据物品名称猜测食物或药水效果。

> 本轮验证：隔离副本 `build/tooltip-visual-check-01` 中运行客户端探针，查看 `composite_tooltip.png`、`composite_details.png`、`sample_tooltip.png`、`sample_details.png` 及 `text_scene.png`。样品中的基底/表层组件和 `text_scene` 中的双层为测试夹具，不代表实际生产配方或混溶结果。定向排版、分层、部件与视图测试见 `SegmentLegendTest`、`LayerStackTest`、`SubstancePartsTest` 等；其他画面尺寸、资源包和各领域尚待实测。

> 自动验证：定向 24 项通过；排除 `*PerfTest` 和 `*Benchmark` 的隔离输出构建共 1307 项、0 失败、1 项跳过（`RefactorStageDeltaTest.serverTickerStagesRequireGameTest`）。完整性能基准构建中断，专用服务端 smoke 未执行；客户端隔离演示成功不等于 GameTest 或全部服务端验证通过。


<a id="play-08"></a>

## 原版玩法实验 · text-ponder（设计提案）

参见[接入与验收说明](../MC_INTEGRATION.md#play-guide)。

### 组合 · 讲台翻页切换实验提示

**玩家操作**。把对照步骤写进书，用讲台和比较器接灯，按原料、过程和成品布置三组样品。

**接入与结算**。按实际页信号布线，相邻页输出相同就共用一灯。Ponder 只演示搭建和时序。

**画面与反馈**。页码对应样品编号和轮廓图例，灯光随翻页改变。演示标明示例。

**对照验收**。取书、倒翻、多人同读不扣物料。无灯也能按编号操作。

### 扩展 · 展示框对照样

**玩家操作**。相邻框放未洗和洗过的织物，近看时选一件为本地参照，再看另一件。

**接入与结算**。仅缓存可见样品摘要，换物、离开范围或版本变化即失效。保留旋转和取物。

**画面与反馈**。框内保留原色，对照栏并排画表面纹样、剩余负载和单位，斜纹标未知。

**对照验收**。旋转不改变物质或截获信号。换入同色旧栈后清除旧读数。

**稳定与变化**。示例可固定种子，实物读当前世界。图例含义与单位跨档稳定。

---

## 动态物质的可读性 · L25–L27（实施提案）

第一层说明手中是什么、还能做什么；第二层查看每份量、可分离部分和当前限制；研究信息仅在授权或发现后提供。名称、色彩、式子和图例来自同一快照。

**验收场景**。连续查看旧栈、真实染色栈、部分洗脱栈。旧栈显示未知，不能显示为零；洗脱后两端同时更新。剧情演示与库存页面分离。

**视觉**。配色之外提供纹理、图标和短标签。远处只显示轮廓、液面与主色；近处再画层界和颗粒；低画质保持可见层次和危险提示。

[原版接入与回退](../MC_INTEGRATION.md) · [任务分工](../SYSTEM_REVIEW.md)

---

> 状态：文本层 v1 已实现；Ponder 软依赖与五个固定演示场景（含 `container_state`）已实现，章节/封面受 Ponder 1.0.69 API 限制暂缓。
> 代码：`presentation/text`（服务端可用的拼装）、`presentation/client`（渲染与状态）、`platform/network`（同步）。
> 决策来源：`docs/systems/DECISIONS.md` PD1–PD24（本文覆盖与文本/Ponder 相关的部分）。

---

## 1. 分层

| 层 | 位置 | 职责 |
|---|---|---|
| 原语同步 | `platform/network/ElementTablePayload`、`BindingSnapshotPayload.Entry.counts` | 服务端只发元素表与组成计数，不发颜色/名字/文本 |
| 客户端状态 | `presentation/client/ElementTableState`、`BindingTooltip.entries` | 登录/`/reload` 覆盖；运行期只读 |
| 文本拼装 | `presentation/text/SubstanceText` | `translatable` + `Style` + hover/click；不 import client |
| 组成份额 | `presentation/client/ElementShares` | `ElementTable + counts → ElementShare`（symbol/count/color/fraction/known） |
| 组成条数据 | `presentation/text/CompositionBar`、`ElementShare`、`SegmentBar` | 统一分段条接口；无 codec，只活在客户端 tooltip 管线 |
| 液体层块 | `presentation/text/LiquidLayerChips`、`LiquidLayerTooltip` | `ContentCell → LiquidLayers → chips`；`LiquidFieldPayload.Cell → chips` |
| 组合物 | `presentation/text/PartsBar` | 部件角色等分条 |
| 形式判定 | `presentation/text/SubstanceView` | COMPOUND / MIXTURE / COMPOSITE → 固定 bar 顺序 |
| 渲染 | `presentation/client/ClientSegmentBar` | 所有形式共用同一个分段条渲染器 |
| 注册 | `presentation/client/TooltipComponents` | `RegisterClientTooltipComponentFactoriesEvent` |

服务器包不 import client；`SubstanceText`/`CompositionBar` 只依赖 `net.minecraft` 公共类。

---

## 2. 数据流

```
ServerStarted / OnDatapackSync
  ElementTableHolder ──ElementTablePayload──▶ ElementTableState (client)
  BindingSolver + CompositionStore ──BindingSnapshotPayload──▶ BindingTooltip.entries (client)

RenderTooltipEvent.GatherComponents
  stack.COMPOSITION (counts) 或 entry.counts
    └─ ElementShares.of(ElementTableState.table(), counts)
         ├─ CompositionBar ─▶ ClientCompositionBar（色条，无 mixin）
         └─ SubstanceText.formula（逐元素着色 + hover 读数 + click 复制）
```

- 组成来源优先栈上的 `elesora:composition` 组件；没有时用快照 `counts`。因此 `compound_sample` 这类未绑定物品也能显示式子和组成条。
- 分层来源：世界格子的 `ContentCell` 在服务端经 `LiquidLayers` 分组后随 `LiquidFieldPayload` 同步；客户端 `LiquidFieldState` 按坐标取 `Cell`，`LiquidLayerTooltip` 转成层色块。`ContentCell → chips` 的同一 builder 也供容器 GUI / demo tooltip 复用。
- 元素缺失（索引越界/未同步）→ 该段灰色 `?`；式子回退到服务端给的字符串，不猜符号。
- 数字显示 1 位小数，hover 给 4 位原始值；相态色取 palette 的 `phase_colors`。

---

## 3. 操作与反馈

| 行为 | 结果 |
|---|---|
| 悬停物品 | 组成式子（逐元素色） |
| 悬停元素符号 | `符号 ×数量（百分比）` |
| 点击式子 | 复制纯 ASCII 式子（`ClickEvent.COPY_TO_CLIPBOARD`） |
| 按住 Shift | 质量/体积/相态 + 构件/组分；熔点、沸点和完整构件内容在详情页 |
| 未绑定但有组成 | 只显示式子与组成条，不伪造质量/相态 |
| 缺字段 | 显示 `?` |
| 注视有 ≥2 层的液体格 | 不再画准星 HUD 色条；按住 Shift 的 tooltip 才显示层色条与组成条 |
| 容器/GUI 需要层数据 | `LiquidLayerTooltip.of(ElementTable, ContentCell)` 或 `of(LiquidFieldPayload.Cell)` 返回可渲染的 `LiquidLayerChips` |
| 组合物种有译名 | `elesora.substance.<namespace>.<path>`（`/`→`.`）存在时，tooltip/详情页在图式前显示译名；`PartsBar`/tooltip 的 `head/handle/binding` 走 `elesora.part.*`，容器 `content <id>` 走物品/方块/流体的本地化名 |
| 真实 tooltip 证据 | `ELESORA_TOOLTIP_SCENE=1` 用真实 `Iron Sword` 物品栈调用 `GuiGraphics.renderTooltip`，输出 `tooltip_closed.png`（无 Shift：无条、只有“按住 Shift”）与 `tooltip_open.png`（条 + 详情 + 紧凑“详情”入口）；`elesora.substance.minecraft.iron_sword` 为示例译名 |
| 点击 tooltip 底部“详情” | `DetailsHint` → `TooltipClickHandler` → `SubstanceDetailsScreen`（客户端，无命令/权限依赖） |

### 3.1 组成形式 → 渲染模式

| 形式 | 判定 | 条顺序 |
|---|---|---|
| `COMPOUND` | 无 parts、无 ≥2 层 | `CompositionBar`（元素分数）；单元素不画条 |
| `MIXTURE` | `ContentCell` 派生出 ≥2 层 | `LiquidLayerChips` → `CompositionBar` |
| `COMPOSITE` | `entry.parts()` 非空 | `PartsBar`（角色等分）→ `CompositionBar` |
| 单组分 | `ContentCell.moles().size()==1` 或无 cell | 归入 `COMPOUND`，不画层条 |

- 所有形式共用 `ClientSegmentBar`：同一宽度、边框、段内 1–3 字标签/段下长标签、`?` 未知段。
- 详情页不再自绘面板，改为 `renderComponentTooltipFromElements`，因此和物品 tooltip 共用**原版 hover 背景**与同一组 bar。
- `ContentCell` 作为 `elesora:content_cell` 组件随 `compound_sample` 保存 volume / species moles / temperature；tooltip 的层条来自真实填充/取样，不是演示数据。

---

## 4. Ponder

- 依赖：`net.createmod.ponder:Ponder-NeoForge-1.21.1:1.0.69`，仓库 `https://maven.createmod.net`；`compileOnly` + `localRuntime`。
- `neoforge.mods.toml` 声明 `ponder` 为 optional client 依赖；Ponder 自身再带 `Ponder-Common` 与 `flywheel-neoforge-1.21.1:1.0.0-9`。
- `PonderCompat` 先查 `ModList.isLoaded("ponder")`，为真才加载 `PonderBootstrap`；`PonderBootstrap` 里才 import Ponder 类并 `PonderIndex.addPlugin(...)`，因此 Ponder 缺失时不会 `NoClassDefFoundError`。
- 场景：`PonderScenes` 注册四个固定演示：
  - `layered_liquids`（入口 `elesora:content_display`）：9×5×9 玻璃槽 + 棕色/青色两层，讲密度差与派生层视图；
  - `content_cell_contract`（同一入口，`orderAfter(elesora:layered_liquids)`）：讲 cell = V + species moles + T、bar 是视图、视图不落存档；
  - `sample_carrier`（入口 `elesora:compound_sample`）：讲样本保存 volume/species/T、tooltip 层条；
  - `sample_round_trip`（同一入口，`orderAfter(elesora:sample_carrier)`）：讲倒回恢复每个物种、密度分组重建同一层序。
- 标签：`elesora:fluids`（`PonderTag`，`addToIndex`，`addTagToComponent` 绑定两个入口；`item(elebook, true, false)` 只作图标、不进关联条目）；`indexExclusions` 只保留 `elesora` 命名空间条目。
- 章节：Ponder 1.0.69 的 `PonderChapter.of(...)` 直接返回 `null`，`PonderChapterRegistry.addChapter` 是包私有，`PonderIndex` 没有章节访问入口；当前用 **tag + scene ordering** 代替章节分组，不伪造章节 API。章节/封面暂缓，等 Ponder 升级后再评估，不引入反射。
- 入口 `content_display` 新增 BlockItem 并加入 `binding_ignored` tag，不参与 binding 审计。
- 场景没有绑定当前存档组成，也没有展示具体产物；入口和 schematic 固定，符合 PD3。

### 4.1 载体统一

- `LiquidCarrier.pour(level, pos, stack)` 只从栈上 `content_cell` 取数据；旧栈只有 `composition` 时先迁移成 `ContentCell` 再倒回。
- `VialItem` / `CompoundSampleItem` 都走同一 `pour(stack)`，不再有 composition-only 分支。
- `SubstanceLiquidBlock.pickupBlock` 同时写 `composition` 与 `content_cell`。

---

## 5. 验证

> 下表是当时的运行记录；测试计数随并行改动会过时，以重跑结果为准。

| 证据 | 结果 |
|---|---|
| `gradlew test` | 348 tests / 0 failures（新增 `SubstanceTextTest`、`CompositionBarTest`、`PartsBarTest`、`SubstanceViewTest`、`ElementTablePayloadTest`、`ElementTableStateTest`、`ElementSharesTest`、`LiquidLayerTooltipTest`） |
| `gradlew runGameTestServer` | Ponder 1.0.69 + Flywheel 1.0.0 加载下 55/55 通过（新增 `TextComponentGameTests` 2 个、`SampleCarrierGameTests` 3 个） |
| `gradlew build` | 成功，jar 内生成 `ponder` optional 依赖声明 |
| `gradlew dependencies --configuration localRuntime` | Ponder / Ponder-Common / flywheel 解析成功 |
| `ELESORA_TEXT_SCENE=1 ELESORA_SCENE_EXIT=1 gradlew runClient` | 日志 `ponder: plugin registered`、`text scene: tooltip elements=6`、`text scene: screenshot requested`；截图 `run/screenshots/text_scene.png` 显示式子/组成条/液体层块/质量/`?` |
| `ELESORA_LIQUID_SCENE=1 ELESORA_SCENE_EXIT=1 gradlew runClient` | 日志 `liquid hover: ... layers=2 tints=[66b0af, 9d5357]`；截图 `run/screenshots/liquid_scene_a.png` 显示准星上方双层色条 |
| `ELESORA_PONDER_SCENE=1 ELESORA_SCENE_EXIT=1 gradlew runClient` | 日志 `ponder: plugin registered`、`ponder scene: bounds=BoundingBox{...maxX=8, maxY=4, maxZ=8}`、`ponder scene: opened elesora:content_display`；截图 `run/screenshots/ponder_scene.png` 显示玻璃槽内棕色/青色两层与场景文本 |
| `ELESORA_SAMPLE_SCENE=1 ELESORA_SCENE_EXIT=1 gradlew runClient` | 日志 `sample scene: stack components=[..., elesora:composition, elesora:content_cell]`、`sample scene: details opened by click=true`；截图 `run/screenshots/sample_tooltip.png`（原版背景 + 层条/元素条/详情按钮）与 `sample_details.png`（同款 bar + 形式标签） |
| `ELESORA_COMPOSITE_SCENE=1 ELESORA_SCENE_EXIT=1 gradlew runClient` | 日志 `sample scene: artifact minecraft:netherite_axe parts=[head ..., binding ..., handle ...]`；截图 `composite_tooltip.png` / `composite_details.png` 显示 `PartsBar`（head/binding/handle）+ 元素条 + `组合物` |
| `ELESORA_PONDER_SAMPLE=1 ...` / `ELESORA_PONDER_INDEX=1 ...` | 日志 `ponder structure: elesora:content_display -> [elesora:layered_liquids, elesora:content_cell_contract]`、`compound_sample -> [elesora:sample_carrier, elesora:sample_round_trip]`；截图 `ponder_index.png`（两个入口条目） |
| `ELESORA_PONDER_ROUNDTRIP=1 ...` | 日志 `ponder scene: advanced to next scene`；截图 `ponder_roundtrip.png`：第四个场景「样本往返」 |
| `ELESORA_PONDER_TAG=1 ...` | 截图 `ponder_tag.png`：标签「流体样本」+ 描述 + 恰好 `content_display` / `compound_sample` 两个关联条目 |
| `ELESORA_SAMPLE_SCENE` / `ELESORA_COMPOSITE_SCENE` / Ponder 探针 | `ProbeOptions` 临时关闭 `advancedItemTooltips` 并在退出前恢复；截图不再含物品 ID / 组件数行 |

## 6. 已知边界

- 客户端在退出世界时清空 `ElementTableState` 与 `BindingTooltip.entries`；登录/`/reload` 再覆盖。
- 物品 tooltip 的分层只对带 `elesora:content_cell` 的载体（`compound_sample`）成立；旧样本只有 `composition` 时退回单组成展示。
- 世界内不再有 `LiquidHover` 色条；层信息只走 tooltip（Shift）与 `content_display`，payload 层只有 tint/体积，没有物种名。
- `ELESORA_TEXT_SCENE` 的 tooltip 是客户端固定演示数据（真实管线、真实组件），不读当前存档组成；`ELESORA_SAMPLE_SCENE` 的样本是真实 `content_cell` 组件但物种是演示值。
- 详情页是客户端只读投影；`DetailsHint` 通过 `TooltipClickHandler` 打开，不发送命令、不依赖权限。
- Ponder 目前有四个固定演示场景，`content_display` 与 `compound_sample` 各两个，共用一个标签 `elesora:fluids`；章节/封面受 Ponder 1.0.69 API 限制未实现，不读当前存档数据。
