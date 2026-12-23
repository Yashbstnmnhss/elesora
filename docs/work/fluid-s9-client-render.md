# 流体系统 v1 · S9 客户端只读渲染接线记录（2026-12-23）

状态：**v1 `LiquidView` 网络 payload 与客户端只读渲染接线完成；尚未做客户端实际画面/截图验收，其余适配器与旧链清理未完成**。用户将亲自开游戏检查渲染；本片确保 finite 世界的 v1 液体 cell 能通过只读 payload 驱动现有 `LiquidFieldRenderer`，并与原版水方块投影配合避免叠画。

基线 `HEAD d32ea22`。

## 1. 本片新增/修改

### 1.1 服务端只读视图发送

- `materialize.liquid.presentation.LiquidViewPayload`：
  - 新 `CustomPacketPayload`（`elesora:liquid_view`）；
  - `StreamCodec<RegistryFriendlyByteBuf, LiquidViewPayload>` 逐 cell 编码 packedPos、派生 volume/fraction、vanillaLevel、source/aqueous/hot、waterLikeFraction、temperature、phaseCount、tint；
  - `fieldPayload()` 把 v1 `LiquidView.Cell` 转成现有只读 `LiquidFieldPayload.Cell`（单层高度 = 派生体积，`water = aqueous`），供既有渲染器/实体支持复用；丢弃旧链整数化混合逻辑，只使用 v1 派生值。
- `FluidServerRuntime`：
  - 状态增加 `viewDirty`，世界生成提交、流动变化、`commit`、`clear` 时置脏；
  - finite 模式 tick 中每 2 tick 向维度玩家发送以玩家为中心 ±48 水平/±32 垂直范围内的 v1 `LiquidView`；
  - `syncViews(level, player)` 供 `ChunkWatchEvent.Sent` 立即推送，且跳过 `player.connection == null` 的测试/无连接玩家；
  - 视图由 `LiquidViewBuilder` 从 `LiquidWorld` 快照 + `AqueousView` + `LiquidEquilibriumCache` 派生，不写回任何状态。
- `Elesora` 的 `ChunkWatchEvent.Sent`：finite 模式调用 `FluidServerRuntime.syncViews`；旧链 `LiquidFieldManager.requestPlayerSync` 仍只在 legacy 路径执行。

### 1.2 客户端状态与渲染

- `LiquidViewPayload` 注册到 `ModNetworking`（`playToClient`）并接入 `ClientPayloadBridge.acceptLiquidView` / `ClientPayloads.setup`。
- `presentation.client.LiquidFieldState`：
  - 新增 `accept(LiquidViewPayload)`；维护 `viewPositions` 与 `isView(pos)`；
  - 继续将 cell 索引到既有 `LiquidFieldState`，使 `LiquidFieldRenderer`、`LiquidBlockRendererMixin`、实体/船支持、tooltip 链路直接读取 v1 cell；
  - 一次性替换快照并按新增/移除位置标脏区块；登出继续清空。
- `LevelLiquidClientProjectionMixin`：v1 view 位置不再把客户端 `getFluidState` 改写为旧 `ModFluids.SUBSTANCE`，保留投影方块自身的原版水流体状态；旧链自定义液体路径不变。
- `LiquidBlockRendererMixin`：v1 view 位置 `LiquidFieldState.has(pos)` 为 true 时跳过原版水方块渲染，由 `LiquidFieldRenderer` 按 v1 派生体积/tint/waterlogged 空腔自定义绘制，避免原版与自定义叠画；`LiquidFieldPayload.EMPTY` 用于空快照清空旧 cell。
- 渲染只读：客户端只接收 payload 并更新只读 display state，不向服务端写回账本。

## 2. 验证证据

### 2.1 单元测试

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.presentation.*" \
  --tests "com.agsl.elesora.presentation.client.LiquidFieldStateTest" \
  --tests "com.agsl.elesora.presentation.client.LiquidFieldComplementsTest" \
  --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" \
  --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 4s`；结果 XML 汇总 `suites=30 tests=68 failures=0 errors=0 skipped=0`。

新增 `LiquidViewPayloadTest` 覆盖：
- `LiquidViewPayload.write/read` 对多 cell 全字段往返一致；
- `fieldPayload()` 的坐标、血量/体积裁剪、tint、单层高度与 `water=aqueous` 行为。

### 2.2 GameTest 回归

在本地 legacy fixture 的 GameTest 运行目录复跑：

```text
.\gradlew.bat runGameTestServer --offline --console=plain
333 GAME TESTS COMPLETE IN 1.470 min
80 required tests failed :(
exit=1
```

新增的 S8 水桶/waterlogged、S7 世界生成、S6 运行时投影测试均不在失败清单中；80 个失败与 S8 基线持平（均为既有旧链/基线 GameTest）。

### 2.3 未完成客户端验证

- 本片**未启动客户端**、未执行 auto-demo、未生成截图/视频或人工视觉对账；
- 渲染路径已编译并通过 payload 单元测试与服务器端 GameTest 回归，但真实画面（水色/生物群系 tint、透明度、层高、waterlogged 空腔、移动时快照覆盖、水下雾/实体交互）需要用户实际客户端确认；如出现叠画/缺失/颜色异常，优先检查 `LiquidFieldState` 是否收到 payload、`LiquidBlockRendererMixin` 是否跳过原版水、以及 `LiquidFieldRenderer` 的体素/层高日志。

## 3. 仍未完成（不能宣称完成全部 S）

1. 其余原版适配器（炼药锅/瓶子/农田/实体/船/混凝土/海绵/灭火/熔岩/滴水石/气泡柱/钓鱼/压力破裂）未接入。
2. finite 模式旧气体/热/环境账仍为 detached 内存 checkpoint，不持久化。
3. 旧链仍存在，80 个旧链/基线 GameTest 失败待清理。
4. 未运行客户端截图、smoke-server、完整验收矩阵。
5. 服务端 v1 视图推送目前为近玩家全量快照（±48×±32），后续应改分区块增量并补性能预算；当前用于体验与渲染验证。
6. `WaterSpecies` 仍走 neutral anchor 绑定组合，尚未接完整 `WaterRoleResolver` 生产候选集。
