# ANCHORS：Elesora 可用的原版事实与机制锚点

> 状态：资料整理，面向实现与审查。不是新机制提案。
> 基线：**Minecraft Java 1.21.1 / NeoForge 21.1.211 / Java 21**。
> 资料来源：`minecraft.wiki` 原始页 `?action=raw` + `mc-ai-coding` `get_minecraft_source(version=1.21.1, mapping=mojmap)` 真实反编译源码 + 1.21.1 客户端 jar 内 datapack JSON。
> 使用方式：每一条“锚点”是**世界必须为真的事实**，用于约束 binding 求解；代码里不允许出现具体方块/物品/元素名，也不允许把这些数值硬编码进 Java。

---

## 0. 版本纪律（先读）

当前 `minecraft.wiki` 页面是滚动更新版（许多段落已到 26.x）。**只有标为“1.21.1 exact”的常数可直接作为本模组锚点**；其余 wiki 表格必须回到 1.21.1 源码/jar 复核。

### 1.21.1 明确**不存在 / 不同**的常被引用的新特性

| 特性 | 实际引入版本 | 1.21.1 状态 |
|---|---|---|
| `crafting_transmute` / `crafting_dye` | 1.21.2 / 26.1 | 不存在；1.21.1 只有 7 个 `RecipeType` |
| 数据驱动 `minecraft:brewing` | 26.3 | 不存在；1.21.1 酿造在 `PotionBrewing.java` 硬编码 |
| `cooking_fuel` / `brewing_fuel` 组件 | 26.3 | 不存在；1.21.1 熔炉燃料在 `AbstractFurnaceBlockEntity.getFuel()` 硬编码 |
| `minecraft:consumable` 组件 | 1.21.2 | 不存在；1.21.1 食物时间在 `food.eat_seconds` |
| `data/<ns>/item/*.json` 物品定义 | 1.21.2 | 不存在；1.21.1 物品由 Java 注册 |
| 谓词根键 `type`、移除 `reference` | 26.3 | **反向**：1.21.1 用 `condition`，`reference` 存在 |
| number provider 注册表 / context providers | 26.3 | 不存在；1.21.1 只有 6 种 loot number provider |
| `match_block` / `int_value_check` / `float_value_check` | 26.3 | 原版不存在；若需要只能是 `elesora:` 扩展叶子 |
| 信标光束 2048 | 1.21.5 | 1.21.1 为 1024 |
| 避雷针氧化/铜傀儡/音符盒铜管乐器 | 1.21.9 / 26.1 | 1.21.1 无 |
| `bounce` 振动事件、火焰半径 gamerule 改名 | 26.2 / 1.21.5+ | 1.21.1 无 |
| 仙人掌花、苍白花园、硫磺/冰洞群系 | 1.21.5+ | 1.21.1 无 |
| 漏斗/箱子等 comparator 的 creaking heart 读数 | 1.21.2+ | 1.21.1 无 |

权威源码缓存根：

```
D:\AGSLGame\tools\mc-ai-coding-assistant\cache\decompiled\1.21.1\mojmap\
```

下文 `net/minecraft/...:line` 均相对该根；wiki 链接统一写 `https://minecraft.wiki/w/<Page>?action=raw`。

---

## 1. 总览：DESIGN §16.11 的 24 条机制 → 锚点映射

| # | 原版机制 | Elesora 取值 | 主要来源 |
|---|---|---|---|
| 1 | 配方类型 | 7 种 `RecipeType`，11 种数据驱动 serializer + 13 种 `crafting_special_*` 硬编码 | §3 |
| 2 | 熔炉燃料 | `getFuel()` 硬编码 burn time；我们的能量密度需自建 datapack 规则 | §3.2 |
| 3 | 水/岩浆互作 | 源态决定黑曜石/圆石；下落岩浆→石头；灵魂土+蓝冰→玄武岩 | §2.1 |
| 4 | 铜氧化 | 4 阶段；`64/1125` 基概率；邻域比例平方；打蜡/刮除/雷击 | §2.5 |
| 5 | 火焰蔓延 | 可燃度表；点火公式 `(odds+40+难度×7)/(age+30)` | §2.4 |
| 6 | 硬度/爆炸抗性 | 方块属性进 `block_property` 生成；挖掘工具 tag 进 MaterialKey（当前违规） | §2.10 / §7 |
| 7 | 雪/冰融化冻结 | 亮度阈值 11；冰摩擦 0.98，蓝冰 0.989 | §2.3 |
| 8 | 堆肥 | 0.3/0.5/0.65/0.85/1.0 概率；0–8 级 | §2.6 |
| 9 | 振动系统 | 1–15 频率；红石强度公式；羊毛遮挡 | §5.1 |
| 10 | 光照 | 0–15；内部天光与客户端光照分离 | §2.12 / §5.8 |
| 11 | 音符盒 | `2^((n−12)/12)`；16 乐器；频率 10 振动 | §2.11 / §5.1 |
| 12 | 比较器 | `floor(1 + 平均 fullness × 14)`；2 tick 延迟 | §5.2 |
| 13 | F3 温湿/光照/维度 | 生物群系 `temperature/downfall` 服务端权威 | §5.7 |
| 14 | 天气 | 雨/雷时长分布；灭火；炼药锅积水；湿度 | §5.6 |
| 15 | 食物组件 | nutrition/saturation/eat_seconds/effects/probability | §4.3 |
| 16 | 药水 | `potion_contents` + 硬编码酿造链 | §4.4 |
| 17 | 植物/骨粉 | 骨粉只改概率/速率，不改组成 | §5.13 |
| 18 | 生物掉落 | loot table JSON；装备 8.5% 掉落 | §4.1–4.2 |
| 19 | 附魔/经验/青金石 | 书架 15 上限；cost 公式；种子来自玩家附魔种子 | §4.7 |
| 20 | 雷击/避雷针 | 5 伤害；半径 128 拦截；8 tick 15 级脉冲 | §5.5 |
| 21 | 坠落/铁砧/三叉戟 | 落地伤害 `ceil((fall−3)×multiplier)`；三叉戟重力 −0.05 | §5.10 |
| 22 | 爆炸 | 同一 attenuation 决定伤害与击退 | §5.9 |
| 23 | 火/灵魂火/岩浆 | 伤害 1/2/4 每 tick；亮度 15/10/15 | §5.12 |
| 24 | 红石/信标/潮涌 | 红石 −1/格；信标半径 `10L+10`；潮涌 `16×⌊frame/7⌋` | §5.2–5.4 |

---

## 2. 方块与世界事实

### 2.1 水 + 岩浆：淬冷相变

来源：`net/minecraft/world/level/block/LiquidBlock.java:149-176`、`net/minecraft/world/level/material/LavaFluid.java:192-205`；wiki `Cobblestone`、`Obsidian`、`Basalt`。

- **黑曜石 vs 圆石**由**岩浆方块自身的 source-ness**决定：
  - 扫描岩浆方块四个水平邻居，若存在水：
    - 岩浆是 source → `OBSIDIAN`
    - 岩浆是 flowing → `COBBLESTONE`
  - 水可以是 source 或 flowing。
- **下落岩浆落入水** → `STONE`，播放 `levelEvent 1501`（岩浆遇水嘶声）。
- **玄武岩**：岩浆方块下方为 `SOUL_SOIL`，且水平邻居有 `BLUE_ICE` → `BASALT`，source/flowing 岩浆都适用。
- 黑曜石：硬度 50、爆炸抗性 1200、需钻石镐；玄武岩硬度 1.25、木镐可挖（wiki，稳定）。

**Elesora 用法**：相变产物是**流体状态 + 邻接介质 + 方向**的函数，不是物品名特判。它对应 DESIGN §7/§16.4 的“水+岩浆淬冷锚点”与“铜氧化校准物”同源思想：锚点声明“必须发生”，产物由条件派生。

### 2.2 流体流动与源规则

来源：`WaterFluid.java:90-111,147-156`、`LavaFluid.java:28,138-164,187-189`、`FlowingFluid.java:53-98,116-188,420-436`、`LiquidBlock.java:46-69`；wiki `Water`、`Lava`。

| 属性 | 水 | 岩浆 |
|---|---|---|
| tick delay | 5 gt/格（4 格/秒） | 下界 10 gt，其他 30 gt |
| slopeFindDistance | 4 | 下界 4，其他 2 |
| dropOff | 1（水平最多 7 格） | 下界 1（8 格），其他 2（4 格） |
| 高度 | `level/9`，level 0 = 1.0 | 同 |
| 新 source 条件 | 水平相邻 ≥2 source 且下方固体/source，或 1 水平 + 1 上方 | 默认 `lavaSourceConversion=false` |
| 可被水替换阈值 | — | `MIN_LEVEL_CUTOFF = 0.44444445`（4/9） |

- 流向下坡口加权；`FALLING` 向量 `(0,−6,0)`。
- `sourceNeighborCount >= 3` 触发侧流；`amount - getDropOff` 决定新格量。
- `getOwnHeight = amount/9.0F`；`getLegacyLevel = source ? 0 : 8-min(amount,8)+(falling?8:0)`。

**Elesora 用法**：这是 R1/R5 的教科书锚点——level/amount 是 `n_i` 派生，流动由高度/势差驱动，source 是边界条件。不要写“某气体跑得快”的特判。原版 source 无限生成是开放储库语义；对应 `rules/reservoir.json` 的惰性读取，而非玩家封闭系统。

### 2.3 水浸、冰与雪

来源：wiki `Waterlogging`、`Ice`、`Snow`；`IceBlock.java:51-64`、`FrostedIceBlock.java:21-56`、`SnowLayerBlock.java:27-39,114-119`、`Blocks.java:2172,3574,5733`。

- `waterlogged` 布尔状态：非完整方块与水 source 共享一格；破方块留下水；不可燃、抗爆、免疫冻结；仍可与岩浆生成圆石/黑曜石（不是石头）。
- 冰：source 水、天空可见、邻块光照 <10、至少一个水平相邻非水块 → 可冻结；邻块光照 >11（忽略天光）→ 融化成水；冰摩擦 `0.98`，蓝冰 `0.989`。
- 霜冰：`MAX_AGE=3`，邻居数 ≥4 年龄增长，<2 或 `nextInt(3)==0` 融化；初始 tick 60–120，级联 20–40。
- 雪层 `MAX_HEIGHT=8`，`HEIGHT_IMPASSABLE=5`，光照 >11 融化。

**Elesora 用法**：水浸 = `porosity → CONTENT` 的直接锚点；冰/雪是“光/温度阈值驱动的可逆相变”，阈值进 `rules/phases` 或 `binding/conversion/<id>.json`，不写方块名分支。

### 2.4 火焰蔓延与可燃度

来源：`FireBlock.java:34-35,52-59,155-219,234-257,301-326,315-491`、`BaseFireBlock.java:23,127-137`；wiki `Fire`。

- `MAX_AGE=15`；计划 tick `30 + nextInt(10)` gt；age 增长 `min(15, age + nextInt(3)/2)`。
- 点火度：`(igniteOdds + 40 + difficultyId×7) / (age + 30)`，困难度 0–3；潮湿群系除 2；判定 `nextInt(100+(dy−1)×100) <= odds`；新火 age `min(15, age + nextInt(5)/4)`。
- 可燃度表 `(ignite,burn)`：木板 5/20，原木 5/5，树叶 30/60，羊毛 30/60，地毯 60/20，草/花 60/100，干草 60/20，TNT 15/100，藤蔓 15/100。
- `IGNITE_* = 60/30/15/5`，`BURN_* = 100/60/20/5`；燃尽 base 300（水平）/250（上下），潮湿群系 −50。
- 雨灭火概率 `0.2 + 0.03×age`；age>3 且无相邻可燃块则移除；`#infiniburn_*` 永恒火。
- 岩浆引火：空气 1 格上方 3×1×3 或 2 格上方 5×1×5，需要可燃邻居，受 `doFireTick` 控制。

**Elesora 用法**：可燃性 = 低活化能 + 高焓释放；odds 是动力学参数，不是“木头会烧”的 `if`；age 依赖衰减是势差衰减，不是特例。

### 2.5 铜氧化：校准物

来源：`ChangeOverTimeBlock.java:10,17-55`、`WeatheringCopper.java:13-44,77-86`、`LightningBolt.java:188-214`；wiki `Block_of_Copper`。

- 四阶段：`UNAFFECTED → EXPOSED → WEATHERED → OXIDIZED`，14 个方块家族有完整 next/prev 映射。
- 每随机 tick 基础概率 `0.05688889F = 64/1125`。
- 邻域扫描 Manhattan 半径 4：
  - 更低阶段邻居 → 本 tick 不氧化；
  - `moreAged` = 更高阶段数，`same` = 同级数；
  - `ratio = (moreAged+1)/(moreAged+same+1)`；
  - `p = ratio² × chanceModifier`；
  - `chanceModifier = 0.75` 对 UNAFFECTED，否则 `1.0`。
- 蜂蜡 → waxed，停止氧化；斧 → 去蜡或回退一级。
- 雷击：被击方块直接回到第一阶段；再做 `nextInt(3)+3`（3–5）次随机游走，每次 `nextInt(8)+1`（1–8）步回退邻居；避雷针把雷导向其后方块。

**Elesora 用法**：这是 DESIGN §16.16 指定的“允许但缓慢且可逆”校准物。把 `64/1125`、`ratio²`、`0.75`、半径 4 写进 `rules/kinetics` / `rules/ambient` 作为速率常数与邻域权重；雷击是 external energy pulse，不是物品特判。

### 2.6 堆肥

来源：`ComposterBlock.java:47-73,69-175,271-315`；wiki `Composter`。

- 等级 0–7，`READY=8`，比较器 0–8。
- 概率桶：`0.3`（叶、树苗、种子、海带）、`0.5`（干海带块、高草、仙人掌、甘蔗、藤蔓）、`0.65`（南瓜、西瓜、苹果、胡萝卜、小麦、蘑菇、花）、`0.85`（干草、蘑菇块、下界疣块、面包、饼干）、`1.0`（蛋糕、南瓜派）。
- level 0 时只要 chance>0 必成功；否则 `nextDouble() < chance`；level 7 后 20 gt 变 READY。
- 输出骨粉；平均所需物品 `y = 1 + 6/x`。

**Elesora 用法**：生物质分解概率 = kinetics 锚点；概率走 number provider，物品到概率的映射走 `binding/conversion/<id>.json`，不写物品名表在代码里。

### 2.7 耕地湿度

来源：`FarmBlock.java:33-35,85-129`；wiki `Farmland`。

- `MAX_MOISTURE=7`；`isNearWater` 扫 `[-4,4]×[0,1]×[-4,4]`，水 ≤4 格水平（含对角），同层或上一层。
- 雨天补水；有水利即 `0→7`；无水利每随机 tick `−1`；无维持/无作物会退化泥土。
- 踩踏：`random.nextFloat() < fallDistance − 0.5`，且实体 `bbWidth² × bbHeight > 0.512`。

**Elesora 用法**：湿度是外部水势的派生状态，不是作物身份；`cell.moisture` 是 view。打湿方块推广（`ContentCapacity`/`Porosity`）应与此同构。

### 2.8 重力方块、摩擦与弹性

来源：wiki `Falling_Block`、`Slime_Block`、`Honey_Block`、`Soul_Sand`；`Blocks.java:2241,3382,6413`。

- 下落实体：重力 `−0.04`，阻力 `0.98`；沙/砾石/铁砧/点状滴石/脚手架可落；混凝土粉末遇水变混凝土；600 tick 自毁。
- 默认摩擦 `0.6`，`speedFactor=1.0`；冰 `0.98`，蓝冰 `0.989`，粘液块 `0.8`，灵魂沙/蜂蜜 `speedFactor=0.4`，蜂蜜 `jumpFactor=0.5`。
- 粘液块：行走约 1.359 m/s，弹跳高度随下落速度衰减，最大约 57.625 格，弹跳发振动频率 2；1.21.1 潜行不取消摔落伤害（1.21.2 修复）。

**Elesora 用法**：`GRANULAR = density↑ ∧ cohesion↓` → 重力塌落是机械输运；`LUBRICANT/ADHESIVE/RESILIENT` 只是轴模式，不能按物品名判断。

### 2.9 声音/振动与羊毛遮挡

来源：`VibrationSystem.java:35-120`、`GameEventTags.java:8-12`、`SculkSensorBlock.java:45-46,91`、`CalibratedSculkSensorBlockEntity.java:31`；wiki `Vibration`。

- 频率 1–15（1.21.1 exact）：
  - 1 `step/swim/flap`
  - 2 `projectile_land/hit_ground/splash`
  - 3 `item_interact_finish/projectile_shoot/instrument_play`
  - 4 `entity_action/elytra_glide/unequip`
  - 5 `entity_dismount/equip`
  - 6 `entity_interact/shear/entity_mount`
  - 7 `entity_damage`
  - 8 `drink/eat`
  - 9 `container_close/block_close/block_deactivate/block_detach`
  - 10 `container_open/block_open/block_activate/block_attach/prime_fuse/note_block_play`
  - 11 `block_change`
  - 12 `block_destroy/fluid_pickup`
  - 13 `block_place/fluid_place`
  - 14 `entity_place/lightning_strike/teleport`
  - 15 `entity_die/explode`
- 红纸强度：`max(1, 15 − floor((15/range) × distance))`；普通 sculk sensor range 8，校准 range 16。
- 羊毛/地毯遮挡：连接方块中心的射线经过羊毛即遮蔽；潜行抑制频率 1–3。
- sculk sensor 激活 30 tick、冷却 10 tick；校准 10 tick 激活 + 10 tick 冷却，可按频率过滤。
- warden 监听距离源码 `GAME_EVENT_LISTENER_RANGE=16`（wiki 写 15 有效卵形，以源码为准）；anger 默认 35，投射物 10，受击 +20，阈值 80，上限 150，衰减 1/s。

**Elesora 用法**：频率 1–15 是现成的“能量释放事件 → 整数轴”；羊毛既遮声又隔热，正好支持 DESIGN §16.5 的“隔音=隔热”一致性；不要把羊毛写进代码，用 `acoustic/porosity` 贡献。

### 2.10 音符盒

来源：`NoteBlock.java:40,54-62,123-134,151-152`；wiki `Note_Block`。

- 25 音级 0–24（两八度，F♯3–F♯5）；音高 `2^((note−12)/12)`；循环递增；音量 3.0；粒子颜色 `note/24`。
- 乐器由上方方块（若 `worksAboveNoteBlock`，如头颅）或下方方块决定；1.21.1 有 16 类（竖琴/低音/军鼓/踩镲/底鼓/钟/长笛/风铃/吉他/木琴/铁木琴/牛铃/迪吉里杜管/比特/班卓琴/slingshot + 生物头颅）；铜乐器是 26.1，1.21.1 铜下方仍是竖琴。
- 可听半径：玩家 48、warden/allay 16、sculk sensor 8；发 `note_block_play` 振动频率 10。

**Elesora 用法**：音高是对数频率比 = 纯 ratio 原语；乐器由邻接材质决定 = “表现是计算下游”的范例；可作为 reaction signature `(instrument, pitch)` 的现成协议。

### 2.11 光照与内部天光

来源：wiki `Light`、`Light_(block)`；`Blocks.java` 发光块。

- 0–15；block light 曼哈顿每格 −1；sky light 暴露 15，垂直穿过透明块不衰减，水平/向上衰减，滤光块（水、冰、树叶、岩浆、蜂蜜等）−1；客户端光 = `max(sky, block)`。
- 内部天光：正午晴 15，雨/雪 12，雷 10（刷怪按 5），午夜 4；敌对生物需内部天光 ≤7 且方块光 0；被动生物需方块光 ≥9。
- 光源（1.21.1）：萤石/海晶灯/信标/潮涌/火/岩浆 15，火把/末地杆 14，熔炉 13，红石火把/附魔台 7；`light` 方块 0–15，水浸，创造/命令。
- 一天 24000 tick（20 分钟）。

**Elesora 用法**：必须区分**存储光场**、**派生内部天光（时间/天气）**、**客户端渲染亮度**；这与 R1（派生量不存）完全一致。发光强度 = energy 硬约束，透明度 = opacity/porosity 派生。

---

## 3. 配方、硬编码机制与数据格式

### 3.1 配方类型（1.21.1 exact）

来源：`RecipeType.java:8-14`、`RecipeSerializer.java:10-48`；wiki `Recipe_(Java_Edition)?action=raw`。

- **7 个 `RecipeType`**：`crafting`、`smelting`、`blasting`、`smoking`、`campfire_cooking`、`stonecutting`、`smithing`。
- `smithing_transform` / `smithing_trim` 是共享 `smithing` type 的 serializer，不是独立 type。
- 数据驱动 serializer：
  - `crafting_shaped`、`crafting_shapeless`
  - `smelting`（默认 200 tick）、`blasting`（100）、`smoking`（100）、`campfire_cooking`（100）
  - `stonecutting`、`smithing_transform`、`smithing_trim`、`crafting_decorated_pot`
- **`crafting_special_*` 共 13 个**：`armordye`、`bookcloning`、`mapcloning`、`mapextending`、`firework_rocket`、`firework_star`、`firework_star_fade`、`tippedarrow`、`bannerduplicate`、`shielddecoration`、`shulkerboxcoloring`、`suspiciousstew`、`repairitem`。它们由 Java `CustomRecipe.matches/assemble` 手写逻辑，不可当普通组成约束来源。
- 1.21.1 ingredient 仅 item id / `#tag` / id 数组；1.21.2 才有 predicate-like ingredient。
- 无 `brewing`、无 `crafting_transmute`、无 `crafting_dye`。

**Elesora 用法**：`crafting_shaped/shapeless` 是组成不变的拓扑操作；`smelting/blasting/smoking/campfire_cooking` 允许挥发损失（开放边界）；`stonecutting` 按比例缩放；`smithing` 为固相重排；`crafting_special_*` / anvil / loom / grindstone / cartography 按 opaque 处理，除非另做 adapter。

### 3.2 熔炉燃料硬编码

来源：`AbstractFurnaceBlockEntity.java:62-63,118-120,122-190,192-217,251-314,347-349,358-374`。

- `BURN_TIME_STANDARD = 200`，`BURN_COOL_SPEED = 2`。
- `getFuel()` 字面量 map（部分）：
  - lava bucket 20000
  - coal block 16000
  - blaze rod 2400
  - coal / charcoal 1600
  - logs/planks/stairs/doors 300
  - slabs 150
  - wool/stick/saplings/bowls 100
  - carpets 67
  - dried kelp block 4001
  - bamboo/scaffolding 50
  - boats 1200
  - signs 200
  - hanging signs 800
- tag 条目受 `ItemTags.NON_FLAMMABLE_WOOD` 排除；`/reload` 通过 `ReloadableServerResources.updateRegistryTags()` 失效缓存。
- NBT：`BurnTime/CookTime/CookTimeTotal/RecipesUsed`。

**Elesora 用法**：burn time = 化学能释放排序约束。1.21.1 没有 `cooking_fuel` 组件；必须自建 `rules/thermo` 或 `binding/contribution__fuel` datapack 等价表，并做版本哈希校验，不能复制 Java 常量到代码。

### 3.3 酿造硬编码

来源：`PotionBrewing.java:17,73-131,133-191,230-235`；wiki `Brewing`、`Potion`。

- `BREWING_TIME_SECONDS = 20`；烈焰粉 1 份支持 20 次酿造。
- 容器：`potion / splash_potion / lingering_potion`。
- 容器混合：
  - `potion + gunpowder → splash_potion`
  - `splash_potion + dragon_breath → lingering_potion`
- 水基：`water + glowstone → thick`，`water + redstone → mundane`，`water + nether_wart → awkward`。
- `addStartMix(item, potion)` 展开为两条：`water+item→mundane` 与 `awkward+item→potion`。
- 起始剂（1.21.1）：breeze_rod→wind_charged，slime_block→oozing，stone→infested，cobweb→weaving，magma_cream→fire_resistance，rabbit_foot→leaping，sugar→swiftness，glistering_melon→healing，spider_eye→poison，ghast_tear→regeneration，blaze_powder→strength，fermented_spider_eye→weakness。
- 延时（redstone）：夜视、抗火、跳跃、缓慢、海龟、迅捷、水下呼吸、中毒、再生、力量、虚弱、缓降 → `long_*`。
- 强化（glowstone）：跳跃/缓慢/海龟/迅捷/治疗/中毒/再生/力量 → `strong_*`；瞬间治疗无 trade-off。
- 腐化（fermented spider eye）：夜视↔隐形、跳跃/迅捷→缓慢、治疗→伤害、中毒→伤害；**强化跳跃/迅捷不能腐化为强化缓慢**。
- `awkward + turtle_helmet → turtle_master`（是头盔不是龟壳）。
- 药水时长（JE）：普通 3:00，long 8:00，strong 1:30；regen/poison 0:45→1:30/II 0:22:30；weakness/slowness/slow_falling 1:30→4:00；luck 5:00；healing/harming 瞬间（4♥/8♥每级）。

**Elesora 用法**：药水是 `Formulation(medium+actives+state+responses)` 的 view；酿造链是 `binding/conversion/<id>.json` 的关系约束；效果/颜色由组成派生，不复制 Java mix 表；版本哈希必须包含“1.21.1 硬编码链”标记。

### 3.4 谓词、战利品表、修饰器、数提供器

来源：`LootItemCondition.java:11-14`、`LootItemConditions.java:9-29`、`LootItemFunctions.java:23-68`、`NumberProviders.java:21-26`、`Loot_table`、`Predicate`、`Item_modifier`、`Number_provider`、`Loot_context` wiki raw。

- 1.21.1 谓词根键是 **`condition`**；组合键 `all_of`（`terms`）、`any_of`（`terms`）、`inverted`（`term`）、`reference`（`name`）。
- 1.21.1 条件类型：inverted, any_of, all_of, random_chance, random_chance_with_enchanted_bonus, entity_properties, killed_by_player, entity_scores, block_state_property, match_tool, table_bonus, survives_explosion, damage_source_properties, location_check, weather_check, reference, time_check, value_check, enchantment_active_check。
- 战利品表根：`type`（context，默认 generic）、`pools[]`、`modifier`、`random_sequence`。
  - pool：`rolls`、`bonus_rolls`、`conditions[]`、`modifier`、`entries[]`，每个 roll 独立、有放回抽样。
  - entry 权重：`max(floor(weight + quality×luck), 0)`；默认 `weight=1, quality=0`。
  - 复合 entry（`group/alternatives/sequence/tag[expand=true]`）先展开，再按条件过滤，再加权抽取。
- 1.21.1 number provider：`constant`、`uniform`、`binomial`、`score`、`storage`、`enchantment_level`；**无 gaussian、无 context provider 注册表**。
- item modifier 根为一个 function 或数组；每 function 用 `type` + conditions 列表（1.21.1 里是 `conditions`）。
- loot context 参数：origin, this/attacker/direct_attacker/attacking_player, tool, block_state, block_entity, explosion_radius, damage_source, enchantment level。

**Elesora 用法**：`preds/` 必须完全复用这套语义，只扩展 `elesora:item_id/target_tag/lacks_tag/block_item/match_block` 叶子（`AGENTS.md` §10；代码已注册的类型见 `BUGS.md` X24）；`random_sequence` 是确定性抽样锚点，必须转成 context hash；不要发明选择器语言，也不要把 26.3 的 `type` 键或 context provider 抄进 1.21.1。

### 3.5 标签与ResourceManager覆盖

来源：`TagLoader.java:41-67,82-110`、`TagManager.java:31-42,47,88`、`ReloadableServerResources.java:75-77`；wiki `Data_pack`、`Tag_(Java_Edition)`；NeoForge 1.21.1 datamaps 文档。

- 同一路径**最后加载的包覆盖先前包**。
- tag `replace:false`（默认）追加合并；`replace:true` 完全替换。
- `values` 可为 id、`#tag` 引用、`{id, required:false}`；循环引用加载失败。
- 1.21.1 reload 顺序中 tag 先于 recipe/function/advancement。
- NeoForge datamap 也是 add-not-overwrite + `replace` 语义。

**Elesora 用法**：玩家 datapack 用 `replace:false` 扩展 `#elesora:variant/...`；我们的 JSON 覆盖走栈顶；不要写 `minecraft/` 目标命名空间目录，目标 id 写在 JSON。

---

## 4. 实体、掉落、食物、药水、附魔

### 4.1 生物掉落（1.21.1 jar 实际 JSON）

来源：`minecraft-1.21.1-client.jar → data/minecraft/loot_table/entities/*.json`；wiki `Drops`。

| 生物 | 关键掉落 | 概率/条件 |
|---|---|---|
| zombie |Rotten flesh `uniform[0,2]` + looting | 稀有：iron ingot / carrot / potato，`unenchanted 0.025, base 0.035, per_level 0.01`，`killed_by_player` |
| skeleton | arrow / bone 各 `[0,2]` + looting | 弓/剑不在 loot table，走装备通道 |
| creeper | gunpowder `[0,2]` + looting | 被 skeleton 击杀时掉 `#creeper_drop_music_discs` |
| spider | string `[0,2]` | spider_eye `[−1,1]` + looting，`killed_by_player` |
| enderman | ender_pearl `[0,1]` + looting | — |
| blaze | blaze_rod `[0,1]` + looting | `killed_by_player` |
| ghast | ghast_tear `[0,1]`、gunpowder `[0,2]` | + looting |
| drowned | rotten_flesh `[0,2]` | 稀有 copper ingot `0.11/0.13/0.02`（1.21 变化）；三叉戟/鹦鹉壳走装备通道 |
| wither_skeleton | coal `[−1,1]`、bone `[0,2]` | 头颅 `0.025/0.035/0.01` |
| cow | leather `[0,2]`、beef `[1,3]` | `furnace_smelt` 条件：着火或 `#smelts_loot` 主手 |
| chicken | feather `[0,2]`、chicken `[0,1]` | 同上 |
| rabbit | hide `[0,1]`、rabbit 1 | rabbit_foot `0.1/0.13/0.03` |
| witch | 1–3 次加权：glowstone_dust/sugar/spider_eye/glass_bottle/gunpowder(w=1), stick(w=2) | 另 redstone `[4,8]` |
| guardian | prismarine_shard `[0,2]` | cod/prismarine_crystals/empty 加权；稀有 fishing loot |
| shulker | shell `0.5/0.5625/0.0625` | — |
| warden | sculk_catalyst ×1 | — |
| ender_dragon / villager | 空表 | nether star 是硬编码（wiki MC-149589） |

- 装备通道：被玩家/驯狼击杀时，每个出生携带物 **8.5%** 掉落（JE），每级抢夺 +1%（III → 11.5%）；耐久为 `MaxDamage − randomInt(1 + randomInt(max(MaxDamage−3,1)))`。
- XP 球只在玩家/宠物攻击后 100 tick 内击杀时掉落。

**Elesora 用法**：这些是世界事实/锚点，不是代码常量；落 `binding/anchor__<mob>.json`，用 `preds` 复用 `killed_by_player/on_fire/smelts_loot`；looting 是 context float provider，不要写“+1 物品”分支。

### 4.2 食物组件

来源：`FoodProperties.java:16-29,47-49,74-77,89-113`、`FoodConstants.java:4-32`；wiki `Food` / `Data_component_format`。

- `FoodProperties` 字段：`nutrition:int`、`saturation:float`、`canAlwaysEat:boolean`、`eatSeconds:float`、`usingConvertsTo:Optional<ItemStack>`、`effects:List<PossibleEffect>`。
- codec 键：`nutrition`、`saturation`、`can_always_eat`(false)、`eat_seconds`(默认 **1.6**，正 float)、`using_converts_to`、`effects`([])。
- `eatDurationTicks() = (int)(eatSeconds × 20)`；`Builder.fast()` = `0.8`。
- **saturation 实际值 = `nutrition × modifier × 2.0F`**（wiki 写 saturation:1 是 modifier；存进去是 `2×nutrition×1`）。
- 常量：MAX_FOOD 20、MAX_SATURATION 20、START_SATURATION 5、SATURATION_FLOOR 2.5、EXHAUSTION_DROP 4、HEALTH_TICK_COUNT 80（饱和时 10）、HEAL_LEVEL 18、SPRINT_LEVEL 6、STARVE_LEVEL 0。
- 消耗：攻击 0.1、冲刺 0.1、游泳 0.01、挖矿 0.005、跳跃 0.05、冲刺跳 0.2、治疗 6。
- modifier：poor 0.1、low 0.3、normal 0.6、good 0.8、max 1.0、supernatural 1.2。
- `PossibleEffect`：`effect` + `probability` [0,1]，默认 1.0。
- 1.21.2+ `eat_seconds` 搬到 `minecraft:consumable{consume_seconds}`；**1.21.1 无 Consumable 类**。

**Elesora 用法**：食物是组成 view，不是身份；`nutrition/saturation_modifier/eat_seconds/effects/probability` 进 `binding/contribution/<kind>/<id>.json`；`using_converts_to` 是 `Formulation`/`use_remainder` 的 shell⊕content 原型。

### 4.3 药水内容组件与颜色

来源：`PotionContents.java:32-44,59-77,99-129`。

- record：`potion: Optional<Holder<Potion>>`、`customColor: Optional<Integer>`、`customEffects: List<MobEffectInstance>`。
- codec 支持简写 `"potion_contents": "minecraft:swiftness"`。
- `getAllEffects()` = 基础药水效果 ⊕ customEffects；`is(potion)` 要求无 custom effects。
- 颜色：无 custom_color 时，对**可见**效果按 `amplifier+1` 加权平均 RGB；无效果默认 `-13083194`（tipped arrow 无效果色 `0x385DC6`）。
- 1.21.1 无 `minecraft:consumable`，无 item definition JSON。

**Elesora 用法**：颜色是 view，由效果/组成派生；`custom_color` 是玩家覆盖，允许但不成为第二真相。

### 4.4 喷溅/滞留药水与 tipped arrow

来源：`ThrownPotion.java:32,93-141`、`AreaEffectCloud.java:29-51,124+,305-369`、`Tipped_arrow` wiki。

- 喷溅半径 `SPLASH_RANGE=4.0`；衰减 `1 − sqrt(d²)/4`，直击 1.0；短于 20 tick 的非瞬间效果跳过。
- 滞留云：
  - `TIME_BETWEEN_APPLICATIONS=5` tick
  - `MAX_RADIUS=32`、`MINIMAL_RADIUS=0.5`、`DEFAULT_RADIUS=3.0`、`DEFAULT_WIDTH=6.0`、`HEIGHT=0.5`
  - 默认持续 600 tick，waitTime 20，reapplicationDelay 20
  - 从滞留药水生成：`radius=3.0, radiusOnUse=−0.5, waitTime=10, radiusPerTick=−3/600=−0.005`
  - 效果持续时间 `/4`，保持 amplifier/ambient/visible。
- tipped arrow：8 箭围绕 1 滞留药水 → 8 支；效果时长 = 药水 `/8`；600 tick 静止后失效；无效果色 `0x385DC6`。

**Elesora 用法**：`material × form` 的现成例子；`1/4`、`1/8`、5 tick 节奏是规则标量，进 `rules/gas` / `rules/solver`；粒子/云只读，不写回账本（R6）。

### 4.5 附魔台

来源：`EnchantmentHelper.java:410-433`、`EnchantmentMenu.java:106-109,135-149,194-210`、`EnchantingTableBlock.java:30-43`；wiki `Enchanting_Table`。

- 书架：`BOOKSHELF_OFFSETS` 为 x,z∈[-2,2] 且 |x|=2 或 |z|=2，y∈{0,1}，共 30 个候选；有效最多 **15**；需要 provider tag 与半程 transmitter tag。
- 费用：`power = min(bookshelves,15)`，`enchantability = item.getEnchantmentValue()`
  - `base = nextInt(8)+1 + (power>>1) + nextInt(power+1)`
  - slot0 `max(base/3,1)`，slot1 `base*2/3+1`，slot2 `max(base,power*2)`
- 支付：经验等级 ≥ slot+1 且 ≥ cost；青金石 ≥ slot+1；支付 `slot+1` 级与 `slot+1` 青金石。
- 选择：`level += 1 + nextInt(enchantability/4+1)×2`，相对抖动 ±0.15，加权抽取；额外附魔条件 `nextInt(50) <= level`。
- seed = `player.getEnchantmentSeed()`，每槽 `setSeed(seed+slot)`。

**Elesora 用法**：书架是 world fact（tag 谓词），附魔是确定性哈希采样；cost 标量进 `rules/solver`；附魔是 view 域，不改物质身份。

### 4.6 铁砧

来源：`AnvilMenu.java:33-41` 等；wiki `Anvil`、`Anvil_mechanics`。

- 常量：`MAX_NAME_LENGTH=50`，`COST_BASE=1`、`COST_REPAIR_MATERIAL=1`、`COST_REPAIR_SACRIFICE=2`、`COST_INCOMPATIBLE_PENALTY=1`、`COST_RENAME=1`。
- 材料修复：每单位修复 `min(damage, maxDamage/4)`（25%）。
- 同物修复：`sacrificeRemaining + targetMax×12/100`，成本 +2。
- 附魔合并：同级 → +1，异级 → max，不兼容 +1 惩罚；书成本减半最小 1。
- 堆叠 >1 → 成本强制 40；最终 `clamp(sum,0,INT_MAX)`；仅改名且 cost≥40 → 39；cost≥40 且非创造 → 无输出。
- 修复成本增长：`min(c*2+1, INT_MAX)`（wiki “doubles”是近似）。
- 使用 12% 概率降级；坠落每格 5%。
- 命名：生物桶改名会改里面生物名；命名蛋生成命名生物；`custom_name` 组件。

**Elesora 用法**：纯组件/内容操作；`repair_cost/custom_name/enchantments` 是 `domain__anvil` view；`c*2+1` 与 39/40 是规则标量；`shell ⊕ content` 映射 `use_remainder`/`potion_contents`。

### 4.7 三叉戟与闪电

来源：`TridentItem.java:34-36,44,81,133-148`、`ThrownTrident.java`、`Enchantments.java`；wiki `Trident`。

- 蓄力阈值 10 tick（0.5 s）；基础伤害 8（投射物）/近战 9；攻击速度修正 −2.9；发射速度 2.5；耐久 250。
- 投射物重力 −0.05，阻力 0.99，起始 Y 1.62。
- Channeling：雷雨天 + 天空可见 + 命中实体/避雷针 → 召唤闪电；雷电伤害 5 并点燃。
- Riptide：水中/雨天冲刺，距离 9/15/21 格。
- 溺尸出生携带三叉戟 6.25%；JE 掉落 8.5% + 每级抢夺 1%。

**Elesora 用法**：闪电是 predicate 门控的 external energy pulse（`weather_check` + `canSeeSky` + block tag），三叉戟伤害/耐久是 view 域，不新增引擎分支。

### 4.8 生物桶、刷怪蛋、命名

来源：`MobBucketItem.java:26-63`、`SpawnEggItem.java`；wiki `Bucket`、`Spawn_Egg`。

- 1.21.1 生物桶：pufferfish/salmon/cod/tropical_fish/axolotl/tadpole bucket；无 sulfur_cube_bucket（26.2）。
- 桶中实体数据存 `BUCKET_ENTITY_DATA`；改名桶会改名内部生物。
- 刷怪蛋类型由 `ENTITY_DATA` 覆盖默认；命名蛋生成命名生物，但不阻止消失（不同于 name tag）。
- 特殊名：`Toast` 兔子、`Dinnerbone/Grumm` 倒置、`Johnny` 卫道士、`jeb_` 羊。
- `custom_name`（显示名）vs `item_name`（类型名）；命名物品不可堆叠。

**Elesora 用法**：`bucket of mob` = `shell(bucket) ⊕ content(entity)`；名字是 view，`preds/reference` 可表达特殊名→行为关系，代码不写 `if(name.equals("Toast"))`。

---

## 5. 红石、环境与能量

### 5.1 振动（精确表）

来源：`VibrationSystem.java:35-120`、`GameEventTags.java:8-12`。见 §2.9 表。补充：

- `DEFAULT_VIBRATION_FREQUENCY = 0`；`resonate_1..15` 映射到自身频率。
- 红纸强度 `max(1, 15 − floor((15/range)×dist))`，range 8（普通）/16（校准）。
- GameEvent 默认 notification radius 16；JUKEBOX 10、SHRIEK 32。

**Elesora 用法**：`energy` 轴可直接映射到频率 1–15；`note_block_play=10` 使乐器/音高成为可校准签名；潜行与羊毛是 source/propagation 抑制谓词。

### 5.2 比较器

来源：`ComparatorBlock.java:47-107`；wiki `Comparator`。

- 延迟 2 tick。
- compare：`output = rear × [left≤rear ∧ right≤rear]`
- subtract：`output = max(rear − max(left,right), 0)`
- 容器 fullness：`floor(1 + (Σ(slot count / max stack size) / slot count) × 14)`；空 0，满 15。
- 其他读数：蜂巢 0–5、蛋糕每片 2（满 14）、炼药锅 0/1/2/3（岩浆恒 3）、堆肥 0–8、讲台 `floor(1+((page−1)/(pages−1))×14)`、重生锚 0/3/7/11/15、物品展示框 1–8、唱片机 1–15、铜灯 15/0。

**Elesora 用法**：只读模拟传感器；`floor(1+avgFullness×14)` 是通用投影，不按方块名分支。

### 5.3 红石粉

来源：wiki `Redstone_Dust`。

- 0–15，每格 −1，最大 15；强/弱供电区分；中继器放大。
- 可上下连接一格，但中间导体会切断。

**Elesora 用法**：整数势，固定衰减 1/格，作为离散输运参照，不是气体特例。

### 5.4 信标 / 潮涌 / 末地杆

来源：`BeaconBlockEntity.java:48-60,165,197-252`；wiki `Beacon`、`Conduit`、`End_Rod`。

- 信标：层级 1–4；半径 `level×10+10` = 20/30/40/50；时长 `(9+2×level)×20` tick；每 80 tick 刷新；金字塔 9/34/83/164 块；光束 1024 格（1.21.1）；颜色混合 `C=(1/2ⁿ)(c₀+Σ2^(i−1)cᵢ)`，最低玻璃优先；光照 15。
- 潮涌：框架 16–42 块；半径 `16×floor(frame/7)` = 32/48/64/80/96；效果水下呼吸+夜视+急迫；满框架每 2 秒对 8 格内湿敌对生物造成 4 魔法伤害；光照 15。
- 末地杆：光照 14；下方放音符盒时乐器 hat。

**Elesora 用法**：都是 explicit field sources：半径/时长/强度公式进规则，方块名只用于 tag/谓词。

### 5.5 雷击与避雷针

来源：wiki `Thunderstorm`、`Lightning_Rod`。

- 雷击伤害 5，点燃；普通/困难 2 格内起火；命中 6×12×6 区域实体。
- 概率：雷暴期间每加载区块每 tick `1/100000`。
- 避雷针：JE 半径 128，需最高且见天；重定向后输出 15 级红石脉冲 8 tick；伤害区 6×12×6；1.21.1 无氧化。

**Elesora 用法**：高压外部能量泵；与铜氧化 RESET 组成校准闭环；`electrical` 通道阈值可直接取这些事实。

### 5.6 天气

来源：wiki `Weather`、`Cauldron`。

- 雨开 12000–24000 tick，关 12000–180000；雷开 3600–15600；雷暴概率 1.44%。
- 降雨需要群系温度 ≥0.15 且非干燥；雪 <0.15；雨时正午内部天光 12，雷 10。
- 雨灭火概率 `0.2+0.03×age`；hydrate 耕地；炼药锅按降雪速率 5% 积水。

**Elesora 用法**：天气是服务器全局 flags + timer 分布；降水是 `(temperature, downfall, Y, dimension)` 谓词；雨是燃烧状态的 sink 和水的慢源。

### 5.7 群系气候

来源：`Biome.java:44-49,102-109,335-346,349-365,374-389`；wiki `Biome`。

- codec：`has_precipitation`、`temperature`、`temperature_modifier`、`downfall`；client 只同步 climate + special effects，生成/刷怪设置服务端权威。
- 高度修正：Y>80 时 `temperature -= (noise×8 + Y−80)×0.05/40` = −0.00125/格（1/800）。
- 代表值（温度/降雨）：沙漠/恶地/ savanna 2.0/0.0；丛林 0.95/0.9；蘑菇岛 0.9/1.0；沼泽 0.8/0.9；平原/海滩 0.8/0.4；森林 0.7/0.8；针叶林 0.25/0.8；雪原针叶林 −0.5/0.4；冻洋/冻河 −0.7~0.0；下界 2.0/0.0；末地 0.5/0.5。
- 降水阈值 0.15；湿润群系 downfall>0.85（火焰燃尽加速）。

**Elesora 用法**：gameplay 必须读服务端 Holder，不从客户端颜色反推；温度/湿度是边界条件源，进 `rules/ambient` / `binding/atmosphere/<id>.json`。

### 5.8 维度效应

来源：wiki `Dimension_type?action=raw`（注意页面当前版已拆分 `skybox/attributes`，只取 1.21.1 字段）。

| 维度 | coordinate_scale | ambient_light | skylight | ceiling | logical_height | block_light_limit | infiniburn |
|---|---|---|---|---|---|---|---|
| overworld | 1 | 0 | true | false | 384 | 0 | `#infiniburn_overworld` |
| nether | 8 | 0.1 | false | true | 128 | 15 | `#infiniburn_nether` |
| end | 1 | 0.25 | true | false | 256 | 0 | `#infiniburn_end` |

**Elesora 用法**：维度是一组物理常数；下界无天光 → 内部天光恒 0，末地固定时间无天气。不要按维度名写反应分支，按这些字段做投影。

### 5.9 爆炸

来源：`Explosion.java:233,245-271`、`ExplosionDamageCalculator.java:27-32`。

- `r2 = radius×2`，`d = distance/r2`，有效当 `d≤1`。
- `a = (1−d)×seenPercent×knockbackMultiplier`
- 伤害 `= (a²+a)/2×7×r2 + 1`
- 击退：单位方向 `× a × (1−knockbackResistance)` 加到 `deltaMovement`
- 方块破坏射线：16³ 方向，`power = radius×(0.7+rand×0.6)`，步长 0.225。

**Elesora 用法**：爆炸 = 径向冲量；伤害与击退同源于 attenuation；抗性作为独立乘性谓词。

### 5.10 坠落 / 铁砧 / 三叉戟动能

来源：`LivingEntity.java:1541-1567`；wiki `Anvil`、`Trident`。

- 坠落伤害 `ceil((fallDistance − safeFallDistance) × multiplier)`；默认安全距离 3，乘子 1。
- 铁砧坠落每格 2 伤害，上限 40；头盔减 25%。
- 三叉戟重力 −0.05、阻力 0.99、发射速度 2.5、起始 Y 1.62。

**Elesora 用法**：动能是速度派生，不是存储 flag；`kinetic` 通道用这些固定积分器做参考。

### 5.11 热源强度分层

来源：wiki `Fire`、`Campfire`、`Soul_Campfire`、`Lava`、`FireBlock.java`。

| 源 | 光照 | 伤害 | 关键行为 |
|---|---|---|---|
| 火 | 15 | 1/tick（免疫→1/2s） | 雨灭 20–65%；`infiniburn` 永恒 |
| 灵魂火 | 10 | 2/半秒 | 青色 |
| 营火 | 15 | 1/tick | 烹饪 600 tick；雨不灭；安抚 5 格内蜜蜂 |
| 灵魂营火 | 10 | 2/tick | 不解冻冰；驱赶 8 格内猪灵 |
| 岩浆 | 15 | 4/tick + 火 300 tick | 下落减半、水平速 −50%、垂直 −20% |

**Elesora 用法**：热是派生标量，亮度与热不等价；`thermal` 通道阈值直接取这些事实。

### 5.12 仙人掌 / 甘蔗 / 骨粉

来源：wiki `Cactus`、`Sugar_Cane`、`Bone_Meal`。

- 二者每 **16 random tick** 长 1 格，最大高 3；忽略光照；JE 骨粉无效。
- 甘蔗需要水平相邻水（含水方块/霜冰亦可），水移除则连根拔起。
- 骨粉：小麦/胡萝卜/土豆 +2–5 阶段；甜菜 75% +1；竹子 +1–2；树苗 45%/阶段；蘑菇 40%；草地 15×15×15 生成植被；仙人掌/甘蔗/藤蔓/下界疣无效；发振动频率 3。

**Elesora 用法**：骨粉是催化剂，只改概率/速率，不给组成；这是“催化 = 机理涌现结果”的现成锚点。

### 5.13 蜂巢与蜂蜜

来源：wiki `Beehive`、`Beehive/Usage`。

- `honey_level` 0–5，最多 3 只蜜蜂；带蜜蜜蜂进出使等级 +1，1% 概率 +2。
- 玻璃瓶取蜜瓶；剪刀取 3 蜂巢；等级归 0。
- 营火在下方 ≤5 格且烟路畅通可安抚；比较器输出 0–5；进出发 `block_change` 振动频率 11。

**Elesora 用法**：离散累积量 + agent 生产 + view（瓶/块/梳）；comparator 是读接口。

---

## 6. 源码常量速查

| 类 | 关键行 | 常量/公式 |
|---|---|---|
| `ChangeOverTimeBlock` | 10,17-18,25-55 | 半径 4；64/1125；ratio²；0.75 |
| `WeatheringCopper` | 13-44,77-86 | 四阶段；14 家族 next/prev |
| `AbstractFurnaceBlockEntity` | 62-63,122-190 | 200；燃料表 |
| `PotionBrewing` | 17,133-191,230-235 | 20s；全部 mix |
| `ComposterBlock` | 47-73,69-175 | 0.3/0.5/0.65/0.85/1.0；0–8 |
| `FarmBlock` | 33-35,85-129 | moisture 7；半径 4；踩踏公式 |
| `FireBlock` | 34-35,52-59,190-219 | age 15；点火公式；可燃表 |
| `LiquidBlock` | 46-69,149-176 | level；水岩浆产物 |
| `FlowingFluid` | 53-98,116-188,420-436 | 高度 amount/9；3 source 规则 |
| `IceBlock` | 51-64 | 亮度 >11 融化 |
| `FrostedIceBlock` | 21-56 | age 3；邻居 4/2 |
| `NoteBlock` | 40,123-134 | `2^((n-12)/12)` |
| `VibrationSystem` | 35-120 | 频率表；红纸公式 |
| `ComparatorBlock` | 47-107 | 2 tick；fullness 公式 |
| `BeaconBlockEntity` | 48-60,165,197-252 | 半径 10L+10；时长 (9+2L)×20 |
| `Explosion` | 233,245-271 | attenuation 与伤害/击退 |
| `LivingEntity` | 1541-1567 | 坠落伤害 |
| `FoodProperties` | 16-29,47-49 | nutrition/saturation/eat_seconds |
| `FoodConstants` | 4-32 | ×2 saturation；消耗常量 |
| `PotionContents` | 32-44,99-129 | 效果合成/颜色 |
| `AreaEffectCloud` | 29-51,124+ | 5 tick；/4 时长；半径常量 |
| `ThrownPotion` | 32,93-141 | splash 4；滞留云参数 |
| `EnchantmentHelper` | 410-433 | cost 公式 |
| `EnchantmentMenu` | 106-149,194-210 | 支付/种子 |
| `AnvilMenu` | 33-41 等 | c×2+1；39/40 |
| `LootItemConditions` | 9-29 | 1.21.1 谓词清单 |
| `NumberProviders` | 21-26 | 6 种 provider |
| `TagLoader` | 41-67,82-110 | replace/append |
| `ItemEntity` | 39-41,174-188 | 6000 tick 消失 |

---

## 7. Elesora 落地映射与禁止清单

### 7.1 必须进入 datapack 的锚点

- `preds/<id>.json`：复用 1.21.1 `condition + all_of/any_of/inverted/reference`；扩展叶子只允许 `elesora:item_id/target_tag/lacks_tag/block_item/match_block`（`AGENTS.md` §10）。
- `rules/thermodynamics.json`：燃料 burn time → energy 排序；热源伤害/亮度分层。
- `rules/kinetics.json`：铜氧化 `64/1125/ratio²/0.75`、堆肥概率、火焰 odds、燃烧概率。
- `rules/fluid.json` + `rules/thermodynamics.json`：水/岩浆 level/9、source 规则、冰/雪亮度阈值、相变产物条件。
- `rules/ambient.json`：群系温度/降雨、维度常数、天气 timer。
- `rules/solver.json`：附魔/铁砧/比较器/爆炸等公式标量；阶段顺序。
- `binding/<type>/<id>.json`：anchor、projection、conversion、contribution、variant、domain 等每目标规则（`<type>` 是 `binding/` 下的子目录）。
- `binding/generated/<source>.json`：原版注册表派生事实（方块属性、燃料、掉落、效果表）只做 replace/补充。

> **约束，不是答案**：本节的数值是 prior / constraint / 排序依据，不是“最终组成”。`AGENTS.md §11.12` 禁止数据给出 `formula`/元素计数；允许复制的只是“世界事实的度量”（burn time、概率、阈值、公式标量），且必须作为约束参与求解。不得把原版硬编码的燃料表、酿造链、loot 整表当作配方或组成答案抄进 `data/elesora/**`；等价表只能标 `generated/` + 版本哈希，做 replace/补充并对未知项 WARN。

### 7.2 不能做的事

- 把上述数值硬编码进 Java（只有 decoder/算法可以进代码）。
- 把 wiki 当前版（26.x）机制当 1.21.1 锚点：尤其 `crafting_transmute/dye`、数据驱动酿造、`condition→type`、context provider、gaussian loot provider、`match_block` 原生谓词、1.21.5+ 信标光束与火焰 gamerule。
- 在代码里写 `if (block == WATER/LAVA/COPPER/...)`；所有具体目标进 JSON/target id。
- 用客户端群系颜色/光照反推 gameplay；gameplay 读服务端 Holder/SavedData。
- 把粒子/云/渲染状态写回账本（R6）。

### 7.3 仍属开放问题

- anvil/loom/grindstone/cartography 没有 recipe system，是否做 adapter 还是 opaque（DESIGN §16.3）。
- 1.21.1 熔炉/酿造等价表的版本校验与 `/reload` 行为。
- ~~worldgen 读取元素表的时序~~ → 已定（`DECISIONS.md` WG1）：元素表在 worldgen 前生成/读取，两者用同一份快照。
- 气体 `AreaEffectCloud` 桥接、atmosphere 从模型 A 到 B 的升级条件。
- 规范 ID、元抽象、研究点货币、真实流体等仍 deferred（见 AGENTS.md §9 / DESIGN.md §12–13）。

---

## 8. 资料来源索引

### Wiki（raw）

```
https://minecraft.wiki/w/Water?action=raw
https://minecraft.wiki/w/Lava?action=raw
https://minecraft.wiki/w/Waterlogging?action=raw
https://minecraft.wiki/w/Ice?action=raw
https://minecraft.wiki/w/Snow?action=raw
https://minecraft.wiki/w/Fire?action=raw
https://minecraft.wiki/w/Block_of_Copper?action=raw
https://minecraft.wiki/w/Composter?action=raw
https://minecraft.wiki/w/Farmland?action=raw
https://minecraft.wiki/w/Falling_Block?action=raw
https://minecraft.wiki/w/Vibration?action=raw
https://minecraft.wiki/w/Note_Block?action=raw
https://minecraft.wiki/w/Light?action=raw
https://minecraft.wiki/w/Recipe_(Java_Edition)?action=raw
https://minecraft.wiki/w/Data_pack?action=raw
https://minecraft.wiki/w/Tag_(Java_Edition)?action=raw
https://minecraft.wiki/w/Predicate?action=raw
https://minecraft.wiki/w/Item_modifier?action=raw
https://minecraft.wiki/w/Number_provider?action=raw
https://minecraft.wiki/w/Loot_table?action=raw
https://minecraft.wiki/w/Loot_context?action=raw
https://minecraft.wiki/w/Data_component_format?action=raw
https://minecraft.wiki/w/Drops?action=raw
https://minecraft.wiki/w/Food?action=raw
https://minecraft.wiki/w/Brewing?action=raw
https://minecraft.wiki/w/Potion?action=raw
https://minecraft.wiki/w/Tipped_Arrow?action=raw
https://minecraft.wiki/w/Enchanting_Table?action=raw
https://minecraft.wiki/w/Anvil?action=raw
https://minecraft.wiki/w/Anvil_mechanics?action=raw
https://minecraft.wiki/w/Trident?action=raw
https://minecraft.wiki/w/Bucket?action=raw
https://minecraft.wiki/w/Spawn_Egg?action=raw
https://minecraft.wiki/w/Comparator?action=raw
https://minecraft.wiki/w/Redstone_Dust?action=raw
https://minecraft.wiki/w/Beacon?action=raw
https://minecraft.wiki/w/Conduit?action=raw
https://minecraft.wiki/w/End_Rod?action=raw
https://minecraft.wiki/w/Thunderstorm?action=raw
https://minecraft.wiki/w/Lightning_Rod?action=raw
https://minecraft.wiki/w/Weather?action=raw
https://minecraft.wiki/w/Cauldron?action=raw
https://minecraft.wiki/w/Biome?action=raw
https://minecraft.wiki/w/Dimension_type?action=raw
https://minecraft.wiki/w/Explosion?action=raw (behavior overview)
https://minecraft.wiki/w/Cactus?action=raw
https://minecraft.wiki/w/Sugar_Cane?action=raw
https://minecraft.wiki/w/Bone_Meal?action=raw
https://minecraft.wiki/w/Beehive?action=raw
```

### 反编译源码（via `mc-ai-coding` `get_minecraft_source`, 1.21.1 mojmap）

```
net/minecraft/world/level/block/LiquidBlock.java
net/minecraft/world/level/material/FlowingFluid.java
net/minecraft/world/level/material/WaterFluid.java
net/minecraft/world/level/material/LavaFluid.java
net/minecraft/world/level/block/ChangeOverTimeBlock.java
net/minecraft/world/level/block/WeatheringCopper.java
net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity.java
net/minecraft/world/item/alchemy/PotionBrewing.java
net/minecraft/world/level/block/ComposterBlock.java
net/minecraft/world/level/block/FarmBlock.java
net/minecraft/world/level/block/FireBlock.java
net/minecraft/world/level/block/IceBlock.java
net/minecraft/world/level/block/FrostedIceBlock.java
net/minecraft/world/level/block/SnowLayerBlock.java
net/minecraft/world/level/block/NoteBlock.java
net/minecraft/world/level/gameevent/vibrations/VibrationSystem.java
net/minecraft/world/level/block/ComparatorBlock.java
net/minecraft/world/level/block/entity/BeaconBlockEntity.java
net/minecraft/world/level/Explosion.java
net/minecraft/world/level/ExplosionDamageCalculator.java
net/minecraft/world/entity/LivingEntity.java
net/minecraft/world/item/alchemy/PotionContents.java
net/minecraft/world/food/FoodProperties.java
net/minecraft/world/food/FoodConstants.java
net/minecraft/world/entity/AreaEffectCloud.java
net/minecraft/world/item/ThrownPotion.java
net/minecraft/world/item/enchantment/EnchantmentHelper.java
net/minecraft/world/inventory/EnchantmentMenu.java
net/minecraft/world/level/block/EnchantingTableBlock.java
net/minecraft/world/inventory/AnvilMenu.java
net/minecraft/world/item/TridentItem.java
net/minecraft/world/entity/projectile/ThrownTrident.java
net/minecraft/world/level/storage/loot/predicates/LootItemCondition.java
net/minecraft/world/level/storage/loot/predicates/LootItemConditions.java
net/minecraft/world/level/storage/loot/functions/LootItemFunctions.java
net/minecraft/world/level/storage/loot/providers/number/NumberProviders.java
net/minecraft/tags/TagLoader.java
net/minecraft/tags/TagManager.java
net/minecraft/world/item/MobBucketItem.java
net/minecraft/world/item/SpawnEggItem.java
net/minecraft/world/entity/item/ItemEntity.java
net/minecraft/world/level/biome/Biome.java
```

---

> 维护规则：新增锚点必须同时写“1.21.1 exact 值 + 来源链接/类行号 + Elesora 用法”；若来自当前 wiki 且未回查 1.21.1 源码，必须明确标注“未核对版本”。
