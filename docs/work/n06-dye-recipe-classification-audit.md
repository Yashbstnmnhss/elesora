# 普通模型静态审计：NEXT/N06 染色信息、原版染色入口与配方分类（2026-12-22）

状态：静态审计 + 1 处有明确证据的只读显示接线修正；按用户暂停要求未运行任何单测、GameTest、smoke、客户端或世界启动。基线 `HEAD 93d40f1`。本轮修改：`src/main/java/com/agsl/elesora/presentation/client/BindingTooltip.java`（把 `elesora.tooltip.non_synthesis` 警告从 `addAssembly` 移入 `addDetails`，使普通物品和构件 item 都遵守 `Entry.massUnstable`）；未修改 recipes、配方适配、库存/组件、`MassAudit` 分类逻辑、规则/数据或持久化协议。只运行了允许的 `gradlew.bat compileJava --offline --console=plain`（`BUILD SUCCESSFUL in 9s`，只证明 Java 编译，不证明客户端 tooltip 布局/数据加载）。前置/相关证据：`docs/BINDINGS.md` C1–C3 §4.5、`docs/UNIFIED-MATTER-PLAN.md` §3.1/§3.2、`docs/work/ore-solver-trace.md`。

## 1. 结论摘要

- **原版染色入口盘点（本地 1.21.1 client jar + NeoForge source jar）**：
  - JSON 配方中共有 **168** 条引用 `*_dye` 物品的配方：**39** 条制染料配方（花/植物/墨囊/青金石/可可豆/仙人掌等 → 16 种染料，含 2 条 smelting 与多条无序合成）、**128** 条染色配方（16 色 × 8 类：羊毛、地毯、床、蜡烛、混凝土粉末、染色玻璃、染色玻璃板、陶瓦），以及 **1** 条 `dark_prismarine`（8 个海晶碎片 + 1 黑染料 → 1 暗海晶石，并非颜色变体）。
  - 另有非 JSON 的特殊配方/交互入口：`ArmorDyeRecipe`（皮革盔甲/皮革马铠/狼铠 + 1 个或多个 `DyeItem` → 带 `DYED_COLOR` 的同物品）、`ShulkerBoxColoring`（1 潜影盒 + 1 染料 → 上色潜影盒，`transmuteCopy`）、`FireworkStarRecipe` / `FireworkStarFadeRecipe`（烟花之星/褪色色，写入 `FIREWORK_EXPLOSION` 颜色列表，`CraftingComposition` 跳过其 tooltip 组成）、`LoomMenu`（旗帜 + 染料 + 旗帜图案 → 带 `BANNER_PATTERNS` 的旗帜，玩家取走结果时 `dyeSlot.remove(1)`）、`DyeItem` 对羊/猫/狼项圈/告示牌染色（各消耗 1 染料）、`VillagerTrades` 随机生成染色的皮革盔甲（不消耗玩家染料物品）以及 `Sheep.getOffspringColor` 的染料颜色混合（非物品库存转移）。
  - 不直接消耗 `DyeItem` 但传播颜色的入口：16 色旗帜由对应颜色羊毛 + 木棍合成；16 色地毯可由 2 个对应颜色羊毛合成 3 个地毯；`*_glazed_terracotta` 由对应颜色陶瓦烧炼（无染料消耗）；`BannerDuplicateRecipe`/`ShieldDecorationRecipe` 复制/装饰已有旗帜图案（无 `DyeItem` 输入，不在 168 条内）。这些都属于“基材颜色传播/视图复制”，不能反推当前栈有可回收染料。
- **实际实例记录能力**：
  - **普通羊毛、地毯、床、混凝土粉末、染色玻璃、染色玻璃板、陶瓦**（以及它们的旧栈/创造所得）当前只有 **C1 外观/静态绑定**：`Domains` exact/form 把静态 snapshot 的颜色变体固定为基材组成/base 或合并基材；没有针对“本次染色”的染料物品 id、质量/摩尔量、附着量或余料库存；没有回收/洗涤入口。玩家合成时 `CraftingComposition.onCrafted` 的通用 `compose` 可能按实际输入写入一个受限 `COMPOSITION` 组件（仅保留 output 静态基材支持的元素并归一），但这不是 C2 染料账本、也不记录 `DyeItem` 作为可回收部件；多产出配方（8 个玻璃/陶瓦/混凝土粉末/玻璃板）的输出数量不参与 `compose` 的单件组成计算。
  - **蜡烛**（`binding/domain/candle.json`，`relation=finish`）是当前唯一在合成时明确记录“实际染料输入”的普通染色路径：`CraftingComposition.attachFinish` 通过 `Domains.assemblySlots(red_candle)` 推导 `[minecraft:candle, minecraft:red_dye]`，若实际槽位正是该 base+finish 且 result 数量为 1，则写入 `COMPOSITION`（base+finish 计数）与 `FINISH_ASSEMBLY`（`base`/`finish` 组成、`inputs` 实际物品 id 列表）。`FinishAssembly` 可随放置/掉落 provenance（`PLACED_FINISH` chunk attachment / `FinishInteractions`）保存；`FormMaterializer.planSeparation/separateOne` 可从带 `FINISH_ASSEMBLY` 的栈恢复 base + finish 两个 ItemStack（返回原始染料的 COMPOSITION 组件）。**但静态检查生产代码没有调用 `FormMaterializer.separateOne` 的入口**（仅测试/API 定义；`planSeparation` 只在 `FinishInteractions` 中用于判断/保存 provenance）；因此玩家当前没有实际 UI/命令/配方可触发拆回染料，`FINISH_ASSEMBLY` 只是已记录且可被未来分离入口使用的 provenance，不能声称游戏内已可回收染料。
  - **`INGREDIENT_INVENTORY` 不覆盖原版染色配方**：`CraftingInventoryOutput.attach` 仅在 recipe 是 `ShapedRecipe`/`ShapelessRecipe`/`Firework*`/`SuspiciousStew` 且 `CraftingAllocation.capture` 能对每个输入槽取得 `FormMaterializer.extract`（只接受 `FormItem`/`FormBlockItem` + `COMPOSITION` 组件）与校准量时才附加 `INGREDIENT_INVENTORY`；原版羊毛/玻璃/陶瓦/染料等普通物品 `FormMaterializer.extract` 返回 empty，因此返回 `UNKNOWN_SOURCE_OR_REMAINDER`，不会记录每槽实际输入/染料。该组件是逐件、逐来源的精确有理数库存（`IngredientInventory`），且 `CraftingInventoryGuard`/各菜单 mixin 会阻止含该组件的物品继续合成/食用/发射，不是 dyed 成品上的可回收染料显示。
  - **烟花、皮革盔甲、潜影盒、旗帜（织布机）、实体/告示牌染色**没有 Elesora 染料库存/返还 ledger：只保留原版物品组件/方块状态/实体/告示牌状态（`DYED_COLOR`、`FIREWORK_EXPLOSION`、`BANNER_PATTERNS`、ShulkerBox 颜色、CollarColor、SignText color 等）；`BindingTooltip` 只读显示静态 formula/颜色（`DYED_COLOR` 优先用于 formula 颜色），不会显示“拥有可回收染料”。
- **不可回收/未显示虚假库存**：代码没有 `wash`/`elute`/`rinse` 命令（`RefactorDyeWashTest` 断言无此命令且无 wash/elut/desorb/rinse 文件名）；`DomainTooltips` 不显示染料库存；`BindingTooltip` 只显示静态 formula/质量/体积/部件/构件，没有染料回收字段。未把颜色反推为染料库存，未修改原版配方，未编造副产物。
- **本轮唯一修正**：`BindingTooltip.addDetails` 在 `entry.massUnstable()` 时追加 `elesora.tooltip.non_synthesis`（红色）。此前该警告只在 `addAssembly`（构件/`FINISH_ASSEMBLY`）分支显示，普通物品（包括可能被 `MassAudit` 标记的颜色/染色物品或其他普通配方产物）即使 snapshot `Entry.massUnstable=true`，按 Shift 展开详情也看不到警告；现统一由 `addDetails` 输出，构件路径行为保持（仍经 `addDetails` 追加一次，不重复）。
- **未改动但需后续/强模型处理**：
  1. BINDINGS C1–C3 要求“新发生且输入可知的普通羊毛染色必须支持 C2”，当前羊毛/玻璃/陶瓦等只有 C1（+可能通用 `COMPOSITION` 受限混合），**C2 未实现**；需要实例数据/组件、染料归属、分摊、旧栈与回收/洗脱协议设计，不能在本切片凭静态审计补写。
  2. `CraftingComposition.compose` 对 exact 域颜色物品（如羊毛/玻璃）仍可能写入受限 `COMPOSITION` 组件；若染料组成与基材静态组成共享元素，`restrict` 后计数与静态 base 不同，可能使实例公式偏离“颜色只改 color、基材组成完全相等”的 C1 约定（若支持元素集合不相交则可能返回空组件）。这是运行时行为/模型边界，需客户端/世界验证后由强模型裁决，不在 N06 擅自改 composition 协议。
  3. `binding/domain/shulker_box.json` 缺失，但 `docs/BINDINGS.md` 的“已落地的 exact 域”表列出了 `shulker_box`（`base=shulker_box`, members `#block:minecraft:shulker_boxes`）；`#block:minecraft:shulker_boxes` 在 1.21.1 jar 中存在（含 17 个盒），git 历史无此 domain 文件。因补文件会改变 data/contentHash、触发旧快照重建，且涉及染色/潜影盒组件边界，本轮只记录不改。
  4. `MassAudit` 的 `nonSynthesis` 集合实际是按比率 `|ratio-1| > tolerance(0.25)` 标出的所有“非守恒超阈值”输出（包含 loss 与 gain），并非只标记 gain；本轮只修复显示接线，不改分类定义。具体哪些染色物品被标记必须在世界快照中运行后读取 `non_synthesis.json`。

## 2. C1 / C2 / C3 与当前实现对照

`docs/BINDINGS.md:210-226` 定义：C1 只持有颜色/图案/静态变体，基材 composition 不变，没有可回收染料库存；C2 已知实际输入、份量、留存位置及余料，可分离表面层用现有装配关系（`FinishAssembly`/`PartLedger`）或均匀分散混合物视图，成品总量计入实际留存；C3 有配平反应通道且实际发生转化，剩余染料继续留在原库存或明确回收端。另有硬边界：不得为了堆叠把可知染料降级 C1；自然/旧栈纯颜色证据只支持 C1；不能凭颜色反推染料库存；不能把染料投入与基材参考质量直接相减；新发生且输入可知的普通羊毛染色**必须支持 C2**。

| 路径 | 现有生产事实 | 当前等级 | 缺口/说明 |
|---|---|---|---|
| `Domains` exact 域（wool/stained_glass/stained_glass_pane/concrete/concrete_powder/terracotta/glazed_terracotta） | `CompositionStore`/`CompositionSolver.force` 把颜色成员强制为 base 组成；`ColorRules`+`palette.json` 写 `Entry.color`；无染料组件/库存 | **C1** | 满足静态“基材组成不变、颜色只写视图”；不记录实际染料/留存/返还；多产出配方只按 ItemStack 输出数量存在，不按输出份额跟踪染料 |
| wool exact 含 `#minecraft:wool_carpets` | 所有羊毛与地毯共享 `white_wool` 成分；`FormProjection` 区分 block/carpet，`MassLedger.sameFormBase` 仅在 form 相同才合并质量 | **C1（组成共享，质量/form 分开）** | 地毯与羊毛不能因同式而把质量当同形；现状保留此区别；染料未记账 |
| `binding/domain/candle.json` `finish` | `CraftingComposition.attachFinish` 记录 `FinishAssembly`（实际输入 `[candle, <color>_dye]`、base/finish 组成）；放置/掉落保留 provenance；`FormMaterializer.planSeparation/separateOne` API 可恢复两个物品 | **C2（合成/放置表层的可分离 finish）** | 实际玩家可操作入口中没有找到调用 `separateOne` 的 UI/命令/配方（仅 API/测试）；分离后染料进入物品而非浴液/干染料，不能等同于溶剂洗脱；不声称 C3 |
| 普通羊毛/玻璃/陶瓦等合成后的运行时 `COMPOSITION` | `CraftingComposition.onCrafted` 在非 `attachFinish` 路径调用 `compose`，只用输入静态/组件组成做加权并按 output 静态基材支持裁剪（`restrict`），归一至 atom budget；无数=量/染料身份 | **C1（可能附带受限组成投影）**，不是 C2 | 可能因染料与基材共享元素而在成分上变化；未记录染料物品/件数/附着量；不是染料库存；需强模型与运行时核验 |
| `INGREDIENT_INVENTORY`（`CraftingInventoryOutput`/`CraftingAllocation`） | 仅当输入为自定义 Form 物品（`FormItem/FormBlockItem`+`COMPOSITION`）且 `WorldMassBasis`/`WorldFormUnits` 可用时记录每槽每件精确模型 mol；原版染色输入不满足 `FormMaterializer.extract`，不会附加 | 不适用于原版染色；自定义 Form 输入部分支持 C2 式来源记录 | 不能把它当普通染色账本；带此组件的栈被 `CraftingInventoryGuard` 阻止继续合成/食用/发射 |
| `ArmorDyeRecipe`/`ShulkerBoxColoring`/织布机/烟花/实体/告示牌 | 原版自定义配方或交互直接消费染料并写原版组件/状态；`CraftingComposition` 可能因结果已有组件/特殊类别跳过，或无染料记录 | **C1** | 无染料库存/返还；旧栈/创造/村民交易只有颜色；`DYED_COLOR` 只用于显示 |
| C3 化学反应 | 无与原版染色配平的转化、无浴液/洗脱/反应进度接口；`RefactorDyeWashTest` 仅测试数学示例并断言生产无洗脱入口 | **未实现/不宣称** | 需反应通道、物理量、余料/溶剂协议，升级强模型/设计 |

## 3. 原版染色入口逐项清单（本地 1.21.1 资源）

### 3.1 JSON 染色配方（128 条 + 1 条暗海晶石）

| 输出类 | 配方数量/形状 | 原版输入（典型） | 输出数量 | Elesora 静态规则 | 实际输入/染料记录 | 返还/副产物 | 当前等级 |
|---|---|---|---|---|---|---|---|
| 羊毛 `minecraft:*_wool` | 16 条 `crafting_shapeless`（`dye_<color>_wool.json`） | 1 个 `<color>_dye` + 15 种其他颜色羊毛之一（例如 red 配方：red_dye + black/blue/.../white_wool 中任意一个，不含 red_wool） | 1 | `wool.json` exact base `white_wool`，members `#minecraft:wool`；palette 颜色；`ColorRules` | 无染料组件/数量/来源；`CraftingComposition` 可能受限 composition；无 `INGREDIENT_INVENTORY` | 无返还；不宣称可洗脱/回收 | C1（C2 未实现，与 BINDINGS 要求有差距） |
| 地毯 `minecraft:*_carpet` | 16 条 `crafting_shapeless`（`dye_<color>_carpet.json`） | 1 个 dye + 15 种其他颜色地毯之一 | 1 | `wool.json` exact（含 `#minecraft:wool_carpets`）；另有 16 条无染料 `crafting_shaped` 2 个同色羊毛 → 3 个同色地毯（颜色随羊毛） | 无染料记录；可能受限组成；无 `INGREDIENT_INVENTORY` | 无返还 | C1 |
| 床 `minecraft:*_bed` | 16 条 `crafting_shapeless`（`dye_<color>_bed.json`） | 1 个 dye + 15 种其他颜色床之一 | 1 | 无 `bed` domain（BINDINGS 说明床有材料输入→COMPOSITE，不挂 domain）；静态绘制/配方图与颜色无关；`ColorRules` 视图颜色 | 无染料记录；可能受限组成/部件账本（床有木+织物的配方图）；不把它当纯 wool base | 无返还；重染不可回收 | C1/未闭合 |
| 蜡烛 `minecraft:*_candle` | 16 条 `crafting_shapeless`（`<color>_candle.json`） | `minecraft:candle` + 1 对应色 dye | 1 | `candle.json` finish base `candle`，members `#minecraft:candles`；`Domains.inferFinish` 从配方推出 `[candle, <color>_dye]`；`Domains.apply` 静态合并 base+finish 组成/PartLedger | 玩家合成时 `CraftingComposition.attachFinish` 记录 `FINISH_ASSEMBLY`（实际 base/finish 组成、`inputs=[candle, dye]`）；未用 `INGREDIENT_INVENTORY`（vanilla 输入不满足）；放置/掉落 provenance 存 chunk | API 可分离为 candle + dye（无生产 UI/命令入口）；无额外副产物 | **C2（components 已记录）**；动态可见性/分离入口待验证/未接 |
| 混凝土粉末 `minecraft:*_concrete_powder` | 16 条 `crafting_shapeless`（`<color>_concrete_powder.json`） | 1 dye + 4 sand + 4 gravel（9 槽） | **8** | `concrete_powder.json` exact base `white_concrete_powder`，members `*_concrete_powder`；`concrete.json` exact base `white_concrete`（由粉末遇水硬化，原版机制） | 无染料记录；`CraftingComposition.compose` 忽略 output count（单件组件）；不记录 4 sand/4 gravel 的分配；无 `INGREDIENT_INVENTORY` | 无返还/副产物 | C1；多产出分摊未闭合 |
| 染色玻璃 `minecraft:*_stained_glass` | 16 条 `crafting_shaped`（`<color>_stained_glass.json`） | 8 个 `glass` 围绕 1 个 dye（3×3） | **8** | `stained_glass.json` exact base `glass`，members `*_stained_glass` | 无染料记录；多产出不按 8 件跟踪染料；无 `INGREDIENT_INVENTORY` | 无返还 | C1；多产出分摊未闭合 |
| 染色玻璃板 `minecraft:*_stained_glass_pane` | 16 条 `crafting_shaped`（`<color>_stained_glass_pane_from_glass_pane.json`，8 `glass_pane` + 中心 dye → 8）；另有 16 条无染料 `<color>_stained_glass_pane.json`（6 个同色染色玻璃 → 16 板） | 8 `glass_pane` + 1 dye（直接染色）；或 6 个同色 stained glass | **8**（直接）/ **16**（由染色玻璃） | `stained_glass_pane.json` exact base `glass_pane`，members `*_stained_glass_pane`；`stained_glass` 域负责上游玻璃 | 直接染色无染料记录；由染色玻璃制板无色/无染料记录；多产出分摊未闭合 | 无返还 | C1 |
| 陶瓦 `minecraft:*_terracotta` | 16 条 `crafting_shaped`（`<color>_terracotta.json`） | 8 个 `terracotta` 围绕 1 个 dye | **8** | `terracotta.json` exact base `terracotta`，members `#minecraft:terracotta`（tag 含无釉 terracotta + 16 色） | 无染料记录；多产出不按 8 件跟踪；无 `INGREDIENT_INVENTORY` | 无返还 | C1；多产出分摊未闭合 |
| 带釉陶瓦 `minecraft:*_glazed_terracotta` | 无含 dye 的 JSON（16 条 `smelting`：对应颜色 terracotta → glazed terracotta，cookingtime 200/experience 0.1） | 对应颜色 terracotta（上游来自 dye 染色，但烧炼本身不消耗新 dye） | 1 | `glazed_terracotta.json` exact base `white_glazed_terracotta`，members `*_glazed_terracotta`；无 finish 关系 | 不消耗染料；无染料记录；颜色继承输入的颜色标记（上游 record 不存在） | 无返还 | C1（颜色/视图）+ 原版烧炼；不能说带釉流程闭合染料账 |
| `minecraft:dark_prismarine` | 1 条 `crafting_shaped`（`dark_prismarine.json`） | 8 个 `prismarine_shard` + 中心 1 个 `black_dye` | 1 | 无 color domain/finish；`ColorRules` 词表不命名字符串颜色；普通静态 binding/recipe | 通用 `CraftingComposition.compose` 可能受限组成；无染料组件/数量/回收 | 无返还 | C1/未闭合（不是颜色变体，但染料被消耗） |

### 3.2 特殊配方（无 JSON 配方 ingredients，来自原版源码）

| 入口（原版类/方法） | 输入 | 输出与颜色数据 | Elesora 适配 | 染料记录/返还 |
|---|---|---|---|---|
| `ArmorDyeRecipe.matches/assemble`（原版特殊合成配方） | 恰好 1 个 `ItemTags.DYEABLE`（`leather_helmet/chestplate/leggings/boots/horse_armor/wolf_armor`）+ 任意数量（网格内）`DyeItem` | `DyedItemColor.applyDyes(stack, dyes)`：复制为 1 件，混合已有 `DYED_COLOR` 与各染料 RGB 平均，写入 `DYED_COLOR`；保留输入 armor 组件（`copyWithCount(1)`） | `CraftingInventoryOutput.supported` 排除 `CustomRecipe`；`CraftingComposition.onCrafted` 若结果无 COMPOSITION 且非 FOOD/FIREWORKS 则可能走通用 `attachFinish`(no) / `compose`；若结果继承已有 COMPOSITION 则 early return；无染料组件 | 无染料物品记录/数量；消耗所有染料，无返还；旧栈/创造/村民交易只有 `DYED_COLOR`（C1） |
| `ShulkerBoxColoring.matches/assemble` | 1 个 `ShulkerBoxBlock` 物品 + 1 个 `DyeItem`（`j<=1,i<=1`） | `DyeColor.getColor(dye)` → `ShulkerBoxBlock.getBlockByColor(color)`；`itemstack.transmuteCopy(block, 1)`（保留输入盒组件按原版操作） | `CraftingInventoryOutput` 排除 `CustomRecipe`；无 `shulker_box` domain 文件（文档表有、数据无）；`CraftingComposition` 仅可能通用 compose/继承组件 | 染料未记录；无返还；`transmuteCopy` 保留组件不代表有染料账本；C1；缺 domain 为静态漂移 |
| `FireworkStarRecipe.matches/assemble` | gunpowder（必须 1）+ 至少 1 个 `DyeItem`（可多个）+ 可选 shape/trail/twinkle 材料 | 新建 `firework_star`，`FIREWORK_EXPLOSION` 记录 shape、颜色 RGB 列表（来自 dye `getFireworkColor`）、fade/trail 标志 | `CraftingInventoryOutput.supported` 包含 `FireworkStarRecipe`，但 vanilla 输入不满足 FormMaterializer/extract → 无 `INGREDIENT_INVENTORY`；`CraftingComposition.onCrafted` 因结果有 `FIREWORK_EXPLOSION` 跳过；`FireworkServer`/`DomainTooltips`/`FireworkPalettes` 只读读取实际组件 | 染料未作为库存记录；无返还；静态 `firework` binding 预览不能替代实例颜色；C1 |
| `FireworkStarFadeRecipe.matches/assemble` | 1 个 `firework_star` + 至少 1 个 `DyeItem` | 复制星栈并 `withFadeColors(intlist)` 更新 `FIREWORK_EXPLOSION` | 同上；`CraftingInventoryOutput` 有特殊继承 `INGREDIENT_INVENTORY` 逻辑（仅当输入带追踪 inventory 且 class=Fade），vanilla 仍不满足；`CraftingComposition` 因结果含 FIREWORK_EXPLOSION 跳过 | 染料未记录；无返还；C1 |
| `BannerDuplicateRecipe` / `ShieldDecorationRecipe` | 图案旗帜 + 空白旗帜（复制）；盾牌 + 图案旗帜（装饰） | 复制/复制到盾牌 `BANNER_PATTERNS`/`BASE_COLOR`；`BannerDuplicateRecipe.getRemainingItems` 保留原图案旗帜 | `CraftingInventoryOutput` 不支持这些自定义类；`CraftingComposition.onCrafted` 非 FOOD/FIREWORKS 可能通用 compose；无 dye 输入 | 不消耗 `DyeItem`（不是染料染色入口）；仅图案传播；不能据此声称染料返还/库存；C1 视图 |

### 3.3 非合成交互/生成入口

| 入口（原版类/方法） | 原版行为 | Elesora 侧 | 染料记录/返还 |
|---|---|---|---|
| `DyeItem.interactLivingEntity` + `Sheep` | 活着未剪毛且颜色不同：`sheep.setColor`，服务端 `stack.shrink(1)`，返回 sided success | 无 mixin/事件拦截；羊颜色/剪羊毛掉落由原版状态决定；`Loom`/实体无 Elesora dye ledger | 消耗 1 染料，无返还；剪毛只产生对应色羊毛（原版掉落）；C1 颜色状态，不能从颜色反推染料库存 |
| `DyeItem.interactLivingEntity` + `Cat` / `Wolf` | 已驯服/拥有者且目标颜色不同：`setCollarColor`，`itemstack.consume(1, player)`（Cat 仅服务端设置并 consume；Wolf SUCCESS） | 无 Elesora 拦截/组件 | 消耗 1 染料，无返还；C1 实体状态 |
| `DyeItem.tryApplyToSign` + `SignBlock.useItemOn` | 未上蜡/可编辑/有权限且 `SignApplicator.canApplyToSign` 成功后 `setColor(DyeColor)`，`stack.consume(1, player)` | 无 Elesora 拦截/组件 | 消耗 1 染料，无返还；C1 告示牌文字状态 |
| `LoomMenu`（`setupResultSlot` + `resultSlot.onTake`） | 槽 0 banner、槽 1 `DyeItem`、槽 2 `BannerPatternItem`；结果 `banner.copyWithCount(1)` 追加 `BannerPatternLayers.Builder.add(pattern, dyeColor)`；取走时 `bannerSlot.remove(1); dyeSlot.remove(1)` | `LoomInventoryMixin` 仅在菜单前 3 槽含 `INGREDIENT_INVENTORY` 时清空结果并取消 `slotsChanged/setupResultSlot`；普通 vanilla 染色不被拦截，无 Elesora 组件/ledger | 消耗 1 染料 + 1 旗帜（图案物品不消耗/保留由原版），结果无染料库存/返还；C1 视图（`BANNER_PATTERNS` 原版组件） |
| `VillagerTrades`（皮革盔甲交易 `ItemListing.getOffer`） | 生成 `DYEABLE` 皮革盔甲（1–3 个随机 `DyeItem` via `DyedItemColor.applyDyes`）作为交易结果；玩家付出绿宝石，不消耗染料物品 | 交易输出仅原版 `DYED_COLOR` 组件；无 Elesora 染料账本 | 来源未知/世界生成；C1；不得把 `DYED_COLOR` 显示为可回收染料 |
| `Sheep.getOffspringColor` | 用两个 `DyeItem` 构造合成输入查询染料混合配方（只用于算颜色，不消耗物品） | 原版行为；无 Elesora 账本 | 非库存转移；C1 颜色遗传/混合，不能记录为染料消耗或产出 |

## 4. 代码与数据接线细查

### 4.1 合成/组件适配

- `CraftingComposition.onCrafted`（`PlayerEvent.ItemCraftedEvent`，`Elesora.java:161` 注册）：
  1. 若结果已有 `COMPOSITION`/`INGREDIENT_INVENTORY`、任一输入槽有 `INGREDIENT_INVENTORY`、结果有 `FOOD`/`FIREWORKS`/`FIREWORK_EXPLOSION`、输出 `BindingSolver.ignored`，直接返回；
  2. 优先 `attachFinish(event.getInventory(), result)`：只对 `Domains.assemblySlots(output)` 恰为 2 个 distinct 输入、结果 count==1、无 `COMPOSITION`/`INGREDIENT_INVENTORY`/`FINISH_ASSEMBLY`、实际输入恰好匹配两个预期 id 且各自有静态/组件组成时成功；把 base+finish 计数合成 `COMPOSITION` 并写 `FINISH_ASSEMBLY`。当前有显式 finish/parts 的染色品是 16 色蜡烛（waxed copper 等非染料走 view/finish 分支）；
  3. 否则 `compose(grid, outputId)`：遍历网格槽，对每槽取 `stack.COMPOSITION`（若存在且非空 `traced=true`）否则 `CompositionStore.get(id)`；按 `weightOf(table,id,counts)`（molar mass × volume × mass factor）加权各元素并累计；`base = CompositionStore.get(outputId)`；`restrict(base, mixture)` 只保留 base 支持的元素（若为空则取 mixture 权重前三元素，保底归一化至 `8` 原子预算）。若 `!traced && kept.equals(base)` 返回 empty，否则返回 `CompositionData(formula, kept)` 并写入结果。
  - 因此普通染色配方的结果**不会**获得 `FINISH_ASSEMBLY`/染料 id 记录；可能因 `compose` 产生受限的 `COMPOSITION`，其与静态 exact 域 base 是否相同取决于世界元素表/染料与基材组成重合度（未运行无法判定）。多产出配方（8 件/16 件）只保留同一个单件 `CompositionData`，没有逐件数量/染料分摊。
  - 作用于原版 `ArmorDyeRecipe`/`ShulkerBoxColoring` 时：若结果已继承输入的 `COMPOSITION`，第一步直接返回（不覆盖）；否则可能走通用 compose（无染料库存语义）。烟花因结果有 `FIREWORK_EXPLOSION` 明确跳过。
- `CraftingInventoryOutput.attach`（由 `CraftingMenuInventoryMixin.slotChangedCraftingGrid` TAIL、`CrafterInventoryMixin` redirect 调用）：只接受 `ShapedRecipe`/`ShapelessRecipe`/`FireworkRocketRecipe`/`FireworkStarRecipe`/`FireworkStarFadeRecipe`/`SuspiciousStewRecipe`，要求 server Level/`ElementTable`/`WorldMassBasis` 兼容、输出未带 `COMPOSITION`/`CONTENT_CELL`/`FINISH_ASSEMBLY`/`INGREDIENT_INVENTORY`/`HEAT`/`STRUCTURE`；`CraftingAllocation.capture` 对每个非空槽再做 `FormIngredientSource.captureOne`，其中 `FormMaterializer.extract` 仅认 `FormItem`/`FormBlockItem` + `COMPOSITION`；原版染色输入全部失败，返回原 output 不变。即使自定义 Form 物品配方成功，结果也带 `INGREDIENT_INVENTORY` 并被 `CraftingInventoryGuard`/菜单 mixin 阻止后续合成/食用/发射；这与普通染料配方无黑账相反，也说明它不能用于普通染色。
- `CraftingComposition.attachFinish` 与 `FinishInteractions`：
  - `Domains.apply` 对 `finish` 关系（`candle`）用 `inferFinish` 从 recipe 唯一双槽推导 base=`minecraft:candle`、finish=`minecraft:<color>_dye`，把静态 member 组成设为 `merge(candle, dye)`、`PartLedger.put(member,[candle,dye])`、`explicit`/`assemblies` 记录；对 `view`+parts 的铜蜡同理。
  - `CraftingComposition.attachFinish` 实际合成时使用真实槽位的 composition（若输入有组件则优先，否则静态），`FinishAssembly.CODEC/STREAM_CODEC` 持久化 `base`/`finish`/`inputs`（`inputs` 允许 2 个 distinct item id）；`FinishInteractions.place/drops` 把它写入/从 chunk `PLACED_FINISH` attachment 恢复（放置时对 block coating/substrate 做检查；非创造、非 multi-place 等），用于保留 provenance；`planSeparation` 在 `FinishInteractions` 中只用于判断是否保存/恢复 parts。
  - `FormMaterializer.planSeparation/separateOne` 要求 `FINISH_ASSEMBLY` + 总 `COMPOSITION` 且 `total` 无 structure hash、`parts.counts().equals(total.counts())`、`parts.inputs` 等于 `Domains.assemblySlots(output)`；成功后返回两个 ItemStack 并各带 `COMPOSITION`。`separateOne` 在生产源码无调用者，只有测试调用；`planSeparation` 生产调用者只出现在 `FinishInteractions` 的 provenance 判定。故“可分离”是现有数据/API 能力，不是已接通的玩家回收操作。
- `ItemStackInventoryMixin`、`CampfireInventoryMixin`、`LoomInventoryMixin` 等 `CraftingInventoryGuard` 只针对 `INGREDIENT_INVENTORY` 的已追踪物品；与普通染色组件无关，不会把普通染色产物标成可回收。

### 4.2 颜色视图与数据

- `rules/palette.json` 有 16 个颜色 token（`white/orange/magenta/light_blue/yellow/lime/pink/gray/light_gray/cyan/purple/blue/brown/green/red/black`）+ notation token；`ColorRules.set` 按 key 长度降序，`colorOf(id)` 仅当 path 等于 token 或以 `token + "_"` 开头才匹配（因此 `redstone`/`redstone_ore` 不会误判为 red；`red_wool` 命中 red）。`ColorRulesTest` 覆盖；本轮未改。`BindingSnapshotPayload.snapshot` 将 `ColorRules.colorOf(id)` 写入 `Entry.color`（静态视图）；`BindingTooltip.colorOf(stack, entry)` 优先 `DataComponents.DYED_COLOR`（运行时皮革/狼铠等），否则静态 `entry.color` 或 GRAY；只用于公式着色，不参与元素/质量/库存。`ColorRules`/`palette` 无错误颜色 token 或重复键。
- `Domains.apply`（`Domains.java`）读取 `data/elesora/binding/domain/*.json`：`exact` 设置 exactBases/members 并强制成员 `COMPOSITION`=base；`finish`/`view` 带 `parts` 设置 `assemblies`/`substrate`/`PartLedger`；`form` 只标 formMembers；`waxed_*` 是 `view`+`parts=honeycomb`（非 N06 染料，但同机制）。当前磁盘上染色相关 domain：
  - `wool.json` exact base `white_wool`，members `#minecraft:wool`,`#minecraft:wool_carpets`（16+16；测试 `woolAndCarpetShareMaterialButNotForm` 要求同式不同 form）；
  - `stained_glass.json` exact base `glass` members `*_stained_glass`（16）；`stained_glass_pane.json` exact base `glass_pane` members `*_stained_glass_pane`（16）；
  - `concrete.json` exact base `white_concrete` members `*_concrete`（16）；`concrete_powder.json` exact base `white_concrete_powder` members `*_concrete_powder`（16）；
  - `terracotta.json` exact base `terracotta` members `#minecraft:terracotta`（原版 block tag 含 17 项：未染色+16 色）；`glazed_terracotta.json` exact base `white_glazed_terracotta` members `*_glazed_terracotta`（16）；
  - `candle.json` finish base `candle` members `#minecraft:candles`（tag 17 项含未染色，members 跳过 base 处理 16 色）；
  - **缺失**：`shulker_box.json`（文档 BINDINGS 表列出 base `shulker_box` members `#block:minecraft:shulker_boxes`，jar 中 block tag 含 `shulker_box`+16 色；git 历史无此文件）。无文件时 `Domains.exactBase`/`isExactMember` 对潜影盒无映射；`ShulkerBoxColoring` 是 CustomRecipe 不在 `RecipeGraph`/`RecipeIndexHolder` 常规 query，静态组成没有 exact 域保证；本轮不改 data 以避免旧快照重建和越过数据/设计边界，记入待办。
- `BindingTooltip` 的数据源：
  - `onTooltip` 对普通 item 读 `Entry.formula/counts/color/phase/mass/volume`、stack `COMPOSITION/CONTENT_CELL`、`FINISH_ASSEMBLY` parts；`INGREDIENT_INVENTORY` 存在时只显示 inventory 行和“世界计量基准未核验/其他部件未合计/已记账物品暂不可合成”提示；普通染色物品无该组件。
  - 颜色从不作为染料身份或库存：仅 `colorOf` 着色；无染料库存/回收/洗脱文本；不把 `DYED_COLOR` 或 palette 颜色倒推为元素/染料数量。旧栈/创造无 `COMPOSITION` 时走 `entry` 静态显示；有 `DYED_COLOR` 时着色优先，仍不产生库存。`SubstanceDetailsScreen` 同样只读 form/parts/cell/inventory；没有染料回收展示。
- `nonSynthesis` 分类：
  - `MassAudit.classify` 遍历 `RecipeGraph.edges()` 非 opaque 输出，对每条 edge 取每个 slot 候选 binding mass 平均（opaque 跳过，某 slot 无候选则 edge 不完整跳过），`ratio = output.mass * max(1, edge.count)/input`；`|ratio-1| <= conservedBand(默认0.05)` 计 conserved，`ratio<1` 计 loss，`ratio>1` 计 gain（记录前 8 个 gain 样本）；`worst=max(|ratio-1|)`；`worst > tolerance(默认0.25)` 加入 `unstable` 并写 `non_synthesis.json`（`MassAudit.write`，仅 `unstable` 非空时写，排序输出）。阈值可被 `binding/value` provider 覆盖（`NumberProviders` 逻辑与 `MassAuditThresholdTest` 静态一致）；本轮未改。
  - 对染色配方而言，exact/form 域的输出 `Binding.mass` 取 base/static 质量（`MassLedger.sameFormBase` 当 form 相同才以 base 质量），输入槽包含染料（以及多产出配方的 8 倍基材），所以比值和是否 `unstable` 依赖具体世界质量、form/domain 和候选平均；本审计不伪造具体被标记名单。
  - **本轮修正**：`BindingTooltip.addDetails` 末尾追加 `if (entry.massUnstable()) tooltip.add(Component.translatable("elesora.tooltip.non_synthesis").withStyle(ChatFormatting.RED));`，原 `addAssembly` 中的重复块删除。这样 `Entry.massUnstable`（已在 `BindingSnapshotPayload` 编解码/快照中存在，无需协议变更）在普通物品按 Shift 展开详情时也会显示，而 `FINISH_ASSEMBLY` 物品仍经 `addDetails` 显示一次；未改 `MassAudit` 阈值/分类/输出文件，未改本地化键值（`en_us` `Not a simple synthesis`、`zh_cn` `⚠ 非简单合成` 已存在）。

## 5. “基材 + 实际染料 = 输出留存 + 真实返还/副产物” 待执行案例（本轮均未运行）

统一记录字段：`run_id | commit | 世界种子/规则快照/元素表 | 入口（配方/交互/交易/创造/旧栈） | 基材 id/数量/是否有 COMPOSITION/COMPONENT | 实际染料 id/数量/是否有组件 | 输出 id/数量/组件（COMPOSITION/FINISH_ASSEMBLY/DYED_COLOR/BANNER_PATTERNS/FIREWORK_EXPLOSION） | 输出留存（成分/染料假设/未知） | 玩家/容器余额、返还/副产物/残渣（含炉/浴/工具） | `non_synthesis.json`/MassAudit 状态 | 客户端 tooltip（普通/Shift/窄屏/中英文） | 结论/未闭合项`。以下每一项都应先在复制世界执行并记录真实 NBT/组件/日志，不以静态表当运行结果。

1. **新羊毛染色（C2 要求重点）**：`white_wool + red_dye -> red_wool`（以及 `red_wool + blue_dye -> blue_wool` 重染；15 色替代输入逐一抽查），记录原版合成后 `red_wool` 是否有 `COMPOSITION`（静态预期通常无 `FINISH_ASSEMBLY`/`INGREDIENT_INVENTORY`；`compose` 是否写组件取决于元素重叠），确认没有 dye 库存/回收/洗脱；对比 BINDINGS“新羊毛染色必须支持 C2”的差距。
2. **多产出配方分摊**：`8 glass + red_dye -> 8 red_stained_glass`、`8 terracotta + red_dye -> 8 red_terracotta`、`8 glass_pane + red_dye -> 8 red_stained_glass_pane`、`4 sand + 4 gravel + red_dye -> 8 red_concrete_powder`；检查输出栈数量 8 的组件是否每件相同、是否只有一个单件 `COMPOSITION`、输入质量/染料是否被按 8 件分摊（预期未分摊；仅配方 edge 在 MassAudit 按 `edge.count()` 计比值）；记录 `non_synthesis`/mass audit 结果。
3. **蜡烛 finish 全链**：`candle + cyan_dye -> cyan_candle`（16 色覆盖）；检查合成结果 `COMPOSITION`/`FINISH_ASSEMBLY` 的 base/finish/inputs、放置方块后 chunk `PLACED_FINISH`、挖掘掉落恢复组件、`FormMaterializer.planSeparation/separateOne` API 返回 candle + cyan_dye 的结果（若通过测试/命令调用）；确认没有生产 UI/命令调用 `separateOne`，所以原版正常玩法下染料未由玩家取回；记录分离后染料 ItemStack 是否带原组件及是否可以再合成。
4. **床/地毯/带釉陶瓦**：`dye_<color>_bed`（任意其他色床 + dye → 1）；`dye_<color>_carpet` vs 2 同色羊毛 → 3 地毯；`<color>_terracotta` 烧炼为 `<color>_glazed_terracotta`；记录静态 domain 组成/质量/form 是否随颜色保持（床木板+织物部件是否一致，地毯与羊毛同式不同 form，带釉继承颜色无额外染料）。
5. **特殊配方**：皮革头盔/马铠/狼铠 + 1 个/2 个/多个混合染料；潜影盒 + 染料（含已带内容/自定义名称/已有组件盒）；烟花之星 + 任意染料组合、已有烟花星 + 褪色染料；检查输出 `DYED_COLOR`/`FIREWORK_EXPLOSION`/潜影盒颜色组件，确认无染料库存、无返还、旧组件保留行为；确认 `ShulkerBoxColoring` 无 domain 文件时的静态显示/质量结果。
6. **织布机/实体/告示牌**：Loom 旗帜+染料+图案取走结果，染料槽消耗 1、输出 `BANNER_PATTERNS` 正确；对羊/猫/狼项圈/告示牌使用染料，核对各消耗 1、颜色状态更新、无组件/库存；对已染色羊剪毛、自然生成羊、村民皮甲交易和 `DyeItem` 颜色混合繁殖，核对来源未知/无染料返还。
7. **旧栈与创造所得**：使用 `give` 或旧版本存档中的 colored wool/glass/terracotta/candle/leather armor/shulker box/banner/firework star（无 Elesora 组件，部分有 `DYED_COLOR`/原版组件）；检查 tooltip 只显示静态 formula/color（或原版 tooltip）而不显示可回收染料；确认不能用颜色/配方反推染料库存或生成副产物。
8. **自动合成（Crafter）与创造模式**：用 Crafter 自动合成，及创造玩家直接取出/使用上述染色配方；crafter 不触发 `PlayerEvent.ItemCraftedEvent`，vanilla 输入不满足 `FormMaterializer`，预期无 `COMPOSITION`/`FINISH_ASSEMBLY`/`INGREDIENT_INVENTORY`；记录与玩家手动合成的差异（是否有组件、是否可作为染料来源）。
9. **`nonSynthesis` 警告显示**：找一个 `MassAudit.unstable` 的普通非构件物品（或按当前世界 `non_synthesis.json` 选取染色输出），在客户端分别查看普通 tooltip 与 Shift 详情，确认 `Not a simple synthesis` / `⚠ 非简单合成` 显示且仅显示一次；再查看带 `FINISH_ASSEMBLY` 的蜡烛确认未重复；核对中英文/窄屏布局（本轮未运行客户端）。

## 6. 证据与覆盖

- 静态核对：
  - 1.21.1 `client.jar` recipe JSON 枚举：168 条含 dye 的配方 = 39 制染料 + 128 染色（16×8）+ 1 `dark_prismarine`；各类形状/输入/输出数如上表。
  - 1.21.1/NeoForge 源码：`DyeItem`、`DyedItemColor`、`ArmorDyeRecipe`、`ShulkerBoxColoring`、`FireworkStarRecipe`、`FireworkStarFadeRecipe`、`BannerDuplicateRecipe`、`ShieldDecorationRecipe`、`LoomMenu`、`SignBlock`、`Sheep`、`Cat`、`Wolf`、`VillagerTrades` 对应行已读取。
  - 数据：`rules/palette.json` 16 色 token + notation；`binding/domain/*.json` 染色 exact/finish 文件与缺失 `shulker_box.json`；`#minecraft:wool`/`wool_carpets`/`terracotta`/`candles`/`#block:minecraft:shulker_boxes` 在实际 jar 中的成员数量静态核对。
  - 代码接口：`CraftingComposition`、`CraftingInventoryOutput`、`CraftingAllocation`、`FormIngredientSource`/`FormUnitCalibration`/`FormMaterializer`、`FinishAssembly`、`FinishInteractions`、`Domains`、`ColorRules`、`BindingTooltip`、`BindingSnapshotPayload`、`MassAudit`、`CraftingInventoryGuard` 与 `LoomInventoryMixin` 全量通读；`FormMaterializer.separateOne` 生产调用者为 0（仅测试），`planSeparation` 生产调用仅在 `FinishInteractions` 的 provenance 分支。
  - 测试源码静态读取（未运行）：`FormBindingGameTests.dyePreservesWoolMaterialAndMass`/`woolAndCarpetShareMaterialButNotForm`、`RefactorDyeWashTest`（只读/无 wash 命令断言）、`FormMaterializationGameTests.dyedAssemblyRoundTrip`、`H1DropFinishAssemblyGameTests` 蜡烛真实合成/分离测试、`H1DropSeparationGameTests`、`RecipeGraphTest.dyeingIsATransform`、`BindingSnapshotPayloadTest`/`RefactorAuditSummaryTest` 的 `massUnstable` 字段断言。
- 编译：`gradlew.bat compileJava --offline --console=plain` → `BUILD SUCCESSFUL in 9s`（本轮唯一源码修改为 `BindingTooltip.java`；仅 Java 编译，不证明客户端效果/数据加载/游戏行为）。
- 未运行：任何 JUnit、GameTest、smoke、客户端、世界启动/旧快照/染色 NBT 实验；本文件所有精确世界结果均为待执行。
- 覆盖登记：scope `n06-dye-recipe-classification-audit` 覆盖本文档、`docs/ORDINARY-MODEL-NEXT-HANDOFF.md`、`docs/BINDINGS.md`、`docs/UNIFIED-MATTER-PLAN.md`、`docs/DESIGN.md`、相关规则/domain/源码/测试（见 `docs/AUDIT_COVERAGE.tsv` 登记行）。
