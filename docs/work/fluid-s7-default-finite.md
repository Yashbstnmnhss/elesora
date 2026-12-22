# 流体系统 v1 · S7 新世界默认有限水与水源初始化记录（2026-12-22）

状态：**默认有限水激活与新世界加载区块水源初始化实现，仍未完成 S5/S6/S7 全量验收**。本片让无旧流体数据的全新世界默认进入 `FINITE_NEW` 并写入 v1 元数据，按区块预算扫描真实原版水源/流水/waterlogged 方块生成初始 `FluidContent`；旧世界（存在旧流体文件）继续记录 WARN 并保留旧链。`WaterSpecies` 暂时通过 `rules/fluid.json` 的 `neutral` anchor 物品从绑定组合解析，尚未接入完整 `WaterRoleResolver` 候选集；原版交互适配器、客户端、气体/热账持久化迁移和旧链退场仍未完成。

基线 `HEAD d6e8f38`。

## 1. 本片新增/修改

### 1.1 默认世界模式与启动激活

- `FluidServerRuntime.modeForRoot(Path)` / `ServerMode`：
  - 空世界根（无旧流体文件、无 `elesora_fluid_v1.dat`）→ `FINITE_NEW`；
  - 仅有 `elesora_fluid_v1.dat` → `FINITE_EXISTING`；
  - 存在任何旧流体文件（优先于 v1 元数据）→ `LEGACY`。
- `FluidServerRuntime.mode(MinecraftServer)` 按服务器缓存模式；`deferOldChain(ServerLevel)` 在 finite 或已激活时返回 true。
- `onServerStarted(MinecraftServer)`：
  - `FINITE_NEW`/`FINITE_EXISTING`：解析 `WaterSpecies.fromRules()`，为所有维度调用 `enable(level, water, waterLike)`，写入/加载 `FluidWorldMetadata` 并激活运行时；
  - `LEGACY`：记录 WARN，不激活 v1，旧链继续运行。
- `onChunkLoaded` / `onChunkUnloaded` 与 `Elesora` 的 `ChunkEvent.Load/Unload` 监听接线，将 finite 维度的已加载区块排入水源初始化队列。
- `onServerStopped` 清理激活态、模式缓存与初始化队列。

### 1.2 有限世界水源初始化

- `world.WorldgenWaterInitializer`：
  - 按区块游标、每 tick `WORLDGEN_BLOCK_BUDGET=1024` 扫描；空 section 用 `maybeHas` 跳过，不逐格生成对象；
  - 识别 `rules/fluid.json` 中 `neutral` anchor 对应流体（同时接受 source `water` 与 flowing `flowing_water` 类型）；
  - source 方块 → 满格 `FluidContent`；level 1..7 流水 → 按 `LiquidVolume.LEVELS` 比例初始化有限体积；`WATERLOGGED` 方块 → 按 `LiquidGeometry` 形状空腔容量初始化；
  - 跳过已有 v1 cell 的位置；不转换 `air`/非目标流体；
  - `scanChunk(level, table, waterSpecies, chunk)` 供真实世界 GameTest 同步扫描；`convert` 为可复用的单格转换入口。
- `FluidServerRuntime.tick` 先处理一批世界生成 cell、提交 journal 并投影，再执行既有流动 tick。
- `world.WaterSpecies`：从 `FluidRules.anchor("neutral").item` 经 `CompositionStore` + `ContainerView` 去壳解析主水 `CompositionData`；找不到时返回 empty 并由运行时记录 ERROR。后续需替换为完整角色求解器候选选择。

### 1.3 旧链停写与隔离

- `FluidCheckpoint.get` 在 `deferOldChain(level)` 时返回每维度内存 detached checkpoint，不注册到 `DimensionDataStorage`，避免旧链气体/热/交换/内容账在 finite 新世界写出 `elesora_fluids.dat` 触发下次启动误判旧世界；代价是这些旧账在 finite 模式下不持久化（待迁移到新事务）。
- `ContentField.get` 复用 detached checkpoint 的空 field，不再单独创建旧文件。
- `LiquidFieldTicker`、`NativeLiquidBridge.chunkLoaded`、`LevelLiquidProjectionMixin`、`LiquidPlacementMixin` 在 `deferOldChain` 时跳过旧链。
- `WaterloggedFluidMixin` 在 finite 模式取消原版流体 tick/spread；v1 运行时接管已加载有限 cell 的流动与水位投影。
- `LiquidBucketInteraction` 在 finite 模式取消旧链水桶交互（返回 FAIL，阻止与 v1 账本脱同步）；`NativeLiquidPickupMixin` 阻止对 managed 位置的 vanilla 拾取；`Elesora` 的旧海绵/旧放置吸收/旧玩家同步在 finite 模式跳过。
- 已知代价：水桶/炼药锅/瓶子/海绵等 v1 原版适配器尚未实现，finite 新世界这些交互当前不可用或保持原版占位，不能宣称玩法闭环。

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

结果：`BUILD SUCCESSFUL in 4s`；结果 XML 汇总 `suites=28 tests=73 failures=0 errors=0 skipped=0`。

新增 `FluidServerModeTest` 覆盖：空世界根 `FINITE_NEW`、仅 v1 元数据 `FINITE_EXISTING`、旧文件优先 `LEGACY`（同时存在 v1 数据时仍 LEGACY）。

### 2.2 GameTest / 真实服务器

- 新增 `src/test/java/com/agsl/elesora/materialize/liquid/FluidV1WorldgenGameTests.java`：
  - 在真实 `ServerLevel` 同一区块放置 source 水、level 6 流水、waterlogged 楼梯与空气；
  - 调 `WorldgenWaterInitializer.scanChunk` 验证 source 满格、流水 `0.25` 满格体积、waterlogged 为部分空腔体积、空气不产生 cell；
  - 还原原始 BlockState。
- **新世界默认激活证据**：在全新运行目录执行 `runGameTestServer`，启动日志实际输出：

```text
fluid v1 enabled: dimension=minecraft:overworld cells=0 transaction=0 ruleHash=-2039914840885289964
fluid v1 default finite: mode=FINITE_NEW dimension=minecraft:overworld cells=0 transaction=0
fluid v1 default finite: mode=FINITE_NEW dimension=minecraft:the_nether cells=0 transaction=0
fluid v1 default finite: mode=FINITE_NEW dimension=minecraft:the_end cells=0 transaction=0
```

  该次全量运行因旧链 GameTest 在默认 finite 世界等待旧流动/旧适配而超时，未作为全量通过证据。
- **旧链兼容基线复跑**：在 worktree 本地 `run/world/data/elesora_fluids.dat` 放入空 legacy checkpoint（仅测试生成目录，不提交）后复跑，确认旧链测试仍按 legacy 路径运行：

```text
.\gradlew.bat runGameTestServer --offline --console=plain
331 GAME TESTS COMPLETE IN 1.763 min
80 required tests failed :(
exit=1
```

  新增 `serial_fluidV1Worldgen:0` 与 `serial_fluidV1ServerRuntime:0` 均不在失败清单中（通过）；80 个失败均为既有旧链/基线 GameTest（储量体、相变、水桶旧链、界面格式等）。

### 2.3 尚未执行的验证

- `tools/smoke-server.ps1` 正常启动 smoke 未跑（仅通过 fresh GameTest 启动日志验证默认激活）。
- 客户端 auto-demo/截图未跑；`LiquidView` 尚未接网络 payload/客户端渲染。

## 3. 仍未完成（不能宣称完成全部 S）

1. **原版水循环适配器未接入**：finite 模式下旧水桶交互被禁用，炼药锅/瓶子/waterlogged 桶交互/农田灌溉/实体、船、溺水/混凝土/海绵/灭火/熔岩/滴水石/气泡柱/钓鱼/超压破裂等仍缺 v1 适配器与 GameTest。
2. **旧气体/热/环境账在 finite 模式使用 detached 内存 checkpoint，不持久化**；需迁移到新事务/SavedData，不能把当前状态当成完整气体/热能闭环。
3. **旧链仍存在**：`ContentField`/`Reservoir*`/`SubstanceLiquidBlockEntity`/`NativeLiquidBridge`/`InfiniteWaterSupply`/旧 `LiquidField*` 未被删除；80 个旧链/基线 GameTest 失败需在退场时替换或清理。
4. **客户端/网络未接线**：无 `LiquidView` payload 发送、客户端只读缓存/渲染、分层/tooltip/窄屏截图。
5. **角色求解未接生产候选集**：`WaterSpecies` 目前走 `rules/fluid.json` 的 neutral anchor 物品绑定组合；需接 `WaterRoleResolver` 世界候选与世界快照并持久化。
6. **完整验收矩阵未绿**：缺少逐物种/热量/owner 对账矩阵、smoke-server 与客户端证据。
