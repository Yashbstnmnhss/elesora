# 流体系统 v1 · S14 炼药锅适配器（桶 / 玻璃瓶 / 水位投影 / lowerFillLevel）（2026-12-23）

状态：**已接入 finite 模式水炼药锅适配器：空炼药锅与水炼药锅作为封存的 v1 液体格保存精确体积，桶倒水/取水、玻璃瓶取水/水瓶子倒水、`lowerFillLevel`（清洗物品等）按体积守恒消费，并正确投影为原版 `water_cauldron[level=1..3]`。** 未适配熔岩炼药锅/细雪炼药锅、雨滴/滴水石补水（在 finite 模式已拦截避免绕过账本）、旧存档已有炼药锅不自动转换；自然河流/瀑布、其它原版适配器、持久化、smoke、旧链退场仍未完成。

基线 `HEAD 7ba32e1`。

## 1. 设计

- `world.CauldronWater`：识别空炼药锅/水炼药锅；3 级水位，每级容量 `fullVolume / 3`；`stateFor(volume)` 将体积映射为 `CAULDRON` 或 `WATER_CAULDRON[level=ceil(volume/unit)]`。
- `LiquidGeometry`：空/水炼药锅容量 `fullVolume`，并标记 `sealed`；`LiquidFlowSystem.Geometry` 新增 `sealed(BlockPos)`，封存格不向相邻流动、也不接收相邻流入（只由交互适配器修改）。
- `LiquidLevelProjection`：
  - 水炼药锅/空炼药锅统一按 v1 cell 体积投影状态；
  - cell 清空时恢复 `CAULDRON`；
  - `clearManaged` 也支持把受管水炼药锅清回空锅。
- `FluidBucketCompat`：
  - 水桶倒向炼药锅时优先以炼药锅为目标；空锅/未满锅按精确剩余空间注入，桶里剩余水量保留为带 `CONTENT_CELL` 的水桶；满锅再倒返回 `CONSUME` 不做事，避免原版直接置满/丢水；
  - 空桶从水炼药锅取水按 cell 体积取出并清空 cell，原版状态投影为空锅；任意部分体积都守恒。
- `compat.CauldronCompat`（在 `RightClickBlock` 监听、finite 模式且点击炼药锅时优先处理）：
  - 玻璃瓶：仅当锅内有至少 `1/3` 单位水时取走一个单位并给原版水瓶子；不足一单位返回 `CONSUME` 不做，避免凭空造水；
  - 水瓶子：向空锅/水锅注入一个单位（满则不做），给回玻璃瓶；
  - 水瓶子目前使用原版物品语义（默认按 1/3 单位计），尚未附加 `CONTENT_CELL` 精确组成。
- `LayeredCauldronBlockMixin`（finite 服务端模式）：
  - `lowerFillLevel`：取消原版直接改状态，改为从 v1 cell 扣除最多一个单位并提交，投影负责水位下降/清空；因此皮革/旗帜清洗等调用 `lowerFillLevel` 的原版交互也会同步扣账本；
  - `handlePrecipitation` / `receiveStalactiteDrip`：finite 模式下取消，避免原版直接改方块状态绕过账本（雨水/滴水石补水适配留给后续）。
- 熔岩炼药锅/细雪炼药锅不受本适配器管理，仍走原版行为。

## 2. GameTest 证据

`.\gradlew.bat runGameTestServer --offline --console=plain`：

- `338 GAME TESTS COMPLETE IN 23.14 s`，`serial_fluidV1Cauldron:0 (3 tests)` 通过：

1. `bucketFillsCauldronAndPickupEmptiesConservatively`：空锅接满桶 `1.0` → cell `1.0`、`WATER_CAULDRON[level=3]`、手回空桶；空桶取回 → 水桶内容 `1.0`、cell 清空、方块回 `CAULDRON`。
2. `bottleFillAndPourConserveCauldronUnits`：三瓶取水分别剩 `2/3, 1/3, 0` 并依次投影 `level=2,1,空锅`；三瓶水倒回分别 `1/3, 2/3, 1` 并投影 `level=1,2,3`。
3. `lowerFillLevelConsumesLedgerAndProjectsLevels`：直接调用三次 `LayeredCauldronBlock.lowerFillLevel`，cell 依次 `2/3, 1/3, 0`，方块投影 `level=2, level=1, CAULDRON`。

- 其余批次 `serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1ServerRuntime:0 (2)` 通过；总计仍有 `80 required tests failed` 既有基线失败，未算新增通过。日志 `run/logs/fluid-v1-s14-gametest.log`。

## 3. 单元测试

- `LiquidFlowSystemTest` 新增 `sealedCellNeitherDrainsNorReceivesSideFlow`：封存格满水不侧漏，相邻自由水也不得流入封存格。
- `LiquidFlowSystemTest`、`LiquidWorldTickerTest`、`LiquidFieldRendererSourceTest` 通过。

## 4. 客户端实机

```text
$env:ELESORA_QUICKPLAY='fluidv1'
$env:ELESORA_FLUID_V1_SCENE='1'
$env:ELESORA_SCENE_EXIT='1'
.\gradlew.bat runClient --offline --console=plain
```

结果：`exit=0`，`BUILD SUCCESSFUL in 43s`；日志 `run/logs/fluid-v1-s14-client.log`。

探针平台新增一个通过 v1 cell 提交的水炼药锅，启动日志：

```text
fluid v1 scene: setup ... cauldronState=Block{minecraft:water_cauldron}[level=3]
```

客户端 `fluid_v1_top.png` 可见平台角落已投影为满水炼药锅；既有顶视/侧视/水池/海洋/石梁瀑布场景与桶倒水/回收日志（`bucket pour result=CONSUME hand=minecraft:bucket cellVol=1.0`、`delta=1.0`）保持正常。

## 5. 已知边界 / 未完成

1. 水瓶子目前未携带 `CONTENT_CELL`；如果后续瓶子按精确组成/体积携带，需要同步接入瓶子容器视图。
2. 雨水与滴水石补水在 finite 模式仅取消原版行为，尚未转换为账本补水；熔岩/细雪炼药锅未纳入 v1。
3. 旧存档中已存在的原版水炼药锅不会被世界生成扫描转换；对其交互可能仍表现为原版行为或空 cell，需要后续迁移/兼容处理。
4. 自然河流/瀑布长距离客户端场景、真实鼠标输入链路、海绵/熔岩/农田/实体等其余原版适配器、finite 气体热账持久化、smoke-server 与旧链退场仍未完成。
