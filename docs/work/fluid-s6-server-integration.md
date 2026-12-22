# 流体系统 v1 · S6 服务器接入切片记录（2026-12-22）

状态：**首个服务器接入切片实现，未完成 S5/S6 全量验收**。本片把 `FluidWorldSavedData`、`LiquidWorldTicker`、真实 `Level` 几何与方块投影接到 `Elesora` 的启动/`ServerTickEvent` 入口，并加入旧链隔离守卫与实验性 `/elesora fluidv1` 命令；默认新世界仍由旧链运行，未自动切换有限水模式，尚未接入原版水桶/炼药锅/农田/实体/客户端等完整适配器，也未删除旧链。基线 `HEAD 6b8231e`。

## 1. 本片新增/修改

### 1.1 `world.FluidServerRuntime`

- 维度级运行时状态：`FluidWorldSavedData`、已投影管理位置集合、可选主水/water-like 物种、首次投影标记。
- `enable(ServerLevel)`：先执行 `LegacyFluidGuard.inspect(worldRoot)`，发现旧流体数据即拒绝（`IllegalStateException`）；通过后从 `FluidWorldSavedData.get(level)` 加载/建立 v1 元数据并激活。
- `activate(ServerLevel, FluidWorldSavedData, primaryWater, waterLike)`：供已加载数据或真实世界测试注入内存数据，校验 metadata current 后激活；`enable` 复用同一路径。
- `onServerStarted(MinecraftServer)`：扫描各维度；存在 `elesora_fluid_v1.dat` 时尝试激活，激活被旧数据拒绝时记录 ERROR；不存在 v1 数据但检测到旧档时记录 WARN 并保持旧链。
- `tick(ServerLevel)`：激活时执行 `FluidWorldSavedData.tick(table, LiquidGeometry.forLevel(level))` 并把投影推送到真实 `ServerLevel`；未激活返回 false，由旧 `LiquidFieldTicker` 接管。
- `commit/clear/disable/status/cell/manages`：供命令、测试及旧链 mixin 查询，所有内容仍由 `LiquidWorld`/`FluidContent` 单一持有。

### 1.2 `world.LiquidLevelProjection`

- 真实 `ServerLevel` 投影：由 `LiquidProjection.View` 生成液体方块状态（`FluidRules.anchor("neutral").fluid()` 解析流体，使用 `createLegacyBlock()` 并设置 `LiquidBlock.LEVEL` 0..7），不写死具体方块名。
- 管理位置集合记录已投影格；空内容清除先前投影的液体方块，不覆盖普通实心方块；`WATERLOGGED` 方块按 `AqueousView` 派生结果设置/清除布尔值，容量仍来自 `LiquidGeometry` 形状空腔。
- `clearManaged` 只清理运行时自己投影的位置。
- `LiquidGeometry.forLevel(Level)`：真实 `Level` 的 `LiquidFlowSystem.Geometry` 适配器，未加载区块/建筑高度外返回 0，避免查询触发区块加载。

### 1.3 `LiquidWorldTicker` / `FluidWorldSavedData`

- `LiquidWorldTicker.Step` 增加 `changedPositions`（排序不可变集合），供运行时只投影变化格。
- `FluidWorldSavedData.tick(table, geometry)`：调用 ticker，变化时标脏。
- `FluidWorldSavedData.clear()`：把当前所有 cell 通过 journal 事务清空并标脏。

### 1.4 `Elesora` 与旧链隔离

- `ServerTickEvent.Post`：先调 `FluidServerRuntime.tick(level)`；未激活才调用旧 `LiquidFieldTicker.tick(level)`。
- `ServerStartedEvent`：完成元素表/绑定初始化后调用 `FluidServerRuntime.onServerStarted(server)`。
- 新增命令 `/elesora fluidv1 status|enable|disable|clear`（enable/disable/clear 需权限 2）。
- 旧链守卫：
  - `LiquidFieldTicker.tick` 在 v1 active 维度直接返回；
  - `NativeLiquidBridge.chunkLoaded` 在 v1 active 维度不再创建旧 `ContentField`；
  - `WaterloggedFluidMixin` 在 v1 active 维度跳过旧桥/旧库存，仅取消 managed 位置的 vanilla 流体 tick/spread；
  - `LevelLiquidProjectionMixin` 在 v1 active 维度跳过旧投影/保护。
- 修复旧链 `LiquidFieldManager.flushSync` 在 GameTest 无网络连接玩家上发送 payload 的 NPE（`player.connection == null` 跳过），使 GameTestServer 可运行到结束；该问题不是本片新引入，但阻塞了真实服务端验证。

## 2. 行为边界

- **默认仍为旧链**：`onServerStarted` 只自动加载已有 `elesora_fluid_v1.dat` 的维度；全新世界不会自动写入 v1 元数据或切换有限水，需显式 `/elesora fluidv1 enable`（且旧档存在时会被拒绝）。所以“新世界默认有限水模式”仍未达成。
- **旧世界拒绝分两层**：`FluidWorldSavedData.get`/`FluidServerRuntime.enable` 对旧流体文件明确拒绝；`onServerStarted` 对尚未切到 v1 的旧世界记录 WARN，保留旧链可用性，避免当前未完成适配前破坏现有世界。
- **尚未完成**：新世界世界生成水初始化/海洋紧凑来源账、`ContentField`/`Reservoir*` 删除、原版水桶/炼药锅/瓶子/农田/实体/船/混凝土/海绵/灭火/熔岩/滴水石/气泡柱/钓鱼/超压破裂真实适配器、客户端 `LiquidView` payload/renderer 接线、`/reload` 后运行时元数据/角色快照同步、smoke-server 与客户端截图证据。

## 3. 测试与证据

### 3.1 单元测试

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.presentation.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" \
  --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 3s`；结果 XML 汇总 `suites=26 tests=58 failures=0 errors=0 skipped=0`。

### 3.2 GameTest

- 新增 `src/test/java/com/agsl/elesora/materialize/liquid/FluidV1IntegrationGameTests.java`：
  - 在真实 `ServerLevel` 用独立内存 `FluidWorldSavedData` 激活运行时，设置隔离石墙与下方支撑；
  - 通过 `FluidServerRuntime.commit` 写入 1 满格水源，验证投影为 `LiquidBlock` level 0；
  - 调 `FluidServerRuntime.tick`，验证两格各 0.5 派生体积、投影 level 4、实心邻居未被覆盖、运行状态 cells/managed=2；
  - 调 `clear` 验证投影方块清除、cells=0，最后禁用并恢复原始 BlockState。
- 首轮 GameTest 发现清理用 `Level.removeBlock` 会按当前流体状态回填水方块，导致投影未清除；已改为写入 `Fluids.EMPTY.defaultFluidState().createLegacyBlock()` 并重跑。
- 复跑命令与汇总（日志保存在 worktree `build/s6-gametest.log`）：

```text
.\gradlew.bat runGameTestServer --offline --console=plain
330 GAME TESTS COMPLETE IN 1.761 min
79 required tests failed :(
exit=1
```

- 新用例批次 `serial_fluidV1ServerRuntime:0 (1 tests)` 已运行且不出现在失败清单中，即 `serverruntimeprojectsticksandclearsreallevel` 通过；启动日志记录 `fluid v1 enabled: dimension=minecraft:overworld cells=0 transaction=0 ruleHash=77`，旧世界维度记录 `fluid v1 inactive for legacy world ...` WARN。
- 79 个失败均为旧链/既有基线 GameTest（水桶、储量体、相变、界面格式、生物掉落等）；本片未宣称它们通过，也未删除或跳过这些断言。

## 4. 后续闭环

1. 将 `FluidServerRuntime` 从显式 opt-in 升级为新世界默认：在世界创建时写 `FluidWorldMetadata.FINITE`，移除旧链对同一维度的写入并实现世界生成水源有限化。
2. 逐项接入原版水循环适配器与 GameTest（水桶、炼药锅、瓶子、waterlogged、农田、实体/船、混凝土、海绵、灭火/熔岩、滴水石/气泡柱/钓鱼、超压破裂）。
3. 将 `LiquidView` 接到网络 payload/客户端只读渲染并补客户端截图；运行 smoke-server；确认无双重 owner 后删除旧链并统一清理。
