# G20 证据：作物与耕地的 1.21.1 原版行为（第一批）

状态：部分完成。基线 `d6136d5`。工具：`mc-ai-coding.get_minecraft_source`，MC 1.21.1，mojmap。
已取证：小麦作物、耕地、蜜蜂授粉。未取证：村民收割、种子携带组件（标为未知，不猜）。
本文件只记录**原版事实**，不代表 Elesora 已实现对应玩法。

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

## 未取证（保持未知）

- 村民农夫收割：本轮未在 Villager 源码中找到对应 goal（`Villager.java` 只有 `hasFarmSeeds`），未猜测类名，需继续按 1.21.1 源码定位。
- 种子携带组件：未核对 `WHEAT_SEEDS` 等物品的 1.21.1 数据组件，不能断言“仅拾取资格”或任何保留数据。

## 未覆盖

- 未运行游戏内操作或 GameTest；以上为源码片段。
- 未取小麦 loot table 与种植/收获的完整组件行为。
