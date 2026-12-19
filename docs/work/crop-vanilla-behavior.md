# G20 证据：作物与耕地的 1.21.1 原版行为

状态：已完成第一批（小麦作物、耕地、蜜蜂授粉、村民农夫收割与补种、种子注册）。基线 `d6136d5`。工具：`mc-ai-coding.get_minecraft_source`，MC 1.21.1，mojmap。
本文件只记录**原版事实**，不代表 Elesora 已实现对应玩法；未取证项在末尾单列。

## 小麦（`net.minecraft.world.level.block.CropBlock`）

- `AGE` 0–7，`MAX_AGE=7`；形状随 age 变化（`:27-38,64-66`）。
- 只能种在 `Blocks.FARMLAND` 上（`mayPlaceOn` `:56-58`）。
- 随机 tick：光照 `getRawBrightness >= 9` 时，按 `nextInt((int)(25.0F / growthSpeed) + 1) == 0` 概率 age+1（`:86-96`）。
- 生长速度由周围耕地湿润度与同种作物排列决定（`:112-154`）。
- 骨粉：`age + Mth.nextInt(random, 2, 5)` 封顶 7（`:99-110,184-196`）；骨粉消耗见 `docs/work/vanilla-1-21-1-evidence.md`。
- 收获：age=7 时 `getBaseSeedId()` 返回 `Items.WHEAT_SEEDS`（`:174-176`），掉落由 loot table 决定（本批未取证 loot table）。

## 耕地（`net.minecraft.world.level.block.FarmBlock`）

- `MOISTURE` 0–7（`:35`）。
- 随机 tick（`:85-96`）：附近有水或上方淋雨时把湿度设为 7；否则湿度递减，湿度为 0 且上方不是 `BlockTags.MAINTAINS_FARMLAND` 时变回泥土。
- `isNearWater` 扫描 `(-4..4, 0..1, -4..4)` 的 9×2×9 区域，只认 `FluidTags.WATER`（`:121-129`）。
- `shouldMaintainFarmland`：上方方块属于 `BlockTags.MAINTAINS_FARMLAND`（`:117-119`）。
- 玩家/生物掉落可把耕地踩成泥土（`:98-109`）。

对 Elesora 的意义：原版耕地只认 `FluidTags.WATER`，我们的液体（自有流体类型）不会让原版耕地变湿。Elesora 的耕地灌溉是独立路径（`WaterloggedWettingGameTests.irrigationFollowsTheMediumAndEndsWhenRemoved`），不能声称“原版耕地会识别我们的液体”。

## 蜜蜂授粉（`net.minecraft.world.entity.animal.Bee$BeeGrowCropGoal`）

- `GROW_CHANCE=30`；每 10 次授粉后不再使用，且 0.3 概率门控、需有花蜜与有效蜂巢（`:16-29`）。
- `tick`：`nextInt(adjustedTickDelay(30)) == 0` 时检查蜂下 1–2 格；若属于 `BlockTags.BEE_GROWABLES`（`:38-63`）：
  - `CropBlock`：未满时 age+1；
  - `StemBlock`：age<7 时 +1；
  - 甜浆果丛：age<3 时 +1；
  - 洞穴藤蔓：`performBonemeal`；
  - 随后粒子事件并 `setBlockAndUpdate`。
- 结论：蜜蜂只改 blockstate 的 age，不改变任何化学组成；Elesora 的 `AGE` 不参与组成（DECISIONS C6）。

## 村民农夫收割与补种（`net.minecraft.world.entity.ai.behavior.HarvestFarmland`）

- 前置：`mobGriefing` 游戏规则开启、职业为 `FARMER`；在 3×3×3 范围内找“满龄作物”或“耕地上方空气”（`:49-86`）。
- tick（`:102-158`）：靠近目标且冷却到期时：
  - 满龄 `CropBlock` → `destroyBlock(pos, true, villager)`（原版正常掉落，无工具）；
  - 上方为空气 + 下方是 `FarmBlock` + 村民持有种子 → 从背包找 `ItemTags.VILLAGER_PLANTABLE_SEEDS` 且为 `BlockItem` 的栈，`setBlockAndUpdate(defaultBlockState())`（age 0）、播放音效、数量减 1（`:112-142`）；
  - 作物未满龄则从候选移除。
- 行为最多持续 200 tick（`:160-162`）。
- 结论：村民只操作 blockstate 与物品数量，不产生/转移任何化学组成；掉落的作物走原版 loot。

## 种子携带组件（`net.minecraft.world.item.Items`，1.21.1）

- `WHEAT_SEEDS = registerItem("wheat_seeds", new ItemNameBlockItem(Blocks.WHEAT, new Item.Properties()))`（`Items.java:1031`）——**没有额外数据组件**（无 food、无组成）。
- `BONE_MEAL = registerItem("bone_meal", new BoneMealItem(new Item.Properties()))`（`:1298`）。
- 因此原版种子本身不携带组成数据；Elesora 的 `COMPOSITION` 是运行时绑定附加的组件，不是原版种子数据。不能把“拾取资格”或物品名当作保留的组成。

## 未取证（保持未知）

- 无。本批已覆盖小麦、耕地、蜜蜂、村民农夫、种子注册；仍未取证的是小麦 loot table 的逐项掉落。

## 未覆盖

- 未运行游戏内操作或 GameTest；以上为源码片段。
- 未取小麦 loot table 与种植/收获的完整组件行为。
