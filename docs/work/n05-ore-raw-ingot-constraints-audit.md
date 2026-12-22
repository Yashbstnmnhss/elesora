# 普通模型静态审计：NEXT/N05 铜、铁、金矿石 / 深板岩矿石 / 粗矿 / 锭约束核对（2026-12-22）

状态：静态审计 + 1 处有明确证据的数据 predicate 范围修正；按用户暂停要求未运行任何单测、GameTest、smoke、客户端或世界编译。基线 `HEAD 0ecf7d7`。修改：`src/main/resources/data/elesora/binding/class/mineral.json` 的 `when` 从 6 个普通矿石的 `elesora:item_id` 列表改为 `elesora:target_tag #c:ores`；其余生产代码、规则、数据、测试未改。只运行了允许的 `gradlew.bat compileJava --offline --console=plain`（`BUILD SUCCESSFUL in 2s`，数据改动不参与 Java 编译；不能证明数据加载、旧快照或世界结果）。前置/相关证据：`docs/work/ore-solver-trace.md`、`docs/work/a08-x31x32-crosscheck.md`、`docs/work/n04-biology-drop-bindings-audit.md`、`docs/UNIFIED-MATTER-PLAN.md` §3.1。

## 1. 结论摘要

- **OreView 实际来源**：`OreView.collect` 遍历所有 `AbstractCookingRecipe`，对每个输入方块做 rejected 判据。静态对照本地 1.21.1 客户端 jar + NeoForge 1.21.1 jar：38 条 smelting/blasting 矿石烹饪配方通过判据，去重为 **19 个输入物品**；该 19 项集合与 NeoForge `data/c/tags/item/ores.json` 解析出的 `#c:ores` 完全一致（`coal_ore`、`deepslate_coal_ore`、`copper_ore`、`deepslate_copper_ore`、`diamond_ore`、`deepslate_diamond_ore`、`emerald_ore`、`deepslate_emerald_ore`、`gold_ore`、`deepslate_gold_ore`、`nether_gold_ore`、`iron_ore`、`deepslate_iron_ore`、`lapis_ore`、`deepslate_lapis_ore`、`redstone_ore`、`deepslate_redstone_ore`、`nether_quartz_ore`、`ancient_debris`）。
- **粗矿不进 OreView 矿石 bundle**：`raw_copper`/`raw_iron`/`raw_gold` 的 6 条 raw→ingot 烹饪配方被拒绝（`raw_*` 不是方块、不是 `#minecraft:mineable/pickaxe`、且是 `raw_*_block` 拆解配方的产物 → `not-block`/`not-pickaxe`/`craftable-input`）。粗矿由各自 `binding/projection/raw_{copper,iron,gold}_family.json` 投影规则获得独立约束，粗矿块由 `binding/variant/physical_raw_*.json` 作为其物理形态；**不与锭声明物理等价**（与 `docs/BINDINGS.md` 2026-12-18 规则修订一致）。
- **锭与矿物键**：`OreView.OreSpec.mineral` 是烹饪输出 id（`copper_ingot`/`iron_ingot`/`gold_ingot` 等）；`Elesora.applyOreBundles` 以 `SubstanceGroups.canonical(mineral)` 作为矿物键（实际就是对应锭 item id），以矿石自身 bundle 的 `dominant()` 作为脉石键，两者不同才写入 `Bundle.normalize({gangue:1-grade, mineral:grade})`，然后清求解器缓存并 `warmBindings()` 两轮。粗矿→锭的冶炼关系不被声明为物理等价；矿石 bundle 使用脉石+矿物两相，不是把粗矿和锭合并。
- **可证实并已修正的 predicate 范围问题**：`binding/class/mineral.json` 的原 `when` 只匹配 6 个普通矿石 item id（`iron_ore`/`copper_ore`/`gold_ore`/`diamond_ore`/`redstone_ore`/`lapis_ore`），遗漏其余 13 个 `#c:ores` 矿石（含 `deepslate_copper_ore`/`deepslate_iron_ore`/`deepslate_gold_ore`/`nether_gold_ore` 以及深层煤/钻石/绿宝石/青金石/红石、下界石英、远古残骸）。改用已有谓词扩展 `elesora:target_tag` 指向已有 NeoForge 标签 `#c:ores` 后，`ClassSpec` 对所有矿石统一生效；不改 profile/公式偏置数值，不写最终元素组成，不强迫所有世界/矿种同一答案，不新增注册表/谓词类型。旧快照影响见 §5。
- **仍存在、未在本切片修改的静态问题**：
  1. `OreView.expectedDrop` 无种子调用 `LootTable.getRandomItems(params)`，通过矿石表的 `random_sequence` 读取并推进 `ServerLevel.getRandomSequence` 的持久 `RandomSequences`（`random_sequences.dat`）状态；该序列正是原版方块破坏 `BlockBehaviour.getDrops -> LootTable.getRandomItems(lootparams)` 使用的同一序列。因此绑定编译/启动/重建会改变世界随机序列状态，矿石品位/掉落计数也会随序列位置变化，影响“保留世界生成/编译确定性”。
  2. 开采倍率（时运/精准采集/爆炸衰减/玩家幸运等）没有进入 OreView 采样（固定 `ItemStack.EMPTY` 工具、无爆炸/幸运参数，仅 16 次平均）；也没有实例矿石库存、工具产出守恒或炉渣/气体去向。现有两相 bundle 只做静态绑定约束，不能当作冶炼质量闭合。
  3. `FormBindingGameTests` 与 `H1WbMaterialIdentityTest` 的部分静态预期与当前代码/数据不一致（见 §8，未运行，不声称失败，只记录漂移）。
- **合金/地质职责**：`OreView` 是地质视图（脉石/矿物/品位）；现有合金只有 `binding/alloy/netherite.json`（4 `netherite_scrap` + 4 `gold_ingot`，role `elesora:alloying`），铜/铁/金没有合金文件；铜族氧化态由 `variant/chemical_*`、形态由 `domain`/`forms`/`volume` 负责。两者共用绑定/快照/物种与转移，不新增平行引擎或注册表。

## 2. 输入规则与约束关系图

```text
原版 1.21.1 datapack（client/compiled jar）
  recipes: smelting/blasting (ore -> ingot/coal/gem/quartz/redstone/netherite_scrap)
  loot_table/blocks/<ore>.json (random_sequence: blocks/<ore>, drops raw_*/coal/etc.)
        │
        ▼
RulesReloadListener.loadRecipeJson / loadLootItems / loadMineralRules
  RecipeJsonHolder / RecipeIndexHolder (buildRecipeFamilies 收集 outputs/inputs)
  LootSourceHolder.worldItems / entityDrops
  MineralRules.outputTags ← binding/ore/{coals,dusts,gems,ingots,nuggets,raw_materials}.json
        │
        ▼
Elesora.buildRecipeFamilies → buildBundles
  seedDeclaredBundles ← binding/item/*.json + binding/projection/*.json
      raw_*_family ← binding/projection/raw_*_family.json (when item_id; tag #c:raw_materials)
      Physical/Bundle/Hierarchy via FamilyUnion; FamilyGraphHolder; MassFactorHolder
  seedLootBundles (profile only) → seedMaterialBundles (MaterialKey) 
  propagateItemRecipes / propagateJsonRecipes / seedBlockBundles / seedLoot... / seedInput...
        │
        ▼
Elesora binding 编译（BindingCompile.scoped）
  BindingSolver.resolve(item) 阶段: direct → tag → bundle → root → feature → property → entity → world
      raw_*: seedDeclaredBundles 写 family bundle → tagStage 命中 projection 家族
      ore blobs: MaterialKey.of(block) 先给 block bundle（脉石候选）
      ingot: 配方传播/物理变体；mineralSource 保护
  warmBindings(); applyOreBundles(server)
      OreView.collect(server):
        MineralRules.isMineral(output) / smeltsToMineral(全部配方输入)
        LootTable.getRandomItems(params) ×16 (空工具)
        ElementTable + CompositionStore + BindingSolver.resolve(mass)
        grade = 0.5*atomShare + 0.5*min(0.95, dropMass/oreMass), clamp [0.02,0.98]
      BundleHolder[ore] = {gangue old dominant : 1-grade, canonical(mineral) : grade}
      2 × (CompositionSolver.clear + BindingSolver.resetSources + warmBindings)
  Conservation.solve / Domains.apply / resyncVariants / resyncStoredParts
  BindingSavedData（schema 30，seed + contentHash + RecipeGraph fingerprint + config salt）
        │
        ▼
BindingSnapshotPayload.Entry → BindingTooltip（formula/mass/volume/phase; 只读投影）
```

- **矿石候选流程**（`Elesora.java:278-350, 615-619, 1204-1298, 1311-1341, 1902-1932, 2053-2066`）：
  - `RulesReloadListener.loadMineralRules`（`:427-445`）只收集 `binding/ore/**.json` 的 `tag`/`id` 字符串，不解码元素组成。
  - `OreView.isMineral`（`:274-290`）逐项检查 `MineralHolder.get().outputTags()` 中标签；空标签/非 Item 返回 false。`binding/ore/` 6 文件分别指向 `#minecraft:coals`、`#c:dusts`、`#c:gems`、`#c:ingots`、`#c:nuggets`、`#c:raw_materials`。
  - `OreView.rejection`（`:253-272`）顺序：`not-block`（`Block.byItem(input)==AIR`）→ `output-is-block`（`isBlockMaterial(outputItem)` 用 `defaultDestroyTime()>0` 或 `MaterialClasses.blockTool(block)!="none"`，因此红石线（BlockItem、destroyTime 0、非工具方块）不算实体方块）→ `not-pickaxe`（`MaterialClasses.blockTool(block)` == `"pickaxe"`，由 `rules/material_classes.json` `#minecraft:mineable/pickaxe` 决定）→ `craftable-input`（`RecipeIndexHolder.isOutput(input)`）→ `not-mineral`（`!isMineral(outputId) && !smeltsToMineral.contains(outputId)`）。
  - `smeltsToMineral`（`:121-138`）遍历**所有**配方的 ingredients，将结果物品 `isMineral` 的配方输入全部收入集合；因此 `ancient_debris -> netherite_scrap` 可通过（`netherite_scrap` 不在 `binding/ore` 的六个标签中，但它是 `netherite_ingot` 的合成输入）；`netherite_scrap` 的矿石 bundle 于是成为两相，`mineralKey = canonical(netherite_scrap)`。
  - `OreView.collect`（`:44-89`）对同一输入多个烹饪配方（smelting/blasting）用 `specs.putIfAbsent(inputId, ...)` 保留首个；`OreView.summary` 按 grade 降序取前 10；`REJECTIONS` 只保留前 40 条。

## 3. 铜 / 铁 / 金逐项目标审计表

说明：`ores` 行在 `applyOreBundles` 后是 `Bundle{gangueKey:1-g, mineralKey:g}`；`gangueKey` 来自替换前的矿石 block `MaterialKey`；普通矿默认硬度 3.0（`band=2`）、深板岩矿 4.5（`band=3`），`nether_gold_ore` 也是 3.0，`ancient_debris` 有自身 block 键。`mineralKey` 是 `SubstanceGroups.canonical(烹饪输出)`，对锭即 `minecraft:<metal>_ingot`。**这些键与分数是约束/表达式，不是最终元素组成；精确元素索引/公式/质量/相变值需要在世界元素表快照上运行求解，本轮未运行。**

| 目标 id（铜/铁/金及相关） | 数据来源 / 读取器 | 配方、谓词或约束关系 | 是否为等价 / 投影 / 配方关联 | 静态未知/待运行 |
|---|---|---|---|---|
| `minecraft:copper_ore` | 原版 recipe `copper_ingot_from_{smelting,blasting}_copper_ore`、loot `blocks/copper_ore`；`OreView.collect`；`binding/ore/ingots.json` `#c:ingots`；`binding/class/mineral.json`（修正后 `#c:ores`）；`rules/material_classes.json` `#minecraft:mineable/pickaxe` | 输入是方块/镐可挖/非产物；输出 `copper_ingot` 属 `#c:ingots` → 接受；loot 无工具掉 `raw_copper` 2–5（uniform）+ fortune/explosion_decay；`grade` 由原子相似度与掉落质量/矿石质量合成；两相 bundle 脉石为普通矿 block 键、矿物为 `copper_ingot` | **地质视图 + 配方/掉落采样**；矿石与锭不是物理等价，矿石 bundle 是两相约束；`Copper_ingot` 与其物理形态（block/door/trapdoor/grate/chiseled/cut/lightning_rod）等价（见下） | 精确 grade/公式/质量/相态；采样 RNG 推进与跨启动漂移；真实工具/时运/精准采集/爆炸掉落 |
| `minecraft:deepslate_copper_ore` | 同矿 recipe（blasting/smelting）、loot `blocks/deepslate_copper_ore`；`OreView`；修正后 `class/mineral` `#c:ores` | 同 copper_ore；block 默认硬度 4.5 → MaterialKey 与普通矿不同（脉石键不同）；矿物键仍 `copper_ingot`；修正前不命中 `class/mineral`，修正后命中 | 深板岩矿石与普通矿石**共享矿物目标但脉石不同**（设计允许“可共享矿物而具不同围岩”）；不与普通矿/锭/粗矿等同 | 精确脉石组成与 grade；旧世界重建影响；采集倍率/炉渣 |
| `minecraft:raw_copper` | `binding/projection/raw_copper_family.json`（`type=elesora:item_tag`、`tag=#c:raw_materials`、`when item_id raw_copper`、`share_binding=true`、`profile={cohesion:2.0, reactivity:6.4}`）；`rules/volume/raw_materials.json` 0.111；`Primitive.rawMaterialClass` 读取 `#c:raw_materials/copper`；`binding/variant/physical_raw_copper.json` base；原版 `raw_copper_block` 拆解配方（9） | 由 `seedDeclaredBundles` 建 `raw_copper_family` bundle，`tagStage` 命中 projection；不是 OreView 矿石（raw→ingot 烹饪被 `not-block/not-pickaxe/craftable-input` 拒绝）；`Primitive.reshape` 走 `rawMaterialClass=copper` 的 `rawShape`；`raw_copper_block` 由 `physical_raw_copper` 强制同组成，配方传播 bundle | **投影约束**（独立 family/profile） + **物理形态等价**（仅 `raw_copper` 与 `raw_copper_block`）；与 `copper_ingot` 无物理等价（BINDINGS 修订） | 精确 projection 解/公式；raw block 质量/体积（blockVolume 与 mass factor）；raw 与锭各自求解后在旧快照/重建中的表现；RNG 采样用它作为掉落质量 |
| `minecraft:raw_copper_block` | `binding/variant/physical_raw_copper.json` base=`raw_copper`；原版 recipe 9 raw ↔ block；`VolumeModel` block shape；`MassFactors` 传播 | `SubstanceGroups` 物理成员映射到 base `raw_copper`；`Conservation.expandGroups`/`resyncVariants` 强制与 base 同组成；bundle 由 recipe 传播得到 `raw_copper_family` | **物理形态等价**于 `raw_copper`（非独立矿物/非新物质）；数量 9:1 关系在配方/质量因子中，组成相等不等于库存数量相等 | 质量/体积精确值；采集/分解实例守恒未闭合 |
| `minecraft:copper_ingot` | 原版 `copper_ingot_from_*` 烹饪/铜块配方；`OreView` 输出；`binding/ore/ingots.json`；`binding/variant/physical_copper.json` + `tags/item/variant/physical/copper.json`；`rules/class/mineral`（经矿石修正影响）；`rules/form` ingot 规则、volume `ingots.json` 0.111 | 不是 OreView 输入；作为矿物目标 `canonical(copper_ingot)=copper_ingot` 进入矿石 bundle；`Primitive.mineralSource` 在矿石两相 bundle 包含该键时使 `Conservation.derive` 保留其基组成而不被配方混合替换；物理标签成员 `copper_block`/`cut_copper`/`chiseled_copper`/`copper_grate`/`door`/`trapdoor`/`lightning_rod` 强制同组成；`form=ingot` 需 cohort≥1.0（FormProjection/体积/元素属性） | **配方输出/矿物目标** + **物理形态等价族**（`copper_ingot` 与其 members）；与 `raw_copper`/矿石不是物理等价；与铜氧化态 `exposed/weathered/oxidized`（`variant/chemical_*`）是化学状态而非同组成 | 精确公式/质量/相位；`seedMaterialBundles` 中同 MaterialKey 首见 profile 顺序依赖；旧快照重建结果；FormProjection 的实际 `requires` 判定需运行 |
| `minecraft:copper_block` / `cut_copper` / `chiseled_copper` / `copper_grate` / `copper_door` / `copper_trapdoor` / `lightning_rod` | `physical_copper.json` + `tags/item/variant/physical/copper.json`；原版配方（block→ingots、door/trapdoor/grate 等）；`binding/domain/waxed_copper*.json` 与 `chemical_copper*` 只处理 waxed/氧化态 | 物理成员由 `SubstanceGroups.canonical` → `copper_ingot`；`Collapse/expand` 强制同组成/同 formula；bundle 经配方传播与 `copper_ingot` 同族（member 不单独发布组成） | 物理形态等价（同一金属的不同形态）；数量/体积另由配方/体积模型表示；氧化/打蜡是化学状态/表面关系（domain/variant），不是粗矿-锭等价 | 具体物理形态的质量/体积/相态；domain/waxed 运行效果；采集/合成守恒 |
| `minecraft:iron_ore` / `deepslate_iron_ore` | 原版 `iron_ingot_from_{smelting,blasting}_{iron,deepslate_iron}_ore`；loot `blocks/iron_ore`/`deepslate_iron_ore` 掉 `raw_iron` 1（fortune/explosion_decay 分支）；`binding/ore/ingots.json`；修正后 `class/mineral` `#c:ores`；`blockTool=pickaxe` | 接受；`grade` 用掉落质量/矿石质量 + 原子相似度；脉石为各自 block MaterialKey（普通/深板岩硬度 3.0 vs 4.5），矿物键 `iron_ingot`；`mineralSource(iron_ingot)` 保留锭基组成 | 矿石=两相地质视图；普通/深板岩共享矿物键但脉石不同；不与 `raw_iron`/`iron_ingot` 等同 | 同上；`deepslate_iron_ore` 原不在 `class_mineral`，修正后进入；实际公式/grade 未运行 |
| `minecraft:raw_iron` / `raw_iron_block` | `binding/projection/raw_iron_family.json` profile `{cohesion:4.2, reactivity:4.6}`；`physical_raw_iron.json` base raw_iron member block；`rawMaterialClass` `#c:raw_materials/iron` | 独立 projection 约束（与 copper/gold profile 不同）；raw block 物理同组成；不进 OreView；raw→ingot 烹饪被 `craftable-input` 拒绝 | 投影约束 + 粗矿↔粗矿块物理等价；**与铁锭无物理等价**（设计修订） | 精确公式/质量；raw block 体积/质量因子；旧快照；掉落采样使用 raw_iron mass |
| `minecraft:iron_ingot` / `iron_block` / `iron_nugget` | `physical_iron.json` base `iron_ingot` members `iron_block`,`iron_nugget`；原版配方（9 ingot↔block、9 ingot→nugget、9 nugget→ingot）；`binding/ore/ingots.json` `#c:nuggets` 也含 `iron_nugget`；`rules/volume` ingots 0.111、nuggets 0.0123、block shape | 锭为烹饪产物/矿物键 `iron_ingot`；`iron_block`/`iron_nugget` 物理成员强制与锭同组成；nugget 质量经 recipe mass factor/体积与 block 9 倍关系表达；nugget 也在 `#c:nuggets` 属 isMineral（但 OreView 只接受烹饪输出，不接受 nugget 作为矿石输入） | 物理形态等价族；铜/铁/金锭彼此不等价（`canonical` 各自身）；nugget/block 的组成相等不代表质量相同 | `nuggets.json` 0.0123 与 1/9 ingot 精确比值的微小差（form_nugget 0.012345679 vs tag 0.0123）；精确 mass；旧快照 |
| `minecraft:gold_ore` / `deepslate_gold_ore` / `nether_gold_ore` | 原版 gold 烹饪配方（3 个输入，含 nether_gold_ore）；loot：stone/deepslate 掉 `raw_gold` 1，nether_gold_ore 掉 `gold_nugget` 2–6；`OreView.collect`；修正前 `nether_gold_ore` 不在 `class_mineral`，修正后 `#c:ores` 同时覆盖三者 | 三者均接受；gold_ore/deepslate_gold_ore 脉石为普通/深板岩 block 键，矿物键 `gold_ingot`；nether_gold_ore 脉石为下界金矿 block MaterialKey（硬度 3.0 与普通矿同 band，但注册顺序/首见 profile 可能影响 key profile），矿物键 `gold_ingot`；`expectedDrop` 对 nether 也用 overworld 的 `blocks/nether_gold_ore` loot 采样，掉落 `gold_nugget` 质量经 `BindingSolver.resolve(gold_nugget).mass()` 参与 grade | 三种矿石共享矿物目标但不保证同组成；nether_gold_ore 是矿石视图/配方输入，不是 `gold_nugget` 的等价声明；`gold_ingot` 与 `gold_block`/`gold_nugget` 物理等价 | nether 矿石 loot 采样使用 overworld level/随机序列影响；grade/RNG；`gold_nugget` 体积/质量因子与锭比例；精确公式 |
| `minecraft:raw_gold` / `raw_gold_block` | `raw_gold_family.json` profile `{cohesion:3.1, reactivity:8.2}`；`physical_raw_gold.json` base raw_gold member block；`#c:raw_materials/gold` | 与 raw_copper/iron 同样独立 projection；不进 OreView；原始金块物理等价；与金锭无物理等价 | 投影约束 + 粗矿↔块物理等价 | 精确公式/质量/体积；采样与旧快照 |
| `minecraft:gold_ingot` / `gold_block` / `gold_nugget` | `physical_gold.json` base gold_ingot members block,nugget；原版配方（block 9、nugget 9、gold_nugget 拆解）；`binding/ore/ingots.json` 和 `nuggets.json`；`binding/alloy/netherite.json` 以 4 gold_ingot 为合金组分；`rules/equipment.json` gold_ingot density/trim | 锭是烹饪产物/矿物键 `gold_ingot`；block/nugget 物理等价同组成但质量按配方因子/体积；gold_ingot 同时作为下界合金配方组分（合金领域多金属熔体/组分，不是地质两相）；`binding/alloy/netherite.json` 4 scrap + 4 gold → bundle 0.5/0.5 | 物理形态等价族；`gold_ingot` 在 netherite 中是合金组分（`Conservation.derive` 按组分计数求和后 reduce），不是与 netherite 同组成；gold ore/deepslate/nether_gold 不因与 gold_ingot 同矿物键而等价 | 精确公式/质量；合金/物理/地质运行分录；`gold_nugget` 采样质量与 1/9 差；旧快照 |
| `minecraft:netherite_ingot` / `netherite_scrap` / `ancient_debris` | 原版 `netherite_ingot.json`（4 scrap+4 gold）、`ancient_debris` 烹饪→`netherite_scrap`；`binding/alloy/netherite.json`；`OreView.smeltsToMineral` 接受 ancient_debris | `ancient_debris` 被 OreView 接受（`netherite_scrap` 通过 `smeltsToMineral`），矿石 bundle 两相（脉石 ancient_debris block 键 + 矿物 `netherite_scrap`）；`netherite_ingot` 进入合金领域，`Conservation.derive` 按 4 scrap + 4 gold 组分合并；scrap 不在 `binding/ore` 六个矿物标签中但仍作为合金组分保留 | ancient_debris→scrap 是配方/矿石视图关联；netherite 是合金，不是矿石物理形态；gold_ingot 只是合金组分；gold/iron/copper 与 netherite 不同组成（`FormBindingGameTests` 约束） | 矿石等级/公式/质量；`smeltsToMineral` 将整个配方图输入收入集合的广义性（见 §4）；合金实际求解/守恒测试未运行 |

### 3.1 具体原版输入列表与判定（静态）

- 通过 OreView 判据的 19 个输入（38 条 smelting/blasting 配方合并后）：`coal_ore`、`deepslate_coal_ore`、`copper_ore`、`deepslate_copper_ore`、`diamond_ore`、`deepslate_diamond_ore`、`emerald_ore`、`deepslate_emerald_ore`、`gold_ore`、`deepslate_gold_ore`、`nether_gold_ore`、`iron_ore`、`deepslate_iron_ore`、`lapis_ore`、`deepslate_lapis_ore`、`redstone_ore`、`deepslate_redstone_ore`、`nether_quartz_ore`、`ancient_debris`。
- 原版 1.21.1 中 raw→ingot 的 6 条配方全部被拒绝：`raw_copper`/`raw_iron`/`raw_gold` 均 `not-block`、`not-pickaxe`、`craftable-input`（它们是 `raw_*_block -> 9 raw_*` 拆解配方的输出，见 `RecipeIndexHolder.isOutput`）。
- 其余被拒的烹饪配方（如 `dark_oak_log->charcoal`、`rabbit->cooked_rabbit`、`sand->glass` 等）与 `docs/DESIGN.md` §16.69 的历史判据一致；`OreView.REJECTIONS` 只保留前 40 条，不能仅从日志反推全部拒绝。
- 关键细节：`smeltsToMineral` 名字像“只扫烹饪”，实际扫描全部配方输入（包含 crafting 的原料），所以 `netherite_scrap` 命中而 `ancient_debris` 被接受；这并非仅靠矿物标签判定，属于广义“可熔/可合成到矿物的中间物”规则。若未来要求“仅烹饪中间物”或增加其他中间物，需重新检查该集合，不要按名字假设只含 cooking。

## 4. 约束求解、只读边界与旧快照

### 4.1 实际生效的约束链

1. `seedDeclaredBundles`（`Elesora.java:2255-2272`）优先给 `binding/item/*.json` 与所有 `projectionFamilyOf(id)!=null` 的物品建立单一 family bundle；`raw_copper/iron/gold` 走 `raw_*_family.json`，各自独立 profile，**没有**粗矿-锭声明。
2. `seedMaterialBundles`（`:2281-2295`）给不是 recipe output 且尚无 bundle 的物品按 `MaterialKey.of(id)` 建块/物品键；矿石方块进入这里，profile 来自 `targetsOf(id)`（包含 `ClassSpec` profile 与 formula bias 间接影响），同一 MaterialKey 以 `putIfAbsent` 取首个物品（注册表迭代顺序）。
3. `propagateItemRecipes`/`propagateJsonRecipes`（`:2309-2383`）在最多 6 轮内由输入传播 bundle 到输出（raw block、锭、nugget/block 等）；`ingot` 是多配方输出（烹饪 ore/raw、合成 block/uncraft 等），哪个 recipe 先满足就取哪个输入 bundle（RecipeManager 迭代顺序静态不可假定为有序）。后续 `Conservation`/`resyncVariants` 与 `applyOreBundles` 会用物理组/矿物源保护组成，但初始 bundle 选择仍可能影响求解路径。
4. `warmBindings()` → `BindingSolver.resolve`：阶段顺序 `direct → tag → bundle → root → feature → property → entity → world`。`raw_*` 命中 `tagStage`；矿石（替换后 bundle 多相）命中 `bundleStage`；`bundleStage` 的 `family = bundle.single()? dominant : target.toString()`。
5. `applyOreBundles`（`:1902-1932`）：
   - `ore = bundles.get(oreId)`，`gangue = ore.dominant()`（旧 bundle 主成分）；
   - `mineralKey = SubstanceGroups.canonical(spec.mineral()).toString()`（即 canonical 后的物品 id；`copper_ingot` 等）；
   - `if (gangue.equals(mineralKey)) continue;`（如某些产物 canonical 与脉石同 id 时跳过，避免同相覆盖）；
   - `Bundle.normalize(Map.of(gangue, 1.0-grade, mineralKey, grade))`（`TreeMap` 排序，键值归一）；
   - `BundleHolder.set(Map.copyOf(bundles))`；
   - 两遍 `CompositionSolver.clear(); BindingSolver.resetSources(); warmBindings();`（配合 `BindingCompile.active()` 写 `CompositionStore`）。
6. `BindingSolver.compose`（`:485-613`）：若 `bundle` 多相且 `bundle.fractions()` 中任一键在 `CompositionStore` 有非空组成（`materialBlend=true`），`blend(table,bundle,true)` 将各组分组成按 fraction 缩放到 `target=10` 原子相加、`Math.max(1, round)` 保支撑并 `Conservation.normalise(...,10)`；若相态不满足目标相则 `shrinkGuest` 把最小分数 ×0.6 归一化重试最多 6 次；失败回退主导相组成。`shapeComposition` 在 `materialBlend` 时跳过（因此矿石不经过 class formula bias cap 的 `shapeComposition` 路径，class bias 仍参与 `CompositionSolver.solve` 的候选选择与 `targetsOf` profile）；`Primitive.mineralSource(target)` 在 `Conservation.derive` 中若目标有单槽配方输入是两相矿石 bundle 且含目标键，则保留 base 而非配方混合。
7. `Domains.apply` / `resyncVariants` / `resyncStoredParts`：`raw_*`/锭不命中 domain 列表；物理变体在 `SubstanceGroups` 的 `expandGroups`、`Conservation.resyncVariants` 中强制成员继承 base；`CompositionStore` 最终被 `BindingSavedData.capture` 保存为快照（schema 30；`compositions`、`parts`、`roots`）。

### 4.2 旧快照影响（关键）

- `RulesReloadListener.hashResources`（`:101-130`）对 `data/elesora` 命名空间下所有 `.json` 内容做 SHA-256 并取前 8 字节，因此 `binding/class/mineral.json` 的任何改动都会改变 `contentHash`，进而改变 `BindingSavedData.fingerprint(table, configSalt)`。
- 当前启动逻辑（`Elesora.java:330-349`）：
  - `compatible = bindings.seedMatches(table.seed())`（schema 30 + seed + compositions 非空）；
  - `snapshotStale = compatible && !bindings.matches(table.seed(), fingerprint)`；
  - `snapshotLoaded = compatible && !snapshotStale`；
  - 若 `compatible && snapshotStale`：`bindings.reset(); LOGGER.warn("binding snapshot: stale ...; reset and rebuilding")`；
  - 若 `!snapshotLoaded` 末尾 `bindings.capture(...)` 并保存；
  - 若 seed 不匹配：WARN "incompatible schema/seed; rebuilding from scratch"（同样重建并重捕获）。
- **结论**：本次改 `binding/class/mineral.json` 会使已有世界下次启动/重载时判定指纹 stale，按当前代码**重置并重建**绑定快照（不是保留旧快照不回溯；`docs/BINDINGS.md:549` 关于 SCHEMA=29/不自动 reset 的描述已漂移）。这是数据规则修正的必然旧世界影响；未修改旧快照格式、迁移代码或世界存档，未在运行中验证重建结果。无 `BindingSavedData.decide` 调用者（`decide` 静态存在但生产不调用；实际分支见上）。
- 对世界生成确定性：`ElementTableSavedData` 固定世界种子表不变；公式解由 `CompositionSolver` 缓存键（seed、rules stamp、family、targets hash、phase、envelope、bias、Axis/Continuity/Providers revision）决定。`class/mineral` 改动只改变 class predicate 命中范围，**不**使所有种子得到同一公式；不同种子/元素表/矿物掉落采样仍会给出不同结果。旧世界会因重建得到基于当前规则的新组成（未运行验证）。

## 5. 本轮最小修正：`binding/class/mineral.json` predicate 范围

| 项目 | 修改前 | 修改后 |
|---|---|---|
| `when` | `minecraft:any_of` 6 个 `elesora:item_id`（仅 stone 的 iron/copper/gold/diamond/redstone/lapis ore） | `{"condition":"elesora:target_tag","tag":"#c:ores"}` |
| 覆盖的矿石 | 6/19 | 19/19（NeoForge `c:ores` 解析结果） |
| `profile` / `formula_bias` | `cohesion 0.25, reactivity -0.1`；`elements_max 6, hetero -0.1, chain -0.2, ring 0.15` | 数值未改 |
| 未改动 | `binding/ore/*`、`binding/projection/raw_*`、`binding/variant/physical_*`、`binding/alloy/netherite.json`、`rules/volume/*`、`rules/forms.json`、`OreView.java`、`Elesora.java` | 同左 |

**修正依据（可静态复现的证据）**：
- NeoForge 1.21.1 `compiledWithNeoForge_48d85198...jar` 中 `data/c/tags/item/ores.json` 递归展开为上述 19 个物品；原版 1.21.1 `client.jar` 的 38 条 smelting/blasting 配方经 `OreView.rejection` 判据静态枚举去重为完全相同的 19 个输入。两者集合相等，说明 `class_mineral` 原本的 6 项仅覆盖 `#c:ores` 的一个旧子集（且不含任何深板岩变种），与 OreView 的实际矿石范围不一致。
- `ClassSpec.Holder.match` 是逐目标命中 `Predicates.test`；`Predicates` 支持 `elesora:target_tag`（`BindingPrimitives.PREDICATE_EXTENSIONS`，`PredicateConditions.TargetTagCondition` 读 `LootParams` TOOL 的 `ItemStack.is(TagKey)`；`elesora:target_tag` 已在 `rules/forms.json` 使用）；`c:ores` 为 NeoForge 已有 item tag，不需新增条件类型、注册表或数据目录。
- 修改后 `class_mineral` 对 copper/iron/gold 的 stone 与 deepslate 变种、nether_gold_ore 以及其余 `#c:ores` 全一致应用；脉石仍由各自矿石 block 的 `MaterialKey`（普通 3.0/band2 vs 深板岩 4.5/band3）与 bundle 决定，矿物目标由烹饪产物 canonical（铜/铁/金各自锭）决定，grade 仍由掉落采样 + 原子相似度决定；未写入任何元素计数/最终公式，也未强迫所有世界或所有矿种同答案。
- 该 JSON 静态 JSON 解析通过；`compileJava` 通过（仅证明 Java 编译；数据在运行时由 `RulesReloadListener` 加载，未运行加载器，因此“`#c:ores` 在运行期标签已绑定”仍待实际启动验证，但 jar 内标签存在）。

## 6. 开采倍率、炉渣去向与强模型边界（未处理、未声称闭合）

按 `docs/UNIFIED-MATTER-PLAN.md` §3.1 / §6 U0/U1：
- **开采倍率/工具**：`OreView.expectedDrop` 固定 `ItemStack.EMPTY` 工具、固定 `ORIGIN=overworld shared spawn`、无 `EXPLOSION_RADIUS`、无 luck、无 `THIS_ENTITY`/`ATTACKING_ENTITY`，循环 16 次 `table.getRandomItems(params)` 取算术平均。它只模拟“无时运/无精准采集/无爆炸”的期望掉落（且受随机序列状态影响，见 §7）；不模拟 fortune `ore_drops`、silk_touch 掉原矿方块、explosion_decay、玩家幸运、原版 `Block.getDrops` 实际传入工具/实体/附魔等。原版实际挖矿的掉落仍由 vanilla loot table 独立生成，与 OreView 采样无任何记账连接；采样结果只进入静态 grade，不创建矿物实例库存，也没有“掉落倍率产生额外物质”的守恒桥接。
- **冶炼/炉渣/气体**：原版熔炉/高炉把 ore/raw→ingot 视为物品转换；绑定层 `OreView`/`applyOreBundles`/`Conservation` 仅约束静态组成；没有炉渣/未转化脉石/杂质库存、炉内残渣槽、废气物种或质量去向，也没有燃烧热/能量结算与此路径连接。`mineralSource(ingot)` 使锭组成保留基组成而非从矿石/粗矿配方质量推导，因此**不能**从 binding 推出冶炼质量守恒或炉渣回收。炉渣是否留在炉内/满容量/何时清理属于 `UNIFIED-MATTER-PLAN` 待玩家决定项；冶炼反应身份、质量分配、跨持有者协议需强模型，不在本切片实现。
- **实例库存与地质/合金职责**：当前没有矿石方块/掉落物/粗矿/锭的实例地质库存或“开采后库存转移”；`OreView` 是静态 `OreSpec` 视图（`ore/mineral/grade/dropCount`），`BundleHolder` 是编译期约束快照，不是世界库存。地质（矿石/围岩/品位/粒度/来源）与合金（多金属熔体与凝固组织）按设计共用物种和转移，新增引擎/注册表需强模型与设计批准；合金目前只有 `netherite` 一个数据文件，铜/铁/金无合金文件。
- **`smeltsToMineral` 语义**：当前把全配方输入作为中间物集合，`ancient_debris` 依赖 `netherite_scrap`（合成到 netherite_ingot 的原料，非烹饪）而通过；若未来要求严格“烹饪成矿物”或引入更多中间物，需确认这是有意广义还是应拆分标签/数据谓词，避免因命名误读；不改动是因为设计 §16.69/§16.72 历史记录明确记录该扩展且 `OreView` 结果与 `#c:ores` 一致。

## 7. 确定性、随机序列与静态风险

1. **`expectedDrop` 推进世界 `RandomSequences`**：
   - 1.21.1 源码（本地 NeoForge 源码 jar）：`LootTable.getRandomItems(LootParams)`（`:126-128`）调用 `new LootContext.Builder(params).create(this.randomSequence)`；`LootContext.Builder.create(Optional<ResourceLocation>)`（`:167-173`）在无显式随机源时取 `serverlevel.getRandomSequence(location)`；`ServerLevel.getRandomSequence`（`:1732-1733`）委托 `RandomSequences.get(location)`；`RandomSequences.get`（`:36-38`）从 `SavedData` 的 `sequences` `computeIfAbsent` 创建/取用持久随机源，并返回 `DirtyMarkingRandomSource`，每次 `nextInt/nextInt(bound)/...` 都调用 `setDirty()`（`:115-191`）；`RandomSequences` 随存档保存（`random_sequences.dat`，见 `save/load` `:60-99`）。
   - 矿石 loot table JSON 都带 `random_sequence: "minecraft:blocks/<ore>"`（如 `blocks/copper_ore`）。原版方块掉落路径 `BlockBehaviour.getDrops`（`:301-310`）同样构造 `LootParams` 后调用 `loottable.getRandomItems(lootparams)`，因此共用同一 `blocks/<ore>` 随机序列。
   - 结果：`OreView.expectedDrop` 的 16 次采样不仅消耗/推进世界持久随机序列（标记 dirty），还会使真实挖矿掉落的下一次随机结果改变；`OreView.collect` 在启动时被 `applyOreBundles` 调用一次、之后 `logOres` 再调用一次，在 `rebuildBindings`/reload 标记 dirty 时再次调用；每次调用的 16×矿石数（×2 烹饪配方重复？不，OreView 对每个 input 只采样一次后 `putIfAbsent`，但所有 19 个输入各采样 16 次，且 `logOres` 再全部采一轮）都在移动序列位置。`grade`/`dropCount` 因而依赖世界此前随机序列位置、调用次数，不能保证跨启动/重建相同；`OreSolverTraceTest` 文档也明确其不测试 `collect`/采样跨运行确定性（见 `docs/work/ore-solver-trace.md:34`）。
   - 本切片**未改**该行为：修复需要明确是改为确定性 seed（如上下文哈希，符合 AGENTS 确定性要求）还是接受“世界采样随机”，并处理旧快照/重建和 RNG 合同；而且会改绑定快照结果，属于模型/契约边界，按任务边界记录并升级强模型/后续小切片，不在 N05 数据修正中夹带。
2. **MaterialKey 首见顺序依赖**：`seedMaterialBundles` 对同一 block MaterialKey 的矿石以 `BuiltInRegistries.ITEM.keySet()` 迭代 `putIfAbsent` 写 profile/FeatureStore；普通矿同一 band（3.0,2）、深板岩矿同一 band（4.5,3），首个矿石决定同 band 脉石键 profile。`class/mineral` 修正后所有矿石都命中 class（同 profile/bias），消除了“普通矿命中而深板岩不命中 class profile”的额外不一致；但首见物品的 `ItemFeatures`/`SourceBlocks` 等仍可能随注册顺序或第三方模组改变，且不同 band 的脉石键仍不同。未改顺序逻辑（属强模型/性能/稳定性契约）。
3. **`RecipeIndexHolder`/recipe iteration 顺序**：`propagateItemRecipes` 按 recipe manager 迭代；同一锭多输入（ore/raw/block/nugget）竞争首次赋 bundle。物理/矿物保护缓解最终组成，但初始 `CompositionStore`/`FeatureStore` 依赖加载顺序，需运行比对两个世界种子/两个启动日志。
4. **采样与统计**：16 次平均只近似 loot 期望，青金石/铜等 uniform 范围会带样本方差；`grade` 的 `drop.mass()/oreMass` 被 `min(0.95, ...)` 截断后再与 `atomShare` 平均，最终 clamp `[0.02,0.98]`；`applyOreBundles` 又对 grade 再 clamp 一次。`drop.mass()` 使用掉落物 `BindingSolver.resolve(mass)`（nugget/raw 的体积×质量因子，受上述 `nuggets.json` 0.0123 与 form_nugget 差异影响）。这些是模型近似而非现实质量。
5. **常量/缓存侧效应**：`OreView.REJECTIONS` 是静态可变 `ArrayList`，`collect` 每次 `clear()` 并写入前 40 条；`logOres` 再次 `collect` 会覆盖 rejection 列表。启动路径单线程但非线程安全；无 TTL/缓存失效问题。`OreView.collect` 每次 new `LinkedHashMap`/`HashSet` 等，无每 tick 调用（只在启动/重建/日志命令），暂无性能告警；但 `rebuildBindings` 会触发一次完整采样/重建。

## 8. 测试/文档静态漂移（未运行，不声称失败或通过）

- `src/test/java/com/agsl/elesora/binding/FormBindingGameTests.java:79-100`（`metalsKeepTheirIdentityAcrossForms`）：
  - 令 `mineral = "minecraft:raw_"+metal`，断言每个 stone/deepslate ore 的 `fractions.getOrDefault(mineral,0.0) > 0` 且 `fractions.size() >= 2`。而当前 `applyOreBundles` 的矿物键是 `canonical(烹饪输出)`（`minecraft:iron_ingot`/`gold_ingot`/`copper_ingot`），粗矿键 `raw_*` 不作为矿石 bundle 的矿物分数组件（`raw_*` 只作掉落物/自身 projection 物理族）。静态上该断言与当前数据/代码不一致。
  - 同一测试把 `raw_<metal>` 加入与 `ingot` 完全同组成/同 formula、质量 1.0×的 `forms` 检查列表；当前 `raw_*_family` 是独立 projection profile、`physical_raw_*` 只把 raw 与 raw_block 组物理族，`docs/BINDINGS.md` 2026-12-18 明确“粗矿与金属锭之间...不再声明为物理等价”，静态上测试预期与现设计/数据不一致。该测试不能作为当前 N05 行为的验收依据，需授权后运行并更新测试/文档（不在本切片修改测试）。
- `src/test/java/com/agsl/elesora/binding/compile/H1WbMaterialIdentityTest.java:66-70`：`VARIANTS` 仍期待 `iron_ingot` 的 variant 文件 `physical_iron.json` base=`minecraft:raw_iron`、成员含 `iron_ingot`；但当前 `physical_iron.json` base=`minecraft:iron_ingot`，members 为 `iron_block`/`iron_nugget`，raw 物理族另在 `physical_raw_iron.json`（base raw_iron, member raw_block）。该测试的 `shippedMaterialDataRelationsDecode` 若运行会与当前数据断言冲突；属于测试/数据规则修订漂移。
- `docs/BINDINGS.md:549`：记录 `SCHEMA=29`、旧指纹不匹配保留旧快照、`/elesora bindings reset` 显式重置；当前代码 `BindingSavedData.SCHEMA=30`、`Elesora.java:330-349` 对 fingerprint stale 直接 `bindings.reset()` + 重建/重捕获。文档滞后，以代码为准记录。
- `docs/DESIGN.md` §16.69-§16.75：历史日志记录 `binding/ores.json`（当前实际目录 `binding/ore/`，由 `RulesReloadListener.loadMineralRules` 读取 `binding/ore`）、早期“矿物键 = MaterialKey.of(product)”与当前 `canonical(mineral)` item id 不同、`g`/脉石历史数值均为历史日志（不能作为当前运行结果）；`docs/DESIGN.md:2822` 提到 `netherrack` 等旧输出已不代表当前 `#c:ores` 采集；`docs/DESIGN.md:3164` “加权混合已回滚”与 `:3166` “两相组成已落地”是同日历史迭代，不是当前代码矛盾（当前 `BindingSolver.blend` 已实现加权/相态重试）。
- `docs/DESIGN.md:4057` 与 `:4122` 对 raw_copper/raw_iron 是否同式的历史状态不一致；当前三份 raw projection profile 互不相同（`H1WbMaterialIdentityTest` 数据断言也要求互不相同），真实公式仍待运行，且本轮不改 profile 数值。
- `docs/work/ore-solver-trace.md` 已正确记录 `OreView.collect/expectedDrop` 采样无种子、不声称跨运行确定；该文档仍把 `binding/projection/*.json` profile 扫描作为测试输入，不覆盖 `OreView.collect` 真实服务器路径，与 N05 的“未运行”一致。

## 9. 验证证据与覆盖

- 静态原版资源核对（只读 jar）：
  - 1.21.1 client jar 中全部 recipe JSON 按 `OreView.rejection` 判据模拟：`ACCEPTED 38`（19 个唯一输入），`REJECTED 68`；6 条 raw→ingot 被拒原因 `not-block/not-pickaxe/craftable-input`；`#c:ores`（NeoForge 1.21.1 compiled jar）展开恰好同样 19 个 id。
  - loot table `blocks/{copper,deepslate_copper,iron,deepslate_iron,gold,deepslate_gold,nether_gold}_ore.json` 的 `random_sequence` 与 drops/函数静态核对（copper 2–5 raw_copper，gold/iron 1 raw，nether_gold 2–6 gold_nugget，均带 fortune/explosion_decay/silk_touch alternatives）。
  - 1.21.1 源码 `LootTable.java` / `LootContext.java` / `ServerLevel.java` / `RandomSequences.java` 确认随机序列路径；`Blocks.java` 确认普通矿 strength 3.0、深板岩 4.5、nether_gold_ore 3.0。
- 数据 JSON 校验：修改后 `binding/class/mineral.json` Python `json.load` 通过；diff 仅替换 `when`。
- 编译：`gradlew.bat compileJava --offline --console=plain` → `BUILD SUCCESSFUL in 2s`（`compileJava FROM-CACHE`；仅 Java 编译，不执行数据加载/测试/客户端）。
- 未运行：任何 JUnit、GameTest、smoke、客户端、世界启动/重载、采样/快照实验；所有“精确公式/质量/grade/旧快照重建/渲染/掉落”均未验证，不应引用静态表为运行结果。
- 覆盖登记：scope `n05-ore-raw-ingot-constraints-audit` 将覆盖本文档、`docs/ORDINARY-MODEL-NEXT-HANDOFF.md`、`docs/UNIFIED-MATTER-PLAN.md`、`docs/BINDINGS.md`、`docs/DESIGN.md`、相关规则/数据与源码（见 `docs/AUDIT_COVERAGE.tsv` 登记行）。

## 10. 待执行验收（用户授权后，复制世界；本轮未运行）

统一记录：`run_id | commit | 世界种子/规则快照 | 维度/坐标/方块 | 操作/入口 | 工具/附魔/幸运/爆炸 | 掉落列表与质量 | OreSpec（ore/mineral/grade/dropCount） | Bundle（gangue/mineral fractions） | CompositionStore/Binding 公式/质量/相态 | `random_sequences.dat` 前后 | 保存/重载/重建结果 | 结论`。

1. 固定世界种子启动服务端，记录首次启动与第二次启动（同一世界）的 `binding/ores`、`ore bundles`、`ores: ...` 日志及 `elesora_bindings.dat`（schema/seed/fingerprint/raw/ore/ingot compositions）；对比 `OreView` 采样是否推进 `random_sequences.dat`、两次启动 grade 是否漂移、`logOres` 与 `applyOreBundles` 采样是否不一致。
2. 对铜/铁/金 stone/deepslate/nether_gold 矿石逐项挖取（空手/木/石/铁/钻石镐、时运 I–III、精准采集、爆炸），记录实际掉落（raw/nugget/ore/experience）与绑定 grade/bundle 的对照；验证静态风险“sampling 影响真实 block loot RNG”与“掉落倍率未入账”。
3. 熔炼/高炉烧炼 ore/raw/deepslate/nether_gold 到 ingot，记录输入/输出数量、经验、燃料/火/时间、炉内残余（空/满/漏斗/破坏/退出），确认当前没有 slag/gas 账本；交强模型决定炉渣残渣与气体去向、质量分配。
4. 两个不同世界种子/不同规则快照比较：铜/铁/金 stone/deepslate/raw/ingot/block/nugget 的公式、质量、相态、bundle 分数；确认 `class_mineral #c:ores` 修正后 deepslate 与 stone 均获得 class profile/bias 且不强迫跨种子同答案；检查 `MaterialKey` 首见顺序与 RecipeManager 迭代顺序对 gangue/profile 的影响。
5. 旧世界升级/重载：备份既有 `elesora_bindings.dat` 与 `datapacks`，放入修改后 `class/mineral.json` 启动，验证 `snapshot stale` WARN、`reset`/重建/`capture` 与 `BindingSnapshotPayload` 下发；与未改规则旧快照对比哪些 composition 改变；验证是否需要额外玩家提示/迁移方案（当前无迁移，交强模型/用户）。
6. 测试/文档漂移：授权后运行 `FormBindingGameTests`、`H1WbMaterialIdentityTest`、`OreSolverTraceTest`、数据形状/契约测试并记录失败/通过；按结果决定是否同步修正测试静态预期（不得在本静态切片擅自修改）。
