# 流体系统 v1 · S1 世界内核记录（2026-12-22）

状态：S1 纯世界内核与持久化契约实现；服务器/区块事件、原版方块投影和客户端渲染尚未接线（不是可启动的新流体世界）。基线 `HEAD 39b8b35`，计划见 `docs/work/fluid-system-v1-plan.md`。S0 记录见 `docs/work/fluid-s0-core.md`。

## 1. 本片新增

### 1.1 区块存储与持久化

- `world.ChunkLiquidStore`：每个 `ChunkPos` 拥有独立 `BlockPos -> FluidContent` 映射；空内容移除条目不保留幽灵格；`save()/load(CompoundTag)` 使用 `FluidContent.CODEC`（经 `FluidContentTag`）往返。
- `world.LiquidWorld`：按 `ChunkPos.toLong()` 管理区块 store（有序 `TreeMap<Long, ...>`）；提供 `cell/put/snapshot/size/save/load/loadedChunks`、`commitChanges` 和 `apply(Transaction)`；保存 `last_transaction` 以支持 journal 幂等。
- `world.LiquidJournal`：`Change(pos, before, after)` / `Transaction(id, changes)`；`capture` 按位置排序生成前后差分，`write/read` 持久化；重放时若当前已是 after 跳过、若是 before 应用、其他状态抛冲突，先整体校验再写入。
- `world.FluidWorldSavedData`：维度级 `SavedData` 包装 `LiquidWorld` + `FluidWorldMetadata` + 可选 pending journal；构造/加载时恢复 pending；`get(ServerLevel)` 创建新世界时用 `LegacyFluidGuard` 检查旧流体文件并在发现旧档时明确拒绝（不删除旧文件）；保存/加载 metadata/world/pending。**当前尚未在 `Elesora` 启动路径挂载。**

### 1.2 几何、水源基线与流动

- `world.LiquidGeometry`：`fullVolume()` 读取 `FluidRules.V1.world.source_cell_volume`；自由/可替换方块容量为满格，带 `WATERLOGGED` 属性的方块容量由形状空腔 `voidFraction` 决定且**不依赖布尔值真假**，普通实心方块容量 0；纯函数 `capacityFor/free/waterloggable/voidFraction` 可单测。
- `world.WorldgenWaterBaseline`：按 `ElementTable` + 水物种 `CompositionData` 的派生 `molarVolume` 创建 `1 满格` 水源 `FluidContent`（温度可指定）；`sources` 为位置集合生成基线映射；`baselineTag` 提供初始源账候选 tagged 形式。
- `world.LiquidTransfer`：按派生体积比例拆分 `FluidContent`（保留逐物种比例与温度），`credit` 校验容量并按热容混合温度；超过容量返回 null，拒绝而不是截断。
- `world.LiquidFlow`：多边流动联合求解，先下行边后横向边，按源可用量/目标剩余容量/请求量做带比例缩放的有界分配；任何源出量不超过源库存、任何目标接收不超过容量；最后按物种量/温度混合写入结果。修复过比例缩放 >1 导致的超分配（以测试锁定）。
- `world.LiquidFlowSystem`：从当前 cell 快照和 `Geometry` 接口生成下行优先/横向水位差边并调用 `LiquidFlow.settle`；提供 `changes(before, after)` 差分。
- `world.LiquidProjection`：`View(volume, fraction, vanillaLevel, source)` 纯投影；满格为 `vanillaLevel=0/source=true`，部分体积为 1..7 flowing level，空为 8；不改变库存。

## 2. 测试与证据

新增测试：

```text
src/test/java/com/agsl/elesora/materialize/liquid/world/ChunkLiquidStoreTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/LiquidWorldTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/LiquidGeometryTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/LiquidTransferFlowTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/LiquidFlowSystemTest.java
src/test/java/com/agsl/elesora/materialize/liquid/world/FluidWorldSavedDataTest.java
```

定向测试命令：

```text
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.world.*" \
  --tests "com.agsl.elesora.materialize.liquid.core.*" \
  --tests "com.agsl.elesora.materialize.liquid.equilibrium.*" \
  --tests "com.agsl.elesora.materialize.liquid.FluidRulesV1Test" --offline --console=plain
```

结果：`BUILD SUCCESSFUL in 3s`，37 个测试通过。

覆盖：Chunk store 空条目清理与 NBT 往返；LiquidWorld 跨 chunk/保存加载；journal 原子预检、幂等重放、冲突拒绝；SavedData metadata/world/pending 恢复；几何容量与 WATERLOGGED 布尔解耦；体积拆分/容量拒绝/温度混合；多源不超填、总量守恒、下行优先；两格横向半步找平、满格下移、source/flowing 投影；有限水源基线派生体积=满格。

## 3. 已知边界与下一步

- 本片没有接入 `ServerLevel` 事件/`ChunkEvent`/`FluidWorldSavedData.get` 启动路径，也没有把 `LiquidWorld` 投影到真实方块/`FluidState`、生成新世界有限海、处理放置挤占或发客户端只读视图；`LegacyFluidGuard` 的服务器拒绝路径仍需接线验证。
- 尚未实现与旧 `ContentField`/`Reservoir`/`SubstanceLiquidBlockEntity` 的切换或禁用；S5 才按计划删除旧链。
- 下一步（S1 接线/S2）需要在隔离切片中接入服务器初始化与新世界模式、区块事件、真实方块投影/客户端 payload，并补 GameTest/客户端证据；当前不能宣称新世界已默认有限水或原版水行为循环已完成。
