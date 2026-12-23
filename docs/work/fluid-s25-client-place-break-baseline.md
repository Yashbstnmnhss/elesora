# 流体系统 v1 · S25 客户端真实放置/破坏含水方块与基线 66（2026-12-23）

状态：**新增客户端实机交互场景：用真实客户端 `/give` 手持楼梯物品、`Item.getPlayerPOVHitResult` 准星射线与 `MultiPlayerGameMode.useItemOn`（`ServerboundUseItemOnPacket`）把楼梯放进 v1 水格，服务端实际投影为 `oak_stairs[...waterlogged=true]` 且水 cell 守恒；再用创造模式真实 `MultiPlayerGameMode.startDestroyBlock`（`ServerboundPlayerActionPacket`）破坏该含水楼梯，服务端经 `BreakEvent → reproject` 恢复为 `water[level=6]` 且水 cell 体积不变；截图 `fluid_v1_gui_interact.png` 已归档。同时退场 3 个旧链重复 GameTest，基线失败 `69 → 66`。** 仍未接入真实 GLFW 鼠标/键盘事件层（本轮是客户端 `MultiPlayerGameMode` 真实输入路径），自然分层默认物质对、熔岩/实体等适配器、finite 气体/热账持久化与旧链退场仍未完成。

基线 `HEAD d7e6837`。

## 1. 客户端真实放置/破坏含水方块

`FluidV1SceneProbe.prepareInteract` 在平台 `center.offset(6, 0, -4)` 搭建测试位：

- `target` 为空气 + 下方石头 + 西/东/南三面屏障，北侧 `wall` 为石头；
- 在 `target` 提交 `0.25` v1 水 cell（投影 `water[level=6]`）；
- 服务端玩家设为创造模式、主手 `OAK_STAIRS`，并传送到 `eye=(-284.5, 69.5, -26.8)`，朝向 `wall` 南面 `aim=(-284.5, 67.5, -28.999)`。

客户端交互路径（不使用手工 `BlockHitResult`）：

1. 客户端玩家按服务端站位/朝向设置，主手放 `OAK_STAIRS`；
2. 调 `Item.getPlayerPOVHitResult(clientLevel, clientPlayer, ClipContext.Fluid.NONE)` 做真实准星射线；
3. 命中 `BLOCK` 后调 `MultiPlayerGameMode.useItemOn(...)` 发出 `ServerboundUseItemOnPacket`；
4. 服务端 `RightClickBlock → ItemStack.useOn` 放置楼梯，`EntityPlaceEvent` 下一 tick 调 `FluidServerRuntime.onBlockChanged` 重投影；
5. 创造模式下调 `MultiPlayerGameMode.startDestroyBlock(target, Direction.UP)` 发出 `ServerboundPlayerActionPacket`；
6. 服务端 `BreakEvent` 下一 tick 调 `reproject`，把残留水 cell 投影回原版水方块。

实机日志（`run/logs/fluid-v1-s25-client.log`）：

```text
fluid v1 scene: interact setup target=BlockPos{x=-285, y=67, z=-29} wall=BlockPos{x=-285, y=67, z=-30} state=Block{minecraft:water}[level=6] cellVol=0.25 eye=(-284.5, 69.5, -26.8) aim=(-284.5, 67.5, -28.999) rot=42.286655/-180.0
fluid v1 scene: interact client place hit type=BLOCK pos=MutableBlockPos{x=-285, y=67, z=-30} face=south
fluid v1 scene: interact client place result=SUCCESS hand=minecraft:oak_stairs
fluid v1 scene: interact server placed state=Block{minecraft:oak_stairs}[facing=north,half=bottom,shape=straight,waterlogged=true] cellVol=0.25 cellEmpty=false waterlogged=true
fluid v1 scene: interact client break target=BlockPos{x=-285, y=67, z=-29} started=true mode=CREATIVE
fluid v1 scene: interact server broken state=Block{minecraft:water}[level=6] cellVol=0.25 cellEmpty=false waterlogged=none
fluid v1 scene: screenshot fluid_v1_gui_interact.png requested pos=BlockPos{x=-285, y=67, z=-27} rot=42.286655/-180.0
```

截图 `run/screenshots/fluid_v1_gui_interact.png`：石台与石墙前目标格显示为原版水方块（破坏含水楼梯后重新投影），无幽灵含水楼梯或消失的水。

说明：交互动作走的是 `MultiPlayerGameMode` 发出真实客户端数据包的真实路径，但并未注入操作系统级 GLFW 鼠标/键盘事件；客户端在场景完成后由验证脚本结束进程，日志未包含 `BUILD SUCCESSFUL` 行，但所有场景截图与交互日志均已落盘。

## 2. 旧链基线清理（69 → 66）

退场 3 个已有 finite v1 等价覆盖的旧链用例并清理未用 import：

| 退场旧链用例 | 文件 | finite v1 等价覆盖 |
|---|---|---|
| `nonPlayerPlacementSpillsInsteadOfLeavingAGhostCell` | `LiquidSpillGameTests.java` | `FluidV1WaterloggedGameTests.solidPlacementClearsGhostCell`（v1 语义为实心块替换清掉幽灵 cell，不采用旧链 spill 规则） |
| `partialBlocksContainTheirVoid` | `WaterloggedWettingGameTests.java` | `FluidV1WaterloggedGameTests.allWaterloggableShapesStoreAndProjectByVoid` |
| `breakingAWetBlockKeepsItsVolumeAsALevel` | `LiquidPlaceBreakGameTests.java` | `FluidV1IntegrationGameTests.brokenWaterloggedStairsReleasesProjectedWater`（v1 投影为原版水方块并保留体积；不再要求旧 `SubstanceLiquidBlockEntity` 的 `LEVEL` 映射） |

GameTest 结果（`run/logs/fluid-v1-s25-gametest.log`）：

```text
serial_fluidV1Farmland:0 (2 tests)
serial_fluidV1Waterlogged:0 (3 tests)
serial_fluidV1Layering:0 (1 tests)
serial_fluidV1Bucket:0 (3 tests)
serial_fluidV1Worldgen:0 (1 tests)
serial_fluidV1Cauldron:0 (3 tests)
serial_fluidV1ServerRuntime:0 (3 tests)
serial_fluidV1Sponge:0 (2 tests)
========= 333 GAME TESTS COMPLETE IN 30.87 s ======================
66 required tests failed :(
```

相对 S24：总测试 336→333（退场 3），失败集合精确减少上述 3 个（66 个，无新增失败）。

## 3. 未完成 / 边界

1. 真实操作系统级鼠标/键盘事件（GLFW 输入、GUI 容器点击）仍未注入；本轮只覆盖客户端 `MultiPlayerGameMode` 真实发包路径。
2. 默认新世界元素表仍缺少自然 χ 超阈值物质对，v1 分层演示依赖探针临时 override。
3. 剩余 66 个失败主要是旧 `Reservoir*` 热账/抽提、旧相变/润湿面积/反应锚点、旧 `ContentField` 扩散与气体蒸发预算、旧 Debug/UI 与旧多物种载体用例；其中反应锚点/储层/气体尚无 v1 等价实现，不能直接删除。
4. 熔岩/实体/船/溺水/混凝土等适配器、finite 气体/热账持久化、客户端性能与旧链生产代码退场仍未完成。
