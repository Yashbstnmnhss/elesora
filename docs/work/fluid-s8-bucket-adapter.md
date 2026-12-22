# 流体系统 v1 · S8 水桶/空桶与 waterlogged 取放适配记录（2026-12-22）

状态：**首个 v1 原版水循环适配器切片完成；完整 S5–S8 验收仍未完成**。本片在 finite 模式接入水桶/空桶与 waterlogged 方块的真实取放，复用现有 `FluidContent`/`FluidWorld`/`FluidServerRuntime`/`ContentCell` 组件，不新增注册表、物种表或顶层目录。炼药锅/瓶子/农田/实体/船/混凝土/海绵/灭火/熔岩/滴水石/气泡柱/钓鱼/压力等适配器仍未接入，旧链未删除，客户端/网络未接线。

基线 `HEAD 1515fda`。

## 1. 本片新增/修改

### 1.1 `materialize.liquid.compat.FluidBucketCompat`

- 数据驱动识别主水桶：
  - `FluidRules.anchor("neutral").item` → 水桶物品；
  - `ContainerView.shellOf(waterBucketId)` → 空桶物品；
  - `FluidRules.anchor("neutral").fluid` → 主水流体；
  - 不写死物品/方块名。
- `RightClickItem` / `RightClickBlock` 入口：
  - finite 模式下旧 `LiquidBucketInteraction` 委托到 `FluidBucketCompat`；
  - 水桶/空桶的 raycast、权限检查与事件取消语义与旧入口一致；非水桶或非主水桶保持 PASS。
- 倒水 `pour`：
  - 从 `ElesoraComponents.CONTENT_CELL` 读取精确 `FluidContent`（无组件时按主水 anchor 与 `WorldgenWaterBaseline.sourceCell` 生成满格内容）；
  - 目标可为空气/可替换/空 waterlogged 方块/未满液体格，容量以 `LiquidGeometry.capacity` 派生；
  - 用 `LiquidTransfer.split` 拆分（不超容量），用 `LiquidTransfer.credit` 混合温度并提交 `FluidServerRuntime.commit`；
  - 倒完替换为空桶；目标容量不足（如 waterlogged 空腔）时余量保留在水桶的 `CONTENT_CELL` 组件中，不丢失。
- 取水 `fill`：
  - 读取 `FluidServerRuntime.cell` 的逐物种 `FluidContent`，经 `AqueousView` 判断含水性；
  - 按桶容量拆分，提交剩余（空则通过投影清除液体/waterlogged 标记）；
  - 生成的水桶写入精确余量 `ContentCell`（moles + temperature；volume 仅派生），不把整数化水位写入账本。
- 播放 `rules/fluid.json` 中 `bucket_fill`/`bucket_empty` 声音；不新增 item/block/component。

### 1.2 `LiquidBucketInteraction` 接线

- `useItem`：finite 模式改调 `FluidBucketCompat.useItem`，不再直接返回 FAIL；
- `use`：finite 模式且手持 `BucketItem` 时委托 `FluidBucketCompat.use`；
- 旧链路径在 finite 模式仍由 `ContentField` detached checkpoint 隔离，不创建旧 `elesora_fluids.dat`。

## 2. 测试与证据

### 2.1 单元测试

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.presentation.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" \
  --tests "com.agsl.elesora.materialize.FluidCheckpointTest" \
  --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 3s`；结果 XML 汇总 `suites=28 tests=73 failures=0 errors=0 skipped=0`。

### 2.2 真实 `ServerLevel` GameTest

新增 `src/test/java/com/agsl/elesora/materialize/liquid/compat/FluidV1BucketGameTests.java`（batch `serial_fluidV1Bucket`）：

1. `bucketPourAndPickupConserveExactWaterContent`：
   - 真实 `ServerLevel` 激活 v1 内存数据，水桶向空气目标倒水；
   - 验证资源消耗为 `CONSUME`、桶变为空桶、v1 cell 派生体积等于满格、投影为 level 0 水方块；
   - 空桶从该位置取水，验证 cell 清空、投影水方块清除、水桶组件中的逐物种 moles/temperature/派生体积与倒水前一致。
2. `bucketFillsAndDrainsWaterloggedVoidWithoutOverflow`：
   - 向未含水的 `WATERLOGGED` 楼梯倒水，验证只填充形状空腔容量、`WATERLOGGED=true`；
   - 验证水桶余量精确等于 `满桶体积 - 空腔容量`，未溢出/丢失；
   - 空桶取走水logged 液体，验证 `WATERLOGGED=false`、cell 清空。

GameTest 命令与结果：

```text
.\gradlew.bat runGameTestServer --offline --console=plain
333 GAME TESTS COMPLETE IN 1.775 min
80 required tests failed :(
exit=1
```

`serial_fluidV1Bucket:0 (2 tests)` 不在失败清单中，即两个新水桶用例均通过；80 个失败均为既有旧链/基线 GameTest（储量体、相变、旧水桶旧链、界面格式等），与 S7 基线持平。

## 3. 仍未完成（不能宣称完成全部 S）

1. **其余原版适配器未接入**：炼药锅/瓶子、waterlogged 方块桶的特殊事件（炼药锅/水龙头等）、农田灌溉、实体/船/游泳/溺水、混凝土、海绵、灭火/熔岩遇水反应、滴水石/气泡柱/钓鱼、压力破裂。
2. **旧气体/热/环境账**在 finite 模式仍为 detached 内存 checkpoint，不持久化；需迁移到新事务。
3. **客户端/网络未接线**：`LiquidView` 未发 payload、无客户端只读渲染/截图；smoke-server 未跑。
4. **旧链未删除**：`ContentField`/`Reservoir*`/`SubstanceLiquidBlockEntity`/`NativeLiquidBridge`/`InfiniteWaterSupply`/旧 `LiquidField*` 仍存在，80 个旧链/基线 GameTest 失败待清理。
5. **角色求解未接生产候选集**：`WaterSpecies` 仍走 `neutral` anchor 物品绑定组合。
6. **完整验收矩阵未绿**：缺逐物种/热量/owner 对账矩阵、客户端截图和全量新世界 GameTest 通过证据。
