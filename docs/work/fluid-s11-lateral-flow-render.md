# 流体系统 v1 · S11 横向流动、含水方块与水体渲染修复（2026-12-23）

状态：**已完成受控客户端实机验证：横向流动不再扩散成大量微米级薄片；受限含水方块不再漏流；跨区块未转换原版水不再吸走已转换水体；水格改用原版 `water_still` 贴图和透明度，截图与日志已归档。** 自然世界长距离流动、玩家实机交互全矩阵、其余原版适配器、有限模式气体/热账持久化、旧链退场与 smoke 仍未完成。

基线 `HEAD 39af946`。

## 1. 本轮修复

### 1.1 客户端渲染 `LiquidFieldRenderer`

- 水格（`cell.water()`）改用原版 `minecraft:block/water_still` 贴图与透明度（顶点 alpha `1.0`，贴图自带 `180/255` alpha，生物群系水色仍由 `waterTint` 计算），非水物质仍使用 `elesora:block/fluid_still_cool`；修复此前水面看起来像拉伸条纹、明显不同于原版水的问题。
- 自由水格按邻居水顶高度裁剪侧面，避免同高相邻水格之间产生格线/微阶梯。
- 自由水格被上方水格覆盖时不再重复绘制内部顶面（垂向多格水体只绘制最上层水面，同时保留外侧面），消除多层半透明顶面叠画。
- 薄层透明度随体积自适应（水格现已按原版贴图透明度绘制）；移除旧探针在平台上的 86 个网格状薄片视觉。
- 已去掉原版水与 v1 水在交界处 `neighborTop=0` 造成的整面竖墙：未转换原版水邻格使用其 `getOwnHeight()`（源水约 `8/9`），仅绘制实际高差。

### 1.2 流动与含水方块 `LiquidFlowSystem` / `FluidServerRuntime`

- `Geometry` 新增 `contained(BlockPos)`；`FluidServerRuntime` 对容量 `< fullVolume` 的不完整方块（如 `WATERLOGGED` 楼梯/半砖等）标记为受限格：
  - 受限格不主动向相邻空气/自由水格横向或向下排液（含水楼梯不再漏成相邻薄片）；
  - 自由水仍可流入受限空格，最多填到其空腔容量。
- 横向扩散改为 8 邻域（仅当两个共享正交邻格都存在空腔时才允许对角，避免隔墙角泄漏）。
- 引入最小可流动水层 `fullVolume / (LiquidVolume.LEVELS * 2)`（`1/16` 格）：
  - 向**干格**扩散时，若该方向分到的体积不足以形成最小水层，则取消对干格的扩散；
  - 对**已湿格**之间仍按原扩散/均衡规则继续找平；
  - 结果：单个 `1.0` 源水格在平坦石面上收敛为 `3x3`、每格 `1/9`（约 `0.111`）的连续浅水层（共 `1.0` 体积守恒），不再无限扩散成几十到上千个 `0.01` 级薄片。
- 保留几何防漏守卫：主水流体方块但 v1 cell 为空的未转换世界生成水格，容量按 `0` 处理，已转换水体不会向未转换原版水块漏流/降面。
- `WaterloggedFluidMixin` 在 finite 模式下只取消主水流体的 tick/spread，不再冻结熔岩等其他原版流体；`WorldgenWaterInitializer.isMainFluid` 提供判定。
- `FluidServerRuntime.snapshot(ServerLevel)` 供探针/验证读取只读快照。

### 1.3 客户端探针 `FluidV1SceneProbe`

- 保留静态 full `1.0`、partial `0.5`、waterlogged `0.25` 三样品；`WATERLOGGED` 楼梯不再加围挡，直接暴露在空气中验证“不泄漏”（`stairsLeak=0.0`）。
- 无围挡横向流动源：单格 `1.0` 在平坦石台自由扩散，日志记录局部格子数、总体积、源格体积、范围及含水楼梯体积/泄漏。
- 真实 tick 垂直下落水柱：验证 `topEmpty=true bottomVol=1.0`。
- 受控跨区块水体（`fluid_v1_waterbody.png`）：
  - Phase 1 只转换区块 A（162 格），区块 B 保持未转换原版水源；验证区块 A 边界格 `boundaryVol=1.0`、`nextCellEmpty=true`、总体积仍 `162.0`（不下降、不吸流）；
  - Phase 2 转换区块 B（324 格，总体积 `324.0`），再抓取完整 v1 水体截图用于目视渲染检查。
- 相机/截图仍只在 `ELESORA_FLUID_V1_SCENE` 下启用，不影响普通客户端。

## 2. 实机运行证据

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

最终结果：`exit=0`，`BUILD SUCCESSFUL in 39s`；日志归档于 `run/logs/fluid-v1-s11-client.log`。

关键日志：

```text
fluid v1 scene: flow topEmpty=true topVol=0.0 bottomVol=1.0 bottomState=Block{minecraft:water}[level=0] topState=Block{minecraft:air} status=Status[active=true, cells=1163, ...]
fluid v1 scene: lateral cells=13 totalVol=3.75 sourceVol=0.11111111152252313 extentX=-293..-287 extentZ=-29..-25 near=Block{minecraft:water}[level=7] stairsVol=0.25 stairsLeak=0.0 worldCells=1163
fluid v1 scene: waterbody setup cells=162 bounds=-294..-283 -30..-22 y=81..83 boundary=BlockPos{x=-289, y=82, z=-26} boundaryVol=1.0 boundaryState=Block{minecraft:water}[level=0] nextState=Block{minecraft:water}[level=0]
fluid v1 scene: waterbody phase1 cells=162 totalVol=162.0 boundaryVol=1.0 boundaryState=Block{minecraft:water}[level=0] nextState=Block{minecraft:water}[level=0] nextCellEmpty=true
fluid v1 scene: waterbody phase2 cells=324 totalVol=324.0 boundaryVol=1.0 boundaryState=Block{minecraft:water}[level=0] nextState=Block{minecraft:water}[level=0] nextCellEmpty=false
fluid v1 scene: client waterbody cells=337 stateCells= ... -291, 67, -28v=0.11111111 ... -291, 67, -25v=1.0 ... -289, 67, -25v=0.5 ... -287, 67, -25v=0.25 ... -288, 81, -26v=1.0 ...
```

解读：

- `cells=13` = 横向浅水层 9 格 + 4 个静态/下落样品（1.0 / 0.5 / 0.25 / 1.0）；`totalVol=3.75` 与初始总注入量一致。
- `sourceVol=0.1111111115`（`1/9`）且投影状态 `water[level=7]`，说明单格源水已找平为 3x3 浅水层而非薄片扩散。
- `stairsVol=0.25 stairsLeak=0.0`：含水楼梯满空腔且不向周围空气漏流。
- Phase 1/2 体积分别 `162.0 / 324.0`：跨区块未转换原版水不再导致已转换水体体积下降。

## 3. 截图目视检查

最终截图归档于 `run/screenshots/`：

- `fluid_v1_top.png`：俯视石台；可见含水楼梯、`1.0/0.5` 样品与一块连续的 3x3 浅水层，无散落薄片网格、无全黑/叠画。
- `fluid_v1_side.png`：侧视；full/partial 水块高度分明，横向浅水层为连续水面，含水楼梯不泄漏到周围石台。
- `fluid_v1_waterbody.png`：俯视受控 12x9x3 水池；整池由 v1 渲染，水面连续，贴图/颜色/透明度与原版海洋水体观感一致，无格线、阶梯或半透明重叠；旧的可疑 `fluid_v1_natural.png` 已从运行目录移除。

## 4. 测试

- `LiquidFlowSystemTest`（新增用例）：
  - `singleSourceStopsAtCoarsePuddleInsteadOfThinFilm`：单格 1.0 源水一步后 9 格各 0.0625，继续迭代收敛到 3x3 各 1/9，二阶外侧保持 0，随后稳定；
  - `containedWaterloggedCellHoldsLiquidAndAcceptsFreeWaterUpToCapacity`：自由水最多把含水楼梯填到 0.25 容量，满后保持不进不出，邻接空气不漏。
- `LiquidWorldTickerTest`、`LiquidFieldRendererSourceTest`、`LiquidFieldComplementsTest` 通过。
- 在 liquid/presentation 包级测试（355 个）中仍有 5 个既有/旧链失败（`ElesoraLiquidHandlersTest` 监听器文本 2、`LiquidBatchTest` 旧 LiquidBatch 1、`RefactorPortionMathTest` 1、`ReservoirHeatTest` 1），均不在本轮改动路径内；本轮未将其视为通过。

## 5. 已知边界 / 未完成

1. 本轮仍是受控探针场景，不代表玩家真实建造/挖放/长距离流动/自然海洋边界全场景验收；3x3 浅水层是最小可流动层 `1/16` 规则下的当前平衡形态，若希望更远扩散需另行调整规则并重做性能/观感验证。
2. 炼药锅/瓶子/农田/实体/船/溺水/混凝土/海绵/灭火/熔岩/滴水石/气泡柱/钓鱼/超压破裂等原版适配器仍未接入。
3. finite 模式旧气体/热/环境账仍为 detached 内存 checkpoint，未持久化。
4. 旧链（`ContentField`/`Reservoir*`/`SubstanceLiquidBlockEntity`/`NativeLiquidBridge`/`InfiniteWaterSupply`/旧 `LiquidField*`）未删除，GameTest 80 个基线失败仍在；`smoke-server.ps1` 与最终全量验收矩阵未完成。
