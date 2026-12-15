# 07 · 非 Binding 词条（索引与判定）

> 目的：覆盖 `Mechanics` 的其余词条，明确它们**不进入组成硬约束**，避免以后误加特判。
> "不进入 binding" ≠ 不重要：它们属于表现层/身份层/实体层。
> 落地核对（2026-12-15）：本页是分类索引。已进入 binding 的具体落点：`FoodSystem`（食物）、`binding/contribution/electrical/`（红石）、`binding/variant/physical_anvil.json`（铁砧）、`binding/block_property/` + `binding/generated/block_properties.json`（爆炸抗性等）。其余条目按判定保持非 binding。

---

## 1. Movement（移动）

Crawling / Flying / Gliding / Jumping / Lying / Riding / Sitting / Sneaking / Sprinting / Swimming / Walking。

**判定：非 binding（实体/玩家行为）。**
不影响物品组成；若要做实体系统，应走独立的 entity/field 数据，而不是 binding。

---

## 2. Player status（玩家状态）

Advancement / Achievement / Experience / Game modes / Health / Healing / HUD / Hunger / Saturation / Inventory / Language / Skin / Emotes / Status Effects / Third-person view。

**判定：多为非 binding。**
- **例外**：Hunger/Saturation 已有 `FoodSystem`（营养/饱和度参与食物组成），属于 binding 的食品分支；
- Health/Healing/Effects 属于实体/状态，不进物品组成；
- HUD/语言/皮肤/视角是表现层。

---

## 3. Interactions and items（交互与物品）

Archaeology / Bartering / Breeding / Brewing / Crafting / Recipe book / Durability / Enchanting / Fishing / Item repair / **Light** / **Materials** / Rarity / Smelting / **Tiers** / Armor materials / **Waterlogging** / Snowlogging。

**判定：**
- 进入 binding 的：Light、Materials、Tiers、Durability、Crafting、Smelting、Brewing、Waterlogging（见 01–06）；
- Rarity：identity/presentation（可作 anchor 的稀有度标签，不改组成）；
- Enchanting：影响工具/护甲属性与耐久，属于 **COMPOSITE/属性**，不直接决定组成；
- Archaeology/Fishing/Bartering/Breeding：来源/掉落关系，走 loot/projection，不特殊改组成。

---

## 4. World events（世界事件）

Daylight cycle / Illager patrol / Tutorial hints / Weather / Zombie siege。

**判定：环境/实体事件。**
- Weather/Daylight 作为环境输入（见 05），不改组成；
- Patrol/Siege/Tutorial 与 binding 无关。

---

## 5. Complex mechanics

### Block related

Anvil mechanics / Enchanting mechanics / Nether portal mechanics / Redstone mechanics（circuits/components/BUD/QC）。

**判定：**
- Anvil → VARIANT（物理三态，见 06）；
- Redstone → contribution/electrical（见 03）；
- Enchanting/Nether portal → 实体/传送/表现，不进组成。

### Entity and structures

Attributes / Chest loot / **Explosions** / Spawning / Village mechanics / Trading / Raid。

**判定：**
- Explosions → properties/blocks（blast，见 03）；
- Chest loot/Trading → 来源/掉落（projection/anchor），不改组成；
- Attributes/Spawning/Village/Raid → 实体/世界，非 binding。

### World related

Altitude / Biomes / Chunks / Coordinates / Structures / World seed / World type。

**判定：环境/世界结构。**
- Altitude/Biomes 作为 atmosphere 输入（见 05）；
- Chunks/Coordinates/Structures/Seed/Type 与组成无关。

### Non specific

Bossbar / Difficulty / Renewability / Scoreboard / **Tint**。

**判定：表现/身份。**
- Tint 影响颜色/地图色，可作 `opacity`/展示（不进组成）；
- Renewability 是来源属性，可作 anchor/来源标记；
- Bossbar/Difficulty/Scoreboard 与 binding 无关。

---

## 6. Unintended mechanics

Duplication / Instant repeaters / South-east rule / Survival bedrock breaking / Zero-ticking / End Crystal invulnerability / X-ray。

**判定：不进入 binding。**
这些是 bug/利用，规则不稳定；不应写进数据，也不应作为约束来源。

---

## 7. 小结

| 类别 | 处理 |
|---|---|
| 观测行为（硬度/亮度/摩擦/抗爆/红石/隔音/化学） | 进入 binding（01–06） |
| 来源/掉落/交易 | projection / anchor（不改组成硬约束） |
| 玩家/实体/世界结构 | 非 binding |
| 表现（Rarity/Tint/HUD） | presentation / identity |
| Unintended | 排除 |

> 原则：**能约束组成的才进 binding；不能的只做身份/表现/来源**，避免为了"覆盖机制"而制造特判。
