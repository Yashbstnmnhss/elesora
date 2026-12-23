# 流体系统 v1 · S18 海绵适配器（2026-12-23）

状态：**已接入 finite 模式海绵吸水适配器：干海绵通过 `SpongeBlock.tryAbsorbWater` mixin 只沿连续水格 BFS 吸收 v1 液体格，按 `absorbent.sponge` 规则容量 `1.0` / 半径 `6` / 最多 65 格吸收，守恒地把水存入海绵位置 cell 并转为湿海绵；湿海绵方块断开后存储的 cell 作为 v1 水在下落/扩散中释放。** 湿海绵物品不携带内容、熔炉烘干/重复放置湿海绵、海带/海草清除等边界未建模；其余适配器、持久化、smoke、旧链退场仍未完成。

基线 `HEAD b47861c`。

## 1. 实现

- `LiquidGeometry`：
  - `AbsorbentSpec.Holder` 匹配的方块（当前为 `sponge.json` 配置的 `minecraft:sponge` / `minecraft:wet_sponge`）容量按满格、`sealed=true` 处理；
  - 因此海绵格的 v1 cell 不会与相邻格发生流入/流出，也不允许流体把海绵当成空格灌入。
- `SpongeCompat.absorb(ServerLevel, BlockPos, AbsorbentSpec)`：
  - 读取海绵位置已有 cell，剩余容量为 `min(fullVolume, spec.capacity()) - 已存体积`（默认 `1.0`）；
  - 从海绵六个邻格开始 BFS，只把 `FluidServerRuntime.cell` 非空且 `AqueousView.aqueous()` 的连续水格加入队列，深度不超过 `spec.radius()`（6），最多访问 `65` 格；空气/非水格不会穿过；
  - 按 BFS 顺序从水格中切分 `min(剩余容量, 该格体积)`，通过 `LiquidTransfer.split` / `ThermalModel.mix` 合并到海绵内容，剩余写回原格或清空；水合楼梯/水合方块 cell 被吸收后由投影自动清掉 `waterlogged`；
  - 将海绵内容写入海绵位置 cell，`FluidServerRuntime.commit` 一次性更新所有被吸水格与海绵格；
  - 将海绵方块替换为 `spec.wet()` 对应方块，播放 `SPONGE_ABSORB`。
- `SpongeBlockMixin`：`SpongeBlock.tryAbsorbWater` 在 finite 服务端模式下 HEAD 取消原版逻辑，改为 `AbsorbentSpec.Holder.match` 后调用 `SpongeCompat.absorb`；非 finite/旧链世界不走该分支。
- `FluidBucketCompat`：
  - `canReceive` 拒绝吸收体方块，避免水桶把水倒进干海绵生成隐藏隔离 cell；
  - `fill` 拒绝从吸收体方块取水，避免空桶把湿海绵当液体源抽走（湿海绵内容属于海绵存储，打破方块后才释放）。
- 湿海绵被破坏后，海绵位置 cell 保留在 v1 账本；空气格容量恢复满格且非 sealed，下一次流动 tick 按正常规则向下/向侧释放，总量守恒。

## 2. GameTest 证据

`.\gradlew.bat runGameTestServer --offline --console=plain`：

- `340 GAME TESTS COMPLETE IN 21.36 s`；
- 新增 `serial_fluidV1Sponge:0 (2 tests)` 通过：

1. `spongeAbsorbsFiniteCellsAndConservesOnBreak`：
   - 海绵邻接自由水 `0.75`、上方自由水 `0.5`、水合楼梯 `0.25`（总量 `1.5`）；
   - `level.setBlock(SPONGE, 3)` 触发真实 `onPlace → tryAbsorbWater → mixin`；
   - 结果：海绵变 `WET_SPONGE`，海绵 cell 精确 `1.0`，按 BFS 吸收掉上方 `0.5`、水合楼梯 `0.25`、东侧 `0.25`，东侧剩 `0.5`；水合楼梯投影 `waterlogged=false`；总水量仍 `1.5`；
   - 破坏湿海绵后 v1 cell 保留并流动：下一 tick 海绵原位置下方 cell 得到 `1.0`，全快照总量仍 `1.5`。
2. `spongeDoesNotAbsorbAcrossAirGap`：
   - 水格与海绵之间隔一格空气，`level.setBlock(SPONGE)` 后海绵保持干海绵、无 cell，远处水格仍为 `1.0`（BFS 不穿空气）。

- 既有批次 `serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1ServerRuntime:0 (2)` 通过；总计仍为 `80 required tests failed` 既有基线失败（第一次运行出现一次无关的 `wheatplantinggrowthandharvestmatchvanillawithoutbreeding` 波动失败，重跑恢复 80；旧链海绵用例 `breakingwetspongetransferscelltoliquidblock` 仍属既有基线失败）。日志 `run/logs/fluid-v1-s18-gametest.log`。

## 3. 客户端回归

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

结果：`exit=0`，`BUILD SUCCESSFUL in 44s`；日志 `run/logs/fluid-v1-s18-client.log`。既有含水楼梯流出、POV 倒水/回收守恒日志保持正常（`bucket pickup server hand=minecraft:water_bucket storedVol=0.182056 platformRemaining=6.817944 totalWithBucket=7.0`）；新增海绵 mixin 在客户端加载无报错。

## 4. 已知边界 / 未完成

1. 湿海绵物品本身不携带 `CONTENT_CELL`；破坏湿海绵时水释放到世界而不进入物品，熔炉烘干/湿海绵再次放置不会搬运已吸收内容。
2. 海绵只吸收 v1 连续水 cell；海带/海草等原版 `removeWaterBreadthFirstSearch` 附带清理、熔岩/其他流体吸收不在本轮范围。
3. 自然河流/瀑布长距离客户端场景、真实鼠标/键盘 GUI 事件、其余原版适配器、finite 气体/热账持久化、客户端性能、`smoke-server.ps1`、旧链退场与 80 个既有 GameTest 失败仍未完成。
