# A03 首批 1.21.1 原版证据索引

状态：已完成（只读 MCP 取证）。基线 `7be9566`。工具：`mc-ai-coding.get_minecraft_source`，MC 1.21.1，mojmap 反编译源码。
本文件是**源码证据**，不是设计权威；按技能权威顺序，涉及玩家体验/设计仍由 `DESIGN.md` 与用户确认裁决，`ANCHORS.md` 中标记 `1.21.1 exact` 的值才是事实约束。

## 压力板（测重 D06/F10 依赖）

`net.minecraft.world.level.block.WeightedPressurePlateBlock`（1.21.1 mojmap，`:41-49,62-64`）：
- `getSignalStrength = ceil(min(getEntityCount(level, TOUCH_AABB, Entity.class), maxWeight) / maxWeight × 15)`；无实体返回 0。
- `maxWeight` 由方块属性的 `max_weight` 给出，codec 限定 1..1024（`:20`）。
- `getPressedTime = 10` tick（`:62-64`）。

结论：原版红石信号取决于**实体数量**，与任何质量/组成读数无关。用户已确认保留原版红石行为，因此 hover 质量读数只能是附加的只读展示，不得改写 `POWER` 或 `getSignalStrength`。

## 骨粉（G29 依赖）

`BoneMealItem.growCrop`（`:63-78`）：
- 仅当目标为 `BonemealableBlock` 且 `isValidBonemealTarget` 为真才进入；服务端分支**无条件** `stack.shrink(1)`，即使 `isBonemealSuccess` 为 false 也消耗；返回 true。目标无效时返回 false 且不消耗。
`CropBlock`（`:184-196,99-109`）：`isValidBonemealTarget = age < 7`，`isBonemealSuccess` 恒 true，`growCrops = age + Mth.nextInt(random, 2, 5)` 封顶 7。
`HoneyBottleItem.finishUsingItem`（`:23-46`）：空栈返回玻璃瓶；非空时向背包加瓶，满则掉落。

## 进食完成路径（G03 依赖）

`LivingEntity.completeUsingItem`（`:3086-3103`）：仅服务端且仍在使用时，`finishUsingItem` 得到新栈，若与旧栈不同则 `setItemInHand`，随后 `stopUsingItem`。
`Item.finishUsingItem`（`:155-158`）：有 `FOOD` 组件则 `entity.eat`。`LivingEntity.eat`（`:3342-3357`）：播放音效、加效果、`stack.consume(1)`、发 `EAT` 事件。
`FoodProperties`（`:16-30,47-49`）：字段 `nutrition/saturation/canAlwaysEat/eatSeconds/usingConvertsTo/effects`；`eatDurationTicks = (int)(eatSeconds × 20)`。1.21.1 **无 `minecraft:consumable` 组件**（见 `ANCHORS.md:21`）。

## 漏斗吸取掉落物（F03/D02 依赖）

`HopperBlockEntity.addItem(Container, ItemEntity)`（`:261-274`）：复制实体物品栈，调用 `addItem(null, container, copy, null)`；若返回空（全部接收）则把实体设为 `ItemStack.EMPTY` 并 `discard()`；否则把**实际余量**写回实体。`getItemsAtAndAbove`（`:364-366`）用 `EntitySelector.ENTITY_STILL_ALIVE` 筛选。冷却字段 `TransferCooldown`（`:63`），`cooldownTime > 0` 时不转移（`:433-441`）。

结论：漏斗对部分接收保留余量在原实体；Elesora 的掉落物转移必须以实际返回余量结算，不能报告“已全部接收”。

## 第二批：桶与海绵（D06/L06 依赖）

`BucketItem.emptyContents`（1.21.1 mojmap，`:99-140`）：
- 仅当 `content instanceof FlowingFluid` 才可放置；目标须为空气、`canBeReplaced(content)` 或 `LiquidBlockContainer.canPlaceLiquid(...)`（`:108-122`）。
- 不可放置时按命中面偏移到相邻格重试（`:126`）；下界维度放水触发蒸发烟雾（`:127-135`）。

`SpongeBlock`（1.21.1 mojmap，`:43-84`）：
- `tryAbsorbWater`：BFS 半径 6、最多 65 格；成功则自身变 `WET_SPONGE` 并播放音效。
- `removeWaterBreadthFirstSearch`：只认 `FluidTags.WATER`（`:61`）；若方块是 `BucketPickup`，调用 `pickupBlock(null, ...)`（`:64-66`）；`LiquidBlock` 直接置 AIR（`:68-70`）；海草/海带掉落资源后置 AIR（`:71-77`）；BFS 命中 >1 格才返回成功（`:83`）。

结论：原版海绵不认识 Elesora 自有液体（它只看 `FluidTags.WATER`）；Elesora 的 `SpongeContent.absorb` 是独立路径，不能声称“原版海绵会吸我们的液体”。桶放置受 `canBeReplaced`/`LiquidBlockContainer` 约束，`LiquidBucketInteraction` 不应强行覆盖。

## 第三批：保存生命周期（F07/D05 依赖）

1.21.1 mojmap 源码中的**调用顺序**（不是磁盘完成顺序）：

- `MinecraftServer.saveEverything(boolean,boolean,boolean)`（`:547-558`）：先 `getPlayerList().saveAll()`（玩家数据，`:551`），再调用 `a(...)` 保存各维度。
- `MinecraftServer.stopServer`（`:565-585`）：先 “Saving players” `saveAll()`（`:574-576`），再 “Saving worlds” 逐维度保存（`:579+`）。
- `MinecraftServer.a`（`:519-545`）：按维度顺序对每个 `ServerLevel` 调 `level.save(null, flush, skipSave)`（`:522-529`），全部维度之后再写 world border、boss events 与 level settings（`:531-535`）。
- `ServerLevel.save`（`:761-780`）：`saveLevelData()` → `ServerChunkCache.save(flush)` → `entityManager.saveAll()`（flush 时）或 `autoSave()`。
- `ServerLevel.saveLevelData`（`:782-788`）：`getChunkSource().getDataStorage().save()`（SavedData，包括 `elesora_fluids`、`elesora_container_state`、两个 archive）先于区块保存被调用。

推论（供恢复设计）：同一维度内 SavedData 的 `save()` 调用发生在区块保存**之前**，实体最后；玩家数据最先。但 `ServerChunkCache.save` 与 IOWorker 可能异步落盘，**调用顺序不能证明磁盘写入顺序**，更不能证明断电时的一致性；`CROSS-CHUNK-RECOVERY-EVIDENCE.md` 的未知项仍然成立。

## 未覆盖（按 O03 仍未知）

- 实体保存/区块卸载的精确生命周期顺序：现已取得调用顺序（第三批），但异步 IOWorker 的实际完成顺序仍未知。
- 桶取水/水浸的 `BucketItem`/`FluidState` 交互细节（待查）。
- 压力板 `max_weight` 在铁/金压力板的具体值（本轮只确认 codec 范围，未查方块注册值）；不从记忆填写。

## 适用边界

以上均为 1.21.1 mojmap 源码片段，不证明 NeoForge 事件顺序、不证明模组交互，也不等于真实世界的断电/落盘行为。
