# 普通模型只读盘点：G-E20 可实际获得的有限液体、升温方式与仪表交互（2026-12-22）

状态：只读静态盘点与缺口整理；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端，未生成材料、未读取真实世界文件。基线 `HEAD d3556d3`。未修改生产代码、规则或数据。所有“可获得/交互”结论来自静态代码与 datapack；不能用调试/命令生成物冒充真实玩法材料，不能声称所有物质都会蒸发或存在有效相变参数。前置证据：`docs/work/g-e18-liquid-evaporation-audit.md`、`docs/work/g-e19-gas-relaxation-insulation-audit.md`、`docs/work/g-e02-g-e16-gauge-audit.md`、`docs/work/g-e07-gauge-describe-locale.md`、`docs/work/g-e17-gauge-observation-plan.md`、`docs/work/n02-vanilla-compat-entry-audit.md`。

## 1. 液体/流体清单（原版与项目实际数据）

### 1.1 可作为“世界液体”进入项目液场/容器的

| 材料 | 原版真实来源与容器（用户操作） | 项目数据与表示 | 有限性/限制 |
|---|---|---|---|
| **水 `minecraft:water`** | 自然水方块/水浸方块、降雨炼药锅、水桶（装/倒）、无限水；原版桶/发射器/炼药锅交互（N02 已记覆盖边界） | 数据：`fluid.json` `anchors.neutral`（`fluid=minecraft:water`, `item=minecraft:water_bucket`, temp 300、density 1000、viscosity 1000、light 0、tint 4159204）；`reservoir.json` `#minecraft:water` composition `water_bucket` temp 300、heat_capacity 1000、base_volume 1,000,000、recharge 0.001、column_pressure 0.1、irrigation_radius 4；`container_view/water_bucket.json` reader `fluid`；`container_content/water.json` LIQUID profile。`NativeLiquidBridge` 可将已加载原版源格/流动体按归属规则迁入 `ContentField`/`Reservoir`；`LiquidBucketInteraction` 通过 `ContainerView` 的 fluid reader 允许水桶倒/取液场、`Reservoir`、`SubstanceLiquidBlockEntity` 或含水方块（N02 所记限制/顺序待运行） | 水/熔岩是唯一配置了 `FluidRules.anchors` + `ReservoirRules` + `fluid` reader bucket 桥的原版液体。自然水体常为开放/无限环境来源；游戏内有限持有单位是桶/炼药锅/液场单元/旧储层余额；`InfiniteWaterSupply`（仅纯 neutral anchor 水）会按环境规则补满相邻格/源格，属于环境补给不是有限材料创造（`UNIFIED-MATTER-PLAN` 要求标明来源）；迁移受已加载/归属条件限制（L01）。是否蒸发取决于世界 `PhaseResolver` 与源温/上方气压，不保证常温蒸发。 |
| **熔岩 `minecraft:lava`** | 主世界/下界熔岩源/流动、炼药锅、熔岩桶；原版桶 | `fluid.json` `anchors.hot`（`minecraft:lava`, `lava_bucket`, temp 1300、density 3000、viscosity 6000、light 15、tint 13917202）；`reservoir.json` `#minecraft:lava` composition `lava_bucket` temp 1300、heat_capacity 3000、base_volume 100,000、recharge 0.0005、column_pressure 0.25；`container_view/lava_bucket.json` fluid reader；`container_content/lava.json` LIQUID profile；`heat` 贡献 `lava` block power 200 falloff 6.0。`NativeLiquidBridge` 归属/Unowned BFS 迁移，`LiquidBucketInteraction` 桶桥 | 熔岩是高温液体（`hot` anchor 1300），同时是热场贡献源（见 §2）；高温/相态由世界 `PhaseResolver`/`FluidRules` 决定，不能保证所有规则种子下蒸发或相变成功；`reservoir.json` 也带 `recharge`，旧储层不是纯粹有限库存。与水/熔岩的 `fluid.json reactions`（water_bucket+lava_bucket，mode hard、ea 24、rate_scale 0.05、max_fraction 0.5、vapor a/b、`reservoir_only` 第二项）是数据规则，生产实际触发/守恒待运行验证。 |

### 1.2 只在容器/领域视图中存在、不是世界液场液体的原版物品

| 材料/容器 | 数据/视图 | 与液场/蒸发/加热的关系 |
|---|---|---|
| **牛奶 `milk_bucket`** | `container_view/milk_bucket.json`：`shell=minecraft:bucket`、`fluid_carrier:true`、content literal `milk`；`container_content/milk.json` LIQUID profile；原版来源为对牛用空桶（用户操作） | 无 `FluidRules.anchors`/`ReservoirRules` 条目，无世界牛奶流体方块；`LiquidBucketInteraction.use` 对普通牛奶桶因 `ContainerView.hasReader(heldId,"fluid")==false` 且无 `CONTENT_CELL` 不进倒液路径（N02 所记），返回 PASS；不进入项目液体蒸发/热账；明确不是当前可放置的有限世界液体（不能承诺加热/蒸发）。 |
| **药水（potion/splash/lingering）** | `container_view/potion.json` shell `glass_bottle`、reader `potion`；`PotionContentRules` 将效果映射到 `potion_base/medicinal/insulating/stimulant/toxic` 内容 profile；原版酿造台/玻璃瓶等用户操作 | 无 `FluidRules.anchors`/`ReservoirRules` 世界液体规则；不是 `BucketItem`/fluid reader 的桶桥，药水瓶不进入液场倒/取路径；属于药水/领域视图（`PotionView`/容器内容），不是可放置液体，不能承诺蒸发/相变。 |
| **细雪 `powder_snow_bucket` / 细雪方块** | `container_view/powder_snow_bucket.json` content literal `powder_snow`；`container_content/powder_snow.json` 声明 `phase: SOLID`；原版细雪桶/炼药锅/细雪方块 | 无 `FluidRules.anchors`/`ReservoirRules` 液体规则，无液场/蒸发/热账；属于固体容器内容视图，不是液体。 |
| **生物桶（axolotl/cod/pufferfish/tadpole/tropical_fish/salmon bucket）** | `container_view/entity_bucket.json` shell bucket、content reader `item`（内容为物品/实体） | 容器视图/领域内容，不是液体；不进入液场/蒸发/热账。 |
| 食物、汤/炖菜、蜂蜜瓶等原版碗/瓶装物 | `FoodSystem.content`/容器视图（`ContainerView.of` 在无 `container_view` 匹配时回退 FoodSystem） | 静态未见其作为世界液体进入 `ContentField`/`SubstanceLiquidBlock` 的路径；属于 item/食物领域，不是当前可放置液体；不承诺相变/蒸发。 |

### 1.3 项目物质液体（公式/绑定组成）

| 类型/来源 | 实际入口与用户操作 | 容器/表示 | 限制/缺口 |
|---|---|---|---|
| `SubstanceLiquidBlock`/`SubstanceLiquidBlockEntity`（`ModFluids.SUBSTANCE` + `ModBlocks.SUBSTANCE`） | 命令 `/elesora liquid [formula]` → `placeLiquid(...)`/`placeLiquidAt(...)`（`Elesora.java:1665-1763`）：解析当前世界元素表的公式（空则 `autoLiquidCounts`），生成 `CompositionData` 与 `LiquidProperties`，`setBlock(ModFluids.SUBSTANCE...createLegacyBlock(), 11)` 并写 BE `setContent`；`/elesora liquid evolve`/`condense` 对已有 BE 调 `holder.evolve/condense`（`Elesora.java:1708-1721`）；`LiquidCellIndex`/`LiquidGravity`/`SubstanceFlowing` 提供流动/下落/扩散（BE ticker 每 20 tick 只调 `diffuse`，`SubstanceLiquidBlock.java:44-61`）。ENV `ELESORA_LIQUID_PROBE` 可在世界初始化 at spawn above 放置探针液体（`Elesora.java:545-548`） | 方块 + BE `cell`（NBT）+ 客户端 `LiquidFieldPayload`；`SubstanceFluidType` 动态读取 `LiquidProbe.properties(level,pos)`（density/viscosity/temperature/light/motionScale/fall/drown/swim/boating），`FluidType` 属性声明 `canConvertToSource(false)`；`ModFluids` 属性 `slopeFindDistance 4/levelDecreasePerBlock 1/tickRate 10`；无注册的 substance bucket 物品/BlockItem（**`ModBlocks.SUBSTANCE` 只注册 block，未注册 `BlockItem`**；`ModItems` 无 substance 桶）；无 `/give` 物品可得的 substance 桶 | **当前主要是命令/调试/环境探针入口**，不是玩家生存配方来源；`Elesora` 命令在 `/elesora liquid` 下可生成任意世界元素表可解析公式（需命令权限/作弊，不能当作自然材料来源）；BE 方块没有物品形态，正常生存无法放置该方块；`LiquidProperties` 由组成与当前温度派生，`LiquidProperty`/`PhaseResolver` 不保证任意组成有可升华/蒸发的合法温度或有效热容；无固定元素/配方答案，组成由世界种子/元素表驱动。 |
| `ContentField` 液格（液场，非方块 BE） | `/elesora liquid cell [formula] [pos]`（`fillContentCellAt`，`Elesora.java:1505-1543`）向 `canHold` 位置 `LiquidFieldManager.add` 写入 `ContentCell`；`/elesora liquid layers [pos]`（`fillLiquidLayersAt`，`:1619-1655`）用当前元素表的互不相溶元素对填两层；`/elesora debug scene ... confirm`（`:1545-1611`）清空/重建 debug 场景并调 `fillLiquidLayersAt`；自然迁移（原版水/熔岩经 `NativeLiquidBridge`）、液场桶/载体交互、`FormThermal`/`FormReaction`/`LiquidReaction`/`SpongeContent` 等也可写入 `ContentField` | `ContentField` cells 持久化于 `FluidCheckpoint`（`elesora_fluids`）；客户端 `LiquidFieldPayload`/`LiquidFieldRenderer`；`ContentDisplayBlock`（透明展示方块，无交互/物品配方见下）仅渲染/展示；`LiquidFieldManager.add/insert` 可向空气/可容纳位置放液，溢出按 `SPILL_BUDGET=8` 向邻格扩散，`ContentLedger.addEnvironment` 记溢出 | 公式液体可由命令/调试直接生成（非生存来源）；自然世界通过 `NativeLiquidBridge` 迁移原版水/熔岩到 `ContentField`（受已加载、归属 ownership、BODY_BUDGET/转换预算限制，L01 已记部分/跨区块中间态）；`FormThermal.tryTransition` 液/固相变可生成 `ContentField` 液体（需要 Form 方块/物品达到相变温度且绑定/热容有效）；`FormReaction`/`LiquidReaction` 可生成液体产物；均不保证任意物质可相变/蒸发（需 `PhaseResolver`/`HeatCapacity`/`FluidRules` 参数有效）。 |
| 自定义液体的容器搬运 | 空桶右击液场/`SubstanceLiquidBlockEntity`/`Reservoir`：`LiquidBucketInteraction.fill` 用 `ContainerView.itemsForShell("minecraft:bucket","fluid")` 候选（水/熔岩/牛奶桶等）+ `ReservoirHeat.compositionOf` 匹配组成；匹配不到时回退 `filledId=null`→使用原 `shellId`（空桶）并写入 `CONTENT_CELL`；`record` 设置 `CONTENT_CELL` 组件；`pour` 优先用 `CONTENT_CELL`/`COMPOSITION` 组件；`CompoundSampleItem`（`elesora:compound_sample`，实现 `ContentCarrier`）右击方块按液层取样/倾倒（`LiquidCarrier`、`PlayerFluidExchange`），湿海绵右击/挤压（`SpongeContent.squeeze`）把 field cell 写到 `ContentCarrier`（`container_carrier` 标签仅 `compound_sample`） | `CONTENT_CELL`/`COMPOSITION` 物品组件 + `PlayerFluidExchange` 收据/chunk `EXCHANGES`；`LiquidBucketInteraction.record` 在 `filled` 物品上写 `CONTENT_CELL`；`CompoundSampleItem` 在 `PlayerFluidExchange.execute/fromBlock` 下 | 桶/样本交互是通用 carrier，不区分液体身份；`ContainerCarrier` 只有 `compound_sample`（海绵挤压需手持该物品）；`milk/potion/powder_snow` 的 `fluiddata` reader 不被当 `fluid` reader；`SpongeContent.absorb`/`squeeze` 已存在但只处理 `ContentField`/`SubstanceLiquidBlockEntity`；不能把样本/桶组件当作已有自然材料来源。命令 `liquid cell/layers` 可直接制造液体（调试/管理员操作，不应当作生存获得）。 |
| `Reservoir`/`ReservoirHeat` 旧储层 | 世界原版水/熔岩+历史/归属数据；规则 `reservoir.json`；`ReservoirRules` 匹配 `#minecraft:water`/`#minecraft:lava`；`Reservoir.tickLegacy`/`ReservoirHeat` | `elesora_fluids` 的 `reservoirs` 段（state species/volume/heat/base_volume/recharge/column_pressure）；`ReservoirRules` 的 `irrigation_radius`/`column_pressure`；`Reservoir.tick` 更新 `recharged()` | 旧储层属于历史/自然源数据，不是新合成材料；`base_volume`、`recharge` 表示水/熔岩可再补给（环境/规则供给，不能当有限材料创造）；跨区块/未加载/归属未确认不迁移（L01/L04）。 |

### 1.4 其它 vanilla 来源/容器（不构成项目液场液体）

- 炼药锅（空/水/熔岩/细雪）、发射器桶、含水方块、炼药锅滴落/降雨、无限水源：N02 审计已确认项目没有 `CauldronInteraction`/`DispenserBlock`/`DispenseItemBehavior` 重写；炼药锅内的水/熔岩/细雪不是项目 `ContentField` 液体库存（`binding/container/{cauldron,water_cauldron,lava_cauldron}.json` 只是通用容器规则数据，不是液体容器桥）。`ContainerView`/`LiquidBucketInteraction` 可能拦截玩家手持桶对炼药锅/含水方块的交互顺序/结果，N02 待运行验证；不得把原版炼药锅水视为项目液场水。
- 冰/雪融化、食物汤/炖菜、蜂蜜瓶、药水、牛奶：无项目世界液体方块/液场/蒸发规则；仅容器/食物/药水领域视图，不能承诺加热/相变/蒸发。
- 调试气体 `/elesora gas formula/auto/burst/<color>`（`Elesora.java:909-935`、`spawnGas` 等）：注入合成/公式调试气体，带随机分散，属于调试夹具；G-E20 明确不以调试气体/调试液体命令当真实材料来源，也不保证与真实容器/相变参数一致。

## 2. 升温方式（原版热源 → 热场 → 液体/气体/Form 温度）

### 2.1 热源数据（`data/elesora/binding/contribution/heat/*.json`）

`BindingSolver.heatOf(BlockState)`（`BindingSolver.java:755-760`）读取 `BindingRulesHolder.contributions()` 中 `type=elesora:heat` 的贡献，匹配 `blocks`/`tag`/`state` 属性；`heatFrom`（`:793-821`）取所有匹配项的最大 `power` 和最大 `falloff`（`falloff` 最终 `max(0.5, ...)`）；`mode`（`process`/`reservoir`）字段在数据中存在但 `heatFrom` 未读取；`always_active` 无 `state` 条件的贡献只要匹配方块即生效。`HeatSource.contributionAt`（`HeatSource.java:3-10`）：`power * exp(-distance / max(0.1, falloff))`；`HeatField.temperatureAt(ambient,x,y,z)` 对每个源求和并四舍五入到 0.01（`HeatField.java:21-27`）。

| 方块/实体（数据文件） | 触发条件/输出（datapack） | 说明/缺口 |
|---|---|---|
| `campfire.json` | `minecraft:campfire`，`state {"lit":"true"}`，power 90、falloff 2.5 | 仅点燃状态贡献；熄灭后需下一轮 `scan` 才移除；无燃料消耗账 |
| `soul_campfire.json` | `minecraft:soul_campfire`，`lit=true`，power 60、falloff 2.0 | 同上；灵魂营火 |
| `furnace.json` | `minecraft:furnace`/`blast_furnace`/`smoker`，`lit=true`，power 70、falloff 2.0 | 只读 `lit` 属性；未绑定熔炉燃料消耗/有限燃烧库存（`docs/DESIGN.md:9` 已声明）；未点燃不贡献 |
| `fire.json` | `minecraft:fire`，always_active，power 90、falloff 2.5、`plasma_anchor=1.0` | 火方块所有状态（无 `lit` 条件）；同时作为等离子锚点（视觉/免疫粒子等，G-E11/G-E19 相关） |
| `soul_fire.json` | `minecraft:soul_fire`，always_active，power 140、falloff 3.0、`plasma_anchor=1.0` | 同上；soul fire 更强 |
| `torch.json` | `minecraft:torch`/`wall_torch`，always_active，power 12、falloff 1.6 | 常亮；无熄灭状态 |
| `soul_torch.json` | `minecraft:soul_torch`/`soul_wall_torch`，always_active，power 18、falloff 1.8 | 同上 |
| `lava.json` | `minecraft:lava`，`mode=reservoir`，power 200、falloff 6.0 | 熔岩方块（含源/流动态的同一 block id）热源；`mode` 不被 `heatFrom` 读取，实际按方块匹配；无燃料消耗 |
| `magma.json` | `minecraft:magma_block`，`mode=reservoir`，power 70、falloff 2.0 | 岩浆块热源 |
| `impact_fireball.json` | `entities ["minecraft:fireball"]`，always_active，`impact_energy=40000`、`impact_radius=3.0`、`plasma_anchor=1.0` | `PlasmaInteractions.impact`（`:28-62`）在投射物命中且 `isPlasma` 时读取 `impact_energy/radius`，对命中点半径内可见气体 `GasGrid.depositHeat` 加热（只加热气体，不直接加热液体）；同时 `plasma_anchor` 标记实体。未接受能量不追索来源（G-E13 CE-4） |
| `impact_dragon_fireball.json` | `dragon_fireball`，impact_energy 60000、radius 3.0、plasma_anchor 1.0 | 同上 |
| `impact_small_fireball.json` | `small_fireball`，impact_energy 12000、radius 2.0、plasma_anchor 1.0 | 同上 |

### 2.2 热场如何作用到液体/物品/气体

- **环境 + 热源扫描**：`FieldState.tick` 每 tick 采样 `AmbientSampler.sample(level, anchor())`（`FieldState.java:127-128`）；`anchor()` 取首个在线玩家或共享出生点（`:596-602`）。`scan()` 每 `SCAN_INTERVAL=40` tick 清空 `heat` 并扫描每个在线玩家 `SCAN_RADIUS=8`（17³ 格）内 loaded 方块，`BindingSolver.heatOf(state)` 非空的加入 `heat` 列表（`:604-623`）；玩家附近以外的热源不被扫描（直到玩家靠近该范围）；扫描范围外的热源/未加载区块不贡献。`AmbientSampler` 由 biome base temperature、降雨/雪（-6/-12）、所在方块 solid（-2）、维度/高度压力（`ambient.json`）计算环境温度（`AmbientSampler.java:30-60`）。
- **液体松弛（field）**：`LiquidFieldTicker.tick` 每 server tick 调 `relax(level)`（`LiquidFieldTicker.java:218-245`）：对每个已加载 `ContentField` cell，`ambient = LiquidFieldManager.ambient(level,pos)` = `FieldManager.temperatureAt(level,pos)`（若 ≤0 回退 `FluidRules.temperature()` 300，`:154-157`）；`cell.relaxTo(ambient, HeatRules.ambientRelax=0.02)`（`ContentCell.relaxTo`/`HeatCapacity.relax` 使用 `T += (ambient-T)*0.02` 并 clamp 到 `heat.json` min/max）；温度变化导致 `HeatLedger.addEnvironment(-exchanged)`（显热变化记环境账）；`syncChanged` 发 `LiquidFieldPayload`。`conduct(level)`（`:253-321`）每 tick 在相邻已加载 field cell 间做热传导（`HeatRules.conduction=0.25`，`HeatConduction.exchange`），并与相邻 `Reservoir` 热状态交换（`ReservoirHeat.set(...exchangeHeat)`）；相邻 BE 液体在 `SubstanceLiquidBlockEntity` 的 20 tick `diffuse` 中互相 equalize。
- **液体松弛（SubstanceLiquidBlockEntity）**：`SubstanceLiquidBlock.diffuse`（`:455-484`）每 20 tick（`pos.asLong()%20` 错开，`SubstanceLiquidBlock.java:55`）以 `cell.relaxTo(FieldManager.temperatureAt(level,pos), ambientRelax)` 松弛 BE 温度，并记录 `HeatLedger.addEnvironment(-delta)`（`:462-471`）；随后与水平相邻 BE 液体 `equalize`（`LiquidDiffusion.plan`/`LiquidTransfer` 分摊，跨区块有 `LiquidJournal` 记录）。不直接读取热源贡献/扣除热源能量，温度目标由热场决定。
- **蒸发/相变触发**：`LiquidFieldTicker.evaporate` 每 20 tick 取 64 格，按液体 cell 温度 `cell.temperature()` + 上方气格压力 `PhaseResolver.resolve` 判断 GAS/PLASMA，并按 `LiquidPhaseChange.vaporize` 温度/潜热公式（G-E18）转移；BE `SubstanceLiquidBlockEntity.evolve` 仅 `/elesora evaporate` 命令触发，使用 `evaporationRate`（温度 cell.temperature + 上方压力 + 可选 `ReactionEngine` phase 通道）。**温度不是由火/熔炉直接接触燃烧关系决定，而是由热场经松弛驱动；热源是无限温度目标，不消耗燃料/无热源热容账。**
- **Form/物品**：`FormThermal.tickWorld`（每 20 tick，预算 `solidify_interval_ticks`/`solidify_budget=16`）、`FormBlock` ticker（每个 FormBlockEntity 每 tick，relax_interval 20、reaction_interval 40）与 `FormItemHeat.tickNow`（每 20 tick 遍历玩家背包/物品实体）使用 `FieldManager.temperatureAt` 作为环境/热场温度，经 `HeatCapacity.relax` / `FormHeat.exchange` 对 FormBlock/ItemStack 温度松弛并记环境账；过热 FormBlock/ItemStack 可相变（`FormThermal.tryTransition`/`overheatItem`，液/固→气或液）；这些是热场下游，不新增热源。
- **`systemHeat`**：`FieldManager.pushSystemHeat`/`FieldState.addSystemHeat` 存在并进入 `FieldState.temperatureAt`（`:625-627`），但静态 grep 生产代码中未见调用者（仅测试/API 可能用）；当前实际主要热场是 `heat`（热源贡献）+ `ambient`。`PlasmaInteractions` 对气体的直接加热走 `depositHeat`/`HeatLedger`，不写入 `systemHeat`；无 `Fuel/HeatSource` 有限能量/热容账。
- **没有找到的升温方式**：无项目加热器/火盆/热传导机器；无手持热源加热液体、无烹饪/熔炼直接加热液体的专用逻辑；无太阳/昼夜/季节温度曲线（`AmbientSampler` 仅 biome/precipitation/solid/dimension/altitude）；无火焰/熔岩对液体的直接点燃/沸腾判定（只经热场温度）；无高温方块检查/水浸自动熄灭火（除 vanilla 方块状态自身变化）。世界内真实的有限热源账、燃料消耗、热容/墙体传热仍未接入（G-E22/G-E23/H-G3/H-G4）。

## 3. 仪表交互（压力表/温度计）与实际可测关系

### 3.1 可用物品/放置/操作

- `ModBlocks.THERMOMETER`/`PRESSURE_GAUGE`（`ModBlocks.java:44-46`）通过 `register(...)` 注册方块 + `GaugeBlockItem`（BlockItem，带 `block.elesora.*.desc`/`elesora.gauge.hint` tooltip）；二者各有 `loot_table/blocks/*.json` 自掉落；静态资源目录只有 `data/elesora/recipe/form_conversion.json`（`form_conversion` 配方）一个 recipe，**未发现温度计/压力表的合成配方、无自定义创造标签（`BuildCreativeModeTabContentsEvent`/`CreativeModeTab` 注册）**；因此在正常生存流程中没有已定义获得路径（只能依赖已有世界/命令/创造/后续数据包补配方）。`thermometer` 方块状态有 `FACING`（`GaugeBlock`），右键 `useWithoutItem` 发送 `gauge.describe()` 聊天；准星 hover 由客户端 `GaugeHover` 只读渲染；每 20 服务端 tick 刷新并 `sendBlockUpdated`。
- **输出与语言**：`PressureGaugeBlockEntity`（服务端 `read` 取 `pos.relative(FACING)` 单节点 `GasGrid.nodeAt`；总压/温度/前 3 分压/其他，G-E02/G-E16 已审计）；`ThermometerBlockEntity`（`read` 取 `pos.relative(FACING)` 的 `FieldManager.temperatureAt`）；`GaugeBlockEntity`/`GaugeHover` 只读显示；`describe()` 已在 G-E07 改为 `elesora.gauge.describe.pressure/temperature` 本地化，英文输出保持原字符串；压力 `%.2f`（describe） vs hover `%.4g`，温度 `%.1f K`；无压力单位、单位/精度/未知态问题仍待 H-G1/G-E16（详见 G-E02/G-E07 审计）。`ThermometerBlockEntity` 无 `available/present/unknown` 字段，`field` 未加载/越界仍按 `FieldManager.temperatureAt` 读热场（无未知提示）；`PressureGauge` `available = hasChunkAt(sample)`，`present=nodeAt!=null`，有 `Sample unavailable`/`No recorded gas here` 分支，但空节点值仍显示 `0.000`。
- **与液体/升温的实际测点关系**：
  - **温度计**：读的是 `FieldState.temperatureAt(sample)` = `heat.temperatureAt(ambient)` + `systemHeat.temperatureAt(0)`（四舍五入 0.01），即**局部热场/环境目标温度**，不是 `ContentField`/BE 液体的 `ContentCell.temperature()`、也不是 `GasGrid.Node.temperature()`。液体实际温度以 `ambientRelax` 逼近该热场，存在滞后（field 每 tick 0.02；BE 每 20 tick 0.02 且与邻液 equalize），因此温度计不能直接读出液体的当前温度/相变进度；将温度计 `FACING` 指向液格或其附近只能读该位置热场；无液体专用探头/量热计/物种浓度显示。
  - **压力表**：读 `sample = pos.relative(FACING)` 的活跃 gas 节点：总压 `pressureOf`（`nRT/V_free`，V 来自 G-E14 缓存/默认 1.0）、节点气体温度、最多 3 个 exact 物种分压 + `Other` 合计，`node.temperature()` 是上方/该格气体节点温度。要观察液面上方蒸气，应把测点格设为液格上方空气格（表 `FACING` 指向该空气格）；若指向液格本身，只有该格存在 gas 节点（G-E14 允许气液同格）时才有读数，否则无记录；**压力表完全不读液体 `ContentCell`/BE 压力、液位、组成、温度**，也不读温度计热场（除非气体温度本身）。液体蒸发前测点无 gas 节点 → 显示 `No recorded gas here`；蒸发产生上方 gas 节点后才显示总压/气体温度/分压。
  - **共同限制**：仪表每 20 tick 刷新（约 1 秒延迟），客户端 hover 读上次同步快照；准星/右键 pin 是只读客户端状态（G-E02 审计），不参与蒸发/热账；两者均不写入液体/气体账本，也不消耗/转移材料；G-E17 验收案已准备零/一/三/四种气体、中英/窄屏/多人等观察方法（未运行）。
  - **液体+仪表可做的观察（待授权运行）**：温度计靠近被营火/熔炉/熔岩/岩浆块等加热的液格观察热场温度上升；等待液体温度松弛（需服务端 cell 温度记录/调试）后再观察上方压力表；用桶/样本取放、海绵、FormThermal/相变改变液体温度/组成后观察 gas 压力表；但不能用温度计读数直接断言液体内部温度等于热场，也不能从压力表粒子/颜色反推液体身份（G-E11）。

## 4. 缺口清单（G-E20）

1. **可用有限液体很窄**：只有原版水/熔岩具有 `FluidRules` anchors + `ReservoirRules` + fluid reader bucket 桥 + 液场/热账/蒸发路径；牛奶、药水、细雪、生物桶、食物/汤只是容器/领域视图（细雪 content spec 甚至声明 SOLID），没有世界液体方块/液场/蒸发/热源规则。不得把它们写成可放置/可蒸发液体。
2. **项目公式液体缺少生存获得路径**：`SubstanceLiquidBlock` 无 BlockItem/substance 桶，`/elesora liquid [formula]`、`/elesora liquid cell/layers`、`/elesora debug scene ... confirm` 是命令/调试入口（且 `debug scene` 明确 destructive）；`compound_sample`/`content_display` 无配方（仅有 `container_carrier` 标签）；无合成配方将原版水/熔岩/物品转化为自定义公式液体的已证实玩法路径（自然迁移只针对原版 water/lava 组成，Form 相变依赖绑定/热场）。当前不能把调试液体/调试气体当实际材料来源。
3. **相变/蒸发不保证所有物质**：`FluidRules`/`PhaseResolver`/`HeatCapacity`/`LiquidPhaseChange` 依赖世界种子元素表/绑定与规则快照；任意公式液体的 `LiquidProperties`/有效相态/热容/温度范围/蒸气压未保证；`SubstanceLiquidBlockEntity.evolve` 仅命令触发，`LiquidFieldTicker.evaporate` 仅 `ContentField` 自动周期且每 20 tick 64 格；`SubstanceLiquidBlockEntity.condense` 仅命令；无相变参数/无蒸发时不得假设会蒸发。
4. **热源是无限环境目标、无燃料/热容账**：lit campfire/furnace 等只读 `lit` 状态贡献，不消耗燃料/不记录燃烧库存；`heat` 扫描每 40 tick 仅玩家半径 8 的已加载方块；热源不被液体吸热而衰减；`systemHeat` 无生产调用；无加热器/热传导墙体/有限热源；`lava`/`magma` 的 `mode=reservoir` 未被 `heatFrom` 区分（代码只看方块匹配）；火/灵魂火/火球 `plasma_anchor` 仅额外标记，不等同于燃料/电离库存；`PlasmaInteractions` 只加热气体且未接受能量无来源账（G-E13/G-E05）。
5. **仪表链路缺口**：无合成配方/创造标签接线；`thermometer` 无未知/未加载态且读热场而非液体温度；`pressure_gauge` 只读活跃 gas 节点、无暂停节点显示、空节点显示 `0.000` 与未知语义待 H-G1；压力/精度/单位未定；两表 20 tick 延迟、不同步液体/储层/容器；没有液体专用温度/组成/体积/压力仪表；G-E17 观察案未执行，客户端中文/窄屏/多人未验证。
6. **容器/交互缺口**：桶桥只接 fluid reader；牛奶/药水/细雪/生物桶不会进入液场；发射器/炼药锅未接入自定义液体（N02 已记录）；海绵只对 ContentField/BE 生效，挤压需 `ContentCarrier`（当前 `compound_sample`，无配方）；`ContentDisplayBlock` 仅为透明方块/展示渲染，无交互/配方；`ContainerView` 的液体内同格/桶组件回退行为需运行验证； farmland/irrigation 只按 reservoir counts/mediumFraction 加环境 ticket，不消费液体（G-E20 相关但非 G-E20 验收项，见 G-E06/N02）。
7. **调试/验证边界**：所有 `gas`/`liquid`/`debug scene` 命令仅作为调试夹具，不能当真实实验材料/可回收库存；本盘点未运行游戏/测试/命令，未验证任何玩家获得路径、热源实际温度、蒸发是否发生、仪表读数或多人同步；所有运行观察需用户明确解除暂停后按 G-E17/G-E20 案例记录真实材料来源/容器/操作/初末账本。

## 5. 待执行观察/验收案例（用户授权后，仅准备，未运行）

1. **E20-A 原版水/熔岩真实获得与容器链路**：在复制世界不借助调试命令，记录：牛/桶/炼药锅/自然水与熔岩的获得操作；空桶取水、水浸方块、炼药锅、自然源格在已加载/归属条件下的 `NativeLiquidBridge` 迁移结果；水/熔岩桶倒到空气/水浸/field/reservoir 的结果与 `FluidCheckpoint` 账本；记录哪些仍是 vanilla 库存、哪些进 `ContentField`/`Reservoir`；不把无限水/旧储层 recharge 当有限材料创造。
2. **E20-B 非液场原版物品验证**：对牛奶桶、普通/喷溅/滞留药水、细雪桶、生物桶、汤/炖菜逐一右击方块/水/液场/炼药锅，记录 `ContainerView` 内容、`LiquidBucketInteraction` 是否 PASS、是否产生 `ContentField`/`SubstanceLiquidBlock`、温度/热账/蒸发是否变化；确认它们只是容器/领域视图而非可放置液体（不承诺蒸发）。
3. **E20-C 热源 → 热场 → 液体温度**：在固定世界种子/规则快照下分别用 lit/unlit campfire、soul campfire、furnace（有/无燃料 lit 状态）、lava、magma_block、fire/soul_fire、torch/soul_torch、火球命中（全部真实方块/实体，不用命令生成热源）；用温度计（按 G-E17 测点）记录热场温度随距离/时间；在服务端授权诊断/快照中对照 `ContentField`/BE 液体 `cell.temperature` 随 `relax` 的滞后与 `HeatLedger` 环境账；记录扫描 40 tick 延迟、玩家远离 8 格后热源消失、熄灭/点燃更新；不把热场温度直接当液体温度。
4. **E20-D 液体加热与蒸发/相变**：对水/熔岩/由 Form 相变或自然迁移产生的项目液体（记录实际组成/来源，不使用调试气体冒充）在不同温度与上方压力下等待 `LiquidFieldTicker.evaporate`/命令 `evolve`，核对是否及何时出现上方 gas 节点、压力表/温度计读数、`HeatLedger` latent/environment 与质量账；对不满足相态/相变参数的物质记录“不蒸发”而非视为失败；不承诺所有物质会蒸发。
5. **E20-E 项目液体命令/存储边界**：在隔离测试世界记录 `/elesora liquid [formula]`、`liquid cell`、`liquid layers`、`debug scene ... confirm` 产生方块/液场的实际坐标与组成（仅作为调试夹具验证显示/存储，不当作生存玩法）；检查 `SubstanceLiquidBlock` 无 BlockItem/配方、`compound_sample`/温度计/压力表无配方的情况；测试桶/`CompoundSampleItem`/海绵 ContentCarrier 搬运自定义 `CONTENT_CELL` 的取放与 `PlayerFluidExchange` 收据。
6. **E20-F 仪表交互**：按 G-E17/G-E09 验收案放置温度计和压力表（地面/墙/顶），分别指向液格/液面上方气格/空节点/未加载边界/容器附近，记录 hover、右键 describe、20 tick 刷新、中英文/窄屏、多人同步；对照温度计热场 vs 液体实际温度 vs 压力表气体温度/分压，确认压力表只在有 gas 节点时读数、温度计读热场而非液体温度；记录无合成配方/未知态/单位/精度缺口，不以静态推断冒充运行结果。

## 6. 结论与边界

- 本轮只读盘点确认：当前具备“真实液体来源 → 容器/用户操作 → 液场/储层 → 热场升温 → 蒸发/相变 → 气体压力表/温度计观测”完整链路的原版材料实际只有 **水、熔岩**（且自然水/旧储层含无限/环境补给，迁移/蒸发受加载/归属/规则条件限制）；牛奶、药水、细雪、生物桶、食物/汤仅为容器/领域视图；项目公式液体可通过命令/调试场景、自然源迁移、Form/Liquid 反应或桶/样本/海绵搬运存在，但**无生存合成配方、无 substance 桶/BlockItem、无保证所有组成都有效相变/蒸发**。
- 升温方式为 `binding/contribution/heat/*.json` 的方块/实体贡献经每 40 tick 玩家半径 8 扫描进入 `heat` 场，加 `AmbientSampler` 环境温度；液体经 `LiquidFieldTicker.relax/conduct` 与 BE `diffuse` 每 tick/20 tick 以 `ambientRelax=0.02`、`conduction=0.25` 向热场松弛并做相邻导热；热源均为只读无限环境目标，无燃料消耗/热源热容/系统热/加热器机器；Form/物品仅作为热场下游相变者，火球只直接加热气体。
- 仪表：温度计读 `FieldState.temperatureAt(sample)`（热场，不是液体或气体节点温度）；压力表读 `FACING` 相邻格的活跃 gas 节点总压/气体温度/分项分压（不是液体库存/温度/压力）；两者只读、20 tick 刷新、无合成配方/创造标签接线（现有世界/命令/创造/后续数据包补齐），存在未知态/单位/精度/延迟/窄屏与多人待验证缺口。
- 未修改生产代码、规则或数据，未运行任何测试、命令、客户端或文件级实验；§5 案例全部待用户明确解除测试/游戏暂停后按真实材料来源与账本记录执行，不得使用调试气体/液体冒充已有物质，也不得宣称所有物质都会蒸发或存在有效相变参数。
