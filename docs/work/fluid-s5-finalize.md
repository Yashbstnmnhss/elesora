# 流体系统 v1 · S5 收尾与验收记录（2026-12-22）

状态：**S5 纯内核收尾实现完成；S5 完整验收未达成**。本片新增世界 tick 事务提交、相平衡缓存与只读客户端视图核心，并完成依赖/旧链边界审计；但没有删除旧流体链，也没有把新内核接入真实服务器事件、原版方块/物品、GameTest、客户端渲染或 `smoke-server.ps1`。因此不能声称“新世界默认有限水”“旧链已退场”或“原版水行为清单已通过”。

基线 `HEAD ed4a283`；计划见 `docs/work/fluid-system-v1-plan.md`；S0–S4 记录见 `fluid-s0-core.md`、`fluid-s1-world-core.md`、`fluid-s2-aqueous.md`、`fluid-s3-environment.md`、`fluid-s4-equilibrium.md`。

## 1. 本片新增

### 1.1 `world.LiquidWorldTicker`

- 每步流程：`world.snapshot()` → `LiquidFlowSystem.step(table, before, geometry)` → `LiquidFlowSystem.changes(before, after)` → `world.commitChanges(changes)`。
- 提交前校验派生总体积守恒（相对误差 `1e-7`），不守恒直接拒绝提交并抛异常。
- 没有变化时返回 `changed=false`、不递增事务号、不写 journal；有变化时返回变化格数、事务号、前后体积和提交后只读快照。
- `totalVolume(table, snapshot)` 按 `VolumeModel` 派生，不维护独立体积库存。
- 快照和 `Step.snapshot` 均为有序不可变 `TreeMap` 视图。

### 1.2 `equilibrium.LiquidEquilibriumCache`

- 有界 LRU 缓存（构造要求容量 > 0），键由 `element table` 指纹、`FluidRules.Interaction`（气体常数/摩尔体积/临界 χ/全部 override）、规则哈希 `ruleHash`、完整 `FluidContent`（逐物种量 + 温度）组成。
- 相同内容/规则/规则哈希命中并复用同一 `LiquidEquilibrium.Result`；内容、温度、规则 override 或规则哈希变化均 miss。
- 提供 `invalidate()` 清空、`size()`、`stats()`（hits/misses/evictions/size）；超出容量淘汰最旧条目，不无限增长。
- 方法 `synchronized`，保证服务端线程与只读视图构建调用时的缓存状态确定性。

### 1.3 `presentation.LiquidView` / `LiquidViewBuilder`

- 只读客户端载荷记录：`LiquidView(List<Cell>)` + `Cell(packedPos, volume, fraction, vanillaLevel, source, aqueous, hot, waterLikeFraction, temperature, phaseCount, tint)`，带 codec。
- `LiquidViewBuilder.build(table, snapshot, waterLikeSpecies, primaryWater, geometry[, cache])`：
  - 按 `BlockPos` 排序输入 snapshot，不修改调用者 `Map`/`FluidContent`/`LiquidWorld`；
  - 复用 `LiquidProjection`、`AqueousView` 和有界 `LiquidEquilibriumCache` 派生体积、水位投影、含水能力、温度、相数与颜色；
  - 输入顺序变化得到相同视图；不依赖客户端类，也不写回任何状态。
- 当前仅为服务端可生成/可序列化的视图核心，尚未挂接网络 payload、客户端渲染或现有 `LiquidFieldPayload` 通道。

## 2. 测试与证据

新增测试：

```text
src/test/java/com/agsl/elesora/materialize/liquid/world/LiquidWorldTickerTest.java
src/test/java/com/agsl/elesora/materialize/liquid/equilibrium/LiquidEquilibriumCacheTest.java
src/test/java/com/agsl/elesora/materialize/liquid/presentation/LiquidViewBuilderTest.java
```

定向测试命令：

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.presentation.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" \
  --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 3s`；测试结果 XML 汇总 `suites=25 tests=56 failures=0 errors=0 skipped=0`。

覆盖内容：

- ticker：重力/找平后事务号递增、前后派生体积相等、逐物种总量守恒、保存加载后快照一致、稳定后重复 step 不产生新事务；空世界与非法参数。
- cache：同输入命中/复用、温度/override/ruleHash 变化 miss、LRU 容量淘汰、`invalidate()` 后重新计算、非法容量拒绝。
- view：排序、满格 source 投影、部分液位 level、aqueous/温度/相数/颜色派生、输入快照不被修改、JSON codec 往返、输入插入顺序改变结果不变。

## 3. 清理与边界审计

执行的检查（在当前 S5 worktree）：

```text
git grep -n "//\|/\*\|java\.util\.[A-Za-z]*\.\|java\.nio\.[A-Za-z]*\." -- <S0-S5 新增源码与 FluidRules.java>
```

- 新增源码无注释、无 `java.util.*`/`java.nio.*` 全限定名；检查输出中均是正常 `import` 行。
- `LiquidView`/`LiquidViewBuilder`/`world`/`equilibrium`/`core` 中没有 `net.minecraft.client` 或 `presentation.client` import。
- 新内核在真实生产入口的引用检查：

```text
git grep -n "LiquidWorldTicker\|LiquidEquilibriumCache\|LiquidViewBuilder\|FluidWorldSavedData\|LegacyFluidGuard" \
  -- src/main/java/com/agsl/elesora/Elesora.java \
     src/main/java/com/agsl/elesora/materialize/FluidCheckpoint.java \
     src/main/java/com/agsl/elesora/materialize/liquid/ContentField.java \
     src/main/java/com/agsl/elesora/materialize/liquid/LiquidFieldTicker.java
```

结果：无匹配。即新内核尚未被服务器启动、区块加载、方块投影或事件路径调用。

旧链引用统计（`git grep -l <符号> -- src/main/java` 文件数）：

```text
ContentField 34
Reservoir 25
SubstanceLiquidBlockEntity 23
NativeLiquidBridge 10
InfiniteWaterSupply 6
LiquidFieldManager 22
LiquidFieldTicker 5
LiquidBatch 6
LiquidGravity 6
LiquidPlacement 4
LiquidEntitySupport 7
```

## 4. S5 未完成项与阻塞原因

以下为 S5 计划验收要求，目前明确**未完成**：

1. **旧链退场未执行**：`ContentField`、`Reservoir*`、`SubstanceLiquidBlockEntity`、`NativeLiquidBridge`、`InfiniteWaterSupply`、旧 `LiquidField*`/`LiquidBatch`/`LiquidGravity`/`LiquidPlacement`/`LiquidEntitySupport` 仍被 34/25/23 等数量生产文件引用；新内核没有任何真实方块/物品/事件写入路径。现在删除旧链会直接破坏当前可运行代码与旧测试，且无法用新链替代，不满足计划“先在新世界路径稳定后删除”的前置条件。
2. **真实服务器集成未完成**：`FluidWorldSavedData.get`/`LegacyFluidGuard` 只有纯类与单测；`Elesora` 启动事件未调用，`LiquidWorldTicker` 未挂到 `ServerTickEvent`，没有 `ChunkLiquidStore` 的区块 attachment/保存装载接线。当前世界仍走旧 `ContentField`/`FluidCheckpoint` 链，不能把新内核单测当作新世界已默认有限水。
3. **原版投影/方块/物品/实体未接线**：水桶、空桶、炼药锅、瓶子、waterlogged、农田、实体/游泳/溺水/船、混凝土、海绵、灭火/熔岩遇水、滴水石/气泡柱/钓鱼、密闭容器超压破裂均没有真实事件/方块/物品适配器调用新内核；S2/S3/S4 的纯模型尚未进入世界。
4. **客户端/网络未接线**：`LiquidView` 已在服务端侧可序列化，但没有网络 payload 发送、客户端只读缓存/renderer、分层高度/颜色/tooltip 截图或窄屏验证。
5. **GameTest / smoke / 客户端证据缺失**：本片未运行 `runGameTestServer`、`tools/smoke-server.ps1` 或客户端 auto-demo；S0–S4 也只运行了单元测试。因此不能宣称逐物种/热量/owner 审计矩阵全绿，也不能宣称 v1 原版验收清单通过。
6. **完整测试套件未在 S5 重跑**：S0 曾运行完整套件得到 `1362 tests, 28 failed, 2 skipped`，失败项为与本片文件不重叠的既有基线问题；S5 只通过了上述 56 个定向测试。完整套件仍需在整合并行改动后重跑并逐项确认。

## 5. 后续实际闭环所需步骤（不改变已锁定决策）

1. 在 `Elesora` 启动/世界加载路径接入 `LegacyFluidGuard`（新世界写 `FluidWorldMetadata.FINITE`；旧世界明确 WARN/拒绝且不删除旧档）以及 `FluidWorldSavedData`/`LiquidWorldTicker` 的服务端 tick；先以只读/影子模式对账，确认不产生双 owner 后再禁用旧链。
2. 把 `LiquidGeometry`/`LiquidProjection` 接到真实 `Level`/`Chunk`/`FluidState`/`WATERLOGGED` 投影，并在原版流体 tick/放置/破坏入口拦截旧写入。
3. 逐项接入 S2/S3/S4 的原版薄适配器与 `LiquidTransaction`/journal 提交；补充 GameTest 与客户端视图/渲染验证。
4. 在新路径 GameTest/客户端/守恒对账通过后，按计划删除旧链并从 `Elesora` 移除 `LiquidFieldTicker`/`NativeLiquidBridge` 等旧入口；最后重跑完整单元测试、GameTest、smoke 与客户端证据并更新本记录及系统文档。

## 6. 文档同步说明

- 已更新 `docs/work/fluid-system-v1-plan.md` 顶部进度说明，区分“已实现的纯内核切片”和“尚未完成的真实集成/S5 退场”。
- `docs/DESIGN.md`、`docs/systems/07-materialize.md`、`docs/systems/10-vanilla-integration.md`、`docs/UNIFIED-MATTER-PLAN.md` 在主树仍有并行未提交改动，本片未覆盖修改，待整合时统一同步。
