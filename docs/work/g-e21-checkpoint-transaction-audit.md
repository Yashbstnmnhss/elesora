# 普通模型静态审计：G-E21 `FluidCheckpoint.transact` 与液场蒸发、气体候选提交、潜热写入的先后（2026-12-22）

状态：只读静态审计 + 待执行验收案例；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令、客户端，也未做真实断电/文件中断测试。基线 `HEAD ad4abfd`。未修改生产代码、规则或数据。内存事务或编译通过不称为真实断电通过。前置证据：`docs/work/g-e18-liquid-evaporation-audit.md`、`docs/work/g-e05-gas-thermal-audit.md`、`docs/work/g-e13-gas-heat-source-temp-audit.md`、`docs/work/g-e14-free-volume-node-creation-audit.md`。

## 1. 结论摘要

- `FluidCheckpoint.transact`（`FluidCheckpoint.java:50-59`）只是 `begin()/finish()` 包裹的**同线程内存重入标志**：`begin` 若 `exchanging` 已 true 返回 false（不执行 action）；否则置 true，`try { action.getAsBoolean() } finally { exchanging=false }`。它**无回滚、无旧值快照、无 WAL、无跨文件提交、不捕获异常**；`exchanging` 为普通 `boolean`（非 volatile/无锁），仅适合服务端单线程假设。
- `exchanging=true` 期间：`FluidCheckpoint.isDirty()` 返回 false（`FluidCheckpoint.java:145-147`），`FluidCheckpoint.save` 若非预期调用会抛 `IllegalStateException("Cannot snapshot a fluid transaction in progress")`（`:197-201`）。`FluidPart.setDirty` 仍会把 owner (`FluidCheckpoint`) 标脏（`FluidPart.java:5-21`）；`finish()` 后 dirty 恢复可见，因此 **action 返回 false 不等于无副作用**（取决于调用方是否在返回 false 前改过对象）。
- 生产代码中唯一调用 `FluidCheckpoint.transact` 的位置是 `LiquidFieldTicker.evaporate`（`:193-205`）；`PlayerFluidExchange` 直接调用 `checkpoint.begin()/finish()`（`:83-101,185-226`）与蒸发路径共享同一 `exchanging` 标志（嵌套时后者 `begin()` 失败跳过）。其余流体写入（`SubstanceLiquidBlockEntity.evolve`、`LiquidReaction.release`、`FormThermal`、`LiquidPlacement`、`Reservoir`、`LiquidGravity` 等）不经过 `FluidCheckpoint.transact`。
- 蒸发成功路径的**内存顺序**：`split`（事务外预计算）→ `transact` 开始 (`exchanging=true`) → `vaporize` 计算温度/容量/潜热并做范围校验 → `deposit` 检查 `gasPassage` → `GasGrid.tryDeposit`：`preview`（无写入）→ `committingSource=true` → `consume`：`field.cell(pos)==split.source()` 引用检查后 `field.put(pos, remaining)`（先改 `ContentField` cell 并标脏）→ `nodes.put(key, candidate)`（后改 `GasGrid` 节点）→ `finally committingSource=false` → `HeatLedger.addLatent(+latent)`（再改 `HeatLedger.latent` 并标脏）→ action 返回 true → `finish()` (`exchanging=false`)；随后事务外执行 `clearWaterlogged(level,pos)`（可能 `level.setBlock`）、`changed.add`、`syncChanged`。
- **同一维度检查点**：`FluidCheckpoint`（`elesora_fluids` SavedData）把 `field`（ContentField）、`reservoirs`（ReservoirHeat）、`gas`（GasSavedData：连接 `GasGrid` live）、`heat`（HeatLedger latent/environment）、`environment`（ContentLedger）、`exchanges` 打包在同一 `save` 快照中（`save` 顺序：heat、environment、exchanges、field、reservoirs、gas）；field 蒸发路径的 `field.put` + `nodes.put` + `addLatent` 在同一事务内先后写入同一 checkpoint 对象，正常保存切面三者同切快照（静态测试 `FluidCheckpointTest.liveGasAndFieldRestoreFromTheSameCut` 也以此为目标，未运行）。但这仍只是内存先后写 + `save` 拦截，不是磁盘写前日志或断电事务。
- **区块液体实体/方块状态/回执是不同文件边界**：`SubstanceLiquidBlockEntity.cell` 与方块 `LEVEL`/`AIR` 在区块（region）数据中；`PlayerFluidExchange` 的 `EXCHANGES`、`LiquidCreationReceipts`/`LiquidRemovalReceipts`/`NativeLiquidReceipts` 使用区块 attachment `ElesoraComponents.EXCHANGES`（调用 `chunk.setUnsaved(true)`）；`SubstanceLiquidBlockEntity.evolve` 无 `transact`，顺序 consume 改 BE cell → `nodes.put` 改 checkpoint 气体 → `refresh`/`setBlock`/`sync`/`syncLevel` 改方块/区块/网络 → `addLatent` 改 checkpoint 潜热；区块与 `elesora_fluids` 保存时点独立，保存中断/崩溃时不能保证一致，**不得称为原子提交**。
- 旧数据载入：`FluidCheckpoint.get` 在无 `elesora_fluids.dat` 时从旧独立文件 `elesora_liquid`/`elesora_reservoir_heat`/`elesora_gas`/`elesora_heat_ledger`/`elesora_content_ledger` 组装 v2 并 `setDirty()`；若已有文件 `version==1` 则 `migrateVersionOne(tag, ..., legacyHeat(level), legacyEnvironment(level))` 合并旧 `heat/environment` 并 `setDirty`；其他版本/缺失段/错误列表类型/坏内部条目均抛异常，不静默置空。测试 `FluidCheckpointTest` 静态覆盖多项，未运行。

## 2. `FluidCheckpoint` API 与脏标记语义（`FluidCheckpoint.java`）

| 成员/方法 | 静态行为 |
|---|---|
| 字段（`:20-28`） | `field: ContentField`、`reservoirs: ReservoirHeat`、`gas: GasSavedData`、`heat: HeatLedger`、`environment: ContentLedger`、`exchanges: CompoundTag`、`exchanging: boolean`（默认 false）。 |
| 构造（`:66-76`） | 依次对 `field, reservoirs, gas, heat, environment` 调用 `part.attach(this)`；`FluidPart.attach` 设 owner 并 `super.setDirty(false)`；之后 `part.setDirty(true)` 转发到 `owner.setDirty()`（`FluidPart.java:8-20`）。`FluidCheckpoint` 不是 `FluidPart`，自身 `setDirty` 继承 `SavedData`。 |
| `begin()/finish()`（`:38-48`） | `begin()`：若 `exchanging` 为 true 返回 false；否则置 true 返回 true。`finish()`：无条件置 false。无引用计数/嵌套计数。 |
| `transact(BooleanSupplier)`（`:50-59`） | `if (!begin()) return false; try { return action.getAsBoolean(); } finally { finish(); }`。action 返回 false 或抛异常时 `finish()` 仍执行；不吞异常、不回滚 action 内已做的内存修改。 |
| `isDirty()`（`:144-147`） | `!exchanging && (super.isDirty() || gas.needsSnapshot())`；`exchanging` 时一律 false；`gas.needsSnapshot()` 为 `live != null && (live.inventorySize()!=0 || !nodes.isEmpty())`（`GasSavedData.java:30-32`）。因此任意气体存在时 checkpoint 持续 dirty；`setDirty` 在 exchanging 时仍可置位 `super.dirty`，`finish()` 后重新可见。 |
| `save(tag, registries)`（`:197-210`） | 先检查 `if (exchanging) throw new IllegalStateException("Cannot snapshot a fluid transaction in progress")`；随后写 `version=2`，按顺序写入 `heat.save(new CompoundTag())`、`environment.save(...)`、`exchanges.copy()`、`field.save(...)`、`reservoirs.save(...)`、`gas.save(...)`。各段 save 在传入新 `CompoundTag` 上构建；若中途某段抛异常，外传异常（已构建的前段留在本次 tag/可能已被外部处理，未回滚内存对象）。`GasSavedData.save` 另有副作用：`if (live != null) nodes = live.inventory()`（`GasSavedData.java:82-88`）把当前 live 活跃+paused 快照复制到 `nodes` 再序列化。 |
| `record(player, history)`（`:61-64`） | `exchanges.put(player, history); setDirty();` 供 `PlayerFluidExchange` 在 exchange 流程内调用。 |
| `get(level)`（`:78-86`） | `level.getDataStorage().computeIfAbsent(new Factory<>(() -> migrate(level), (tag, reg) -> tag.getInt("version")==1 ? migrateVersionOne(tag, reg, legacyHeat(level), legacyEnvironment(level)) : load(tag, reg)), "elesora_fluids")`；每维度（ServerLevel DataStorage）一个实例。 |
| 旧数据路径（`:88-122,149-195`） | 见 §5。 |

## 3. 液场蒸发（`LiquidFieldTicker.evaporate`）事务内外的精确顺序

`LiquidFieldTicker.tick` 每 server tick 执行，`gameTime % EVAPORATION_INTERVAL(20)==0` 才调用 `evaporate(level)`（`LiquidFieldTicker.java:34,63-65`）；每轮最多 64 位置。逐位置：

1. 循环前（每位置）：`pos` 从 `field.after(cursor,64)` 取，先更新 `EVAPORATION_CURSOR`；若 `!hasChunkAt`/cell 空/体积≤1e-3/`!gasPassage(pos, above)`/fraction≤0/`split.vapor().isEmpty()` → `continue`（**不进入 `transact`**，cursor 已推进，无任何 checkpoint 写入）。
2. `split = LiquidPhaseChange.split(...)`（`LiquidFieldTicker.java:182-189`）在 `transact` **之外**计算：得到 `Transfer(source, remaining, vapor)`；不可变 `ContentCell`，只读引用，不改 checkpoint。
3. `FluidCheckpoint.get(level).transact(() -> { ... })`（`:193-205`）：
   - `begin()`：`exchanging=true`；若已被 `begin()`/`transact` 持有（如 `PlayerFluidExchange`）则立即返回 false，整个 lambda **不执行**。
   - lambda 内 `LiquidPhaseChange.vaporize(level,pos,table,split, consume)`（`LiquidPhaseChange.java:86-111`）：
     - `split.vapor().isEmpty()` → false；
     - 计算 `latent=latentEnergy(split)`、`gas` map/`C_src/C_liq/C_gas`、`available`、`temperature`；若容量/温度校验失败 → false（**在任何内容修改前**）；
     - `cooled = remaining.empty()? EMPTY : remaining.withTemperature(temperature)`；
     - `deposit(level,pos,table,split.vapor(),temperature,consume)`（`:75-84`）：先 `gasPassage(pos, pos.above())`（失败 → false，无修改）；构造 `batch`；调用 `gasGrid().tryDeposit(pos.x, pos.y+1, pos.z, batch, temperature, consume)`。
   - `GasGrid.tryDeposit`（`GasGrid.java:526-542`）：
     - `candidate = preview(...)`（`:567-606`）：检查 `committingSource`（当前 false）、目标 `paused`、`unavailable.blocked`（chunk 未加载）、amounts 非空、温度有限>0、新目标时 `nodes.size()>=budget`；构建 candidate（与已有节点 `mergeInto` 混合/校验 parts 增量和浮点容差）；**只构建对象，不改 `nodes`**；失败返回 null → `tryDeposit` false，无 `consume`。
     - `committingSource = true`；`try { if (!consume.getAsBoolean()) return false; nodes.put(key(x,y,z), candidate); return true; } finally { committingSource = false; }`。
       - `consume`（来自 `LiquidFieldTicker` `:194-200`）：先 `if (field.cell(pos) != split.source()) return false;`（引用相等检查；若 false，无 `field.put`、无 gas 写入）；否则 `field.put(pos, remaining)`（`ContentField.java:224-236`）：empty 时从 `cells` 删除/清 `orderedPositions`/`setDirty()`，非空 `cells.put(pos.immutable(), cell)` 并 `setDirty()`；返回 true。**这是最早的 checkpoint 内存修改**。
       - consume 返回 true 后 `nodes.put(...)`（**第二个修改**；当前 `GasGrid` live 节点被替换/新增，`GasSavedData.live` 指向该 grid，`isDirty` 的 `gas.needsSnapshot` 将看到库存；`GasSavedData.nodes` 字段直到 save 才更新）。`nodes.put` 是 HashMap put，无校验失败返回，但理论上可抛运行时异常（OOM 等）。
     - `tryDeposit` 返回 true → `vaporize` 返回 true。
   - lambda 内 `if (transferred) HeatLedger.addLatent(level, LiquidPhaseChange.latentEnergy(split))`（`:201-203`）：`HeatLedger.get(level)` → `FluidCheckpoint.heat()`；`data.latent += delta`（delta!=0&&finite 时）并 `setDirty()`（`HeatLedger.java:108-115`）。**这是第三个修改**。
   - lambda 返回 `transferred`；`transact` `finally` 调 `finish()` 置 `exchanging=false`。
4. 调用方拿到 `committed`：
   - 若 false：`continue`（不 `clearWaterlogged`、不 `changed.add`；若 `transact` 是因外层已交换而返回 false 则无任何执行；若正常拒收则无修改）。
   - 若 true：**事务外** `LiquidFieldManager.clearWaterlogged(level, pos)`（`:209`；若方块 `WATERLOGGED=true` 调用 `level.setBlock(..., flags 2)`）；`changed.add(pos)`；循环后 `syncChanged(level, changed)`（`LiquidFieldManager.sync`，`:215`）。
5. 顺序总结：`split`（事务外只读）→ `field.put`（ContentField 内存+脏）→ `nodes.put`（GasGrid live 节点）→ `HeatLedger.addLatent`（latent 内存+脏）→ `exchanging=false` → `clearWaterlogged`（方块状态/区块内存修改，事务外）→ 网络同步。后两者与 checkpoint 不在同一防护范围，且 `clearWaterlogged` 在 `transact` 结束后才可能失败/被保存穿插。

### 3.1 拒收/失败各点状态

| 失败点（`LiquidFieldTicker.evaporate` 路径） | 修改过的对象 | `transact` 返回 | 备注 |
|---|---|---|---|
| 外层未验证（未加载/空/太小/无 passage/fraction≤0/无 vapor） | 无 | 未调用 `transact` | cursor 已推进，无 dirty 变化（除无）。 |
| `transact` 因 `exchanging` 已 true 直接 false | 无 | false（未执行 action） | 静默跳过当前位置；仍推进 cursor；下一轮再试（若外层结束）。 |
| `vaporize` 容量/温度/潜热校验失败 | 无 | false（action 返回 false） | 无 `field/gas/latent` 修改；`finish()` 复位。 |
| `deposit` `gasPassage` 失败 | 无 | false | 同上。 |
| `tryDeposit.preview` 返回 null（paused/unavailable/budget 满/amounts非法/温度非法/合并校验失败） | 无 | false | 无 consume、无 `nodes.put`。 |
| `tryDeposit` 中 `consume` 返回 false（`field.cell(pos)!=split.source()`） | 无（consume 在 `field.put` 前返回） | false | 无 `nodes.put`。 |
| `consume` true、`nodes.put` 成功、`addLatent` 成功 | `field`（put/remove+setDirty）、`GasGrid.nodes`（live）、`HeatLedger.latent`（+delta+setDirty） | true | 三个内存修改顺序提交；之后事务外 `clearWaterlogged`/`changed`/`sync`。 |
| `consume` 中 `field.put` 成功之后 `nodes.put` 或 `addLatent` 抛异常（理论/故障注入） | `field` 已改并标脏；可能 `nodes` 未改/已改；`latent` 可能未改 | 异常传出，`finish()` 仍执行 | **无回滚**：`exchanging` 复位、checkpoint dirty 保留，已写入部分留内存，可能导致液/气/潜热三者不一致；后续保存可能落盘不一致状态（静态风险）。 |
| `transact` 成功后 `clearWaterlogged`/`syncChanged` 异常 | checkpoint 三处已改；方块状态可能部分改/未改/网络未发 | 已 true | 错误传出；无回滚；重载后 checkpoint 与区块状态可能不一致。 |

## 4. `SubstanceLiquidBlockEntity.evolve`（BE 路径）与其它写入者的边界

- `SubstanceLiquidBlockEntity.evolve(level,table)`（`SubstanceLiquidBlockEntity.java:546-553`）：`split`（`fraction=0.4*evaporationRate`，含 `ReactionEngine` 通道）→ `evaporate(level,table,split)`（`:555-577`）：
  1. `vaporize(level,worldPosition,table,split,consume)`，**无 `FluidCheckpoint.transact`**；
  2. `consume`（`:559-565`）校验 `cell != split.source() || isRemoved() || level.getBlockEntity(worldPosition) != this`，通过后 `cell = remaining`（**修改方块实体内存字段，先于 `nodes.put`**）；
  3. `tryDeposit` `nodes.put(candidate)`（改 `elesora_fluids` 内存中的 gas）；
  4. `vaporize` 返回 true 后：`refresh()`（若空设 composition=EMPTY；`:680-696`）；若 `cell.empty()` `level.setBlock(worldPosition, AIR, 3)`（修改区块方块/移除 BE，触发方块更新/客户端同步）；否则 `sync()`（`setChanged` + `notifyClients` 对 128 格内玩家发 BE 包，`:698-714`）+ `syncLevel()`（按 `cell.volume` 改 `LEVEL` flags 2，`:393-406`）；
  5. `HeatLedger.addLatent(level, latentEnergy(split))`（改 `elesora_fluids` 内存中的 `HeatLedger.latent`）。
  - 顺序：BE `cell`（区块内存）→ gas（checkpoint 内存）→ 方块状态/同步（区块/网络）→ latent（checkpoint 内存）。拒收点（split 空、vaporize 校验失败、gasPassage/preview/consume 失败）均在对应修改前返回 false，正常拒收无修改；异常/保存中断可产生区块（BE cell/方块）与 `elesora_fluids`（gas/latent）不同步。
  - `SubstanceLiquidBlock` 的 ticker 每 20 tick 只调用 `holder.diffuse(server)`（`SubstanceLiquidBlock.java:44-61`）；`evolve` 目前仅 `/elesora evaporate` 命令（`Elesora.java:1708-1730`）与测试触发，不是自动周期路径。
- `PlayerFluidExchange`：`fromBlock`（`:83-101`）与 `execute`（`:185-226`）在操作前 `checkpoint.begin()`（若已 exchanging 则 `InteractionResult.FAIL`），`try { operation... } finally { checkpoint.finish(); }`；`execute` 在操作后写 `checkpoint.record(id, next)`（修改 `exchanges`+`setDirty`），同时把 receipt 写玩家 persistent data/区块 `EXCHANGES`（`receipt.commit`/`chunk.setUnsaved(true)`）。它不调用 `transact`，与 field 蒸发共享 `exchanging`：若玩家交换正在进行，`LiquidFieldTicker.evaporate` 每位置 `transact` 返回 false 跳过；反之亦然（`PlayerFluidExchange` 返回 FAIL）。其 `operation` 可修改库存/世界并可返回非成功 Result；`finally` 仅复位标志，无回滚；`record` 在 exchanging 内仍会 `setDirty`（`isDirty` 暂时 false，finish 后 true）。
- `LiquidReaction.release`（`LiquidReaction.java:449`）直接调用公开 `LiquidPhaseChange.deposit(level,pos,table,taken,before.temperature())`，不经 `vaporize`/`transact`，无 latent/温度重算，`deposit` 内 `tryDeposit` 只在内存改 gas；调用方液体 `ContentField` 修改在 `LiquidReaction` 调用链另处（G-E08 已记）；无 checkpoint 事务保护。
- `LiquidPlacement`/`LiquidFieldManager`/`Reservoir`/`FormThermal`/`Feed` 等其它写入 checkpoint 的路径大多不调用 `FluidCheckpoint.transact`（生产 `transact` 仅 `LiquidFieldTicker.evaporate` 一处静态搜索结果）；因此 `exchanging` 标志主要防护字段蒸发单点与玩家交换，不覆盖全系统。

## 5. 存档/文件边界与旧数据载入

### 5.1 同维度 `elesora_fluids` 检查点

- 每个 `ServerLevel` 的 `DataStorage` 独立保存 `elesora_fluids`（`FluidCheckpoint.NAME`）；同一维度所有 liquid field（`ContentField`）、储层热量（`ReservoirHeat`）、气体节点/parts（`GasSavedData` live 绑定 `GasGrid`）、热账（`HeatLedger` latent/environment）、物质环境账（`ContentLedger`）、玩家交换历史 `exchanges` 在**同一个 NBT compound 的同一次 `save` 快照**中。
- `FieldState` 构造时 `GasSavedData.get(level).bind(gas)`（`FieldState.java:58-63`）让 gas `GasSavedData.live` 指向该 `GasGrid`；`GasSavedData.save` 时用 `live.inventory()` 覆盖其 `nodes` 并序列化（活跃+paused）；因此 `GasGrid` 内存变更即使不调用 `GasSavedData.setDirty`，`FluidCheckpoint.isDirty()` 也会因 `gas.needsSnapshot()` 为真而报告 dirty（`FluidCheckpoint.java:145-147`、`GasSavedData.java:30-32`）。
- 保存触发：`Elesora` 在 `ServerStoppingEvent`/`ServerStoppedEvent` 调 `FieldManager.saveAll`（`Elesora.java:225-232`），`FieldManager.saveAll` 对每个 level `GasSavedData.get(level).setDirty()`（`FieldManager.java:56-60`）→ `FluidPart.setDirty` → `FluidCheckpoint.setDirty`；正常周期保存由 vanilla `SavedData` 调度；`exchanging=true` 时 `isDirty` 隐藏 dirty；若 vanilla 在此时调用 `save` 会命中 guard 抛异常（正常服务端单线程下交易与保存不同时执行，但未测/未证明）。
- `FluidCheckpoint.transact` 不写入磁盘、不记录 action 日志、不保留修改前副本；`save` 拦截只能避免“交易进行中被截取”，不能防止交易内异常/中途崩溃/跨文件不同步。
- `FluidCheckpointTest.liveGasAndFieldRestoreFromTheSameCut`（静态引用，未运行）展示同 checkpoint `field`+`gas` 同切恢复的预期；`dirtyPropagationAndReentrancy` 展示 `begin()` 第二次 false、exchanging 中 `part.setDirty` 后 `part.isDirty()`/`checkpoint.isDirty()` 均 false、`finish()` 后 `isDirty()` true；`FluidCheckpointTest` 另含 malformed lists/version/segments/exchanges 与 v1 迁移等测试（全部未运行）。

### 5.2 区块液体实体、方块状态与 chunk attachment

| 持有者/数据 | 存储边界 | 与 `elesora_fluids` 的关系 |
|---|---|---|
| `SubstanceLiquidBlockEntity.cell`/`composition`/`properties` 等字段 | 方块实体 NBT，随区块数据保存（region 文件） | 与 `elesora_fluids` 是不同文件；`SubstanceLiquidBlockEntity.evolve` 无 `transact`，consume 先改 `cell`，再写 checkpoint gas，再改方块状态/sync，最后 `addLatent`；保存/崩溃可产生两边不同的截点；`LiquidRemovalReceipts`/`LiquidJournal` 提供部分恢复线索，不是完整 2PC。 |
| 方块 `BlockState`（`SubstanceLiquidBlock.LEVEL`、`WATERLOGGED` 属性、AIR 移除等） | 区块数据（region 文件） | Field 蒸发成功后的 `clearWaterlogged(level,pos)` 在 `transact` 之外通过 `level.setBlock` 修改方块状态；BE 路径 `setBlock(AIR,3)`/`syncLevel()` 同样在 checkpoint gas 写入之后；保存时点独立，异常/中断可不同步。 |
| `ElesoraComponents.EXCHANGES` chunk data（`PlayerFluidExchange` receipts、`LiquidCreationReceipts`、`LiquidRemovalReceipts`、`NativeLiquidReceipts`） | 区块 attachment/`chunk.getData(...)`，`chunk.setUnsaved(true)` | 与 `elesora_fluids` 不同文件/不同保存单位；玩家交换 `record` 写 checkpoint `exchanges` 与玩家 persistent data，`receipt.commit` 写 chunk `EXCHANGES`/player 数据，均在 `exchanging` 内，但仍是跨区块/玩家/维度的多文件写入；登录 `reconcile` 检测历史不一致并暂停交换，不是断电事务。 |
| 玩家 inventory / persistent data | 玩家 `.dat` | `PlayerFluidExchange.execute/fromBlock` 的 operation 修改物品栈并 node 记录 changes；与 checkpoint/区块独立保存；`reconcile` 为对账机制，不保证崩溃原子性。 |
| 其它 SavedData（如 `EnclosureWallSavedData`、`FormBlockArchive`、`ContainerStateSavedData`、`LiquidJournal` 等） | 各自 `SavedData`/chunk 数据 | 不在 `elesora_fluids` compound 内，也不受 `FluidCheckpoint.exchanging` 保护；蒸发热账/气体/液场与这些系统的跨系统一致性不由本事务保证。 |

### 5.3 旧数据载入路径（静态）

- `FluidCheckpoint.get(level)`（`:78-86`）：
  - 新建/无 `elesora_fluids.dat`（supplier `migrate(level)`，`:113-122`）：先 `requireAbsent(level, "elesora_fluids")`（若路径文件存在则抛 `IllegalStateException("Refusing to replace unreadable fluid inventory ...")`）；随后通过 `legacy(level, name, factory)` 逐个读取旧独立 SavedData：`elesora_liquid`（ContentField）、`elesora_reservoir_heat`（ReservoirHeat）、`elesora_gas`（GasSavedData）、`elesora_heat_ledger`（HeatLedger）、`elesora_content_ledger`（ContentLedger）；`legacy` 若 `DataStorage.get` 返回 null 则 `requireAbsent(name)` 确认旧文件不存在后新建空对象，否则直接用已加载对象；组合后 `result.setDirty()`。旧文件本身不删除（静态观察，遗留数据保留在磁盘；后续保存写 `elesora_fluids`）。
  - 已有 `elesora_fluids.dat` 且 `version == 1`（loader lambda，`:80-84`）：调用 `migrateVersionOne(tag, registries, legacyHeat(level), legacyEnvironment(level))`（`:183-195`）：校验 `version==1`、`validInventoryLists(tag)`、可选 `exchanges` 必须是 compound；加载 v1 内的 `ContentField/ReservoirHeat/GasSavedData`，吃入**旧独立** `heat`/`environment`（`legacy(level,...)`），复制 `exchanges`（缺失则为空），`setDirty()`（下次保存写 version 2）。若旧独立 heat/environment 文件缺失，`legacy` 会检查 `.dat` 不存在后新建空对象；若存在但读取失败则异常。
  - 已有 `elesora_fluids.dat` 且 `version != 1`（`:84`）：`load(tag,registries)`（`:149-163`）：要求 `version==2`、`exchanges` 为 compound、`heat.latent` 为 double、`environment.environment_moles` 为 double、`validInventoryLists`（`field.cells` 为 compound 列表或空；若带 `field.displaced`/`field.native_owners` 也必须是 compound 列表；`reservoirs.states`、`gas.nodes` 同理）；随后依次 `ContentField.load`、`ReservoirHeat.load`、`GasSavedData.load`、`HeatLedger.load`、`ContentLedger.load`；任一内部条目非法抛异常（如 `IllegalArgumentException`/`IllegalStateException`）；最后复制 `exchanges`。**不静默重置/补空**；坏档/未知版本启动失败。
- 已知载入语义（G-E05/G-E03 已记）：`GasSavedData.load` 校验电离字段但未校验 node temperature/density/moles 有限性等；`FluidCheckpoint.load` 只做顶层结构类型检查，具体字段范围/数值由各子 loader 校验；`migrate` 旧 `elesora_*` 文件不删除；未在当前切片修改。
- 相关静态测试名（未运行）：`FluidCheckpointTest.liveGasAndFieldRestoreFromTheSameCut`、`dirtyPropagationAndReentrancy`、`receiptsWorkInBothDirectionsAndRejectConflicts`、`checkpointRejectsMalformedInventoryListsAndLegacyExchangeHistory`、`checkpointRejectsWrongVersionAndMissingSections`、`malformedOwnerHistoryIsPreservedAndNeverTreatedAsEmpty`、`innerInventoryEntryCorruptionRejectsOrIsRecordedAsDefect`、`currentCheckpointRejectsInnerEntryCorruptionAndMalformedExchanges`、`versionOneMigratesAndSurvivesTwoRestarts`、`eachDamagedSegmentKeepsEvidenceAndIsRejected`、`invalidRecoveryLeavesNoPartialPlan`、`invalidOwnerHistoryCannotBecomeEmptyHistory`；另有 `LiquidEvaporationGameTests`、`EvaporationBatchPerfGameTests`、`H1DropLiquidGasRejectGameTests`、`LiquidGameTests` 等（均为静态引用，未执行）。

## 6. 待执行验收案例（G-E21，用户授权后执行，复制世界）

统一记录：`run_id | commit | 世界种子/规则快照 | 路径(field/BE/player exchange) | 维度/持有者/坐标 | 操作前 checkpoint 段(field cells/gas nodes/heat latent/env/environment/reservoirs/exchanges)与区块 BE/方块/chunk receipt/玩家数据 | 操作前后 `isDirty`/begin/transact 返回值/异常 | 操作后同一保存切面 `elesora_fluids` 与区块文件/回执内容及差异 | 是否正常重启/强制停止/保存中断 | 结果与证据路径`。不得以内存日志代替磁盘/断电验证。

1. **E21-A 成功同切（同维度检查点）**：在 `ContentField` 可蒸发位置执行 `LiquidFieldTicker.evaporate` 成功一次；验证 `transact` 返回 true、`finish` 后 `isDirty` true；在无交换进行时触发一次保存/停服，读取 `elesora_fluids` NBT，确认同一快照中 `field.cells` 已扣减/移除、`gas.nodes` 已增加对应上方节点、`heat.latent` 已加 `L`、`environment` 不变（对照 G-E18 公式）；重新加载后 `ContentField`/`GasGrid`/`HeatLedger` 一致（同切），记录保存前后坐标/物种/数值。
2. **E21-B 拒绝与无副作用**：分别构造 `gasPassage` 失败、`tryDeposit.preview` 失败（预算满/paused/未加载/非法量/温度）、`consume` 引用检查失败（split 后替换源 cell）、`vaporize` 温度/容量校验失败；验证返回值 false、`transact` 后 `exchanging=false`、`field`/gas/latent/environment 与操作前一致（对照内存与保存后 NBT）、cursor 已推进无 `changed/sync`；确认不会因 `finish()` 丢弃此前已有的 dirty。
3. **E21-C 嵌套事务**：在 `FluidCheckpoint.begin()` 已持有时直接调用 `LiquidFieldTicker.evaporate`（或触发玩家交换 `PlayerFluidExchange` 期间/嵌套调用），验证第二次 `begin()/transact()` 返回 false、lambda 不执行、无字段/气体/潜热变更、`exchanging` 仍保持外层 true 直到外层 `finish()`；在 `exchanging=true` 时直接调用 `checkpoint.save(new CompoundTag(), null)` 验证抛 `IllegalStateException("Cannot snapshot...")`、`isDirty` 返回 false；捕获异常/外层 finish 后再验证可正常保存且 dirty 正确；另测 `PlayerFluidExchange.fromBlock/execute` 与蒸发竞争时一方 FAIL/跳过而非双执行。
4. **E21-D 保存中断与异常**：模拟/注入 action 在 `consume` 修改 `field` 后、`nodes.put`/`addLatent` 前抛异常；验证 `transact` finally 复位 `exchanging`、异常外传、已改 `field` 未回滚且 dirty 残留；随后正常保存并重载确认部分状态（记录为非原子风险，不判定为通过）；若无法注入异常，用代码阅读静态记录并标待补故障夹具，不伪造。测试正常停服与保存过程中的强制终止/复制世界回滚（取决于 vanilla SavedData 写入机制，未做不断言原子性）；验证重载后 `elesora_fluids` 内部同切或旧切、与区块数据可能错位。
5. **E21-E 区块 BE/方块/回执分文件边界**：在 `SubstanceLiquidBlockEntity` 执行 `/elesora evaporate` 成功/失败，记录 `cell`/`LEVEL`/方块 AIR 移除、checkpoint gas/latent、chunk `EXCHANGES`/玩家数据；在 gas 写入后、`setBlock`/`addLatent` 前或保存中断窗口制造不一致（若可），重载验证 `elesora_fluids` 与区块 BE/方块/回执是否匹配，确认 `evolve` 无 `transact` 保护；记录 `LiquidRemovalReceipts`/`LiquidJournal` 是否恢复/是否只部分恢复。另测 `PlayerFluidExchange` 的 `checkpoint.record`/chunk receipt/player data 与 `elesora_fluids` 保存切面差异及登录 `reconcile` 行为，不把 reconcile 当断电原子提交。
6. **E21-F 旧数据载入/迁移**：在复制世界准备（a）无 `elesora_fluids` 但存在旧独立 `elesora_liquid`/`elesora_reservoir_heat`/`elesora_gas`/`elesora_heat_ledger`/`elesora_content_ledger` 文件；（b）v1 `elesora_fluids` + 旧 heat/environment 文件；（c）v2 正常文件；（d）v2 缺 section/错 version/错列表类型/坏内部条目（变体/hash/交换历史）；验证迁移后字段/气体/热账/环境账/exchanges 与预期、`setDirty` 触发 v2 写回、连续两次重启稳定；坏档抛异常而非静默清空；确认旧文件保留且不被当作第二真相覆盖。记录具体文件路径、版本与日志；全部待用户授权后执行，未运行。
7. **E21-G 真实断电/多人边界（待另行授权，不承诺当前可执行）**：若未来允许，在复制世界/专用服务器上做强制终止（非正常 /stop）与跨区块/玩家交互测试，核对 `elesora_fluids`、区块 region、chunk attachment、玩家数据、`LiquidJournal`/receipts 的实际一致性及日志；不得用正常重启、内存事务或编译结果代替。

## 7. 静态风险与交强模型/维护问题（未改代码）

1. **`transact` 非回滚/非异常安全**：action 抛异常或 action 内部分成功但最终 false（在本切片正常蒸发路径中 `false` 发生在修改前，属正常；但其他调用方/未来改写可能先改后 false），`finish()` 只清标志，已修改的 `field/gas/latent` 与 dirty 保留；`tryDeposit` 先 `consume`（改液体）再 `nodes.put`，`addLatent` 在其后，异常窗口可产生部分写入。需要真正的写前日志/事务或明确禁止异常后继续使用状态，不是本切片可擅自设计。
2. **`exchanging` 覆盖面有限**：普通 `boolean` 无同步/无引用计数；二层 `begin()` 返回 false 依赖调用方正确传播（`LiquidFieldTicker.evaporate` 将 false 当跳过；`PlayerFluidExchange` 返回 FAIL）；`PlayerFluidExchange` 与 field 蒸发共享全局标志而非按位置锁；其它写入者（BE/玩家/Form/Reservoir/Placement 等）不经过 `transact`；`PlayerFluidExchange` 在 `record` 后才 `finish`，但 operation/库存/区块回执仍非原子。
3. **跨文件非原子**：`elesora_fluids` 内 `field+gas+heat+environment+reservoirs+exchanges` 同 `save` compound（仅内存与单次 SavedData 序列化），但区块 BE `cell`/方块状态、chunk `EXCHANGES` 回执、玩家 `.dat`、其他 SavedData 分别保存；`SubstanceLiquidBlockEntity.evolve` 无 `transact` 且顺序跨文件；正常停服/保存调度与异常/断电组合未验证。`GasSavedData.save` 依赖 live grid 副作用（`nodes=live.inventory()`），保存时点与内存修改顺序需注意。
4. **保存快照边界**：`FluidCheckpoint.save` 先 `if(exchanging) throw`，`isDirty` 在 exchanging 时 false；若 vanilla 调度在交易内调用 save（单线程下一般不同时；存在回调/异步/异常状态时）会抛异常中断保存；`save` 中途某段抛异常无部分回滚；`GasSavedData.save` 在构建列表时有额外状态复制；未运行验证 vanilla 实际文件替换/损坏保护。
5. **旧数据载入缺口**：`requireAbsent`/`legacy` 对旧文件存在但读取失败的处理依赖 `DataStorage.get` 抛出；`migrate` 不删除旧文件；`load`/`migrateVersionOne` 结构校验与子 loader 数值校验边界（如 GasSavedData 不检温度/density 等）已有 G-E05/BUGS 记录；测试未运行，不能确认老存档/异常档迁移的实际行为。
6. **与 G-E18 衔接**：`split` 在 `transact` 外计算（只读 snapshot）；`vaporize` 的 `latentEnergy(split)` 在事务内重算；`HeatLedger.addLatent` 在 `tryDeposit` 成功后执行；若事务被跳过（外层占用）或 `finish` 后 `clearWaterlogged`/`sync` 失败/延迟，需在验收中确认液体/气体/潜热/客户端表现一致（G-E18 §7 已列别的模型风险）。
7. **文档/设计边界**：`docs/GAS-EMERGENCE-HANDOFF.md:20` 已写“维度液场、气场和热账同属 `FluidCheckpoint`，蒸发的扣液、加气和潜热进入共同事务；区块液体实体与玩家仍是独立保存边界。以上尚无实际断电或游戏验证”，与静态代码一致；但“共同事务”应准确理解为内存 `transact`+同次 `save` 快照，不是可崩溃恢复的写前日志/2PC；本切片未改文档/代码。

## 8. 结论

- 静态核实：生产唯一 `FluidCheckpoint.transact` 调用是 `LiquidFieldTicker.evaporate` 每位置包裹一次；`transact` 通过 `begin/finish` 提供同线程重入互斥（`exchanging`），期间 `isDirty` 返回 false、`save` 抛异常；不提供回滚/日志/跨文件事务。field 成功蒸发在内存中按 `field.put` → `nodes.put` → `HeatLedger.addLatent` 顺序改同一 `elesora_fluids` checkpoint，事务外再做 `clearWaterlogged`/`changed`/`sync`；失败路径正常发生在写入前，但异常路径可部分写入。
- BE `SubstanceLiquidBlockEntity.evolve` 无 `transact`，按 BE cell → checkpoint gas → 区块方块/同步 → checkpoint latent 的顺序跨文件写入；`PlayerFluidExchange` 用 `begin/finish` 共享 flag 并另写 chunk `EXCHANGES`/玩家数据；普通周期/停服保存由 `GasSavedData`/`FluidCheckpoint` 及 vanilla SavedData 调度；区块 BE/方块/回执与 `elesora_fluids` 分文件，不能称原子提交。
- 旧数据 `get` 支持无新文件时合并旧独立文件、v1 合并旧 heat/environment、v2 严格结构校验，坏档抛异常不静默清空；`FluidCheckpointTest` 等仅静态引用未执行。
- 本轮只写静态审计与待执行案例（E21-A～G），未修改生产代码/规则/数据，未运行测试、命令、客户端或真实断电测试；所有验收与故障注入待用户明确解除暂停后按 §6 执行。
