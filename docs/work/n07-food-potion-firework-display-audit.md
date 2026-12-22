# 普通模型静态审计：NEXT/N07 食物、药水、烟花实例展示（2026-12-22）

状态：静态审计 + 只读展示/本地化/重复数据/图标修正；按用户暂停要求未运行任何单测、GameTest、smoke、客户端或世界启动。基线 `HEAD 2b17134`。修改范围仅展示与只读命令：`src/main/java/com/agsl/elesora/presentation/client/DomainTooltips.java`、`src/main/java/com/agsl/elesora/platform/command/mvp/{FoodCommand,BrewingCommand,FireworksCommand}.java`、`src/main/resources/assets/elesora/lang/{en_us,zh_cn}.json`。未修改食物食用、药水酿造/倾倒、烟花制作/发射/粒子或任何跨存储账目/组件协议；未改绑定数据、规则或快照格式。只运行允许的 `gradlew.bat compileJava --offline --console=plain`（`BUILD SUCCESSFUL in 6s`；后续小改后 `BUILD SUCCESSFUL in 1s`；仅 Java 编译，不证明客户端布局或世界运行结果）。相关证据：`docs/systems/02-food.md`、`03-brewing.md`、`04-fireworks.md`、`docs/work/v02-domain-badge-item-icon.md`、`docs/work/food-matrix-audit.md`。

## 1. 结论摘要

- **图标**：`V02`（`7a7b851`）已把 `ClientDomainBadge.renderImage` 从固定贴图改为 `graphics.renderItem(badge.icon(), x, y)`，并去掉 `renderItemDecorations` 以只画图标本体。食物主行、药水行、实际烟花行 `DomainTooltips.of` 已传入当前真实 `stack`；本轮补上静态烟花预览徽章也携带 `stack`，因此食物、药水、烟花的全部 `DomainBadge` 行都使用当前原版 `ItemStack` 渲染。未改动 `ClientDomainBadge` 的两行截断/宽度算法。
- **食物**：
  - `DataComponents.FOOD`（`FoodProperties`）的 `nutrition/saturation/eatSeconds/effects/usingConvertsTo` 已显示；**`canAlwaysEat` 此前未显示**，本轮增加独立摘要行 `elesora.tooltip.domain.food_always`（中英文均已添加），仅在 `canAlwaysEat=true` 时出现。
  - `FoodObservable` 静态绑定仍只有 `nutrition/saturation/effects(id+weight)/returnedContainer`，不包含 `eatSeconds/canAlwaysEat`；工具提示直接读物品真实 `FOOD` 组件，不把静态 observable 当实例字段；`FoodCommand` 本轮在保留静态 observable 摘要的同时追加真实 `stack={...}` 字段（含 `eat_seconds/can_always_eat/effects` 的 id/概率/时长/等级、`remainder`），缺失 `FOOD` 时明确 `stack=none`。
  - 食物效果名称通过 `MobEffectInstance.getDescriptionId()` 走原版 lang 翻译；概率非法/非有限值显示 `?`。效果行仍只展示前 2 个 + `另有 N 种效果`，这是既有克制布局，不改成无限铺开。
- **药水**：
  - `DataComponents.POTION_CONTENTS`（`PotionContents`）的 `potion/customColor/customEffects` 由原版持久化和同步；`DomainTooltips` 的实际摘要为 `getAllEffects()` 总数（把 `potion.getEffects()` 与 `customEffects` 合并计算），不展示静态 `PotionSpec` 配比/浓度充作实际原料。
  - `PotionBinding.tooltip`/`PotionSpec` 静态配比仅测试/命令诊断引用，未接入客户端 tooltip；药水的效果名称、等级、时长、自定义名称由原版 `PotionContents.addPotionTooltip`/物品 tooltip 展示。`customColor` 已通过原版物品图标着色体现，本轮不增加裸露十六进制颜色行以免拥挤。
  - `BrewingCommand` 此前只打印静态 `PotionSpec`；本轮新增 2 参 `report(id, stack)`（保留原 1 参签名），命令执行时额外打印真实 `stack={potion,custom_color,custom_effects,total_effects}`；即使没有静态 binding 或 `potion` 为空，只要持有 `POTION_CONTENTS` 也能打印真实组件。
- **烟花**：
  - 实际组件 `DataComponents.FIREWORKS`（`flightDuration` + `explosions[]`）和 `DataComponents.FIREWORK_EXPLOSION`（单个星）由原版持久化/同步，原版 tooltip 已显示飞行时间、花型、颜色名、褪色、拖尾、闪烁。
  - **重复数据**：此前对带实际组件的烟花火箭/星同时显示 `firework_actual`（实际爆炸次数）和静态 `firework` 绑定预览徽章。本轮改为实际组件存在时只显示实际徽章，缺失实际组件时才显示带“绑定预览”文案的静态 `FireworkSnapshot` 徽章，并给它传入当前 `stack` 图标；不会把静态预览冒充实例子弹。
  - 实际组件存在时 `BindingTooltip.onGather` 仍追加 `FireworkPalettes.of(fireworks, star, 2)` 的颜色/褪色块（前 2 次爆炸，超出的走 `elesora.tooltip.firework.more`）；`ClientFireworkPalette` 按窄屏可用宽度截断色块并显示 `+N`。静态预览不生成色块。
  - `FireworksCommand` 此前只读静态 `FireworkServer.snapshot()`；本轮新增 3 参 `report(id, snapshots, stack)`（保留原 2 参签名，`MvpCommandEntriesTest` 兼容），命令执行时追加真实 `stack={flight_duration,explosions=[{shape,colors,fade,trail,twinkle}]}` 或 `stack={shape,...}`；没有实际组件或无静态快照时明确 `stack=none`/保留 `no snapshot` 并追加实际字段。
  - 静态 `FireworkSnapshot` 由 `FireworkServer.snapshot()` 在登录/同步时经 `FireworkPayload` 下发到 `FireworkView`，无客户端写回；`FireworkRenderer` 对带 `FIREWORKS`/`FIREWORK_EXPLOSION` 的火箭停用静态类型粒子、保留原版实例效果；无组件旧火箭仍回退静态快照且依赖实体消失推断爆炸（既有已知限制，未改）。
- **本地化/窄屏**：`en_us`/`zh_cn` 本轮均为 150 键、无缺键、占位符计数一致；新增 `elesora.tooltip.domain.food_always`（`Edible anytime` / `可随时食用`）。所有既有 domain/firework 中文键存在；未发现其他确定缺键或格式参数不匹配。窄屏布局（`ClientDomainBadge` 最小宽度、两行截断、`ClientFireworkPalette` 色块 `+N`）未运行客户端，列入待执行案例。
- **未改但记录**：食物/药水/烟花在无 Shift 时 `onGather` 不注入徽章；这些物品因 `displayEntryOf` 返回 null 且通常无 `COMPOSITION`/`CONTENT_CELL`，`onTooltip` 提前返回，故无 `DetailsHint`/点击详情入口。本轮不新增提示/详情入口，避免改变既有 tooltip 布局和打开不含 domain 字段的 `SubstanceDetailsScreen`；列为待确认 UX 事项。

## 2. 本轮修改与证据

| 文件 | 修改 | 验证 |
|---|---|---|
| `presentation/client/DomainTooltips.java` | 食物在 `can_always_eat` 为真时追加 `elesora.tooltip.domain.food_always` 行；烟花用 `if (actual) ... else preview` 消除实际+静态重复，静态预览徽章传入 `stack` 图标 | 静态读取 + `compileJava` |
| `resources/assets/elesora/lang/en_us.json` / `zh_cn.json` | 新增 `elesora.tooltip.domain.food_always`: `Edible anytime` / `可随时食用`（无占位符） | Python JSON 读取：`keys 150 150 diff set()`，全部共享键占位符一致 |
| `platform/command/mvp/FoodCommand.java` | 保留静态 observable 摘要；追加真实 `stack={nutrition,saturation,eat_seconds,can_always_eat,effects=[id@prob/duration/amp],remainder}`；无 `FOOD` 时 `stack=none` | `compileJava` |
| `platform/command/mvp/BrewingCommand.java` | 保留 `report(id)`；命令改用 `report(id, stack)`，追加真实 `stack={potion,custom_color,custom_effects,total_effects}`；无静态 binding/无 base potion 仍能打印组件；无 `POTION_CONTENTS` 时保持“no potion”提示 | `compileJava` |
| `platform/command/mvp/FireworksCommand.java` | 保留 `report(id,snapshots)`；命令改用 `report(id,snapshots,stack)`，追加真实 `FIREWORKS`/`FIREWORK_EXPLOSION` 字段，缺失时 `stack=none`；无 snapshots 时也打印 `stack=...` | `compileJava` |

编译证据：
```
.\gradlew.bat compileJava --offline --console=plain
BUILD SUCCESSFUL in 6s
...
BUILD SUCCESSFUL in 1s
```
未运行：`gradlew test`、GameTest、smoke、客户端、auto-demo、世界启动/旧快照实验。

## 3. 逐字段来源表

### 3.1 食物 `DataComponents.FOOD`（`FoodProperties`）

生产者：原版物品注册默认组件（如 `Items.GOLDEN_APPLE`、`COOKED_BEEF`、`SUSPICIOUS_STEW` 等）或数据包/命令/模组直接写物品栈组件。持久化：`FoodProperties.DIRECT_CODEC` 随 `ItemStack` 的 `DataComponents` 持久化。同步：随原版 `ItemStack` 组件流编解码（容器/背包/掉落物/实体装备等）；Elesora 没有单独的食物实例 payload。读取/使用位置：`FoodSystem.nutrients(ItemStack)`/`compose` 从真实 `FOOD` 计算模型元素预算；`GeneratedSources.foods` 只在绑定生成时读默认物品 `FOOD` 建静态 `FoodObservable`；`DomainTooltips.of` 读真实 `FOOD` 显示；`FoodCommand.report` 读真实 `FOOD`；原版进食逻辑读取 `FOOD`（Elesora `PlayerIngestion` 只处理带 `INGREDIENT_INVENTORY` 的受管摄入门控，不改普通食物组件）。

| 字段 | 生产者/说明 | 持久化 | 同步 | 当前展示/使用 | 缺失/路径 |
|---|---|---|---|---|---|
| `nutrition` | 食物物品默认组件/实例组件 | `ItemStack` `minecraft:food` | 原版 ItemStack | `DomainTooltips` 首行 `food`；`FoodCommand` 静态 observable 与 `stack={nutrition}`；`FoodSystem.nutrients` | 无 `FOOD` 时无徽章；命令 `stack=none` |
| `saturation` | 同上（修饰值，显示两位小数） | 同上 | 同上 | `DomainTooltips` 首行 `%.2f`；`FoodCommand` 两处；`FoodSystem` | 同上 |
| `canAlwaysEat` | 默认 `false`，如金苹果/附魔金苹果/蜂蜜瓶为 true | 同上（codec 字段 `can_always_eat`） | 同上 | **本轮新增**：`DomainTooltips` 在 true 时显示 `food_always`；`FoodCommand` 显示 `can_always_eat=`；`FoodObservable` 未保存该字段（静态绑定非实例真相） | false 时省略该行（克制布局） |
| `eatSeconds` | 默认 `1.6F`，可被组件覆盖；显示 `%.1f` 秒 | 同上（`eat_seconds`） | 同上 | `DomainTooltips` `food_details`；`FoodCommand` `eat_seconds=` | 无 `FOOD` 时省略；`FoodObservable` 未保存 |
| `effects[]` | `FoodProperties.PossibleEffect` 列表，含效果实例与概率；默认通常空，金苹果/河豚/腐肉等有 | 同上（`effects` 列表，`MobEffectInstance` codec） | 同上 | `DomainTooltips` 显示前 2 个名称+概率、超出的 `food_more` 计数；`FoodCommand` 输出全部 `id@prob/duration/amp` | 0 个时首行仍显示 `· 0 种效果`；>2 仅显示计数不展开全部（既有克制布局） |
| `effects[].effect` | `Holder<MobEffect>`、`duration`、`amplifier`、`ambient/visible/showIcon` | 同上 | 同上 | 名称用 `getDescriptionId` 走原版 lang 翻译；概率 `%.1f%%`（非法/非有限 `?`）；命令额外显示 duration ticks 与 amplifier；`ambient/visible/showIcon` 未展示 | 效果名称依赖原版 lang；未在 Elesora 徽章逐项展示等级/时长（避免拥挤） |
| `effects[].probability` | `0..1`，默认 `1.0`（省略即 100%） | 同上（`probability`） | 同上 | `DomainTooltips` 百分比；`FoodCommand` 原始浮点值 | 越界/非有限 -> `?` |
| `usingConvertsTo` | `Optional<ItemStack>`（如蘑菇煲→碗、蜂蜜瓶→玻璃瓶） | 同上（`using_converts_to`） | 同上 | `DomainTooltips` 显示 `food_remainder` + `getHoverName()`；`FoodCommand` 显示 `remainder=<item id>` 或 `none` | 为空时省略该行；只显示名称/物品 id，不把返还物作为已入账库存 |

### 3.2 药水 `DataComponents.POTION_CONTENTS`（`PotionContents`）

生产者：原版酿造/药箭/药水箭袋/喷溅与滞留药水注册、命令 `give` 组件、创造模式或数据包；`PotionContents` 可只含 `customColor`/`customEffects` 而 `potion` 为空。持久化：`PotionContents.CODEC`/`FULL_CODEC` 随 `ItemStack` 组件。同步：原版 `DataComponents.POTION_CONTENTS` 的 `STREAM_CODEC` 随物品栈同步。读取/使用位置：`ContainerView.potion` 读取 `getAllEffects()` 的效果 id 排序后按 `PotionContentRules` 得内容视图；`PotionBinding`/`PotionSpec` 按注册表 `Potion` 的静态效果/spec 生成绑定预测（不读实例 `customEffects/customColor`）；`PotionView.variants` 按注册表 Potion 统计；`DomainTooltips` 读取真实 `POTION_CONTENTS` 的 `getAllEffects()` 计数；`BrewingCommand` 追加真实组件；原版 `PotionContents.addPotionTooltip` 显示效果名称/等级/时长，物品渲染按 `getColor()` 着色；`BindingTooltip.displayEntryOf` 对任何带 `POTION_CONTENTS` 的物品返回 null（不显示静态 binding formula 冒充实例组成）。

| 字段 | 生产者/说明 | 持久化 | 同步 | 当前展示/使用 | 缺失/路径 |
|---|---|---|---|---|---|
| `potion` | `Optional<Holder<Potion>>`，酿造/药水物品设置；可为空（纯自定义） | `PotionContents.CODEC`（`potion`） | `PotionContents.STREAM_CODEC` | 原版 tooltip 通过 `potion.getEffects()` 显示效果；`DomainTooltips` 合并计数；`ContainerView` 用合并效果 id；`BrewingCommand` `stack={potion=...}`；`PotionBinding` 仅静态按 id 查表，不冒充实例 | 为空但 `customEffects` 非空仍有效；`BrewingCommand` 无静态 binding 时只输出 `stack=`；客户端不显示静态 binding |
| `customColor` | `Optional<Integer>`（RGB 24 位；药水渲染 tint） | 同上（`custom_color`） | 同上 | 原版物品图标 tint；`BrewingCommand` `custom_color=#RRGGBB`/`none`；`DomainTooltips` 不额外显示裸颜色行 | 未设置时用效果色；客户端徽章不显示十六进制（避免拥挤，图标已着色） |
| `customEffects`（逐项：effect/duration/amplifier/ambient/visible/showIcon） | `List<MobEffectInstance>`，可添加多个自定义效果/改时长等级 | 同上（`custom_effects`） | 同上 | `getAllEffects()` 合并计入 `DomainTooltips` 的 `potions %s effects`；原版 tooltip 逐项显示名称/等级/时长/属性；`BrewingCommand` 输出 `custom_effects=[id@duration/amplifier]` | Elesora 徽章只显示总效果数，不重复列出明细（原版已显示）；`ambient/visible/showIcon` 不显示 |
| 自定义名称 | 实际为 `DataComponents.CUSTOM_NAME`，不是 `PotionContents` 字段 | ItemStack 组件 | 原版 ItemStack | 原版物品 tooltip/名称渲染 | Elesora 不覆写；未发现独立 `PotionContents.customName` 字段（1.21.1 源码核对） |
| 效果总数（派生） | `getAllEffects()`：`potion` 效果 + `customEffects`，无 buff 时取 custom | 不独立存盘 | 不独立同步 | `DomainTooltips` `elesora.tooltip.domain.potion` 实际计数；`BrewingCommand` `total_effects=` | 无 `POTION_CONTENTS` 不显示药水徽章；空内容显示 `0` |

### 3.3 烟花 `DataComponents.FIREWORKS` / `DataComponents.FIREWORK_EXPLOSION` 与静态 `FireworkSnapshot`

生产者：原版烟花火箭/烟火之星特殊配方、渐变配方、命令/创造/数据包；`Fireworks` 组件在火箭上，`FireworkExplosion` 组件在星上（`FireworkStarFadeRecipe` 修改已有星的 `fadeColors`）。持久化：`Fireworks.CODEC`/`FireworkExplosion.CODEC` 随 `ItemStack` 组件。同步：原版 ItemStack 组件 `STREAM_CODEC`；Elesora 另有**类型级静态** `FireworkSnapshot`：`FireworkServer.snapshot()` 由 `FireworkServer` 从 `FireworkRules`/`PartLedger`/`CompositionStore`/tag 计算（`Fireworks.compute`），登录时 `FireworkServer.sync` 发 `FireworkPayload`，客户端 `FireworkView.accept` 只读保存，`TooltipComponents.onLogout` 清理；客户端不写回。读取/使用位置：`DomainTooltips`（实际 badge 优先，缺失时才显示带“绑定预览”的静态 badge）；`BindingTooltip.onGather`（实际移动/星的前 2 个 `FireworkPalettes` 色块 + more）；`FireworkRenderer`（带实际组件的火箭停用静态粒子；无组件旧火箭仍用静态 snapshot）；`FireworksCommand`（静态 snapshot 摘要 + 本轮追加真实 stack 字段）。

| 字段 | 来源/生产者 | 持久化 | 同步 | 当前展示/使用 | 缺失/路径 |
|---|---|---|---|---|---|
| `FIREWORKS.flightDuration` | 火箭实例组件（原版 `Fireworks`） | `Fireworks.CODEC`（`flight_duration`） | ItemStack 组件 | 原版 tooltip `item.minecraft.firework_rocket.flight`；`FireworksCommand` `stack={flight_duration=}`；Elesora 徽章不重复显示飞行时长 | 无 `FIREWORKS` 时只有星/无实例 |
| `FIREWORKS.explosions`（数量/列表） | 火箭实例组件，可多星多爆炸 | `explosions` 列表 | ItemStack 组件 | `DomainTooltips` 实际徽章显示 `%s 次爆炸`；`BindingTooltip` 取前 2 个色块并显示 `另有 N 次爆炸`；`FireworksCommand` 输出全部 explosions；原版 tooltip 逐 explosion 显示花型与附加信息 | 0 个时实际徽章 `0`；无实际组件才显示静态绑定预览徽章（带图标） |
| `explosion.shape` | 每个 `FireworkExplosion`（`small_ball/large_ball/star/creeper/burst`） | `FireworkExplosion.CODEC` | ItemStack/组件 | 原版 tooltip `shape.getName()`；`FireworksCommand` `shape=<serialized>`；静态 snapshot 的 `shape/rays/layers` 只是类型预览 | 静态预览不替代实际 shape |
| `explosion.colors` | `IntList` RGB 颜色列表（染料组合） | `colors` | 组件 | `FireworkPalettes` 前 2 个 explosion 色块（最多 32 色/块裁剪）+ `ClientFireworkPalette` 窄屏 `+N`；原版 tooltip 颜色名；`FireworksCommand` `#RRGGBB` 列表 | 空颜色不生成色块；默认 RGB 由原版烟花渲染 |
| `explosion.fadeColors` | 渐变颜色列表（渐变配方/命令） | `fade_colors` | 组件 | 同上 `FireworkPalettes` 后半色块 + `›` 分隔；原版 tooltip “Fade to”；命令 `fade=` | 无 fade 时 palette 只画主色 |
| `explosion.hasTrail` | 拖尾标记（trail 材料/命令） | `has_trail` | 组件 | 原版 tooltip `Trail`；命令 `trail=`；`FireworkPattern.of` 用 `spark.trail()` 做漂移（仅在静态 fallback 渲染使用） | Elesora 徽章不额外显示布尔行（原版已显示） |
| `explosion.hasTwinkle` | 闪烁标记（twinkle 材料/命令） | `has_twinkle` | 组件 | 原版 tooltip `Twinkle`；命令 `twinkle=`；静态 fallback `FireworkPattern` 用 `spark.twinkle()` 缩放 | 同上 |
| `FIREWORK_EXPLOSION`（星） | 单个 `FireworkExplosion` 组件 | `FireworkExplosion.CODEC` | ItemStack 组件 | `DomainTooltips` 实际徽章 `1 次爆炸`；`FireworkPalettes`/命令按单星；原版 tooltip 全字段 | 无 `FIREWORK_EXPLOSION` 且无 `FIREWORKS` 时才显示静态预览；纯旧星无组件保持预览 |
| 静态 `FireworkSnapshot`（shape/params/seed/rays/layers/colors/flight/trail/twinkle/tint） | `FireworkServer.snapshot` 由规则/绑定/部分表/染料 tag 计算；`FireworkRulesHolder` 空则空 payload | 不落入物品实例；持久规则在 datapack，快照仅网络载荷/客户端内存 | `FireworkPayload` 登录/命令同步；`FireworkView` 只读 | 仅作为 `elesora.tooltip.domain.firework` 的“绑定预览 N 束 · M 层”和旧渲染 fallback；有实际组件时徽章不再叠加；命令保留静态摘要并另列 `stack=` | 无静态 snapshot 时不显示预览；不将预览当作实际爆炸/颜色账本 |

## 4. 缺失字段、混合内容与布局边界

- **缺失实例字段**：`DomainTooltips` 只在组件非 null 时添加对应徽章；没有 `FOOD` 不生成食物行，没有 `POTION_CONTENTS` 不生成药水行，没有实际烟花组件时不生成实际烟花行，仅当静态 `FireworkView` 有快照且无实际组件时显示带“绑定预览”的图标徽章。`FoodCommand`/`BrewingCommand`/`FireworksCommand` 对缺失组件显式 `stack=none`（或“no potion”），不拿静态 observable/spec/snapshot 冒充实际字段。静态 `FoodObservable`/`PotionSpec`/`FireworkSnapshot` 只作为各自静态绑定摘要保留，不写入组件，也不形成第二真相。
- **混合内容**：带多种食物效果（>2 时首 2 行 + more + 计数）、带返还容器、`canAlwaysEat` 同时出现时按固定顺序增加行；药水基础 `potion` 效果与 `customEffects` 合并计数且原版 tooltip 展开全部效果/属性；烟花火箭多个 `explosions` 时实际徽章显示总数，Shift 色块只取前 2 个并显示 more；同时带 `STRUCTURE`/`HEAT` 等 Elesora 材料组件时它们在 domain 徽章后继续追加（`MATERIAL` 行无图标），不互相覆盖。
- **图标/宽度**：`DomainBadge` 主行（food/potion/actual firework/静态 firework 预览）均携带当前 `stack`，由 `graphics.renderItem` 渲染；非主行的效果/剩余物/更多/材质行不重复画图标。`ClientDomainBadge.getWidth` 受 `min(windowWidth-16, min(164, 20+textWidth))` 限制，文字最多 2 行并以 `…` 截断；`ClientFireworkPalette.getWidth` 受 `min(132, windowWidth-16)` 限制，色块按 `available/7` 截断并显示 `+N`。这些布局未在客户端实际截图验证。
- **无 Shift 行为**：`onGather` 仅当 `detailsVisible()`（Shift 或 `forceDetails`）添加 `DomainTooltips`/`FireworkPalettes`；食物/药水/烟花无静态 `Entry.data/cell` 时 `onTooltip` 提前返回，不挂 `DetailsHint` 点击入口。普通无组件的食物/药水/烟花不显示 Elesora 行是既有紧凑约定；是否要给这些 domain 物品加 hint/详情页属于 UX/设计待确认，不在本切片新增。

## 5. 待执行验收案例（本轮未运行，授权后按字段记录）

统一记录列：`run_id | commit | 世界种子/规则快照/元素表 | 物品真实 NBT/组件（FOOD/POTION_CONTENTS/FIREWORKS/FIREWORK_EXPLOSION/CUSTOM_NAME/IngredientInventory 等） | 来源（合成/酿造/命令/创造/旧档/交易） | 客户端 tooltip（中文/English，普通 vs Shift，窄屏宽度） | 实际渲染图标/色块/截断 | Elesora 只读命令输出 | 预期/实际/未闭合项`。

1. **普通物品（默认字段）**：面包/苹果/熟牛肉（默认 `FOOD`，`canAlwaysEat=false`，1 个效果或无效果）、水瓶/平凡药水、无组件旧 `firework_rocket`/`firework_star`（仅静态预览）。记录是否显示预期行/图标、`can_always_eat` 不显示、普通食物 `stack=` 命令字段、静态烟花预览带真实物品图标且文案明确“绑定预览”。
2. **食物实例字段**：命令给苹果/金苹果/蜂蜜瓶写自定义 `FOOD`：改 `nutrition/saturation/eatSeconds/canAlwaysEat=true/false`、3 个以上效果（含不同 duration/amplifier/probability）、`usingConvertsTo` 有/无；核对 tooltip 行数、首 2 条效果概率与中文名称、`food_more`、`food_always` 仅 true 出现、remainder 名称；核对命令 `stack={...}` 全部字段（effect 概率/时长/等级）且无静态 observable 时仍以 `source=component` 正确显示。
3. **药水实例字段**：普通/splash/lingering 药水（`potion=swiftness/weakness`）、命令加 `custom_color`、`custom_effects`（多个不同 duration/amplifier）、只有 `customEffects` 无 `potion`、带 `CUSTOM_NAME`；核对 tooltip 药水总效果数=base+custom、原版效果行/等级/时长/名称、图标 tint、命令 `stack={potion,custom_color,custom_effects,total_effects}` 与无静态 binding 情况；确认不显示静态 `PotionSpec` 组成/浓度。
4. **烟花实例字段**：单星火箭/多星火箭（2/3+ explosions，含不同 shape、多颜色+褪色、trail/twinkle 开关）与配置 `FIREWORK_EXPLOSION` 的烟火之星；核对实际徽章只出现一次、Shift 色块与 `›`/`+N`、原版飞行时长/花型/颜色/褪色/拖尾/闪烁行、命令 `stack={flight_duration,explosions=[...]}`；确认无静态预览徽章叠加、实际粒子使用原版实例效果且 `FireworkRenderer` 不额外发静态粒子。
5. **缺失字段/旧栈**：无 `FOOD` 的 `apple`（若通过组件移除/旧包）、无 `POTION_CONTENTS` 的 `potion`、无 `FIREWORKS` 的旧火箭、无 `FIREWORK_EXPLOSION` 的旧星；检查不生成对应徽章、不把静态 binding 当实际字段、命令 `stack=none`/旧 `no snapshot` 行为；检查旧存档与创造所得只保留原版可见信息。
6. **混合/边界布局**：食物同时有 3 个效果+remainder+canAlwaysEat、食物同时带 `STRUCTURE`/`HEAT` 组件、药水同时 base+custom effects+自定义名称、火箭 2 个 explosion 每色超 32 色且窄屏 160/240/320 宽度、长中文效果名与英文材质名；检查两行截断带 `…`、色块 `+N`、行高一致、无重叠/挤出、图标不渲染数量/耐久装饰。
7. **语言与命令**：客户端切换 `zh_cn`/`en_us` 逐条核对 `food_always`、`food_details`、`food_effect`、`food_more`、`food_remainder`、`potion`、`firework_actual`、`firework`、`firework.more`、结构/热键；运行 `/elesora inspect food|brewing|fireworks` 对普通/实例/缺失/混合栈截图与文本比对；`/reload` 后静态快照重同步确认无客户端写回。
8. **协议边界回归**：确认本轮未改烹饪/食用、酿造/倾倒、烟花发射/制作/组件写入；带 `INGREDIENT_INVENTORY` 的受管食物/药水/烟花 tooltip 仍显示库存行并阻断食用/发射提示；`FireworkRenderer` 对带实际组件火箭停用静态粒子的行为未回退。

## 6. 覆盖登记

- scope：`n07-food-potion-firework-display-audit`，登记文件见 `docs/AUDIT_COVERAGE.tsv`（文档、相关系统/设计文档、展示/命令/绑定/组件/网络/测试源码、语言与相关数据文件）。
- 静态核对：本地 1.21.1 `client.jar`/NeoForge sources 核对 `FoodProperties`、`PotionContents`、`Fireworks`、`FireworkExplosion` 的字段/codec/stream codec/tooltip 行为；当前仓库 `DomainTooltips`、`ClientDomainBadge`、`BindingTooltip`、`ClientFireworkPalette`、`FireworkPalettes`、`FireworkRenderer`、`FireworkServer`、`FireworkPayload`、`FoodSystem`、`FoodObservable`、`GeneratedSources`、`Food/Brewing/FireworksCommand`、`PotionBinding`/`PotionSpec`/`PotionView`/`ContainerView`、`ElesoraComponents` 与 lang 静态通读。
- 未运行任何测试/客户端/世界；所有待执行案例均未标记通过。
