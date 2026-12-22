# 普通模型静态审计：G-E22 `CampfireBlock`/`AbstractFurnaceBlock` 已点燃状态与 heat contribution 规则（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD ef399f5`。原版依据为本地 1.21.1 NeoForge 源码 jar（`sourcesAndCompiledWithNeoForge_e2822c63fdbd15673220cb8e815e2d607a359326_output.jar`）；项目资源 ID 存在性对照本地 1.21.1 `Blocks.java`/`EntityType.java`。未修改生产代码、资源或本地化；未把热源称为已有有限燃料/热量账。前置证据：`docs/work/g-e20-liquids-heating-gauges-inventory.md`、`docs/work/g-e05-gas-thermal-audit.md`、`docs/work/g-e12-gas-traversal-cost-audit.md`。

## 1. 1.21.1 原版已点燃状态与开关语义

### 1.1 `CampfireBlock` / `CampfireBlockEntity`

| 事实 | 1.21.1 源码位置 | 说明 |
|---|---|---|
| 类与属性 | `CampfireBlock.java:52,62,64,83-85,333-335` | `CampfireBlock extends BaseEntityBlock implements SimpleWaterloggedBlock`；属性 `LIT`（`BlockStateProperties.LIT`，属性名 `lit`）、`SIGNAL_FIRE`、`WATERLOGGED`、`FACING`；默认 `LIT=true, WATERLOGGED=false, SIGNAL_FIRE=false, FACING=north`（`campfire` 与 `soul_campfire` 都用 `CampfireBlock`，区别在构造参数/燃烧伤害/粒子等；`soul_campfire` 仍使用同一 `LIT`/`WATERLOGGED` 属性）。 |
| 放置 | `CampfireBlock.java:133-141` | `getStateForPlacement`：`WATERLOGGED = (pos fluid == Fluids.WATER)`；`LIT = !WATERLOGGED`；即普通放置（无水）默认已点燃；放入水中放置为含水且未点燃。 |
| 点火 | `CampfireBlock.java:359-363` `canLight`；`campfire`/soul 共用；`FlintAndSteelItem.java:30-37` 经 NeoForge `IBlockExtension.getToolModifiedState(..., FIRESTARTER_LIGHT)`（`IBlockExtension.java:817-820`） | `canLight(state)` 要求方块在 `BlockTags.CAMPFIRES` 且具有 `WATERLOGGED` 与 `LIT` 属性、`!WATERLOGGED`、`!LIT`；打火石/火焰弹等 `FIRESTARTER_LIGHT` 可将未点燃且不含水的营火设为 `LIT=true`（flags 11）。 |
| 火焰弹/燃烧投射物 | `CampfireBlock.java:251-261` | `onProjectileHit`：服务端且 `projectile.isOnFire()` 且有权限、`!LIT`、`!WATERLOGGED` 时设 `LIT=true`（flags 11）。 |
| 灭火（水/水桶/药水/铲） | `CampfireBlock.java:216-249`；`ThrownPotion.java:190-194`；`IBlockExtension.java:813-816`；`ShovelItem.java:45-60` | `placeLiquid`（水桶/水流经 `SimpleWaterloggedBlock.placeLiquid`）：若未 waterlogged 且水 → 若原 `LIT` 则 `dowse`/播放熄火声；随后 `setBlock(... WATERLOGGED=true, LIT=false, flags 3)`，调度水 tick；`ThrownPotion` 水/喷溅药水命中已点燃营火 → `dowse` + `LIT=false`；铲子 `SHOVEL_DOUSE` 经 `IBlockExtension.getToolModifiedState` → `dowse` + `LIT=false`（`dowse`（`CampfireBlock.java:216-229`）清 BE 状态/事件）。1.21.1 `CampfireBlock`/`CampfireBlockEntity` 源码没有“下雨自动熄灭”逻辑（客户端 `LevelRenderer.java:463-465` 仅选择雨/烟粒子外观）；雨淋不改变 `LIT`。 |
| 水浸状态 | `CampfireBlock.java:133-141,232-249,311-314,359-363` | 放置/进水会设 `WATERLOGGED=true, LIT=false`；`canLight` 要求 `!WATERLOGGED`，因此正常原版流程下含水的营火不能点火，直到水被移除（如 `SimpleWaterloggedBlock.pickupBlock`/水流更新）；`getFluidState` 在 `WATERLOGGED` 时返回水源；`updateShape` 对 `WATERLOGGED` 调度水 tick。正常状态下 `LIT=true` 与 `WATERLOGGED=true` 互斥（但命令/模组/直接 setBlock 可理论构造 `lit=true, waterlogged=true`，见 §3 缺口）。 |
| 粒子/烹饪 | `CampfireBlock.java:342-352`；`CampfireBlockEntity.java:44-80` | `getTicker`：客户端 `LIT` 时 `particleTick`；服务端 `LIT` 时 `cookTick`，否则 `cooldownTick`；`LIT=false` 不烹饪、不产生营火烟/热源。 |
| 外部可破坏/替换 | 常规方块替换/爆炸/拆除 | 方块不存在或变为非 `CampfireBlock` 后，下一次热场扫描不再有该方块；项目热贡献不读取 `CampfireBlockEntity`、燃料物品、烹饪进度、`SIGNAL_FIRE` 或雨的熄灭（后者不存在）。 |

### 1.2 `AbstractFurnaceBlock` / `AbstractFurnaceBlockEntity`

| 事实 | 1.21.1 源码位置 | 说明 |
|---|---|---|
| 类与属性 | `AbstractFurnaceBlock.java:27-34,114-117` | 抽象方块（`FurnaceBlock`/`BlastFurnaceBlock`/`SmokerBlock` 继承）；属性 `FACING`、`LIT`（`BlockStateProperties.LIT`，属性名 `lit`），默认 `LIT=false`；`getStateForPlacement`（`:57-59`）只设朝向，不设 `LIT`（新放置未点燃）；`createFurnaceTicker`（`:119-124`）服务端用 `AbstractFurnaceBlockEntity::serverTick`，客户端返回 null。 |
| litTime/isLit | `AbstractFurnaceBlockEntity.java:65-66,246-247,253-269` | 字段 `litTime`/`litDuration`；`isLit()` 为 `litTime > 0`；NBT `BurnTime`/`BurnTimeTotal` 持久化。 |
| 燃料消耗与 `LIT` 切换 | `AbstractFurnaceBlockEntity.java:278-342` | 每 server tick：`flag = isLit()`；若已 lit 则 `litTime--`（`:281-283`）；若 `!isLit() && canBurn(...)`（有可烹饪输入/配方/输出空间且燃料可烧）→ `litTime = getBurnDuration(ItemStack)`、`litDuration = litTime`、消耗一个燃料物品（有合成剩余物则替换，`:298-313`），`flag1=true`；`isLit() && canBurn(...)` 时推进 `cookingProgress`（`:316-329`）；当 `flag != isLit()`（点燃或燃尽切换）时把 `state.setValue(LIT, isLit())` 并 `level.setBlock(pos, state, 3)`（`:334-338`），`flag1` 时 `setChanged`。 |
| 燃尽/无配方 | 同上 | `litTime` 在每 tick 递减，无论当前是否仍有可烹饪输入/配方（若点燃后移除输入/配方，`cookingProgress` 归零，但 `litTime` 继续倒计时，`LIT=true` 持续到 0 才切 false）；燃料是在点燃时一次性消耗一个物品，而不是按热量/产出连续扣减。 |
| 冰冻/水/雨 | 无对应逻辑 | `AbstractFurnaceBlock` 无 `WATERLOGGED` 属性，不因水/雨改变 `LIT`；`LIT` 只由 BE `litTime` 驱动。 |

## 2. 项目 heat contribution 匹配规则与资源引用

### 2.1 规则语言/加载（`ContributionSpec`、`BindingRules`、`BindingSolver`、`RulesReloadListener`）

- `ContributionSpec`（`ContributionSpec.java:13-81`）字段：`id`, `type`, `tag`, `blocks`, `state`（`Map<String,String>`）, `mode`（默认 `"reservoir"`）, `alwaysActive`（JSON `always_active`，默认 false）, `outputs`, `entities`。`outputs` 经 `NumberProvider.of(element).resolve(context, "contribution")` 解析（`ContributionSpec.java:78-80`）；`tagId()` 去掉前导 `#`（`:84-86`）；`process()` = `"process".equals(mode)`（`:75-77`）。
- `BindingRules.validate()`（`BindingRules.java:104-125`）：contribution 必须具有已知 `type`（`BindingPrimitives.CONTRIBUTION_TYPES` 含 `elesora:heat`，`BindingPrimitives.java:68`）、非空 `tag/blocks/entities/state` 至少一项、非空 `outputs`、合法 entity id 语法、`mode` 为 `reservoir/process`；当 `process && state.isEmpty() && !alwaysActive` 时报错；**未检查 block/property 在注册表是否存在**。
- `BindingSolver.heatOf(BlockState)`（`BindingSolver.java:755-762`）：取 `BuiltInRegistries.BLOCK.getKey(state.getBlock())`，调用 `heatFrom`，`tagMatcher` 用 block registry tag，`stateLookup` 用 `propertyValue(state,name)`。
- `heatFrom`（`:793-820`）：遍历 `BindingRulesHolder.contributions()`；忽略非 `elesora:heat`；若 `blocks` 空且 `tag` 空且 `entities` 非空（纯实体贡献）跳过；`matchesTarget(...)` 返回 true 表示不匹配 → continue（`:807-809`）；`matchesState(...)` 返回 true 表示状态不匹配 → continue（`:810-812`）；对匹配项取 `max(power)`、`max(falloff)`（`:813-815`），`power<=0` 返回 null，否则 `new HeatSpec(power, max(0.5, falloff))`（`:816-819`）。
- `matchesTarget`（`:856-868`）：若 `blockId` 在 `blocks` 中返回 false（命中）；否则若 `tag` 空返回 `!blocks.isEmpty() || !state.isEmpty()`（对纯 `blocks` 或带 `state` 的贡献表示不匹配）；若 `tag` 非空返回 `!tagMatcher.test(tag)`。**静态边界**：只有 `state` 而没有 `blocks`/`tag` 的贡献会因 `tag` 空且 `state` 非空而返回 true（永不匹配任何方块），但 `BindingRules.validate` 对该形态不报错（`needs tag, blocks or state` 允许 state-only）；当前 shipped heat 均有 `blocks` 或 `entities`，不触发。
- `matchesState`（`:870-884`）：`alwaysActive` 为 true 或 `state` 为空 → false（状态通过）；否则要求每个 `name→value` 都满足 `entry.getValue().equals(stateLookup.apply(name))`，任一不等返回 true（拒配）。`propertyValue`（`:886-897`）按 `Property.getName().equals(name)` 精确匹配（区分大小写），值用 `state.getValue(property).toString()`。
- `mode` 字段：`heatFrom`/`plasmaAnchorOf` **不读取 `mode`**；`mode=reservoir/process` 仅参与 `BindingRules.validate`（process 必须声明 state 或 always_active），不影响最终 `power/falloff` 计算；`PlasmaInteractions` 读取实体贡献 `impact_energy/impact_radius`，`plasmaAnchorOfEntity` 读 `plasma_anchor`。
- `RulesReloadListener` 通过 `decodeAll(tree,"contribution",ContributionSpec::decode, diagnostics)`（`RulesReloadListener.java:783-784`）加载 `binding/contribution/...` 并构造 `BindingRules`（`:869`），`GeneratedSources.contributions` 追加生成贡献（`:806`）；热场实际取 `BindingRulesHolder` 当前快照，`/reload` 后下一次 `scan` 使用新快照（`heat` 列表在 scan 时重建，G-E20）。

### 2.2 已装入的 12 个 heat contribution（`data/elesora/binding/contribution/heat/*.json`）

| 文件/id | `type`/`mode`/状态 | outputs（datapack） | 与 1.21.1 状态匹配核对 |
|---|---|---|---|
| `campfire.json` (`elesora:heat_campfire`) | `elesora:heat`, `mode=process`, `blocks=["minecraft:campfire"]`, `state={"lit":"true"}` | power 90, falloff 2.5 | `CampfireBlock` 有 `lit` BooleanProperty；`propertyValue` 返回 `"true"`/`"false"`；仅 `LIT=true` 匹配。无 `waterlogged=false` 条件（见 §3）。 |
| `soul_campfire.json` | process, `soul_campfire`, `state lit=true` | power 60, falloff 2.0 | `soul_campfire` 同 `CampfireBlock` 属性和 `lit` 名；同上。 |
| `furnace.json` | process, `blocks=["minecraft:furnace","minecraft:blast_furnace","minecraft:smoker"]`, `state lit=true` | power 70, falloff 2.0 | `AbstractFurnaceBlock` `LIT` 属性名 `lit`；三子类共用 `AbstractFurnaceBlock` 状态定义；仅 `LIT=true` 匹配。 |
| `fire.json` | process, `always_active=true`, `blocks=["minecraft:fire"]` | power 90, falloff 2.5, `plasma_anchor=1.0` | `alwaysActive=true` 使 `matchesState` 恒 false（忽略空 state）；`fire` 无 `lit` 属性，方块存在即贡献；`plasma_anchor` 供 `plasmaAnchorOf`/粒子/等离子用。 |
| `soul_fire.json` | process, always_active, `soul_fire` | power 140, falloff 3.0, `plasma_anchor=1.0` | 同上；soul fire 更强。 |
| `torch.json` | process, always_active, `torch`/`wall_torch` | power 12, falloff 1.6 | `wall_torch` 为独立 block id（1.21.1 `Blocks.WALL_TORCH` 存在）；常亮贡献。 |
| `soul_torch.json` | process, always_active, `soul_torch`/`soul_wall_torch` | power 18, falloff 1.8 | `Blocks.SOUL_WALL_TORCH` 存在；常亮。 |
| `lava.json` | `mode=reservoir`, `blocks=["minecraft:lava"]`, no state | power 200, falloff 6.0 | `mode` 不参与匹配；lava block id 所有 blockstate（源/流动态同一 block）按 block 匹配；无燃料/消耗。 |
| `magma.json` | reservoir, `magma_block`, no state | power 70, falloff 2.0 | 同上。 |
| `impact_fireball.json` | process, always_active, `entities=["minecraft:fireball"]` | `impact_energy=40000`, `impact_radius=3.0`, `plasma_anchor=1.0` | 纯实体贡献：`heatFrom` 因 blocks/tag 空且 entities 非空跳过（不作为方块热源）；`plasmaAnchorOfEntity` 读 entity + plasma_anchor；`PlasmaInteractions.impact` 读 impact_energy/radius 并只加热气体。 |
| `impact_dragon_fireball.json` | 同上 | 60000, 3.0, plasma_anchor 1.0 | 同上。 |
| `impact_small_fireball.json` | 同上 | 12000, 2.0, plasma_anchor 1.0 | 同上。 |

资源引用静态核对：所有 `blocks` 列出的 13 个方块 id（`campfire`, `soul_campfire`, `furnace`, `blast_furnace`, `smoker`, `fire`, `soul_fire`, `torch`, `wall_torch`, `soul_torch`, `soul_wall_torch`, `lava`, `magma_block`）在本地 1.21.1 `Blocks.java` 中均存在（`campfire/soul_campfire/furnace/blast_furnace/smoker/magma_block/torch/wall_torch/soul_torch/soul_wall_torch/fire/soul_fire/lava` 字段检查均为 true）；3 个 `entities` id（`fireball`, `dragon_fireball`, `small_fireball`）在 `EntityType.java` 均存在；`NumberProvider` 输出字段 `power/falloff/impact_energy/impact_radius/plasma_anchor` 均为代码消费键（`heatFrom`/`PlasmaInteractions`/`plasmaAnchorOf*`）。未发现需要修改的 block/entity 资源引用。
本地化静态核对：`lang/en_us.json:20` 与 `lang/zh_cn.json:20` 有 `elesora.tooltip.domain.heat`（“Material temperature %s K”/“材料温度 %s K”）；未发现与 heat contribution id 对应的玩家可见 lang 键（`BindingAudit`/`BindingDump` 日志打印 contribution type/id，属于开发者日志，不需要 lang）；无缺失翻译键证据。G-E22 的“可修资源引用和明确的本地化”检查未发现缺陷，本轮无资源/本地化修改。

## 3. 静态风险与待裁决（未改代码/数据）

1. **热源无有限燃料/热量账（明确）**：`heatOf` 只读当前 `BlockState`（`lit=true` 或 always_active 方块），输出固定 `power/falloff` 到 `HeatField`；不读取 `CampfireBlockEntity` 的烹饪物品/进度、`AbstractFurnaceBlockEntity.litTime/litDuration`/燃料槽、`CampfireBlock.SIGNAL_FIRE`、任何燃料剩余能量；不因吸收液体/气体热量而消耗燃料/降低功率；`HeatLedger` 只有 `cells/gas/reservoirs/solids/items/latent/environment`，没有热源燃料/火源热容项；`campfire`/`soul_campfire`/furnace 的燃料在 vanilla 内部消耗（furnace 点燃时扣一个燃料物品，campfire 原版不自动消耗燃料物品；掉落/破坏时物品按原版掉落），项目不追踪也不据此调整热源。不得称热源已有有限燃料热账。
2. **`lit=true` 状态本身不保证可烹饪/含输入**：1.21.1 `AbstractFurnaceBlockEntity.serverTick` 在 `litTime>0` 时即便没有输入/配方，`litTime` 仍逐 tick 递减，`LIT=true` 持续到倒计时结束；项目 contribution 会在该残余 `LIT=true` 期间按 70/2.0 继续供热；`CampfireBlock` 只要 `LIT=true` 也存在（即使 `CampfireBlockEntity` 无食物/烹饪槽），贡献仍按 90/2.5 或 60/2.0 供热。无法从方块状态区分“有火但未在烹饪”与“有效产出”。
3. **`waterlogged` 条件未在 contribution 中显式匹配**：`campfire.json`/`soul_campfire.json` 仅检查 `lit=true`，未检查 `waterlogged=false`。1.21.1 正常原版路径（放置于水、水桶 `placeLiquid`、喷溅药水、铲子、`canLight`）保持 `LIT` 与 `WATERLOGGED` 互斥；但命令/其他模组/直接 `setBlockState` 或存档修改可构造 `waterlogged=true && lit=true`，此时 `heatOf` 仍判定为热源（contribution 不检查 `WATERLOGGED`）。是否加 `waterlogged=false` 状态约束属数据/语义修复候选，需确认是否兼容旧数据/其它模组及测试；本轮未改。
4. **扫描范围/多人/延迟**：热源并不是连续存在于整个维度：`FieldState.scan` 每 `SCAN_INTERVAL=40` tick 清空 `heat` 并对所有在线玩家周围 `SCAN_RADIUS=8`（17³）已加载位置调用 `heatOf`，`scanned` 去重（`FieldState.java:35-36,604-623`）。若所有玩家离热源超过 8 格/离开维度，下一轮 scan 后热源从热场消失（即使炉火仍 `LIT=true`）；玩家靠近/返回后下一轮重新加入；扫描只读已加载且 `hasChunkAt` 的方块，未加载区块无热源；多玩家时扫描为各玩家范围并集（同一方块仅加入一次），`anchor()` 的 ambient 只取第一个在线玩家/共享出生点（`:596-602,128`），因此不同玩家/远点的环境温度仍共享一个 ambient 值；`FieldState` 每维度一个热场，服务端与客户端不共享 `heat`（客户端仅通过同步/渲染看到结果）。
5. **扫描延迟与被动延迟叠加**：`scanTimer` 首次 tick 为 0 会立即 scan，之后每 40 tick 重建；`LIT` 点燃/熄灭/方块替换/破坏/水浸/燃料耗尽到 `heat` 更新的最大延迟约 40 tick（且需玩家在范围内）；之后液体温度仍按 `ambientRelax=0.02` 每 tick 松弛（约 50 tick 时间常数）、BE 液体每 20 tick 松弛并 equalize、`LiquidFieldTicker.evaporate` 每 20 tick 轮转 64 格、仪表每 20 tick 刷新；这些延迟叠加，不能用温度计瞬时读数断言热源开关已经同步。`scan` 无逐方块通知/无增量更新；`NeighborNotifyEvent` 只会清 seal/thermal 缓存（G-E19），不会立即重算 `heat`；`campfire`/furnace 的 `lit` 变化不触发专门的 `FieldState` 热量失效。
6. **规则/数据格式边界**：`BindingRules.validate` 不验证 `blocks` 中 block id 是否存在/是否有对应属性；若写错 block id 或把属性名写成 `LIT` 大写，`heatOf` 静默不匹配（`matchesTarget`/`propertyValue` 逻辑不报 WARN）；只有 `state` 没有 `blocks/tag` 的 `elesora:heat` contribution 在 `BindingRules.validate` 可通过但 `matchesTarget` 永远不匹配（静态代码边界）；`mode=process/reservoir` 校验语义未被 `heatFrom` 使用；`always_active=true` 会忽略 `state`（即使同时写了 `state`）；同方块多个匹配 contribution 取最大 `power` 与最大 `falloff`（`HeatSpec`），而非求和；`falloff` 最终下限 0.5；`HeatSource` 指数衰减 `power*exp(-distance/falloff)`，`HeatField.temperatureAt` 四舍五入 0.01；当前 shipped 数据均用显式 `blocks` 小写 `lit=true` 或 `always_active`，未触发这些边界。
7. **文档/测试漂移（仅记录，未修改）**：
   - `docs/DATAPACK.md:500` 日志示例写 `elesora:heat=6`，当前 `binding/contribution/heat/` 实际有 12 个文件（3 个 campfire/furnace + fire/soul_fire/torch/soul_torch 4 + lava/magma 2 + 3 个 impact 实体 = 12），旧统计值过期。
   - `docs/DESIGN.md:1217,1300` 仍写热源表为旧单文件 `data/elesora/binding/contributions/heat.json`；当前实际路径为 `data/elesora/binding/contribution/heat/*.json`（`RulesReloadListener` 从 `contribution` 目录加载）；`docs/DESIGN.md:1744` 示例 `elesora:heat_blast_furnace` 也非当前 shipped id（当前 `elesora:heat_furnace`）。仅记录文档漂移，不在本切片改文档。
   - 现有单测 `FieldRulesTest.containersAreNotHeatContributions`（`FieldRulesTest.java:65-73`，未运行）断言 heat contributions 中不得出现包含 `furnace` 或 `campfire` 的方块，但 shipped 数据实际有 `campfire.json`/`soul_campfire.json`/`furnace.json`；若运行该测试预计失败，应归入测试与当前基线漂移（类似 G-E15）由授权后的测试维护处理，不是本切片改测试。`HeatContributionTest`（`HeatContributionTest.java:39-110`，未运行）仅覆盖通用 `heatFrom` 的 reservoir/process 状态/always_active/取最大/unknown/非 heat 忽略，不覆盖 shipped campfire/furnace 文件或水浸条件。

## 4. 待执行验收案例（用户授权后，复制世界；本轮未运行）

统一记录：`run_id | commit | 世界种子/规则快照（binding/contribution/heat、heat.json、FluidCheckpoint） | 维度/坐标/玩家位置与数量 | 热源方块与真实状态（lit/waterlogged/litTime/litDuration/燃料/烹饪输入） | 点火/灭火/水浸/燃料耗尽操作与 tick | 玩家距离/在扫描半径 8 内与否 | 温度计/液体温度/gas 温度/pressure/HeatLedger 初末与时间戳 | 截图/日志 | 结果`。

1. **E22-A 营火点火/放置/水浸**：（a）普通空气格放置 `campfire` 与 `soul_campfire`：核对默认 `LIT=true`、在首个 scan 后是否成为热源、温度计/液体温度变化；（b）把营火放入水或对点燃营火使用水桶/铲子/喷溅药水/水弹（`placeLiquid`/`ThrownPotion`/`SHOVEL_DOUSE`）：核对 `WATERLOGGED=true,LIT=false`、`dowse`、下一/40 tick 内热源消失、温度计/热账变化；（c）对未点燃但未水浸的营火用打火石/燃烧投射物 `onProjectileHit` 点火：核对 `LIT=true` 后下一 scan 热源出现；（d）用 `/setblock`/调试构造 `lit=true, waterlogged=true`（仅在隔离测试世界，标注为人工状态）验证 contribution 仍供热这一静态缺口，不当作正常玩法；（e）雨天观察 1.21.1 是否保持 `LIT`（源码无雨熄灭逻辑，记录实际结果）。记录玩家与热源相对位置。
2. **E22-B 熔炉/高炉/烟熏炉点火与燃料**：放置三种炉子检查默认 `LIT=false`；放入真实配方输入与燃料（记录燃料物品/数量/配方/输出空间），触发 `serverTick` 点燃，核对 `LIT=true`、`litTime/litDuration`（授权诊断/BE 快照或观察熄灭 tick）、温度计/热场在下一 scan 出现、输出进度；分别测试（a）燃料燃尽（`litTime` 到 0）切换 `LIT=false`、下一 scan 热源消失；（b）点燃后移走输入/配方（`LIT=true` 残余期间仍被 contribution 当热源，记录残余 tick 与热源消失时刻）；（c）输入/输出满、无可烧配方、无燃料时不点燃；（d）破坏/替换炉子后下一 scan 无热源；（e）对比 `furnace`/`blast_furnace`/`smoker` 同为 power 70/falloff 2.0、不随燃料种类/剩余量改变。确认项目不扣/不记燃料热账（仅 `HeatLedger` 气体/液体等下游记录），不把 `lit` 当作燃料库存。
3. **E22-C 多人/远近/扫描延迟**：两个以上客户端（授权后）在热源附近/远处/不同维度，记录（a）唯一玩家在半径 8 内 vs 走出 8 格（或切换维度）后热源在下一 scan 消失/返回重新出现的时间（tick/秒，按 40 tick 扫描对齐）；（b）玩家 A 靠近热源、玩家 B 远离但在同一维度：检查远端液体/气体/温度计是否仍受已扫描热源影响（热场是维度共享而非按玩家裁剪）；（c）每玩家不同位置时 `scan` 并集、`ambient` 仍取第一个玩家的影响（如何观察/记录）；（d）在 `gameTime` 周期间点燃/熄灭/替换方块，测量从方块更新到 `heat`/温度计/液体温度/gas 变化的最大延迟与 40 tick+20 tick 仪表/蒸发节奏叠加；（e）区块卸载/重载热源与玩家位置；记录实际日志/截图，不把静态预期当通过。
4. **E22-D 数据与测试回归（授权后）**：验证 12 个 heat contribution 的解析/ID 存在性/`HeatSpec` 匹配（含 shipped campfire/furnace/soul 状态、`always_active`、entity-only impact 不进入 block heat、未知方块/错误大小写/state-only contribution 的静默不匹配）；复核 `FieldRulesTest.containersAreNotHeatContributions` 与 shipped 数据冲突及 `DATAPACK.md`/`DESIGN.md` 文档漂移；按需由强模型/维护者决定是更新测试/文档还是调整数据，不在本静态切片擅自改测试或把热源接到燃料账。
5. **E22-E 热源与有限燃料/账本关系（设计确认后）**：若未来引入燃料/热源热容账，应先改 `docs/DESIGN.md`/heats 规则并明确谁拥有燃料库存、热源功率与 `HeatLedger` 交互；在此之前记录每次观察中 vanilla 燃料/营火物品消耗与项目 `HeatLedger` 无关联，禁止在日志/tooltip 宣称“燃料热账已守恒”。

## 5. 结论

- 1.21.1 `CampfireBlock`：`LIT`/`WATERLOGGED` 属性名 `lit`/`waterlogged`；放置默认 `LIT=true`（水格放置为 waterlogged 且 LIT=false）；`canLight` 要求 campfire tag、非水、非 lit；水桶 `placeLiquid`/水弹/铲子可熄灭并置 waterlogged/LIT=false；燃烧投射物 `onProjectileHit` 可在非水、非 lit 时点燃；源码无雨自动熄灭。`AbstractFurnaceBlock`/`AbstractFurnaceBlockEntity`：`LIT` 默认 false，服务端 `litTime>0` 才 lit；点燃时消耗一个燃料物品并设置 `litTime/litDuration`，每 tick 递减，`litTime` 变 0 时把 blockstate `LIT` 更新为 false；无输入时残余 litTime 期间可保持 LIT=true。
- 项目 `BindingSolver.heatOf/heatFrom/matchesTarget/matchesState/propertyValue` 精确按 block id + property name/value（小写）匹配；12 个 shipped heat contribution 的所有 block/entity ID 在 1.21.1 注册表中存在，campfire/soul_campfire/furnace 的 `state {"lit":"true"}` 与 `CampfireBlock`/`AbstractFurnaceBlock` 的 `LIT` 属性名/布尔字符串匹配；fire/soul_fire/torch/soul_torch 用 `always_active` 匹配；lava/magma reservoir 无 state 按方块匹配；impact 实体贡献仅用于实体 plasma/impact 加热、不进入方块热源。
- 资源引用与本地化未发现需修改项（`elesora.tooltip.domain.heat` 中英文键存在；无 contribution 玩家 lang 键需求）；文档/测试漂移（DATAPACK heat=6、旧 contributions 单文件路径、FieldRulesTest 假想无 furnace/campfire 贡献）仅记录，不改。
- 热源仍为**无限环境温度目标**：只读方块状态、固定 power/falloff、扫描 40 tick/玩家半径 8、无燃料/热源热容账、无吸收热量扣减；multiplayer/scan delay/waterlogged-lit 人工状态等案例全部待用户明确解除测试/游戏暂停后按 §4 执行。未修改生产代码、数据、资源或本地化，未运行任何测试/命令/客户端。
