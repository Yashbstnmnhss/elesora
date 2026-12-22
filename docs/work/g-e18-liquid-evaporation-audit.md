# 普通模型静态审计：G-E18 `LiquidFieldTicker.evaporate` 与 `LiquidPhaseChange.vaporize` 的源、温度、潜热和气体接收路径（2026-12-22）

状态：只读静态审计 + 待执行验收案例；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD db893c7`。未修改生产代码、规则或数据。所有公式为源码符号推导，不是运行测量；分文件/内存操作不称为原子提交。前置证据：`docs/work/g-e05-gas-thermal-audit.md`、`docs/work/g-e13-gas-heat-source-temp-audit.md`、`docs/work/g-e14-free-volume-node-creation-audit.md`、`docs/work/g-e08-gas-liquid-exchange-identity-audit.md`。

## 1. 入口与范围

| 入口 | 触发/频率 | 源液体容器 | 共享核心 |
|---|---|---|---|
| `LiquidFieldTicker.evaporate(ServerLevel)`（`LiquidFieldTicker.java:155-216`） | `LiquidFieldTicker.tick` 每 server tick 调用，仅 `gameTime % EVAPORATION_INTERVAL(20) == 0` 执行（`:34,63-65`）；每轮最多 `EVAPORATION_BUDGET=64` 个 `ContentField` 位置（`:35,162`） | `ContentField` 的 `ContentCell`（`cells` map） | `LiquidPhaseChange.split`（`:35-52`）→ `vaporize`（`:86-111`）→ `deposit`（`:75-84`）→ `GasGrid.tryDeposit`（`GasGrid.java:526-542`） |
| `SubstanceLiquidBlockEntity.evolve(ServerLevel,ElementTable)`（`SubstanceLiquidBlockEntity.java:546-553`）→ `evaporate(...)`（`:555-577`） | **当前生产仅 `/elesora evaporate` 命令**（`Elesora.java:1708-1730` 的 `evolveLiquid`，`holder.evolve` 在 `:1721`）与测试调用；`SubstanceLiquidBlock` 的 ticker 每 20 tick 只调 `holder.diffuse(server)`（`SubstanceLiquidBlock.java:44-61`），不会自动调用 `evolve`/`evaporate` | 单个 `SubstanceLiquidBlockEntity.cell`（区块/方块实体持有） | 同上 `split` → `vaporize` → `deposit` → `tryDeposit` |
| 直接调用 `LiquidPhaseChange.deposit`（公开） | `LiquidReaction.release`（`LiquidReaction.java:449`）等；不经过 `vaporize` | 反应液体 cell | `deposit` → `tryDeposit`；**无**温度重算/潜热扣除/潜热记账，直接使用调用方传入的 `before.temperature()` |
| 反向路径 `SubstanceLiquidBlockEntity.condense` | 仅 `/elesora condense` 命令与测试（`Elesora.java:1700`）；不在 ticker | `SubstanceLiquidBlockEntity.cell` | G-E08 已审；本切片不作为蒸发正向路径展开，仅用于理解气体接收端 |

`LiquidFieldTicker.evaporate` 是周期性自动路径；`SubstanceLiquidBlockEntity.evolve` 目前不是周期自动路径（仅在命令/测试调用，待后续玩法决定是否接入 ticker）。

## 2. `LiquidFieldTicker.evaporate` 逐步追踪（`:155-216`）

1. `table = ElementTableHolder.get()`；为 null 直接 return（不改 cursor/changed）。
2. `field = ContentField.get(level)`；`changed = new TreeSet<>()`。
3. `for (BlockPos pos : field.after(EVAPORATION_CURSOR.get(level), EVAPORATION_BUDGET))`：
   - `after`（`ContentField.java:247-262`）在 `TreeMap<BlockPos,...> cells` 中从 cursor 后继（null 则首 key）循环取最多 `min(cells.size(),64)` 个位置，顺序为 `BlockPos` 自然序。
   - 每进入一个位置先 `EVAPORATION_CURSOR.put(level, pos)`（`:163`）——**跳过/拒绝的位置也推进 cursor**。
   - `!level.hasChunkAt(pos)` → continue（不报错、不重试；等下一轮 cursor 绕回）。
   - `cell = field.cell(pos)`；`cell.empty() || cell.volume() <= 1e-3` → continue。
   - `!FieldManager.state(level).gasPassage(pos, pos.above())` → continue：`gasPassage`（`FieldState.java:385-390`）要求两端非越界、两端 `hasChunkAt` 且 `conductance(pos,pos.above())>0`（`conductance` 对固体/未加载邻格返回 0；只判几何与加载，不判目标气体库存/paused/预算）。
   - `temperature = cell.temperature()`；`pressure = gasPressureAt(pos.x+0.5, pos.y+1.5, pos.z+0.5)`（读取**上方格**单节点总压 `pressureOf`；若上方为新节点/未缓存 `volumes` 默认 V=1.0，见 G-E14）。
   - `fraction = min(0.25, FluidRules.get().evaporation().fraction() * EVAPORATION_SCALE(0.05))`；`fluid.json` 默认 `evaporation.fraction=0.4` → 默认 `fraction = 0.02`；`fraction <= 0` continue。
   - `split = LiquidPhaseChange.split(table, cell, species -> ...)`（`:182-189`）：每个液体物种 `CompoundGenerator.create(table, species.counts())`（null → 0）；`PhaseResolver.resolve(compound, temperature, pressure, ThermoHolder.get())` 仅当 `GAS` 或 `PLASMA` 时返回 `fraction`，否则 0。
   - `split.vapor().isEmpty()` → continue（无物种满足相态/速率）。
   - `committed = FluidCheckpoint.get(level).transact(() -> {...})`（`:193-205`）：
     - `transact`（`FluidCheckpoint.java:50-59`）先 `begin()`；若已 `exchanging` 返回 false（不执行 lambda）；否则 `exchanging=true`，`try { action.getAsBoolean() } finally { exchanging=false }`。`FluidCheckpoint.save` 在 `exchanging` 时抛 `IllegalStateException("Cannot snapshot a fluid transaction in progress")`（`:197-201`），`isDirty()` 在 `exchanging` 时返回 false（`:144-147`）。它是**同线程内存重入标志/保存快照防护**，不是磁盘事务或回滚日志。
     - lambda 内 `transferred = LiquidPhaseChange.vaporize(level,pos,table,split, remaining -> { if (field.cell(pos) != split.source()) return false; field.put(pos, remaining); return true; })`：
       - `vaporize` 详情见 §3；`consume` 用**引用相等** `field.cell(pos) != split.source()` 检查源 cell 未被替换（同一对象才继续）；`field.put(pos, remaining)`（`ContentField.java:224-236`）在 `remaining.empty()` 时从 `cells` 移除并 `orderedPositions=null,setDirty()`；否则 `cells.put(pos.immutable(), cell)` 并 `setDirty()`。
     - `if (transferred) HeatLedger.addLatent(level, LiquidPhaseChange.latentEnergy(split))`（`:201-203`）：`addLatent`（`HeatLedger.java:108-115`）仅在 `delta != 0 && finite` 时累加 `HeatLedger.latent` 并 `setDirty()`；`latentEnergy` 见 §3。
     - lambda 返回 `transferred`；`committed=false` 时跳过后续（源液体/气体/潜热不变，见拒收）。
   - 若 `committed=true`：`LiquidFieldManager.clearWaterlogged(level, pos)`（若方块有 `WATERLOGGED=true` 则设 false，flags 2；`LiquidFieldManager.java:616-622`）；`changed.add(pos)`。
4. 循环结束后若 `field.size()==0` 则 `EVAPORATION_CURSOR.remove(level)`（`:212-214`）；`syncChanged(level, changed)` 对成功位置同步（`LiquidFieldManager.sync`）。

关键顺序：先 `field.put`（consume 内，可能删除/缩小液体），随后 `GasGrid.tryDeposit` 才执行 `nodes.put(candidate)`（`GasGrid.java:534-537`：`consume.getAsBoolean()` 在 `nodes.put` **之前**）；最后 `addLatent`、`clearWaterlogged`、`syncChanged`。无 `HeatLedger.addEnvironment` 调用，无 `ContentLedger` 环境账调用。

## 3. `LiquidPhaseChange` 核心（`:35-119`）

### 3.1 `split`（`:35-52`）

- `shares = LiquidLayers.volumeShares(table, cell)`（按液体层/密度体积份额）。
- 对每个 species：`requested = rate.applyAsDouble(species)`；`fraction = finite(requested) ? min(1, requested) : 0`；若 `fraction>0`：`vapor.put(species, moles * fraction)`，`volume += share * fraction`。
- `remaining = cell.removeFraction(vapor, cell.volume() * min(1, volume))`（`ContentCell.removeFraction` 扣 species 摩尔与体积，保留原温度；若 `changed=false` 返回源实例）。
- `debited(source, remaining, vapor)`：`remaining==source` 或空 remaining 仍有 moles → false；每个 vapor species 的减少量必须与 vapor 量之差 ≤ `amount*1e-9`，否则 false；失败返回 `Transfer(cell, cell, Map.of())`；成功返回 `Transfer(source, remaining.empty()? EMPTY : remaining, vapor)`。
- `split` 不修改源 cell（不可变 record），不改变温度；`remaining` 仍为源温度（若空则 `EMPTY`，其温度为 standard）。

### 3.2 `vaporize`（`:86-111`）的符号公式与判定

令源液体 cell 为 `S = (V_s, n_i, T_s)`；vapor 为 `n_i^v`；`remaining` 为 `R`（moles `n_i - n_i^v`，体积 `V_s - ΔV`，温度仍 `T_s` 或空）。

- `L = latentEnergy(split) = LatentHeat.energy(atomMoles)`，其中 `atomMoles = Σ_i n_i^v * atoms(counts_i)`，`LatentHeat.energy(x) = max(0,x) * FluidRules.get().phase().latentScale()`；`fluid.json` 默认 `latent_scale = 200.0`（`:115`），`LatentHeat.java:6-14`。**只按 vapor 的原子摩尔总数乘全局标量**，不区分物种、键能、沸点或相态。
- `gas` map：`GasSubstance.of(table, species.identity())`（保留 `SpeciesIdentity` 的 hash/variant，G-E03 已记）+ `new GasParcel(amount, 0.0)`（moles=amount、volume=0、ionizedMoles=0、ionizationEnergy=0），重复身份 `merge`。
- `C_src = HeatCapacity.of(table, split.source())`：遍历源 cell 各 species `n_i * of(table, species)`；`of(table, species)` = `of(table, counts, "liquid")` = `metrics.mass() * phaseSpecific.getOrDefault("liquid", 4.0) * (1 + energyScale * energy/atoms)`（`HeatCapacity.java:15-48`）；`heat.json` 默认 liquid=4.0、gas=1.0、energy_scale=0.08；table null/空 composition → 0。
- `C_liq = HeatCapacity.of(table, remaining)`（R 为空 → 0）。
- `C_gas = PlasmaEvolution.capacity(gas, table)`：遍历 gas parts `moles * specific(table, substance)`；非 synthetic `specific = HeatCapacity.of(table, counts, "gas")`（`phaseSpecific.gas=1.0`），按 `SpeciesIdentity`+table+rules+mass revision 缓存；异常/非有限/≤0 返回 `NaN`；synthetic = `density * gasPhase`（`PlasmaEvolution.java:34-82`）；`table==null` 返回 0。
- `C_tot = C_liq + C_gas`；`Q_avail = C_src * T_s - L`。
- 前置拒绝（`:101-108`，全部在 `deposit`/consume 之前，不改任何状态）：
  - `!(C_tot > 0)`（NaN 或 ≤0 同样被 `>` 拒绝）、`!(C_gas > 0)`、`!Double.isFinite(Q_avail)` → return false。
  - `T' = Q_avail / C_tot`；若 `!finite(T')` 或 `T' < HeatRules.Holder.get().min()` 或 `T' > HeatRules.Holder.get().max()` → return false。`heat.json` 默认 min=1.0、max=5000.0；**不做 clamp、不做部分蒸发/裁剪**，整次 split 被拒收。
- `cooled = remaining.empty() ? ContentCell.EMPTY : remaining.withTemperature(T')`（`ContentCell` 构造时仍 clamp 到 `[min,max]`，但 T' 已先校验在该区间）。
- `deposit(level,pos,table,split.vapor(),T',consume)`：
  - `gasPassage(pos, pos.above())` 再次检查（与 `evaporate` 开头重复）；失败 false。
  - `batch`：`vapor.forEach((key,n) -> batch.merge(GasSubstance.of(table,key.identity()), n, Double::sum))`；注意 `deposit` 未检查 `n>0`，由 `tryDeposit.preview` 的 `amount>0` 拒绝零/负。
  - `gasGrid.tryDeposit(pos.x, pos.y+1, pos.z, batch, T', consume)`（目标为液体**上方格**）。
- 正常成功代数（有限容量、无其它并发变化）：
  - 源液体显热 `C_src * T_s`；扣除潜热 `L` 后剩余总显热 `Q_avail` 在剩余液体 `R` 与入气 `gas` 间按容量分配同一温度 `T' = (C_src*T_s - L)/(C_liq + C_gas)`。
  - 终态显热和 `C_liq*T' + C_gas*T' = C_src*T_s - L`；`HeatLedger.addLatent(+L)` 后 `cells + gas + latent` 净变化为 0（环境账不变）。若目标上方已有气体节点，`GasGrid.mergeInto` 以容量加权混合已有气体 `(C_existing,T_existing)` 与新 vapor 的 `(C_gas,T')`，显热和守恒（正常容量路径；G-E13 CE-1 回退风险同样适用）。`gas` 的 `ionizationEnergy=0`、`ionizedMoles=0`，无电离能项。
  - 仅当 `remaining` 确实写入 `ContentField`/BE cell 且 `nodes.put(candidate)` 成功、`addLatent` 执行时，上述账本恒等式成立；跨文件/异常/拒收见 §6。

### 3.3 `LiquidPhaseChange.latentEnergy` / `latentDelta`

- `latentEnergy(split)`（`:113-119`）使用 `LatentHeat.energy(atomMoles)`，全局 `latent_scale=200`；`latentDelta(table,cell,atomMoles)`（`:121-124`）用 `LatentHeat.delta = capacity>0 ? energy(atomMoles)/capacity : 0`，供 `SubstanceLiquidBlockEntity.condense`（升温）/`FormThermal` 等其它路径使用；两者共享 `LatentHeat`，不是物种焓。

## 4. `SubstanceLiquidBlockEntity.evolve/evaporate` 逐步追踪（`:541-577`）

- `canEvaporate(level,table)`：`!recovering` 且存在 `evaporationRate(level,table,species)>0`；`evaporationRate`（`:669-678`）：`probe(level,table,species)`：`CompoundGenerator.create(table,species.counts())`（null → null）；`temperature=cell.temperature()`；`pressure=gasPressureAt(pos.x+0.5, pos.y+1.5, pos.z+0.5)`（上方节点总压）；`ReactionEngine.evaluate(...ReactionEnvironment.fixed(temperature,pressure))` 找 `kind="phase"` 通道；`PhaseResolver.resolve(compound,temperature,pressure,ThermoHolder.get())`；只有当 phase 为 GAS/PLASMA 时非零：无 phase 通道返回 1.0，否则 `clamp(channel.rate(),0.05,1.0)`。
- `evolve(level,table)`（`:546-553`）：`recovering || table==null || cell.empty()` → false；`split = LiquidPhaseChange.split(table, cell, species -> FluidRules.get().evaporation().fraction() * evaporationRate(level,table,species))`；调用 `evaporate(level,table,split)`。与 field 路径差异：**不乘 `EVAPORATION_SCALE=0.05`、无 `min(0.25,...)` 上限**；`evaporation.fraction=0.4` 时速率范围约 `0.4 * [0.05..1.0] = 0.02..0.4`（field 路径固定上限 0.02）。`evaporationRate` 使用 `ReactionEngine` phase 通道，field 路径不用 `ReactionEngine`，只用 `PhaseResolver`。
- `evaporate(level,table,split)`（`:555-577`）：
  - `split.vapor().isEmpty()` → false。
  - `vaporize(level,worldPosition,table,split, remaining -> { if (cell != split.source() || isRemoved() || level.getBlockEntity(worldPosition) != this) return false; cell = remaining; return true; })`：**无 `FluidCheckpoint.transact`**；consume 检查 BE 未移除/方块实体仍是自身/`cell` 引用仍为源，然后把 `cell = remaining`（在 `tryDeposit` 写 `nodes.put` 之前）；失败返回 false 不改 cell/gas/latent。
  - 成功（`vaporize` 返回 true）：`refresh()`（若 cell 空设 composition=EMPTY 并 return；否则重建 composition/properties）；若 `cell.empty()` 则 `level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3)`（移除液体方块/BE，`LiquidCellIndex` 移除依赖方块实体移除路径，见 `SubstanceLiquidBlockEntity.java:772`）；否则 `sync()`（`setChanged` + `notifyClients` 对 128 格内玩家发 `ClientboundBlockEntityDataPacket`）+ `syncLevel()`（按 `cell.volume` 调 `LiquidBlock.LEVEL`，flags 2）；最后 `HeatLedger.addLatent(level, LiquidPhaseChange.latentEnergy(split))`；return true。
  - 顺序：`split` → `vaporize` 内计算 T' → `deposit` 检查 `gasPassage` → `tryDeposit.preview` → `consume`（`cell=remaining`）→ `nodes.put`（气体写入）→ 回到 `evaporate` 更新方块/同步/移除 → `HeatLedger.addLatent`。任一步 false/异常（异常不在本切片运行验证）都可能先后顺序不同；不是跨持有者原子事务。
- `evaporateUnchecked(table)`（`:640-644`，包可见）直接以 `fraction` split 并调 `evaporate`，仅测试引用；`canEvaporate`/`evolve` 当前生产仅命令 `/elesora evaporate`（`Elesora.java:1711-1728`）调用。

## 5. 调度、预算、未加载与热容/温度条件

| 条件 | Field 路径（`LiquidFieldTicker.evaporate`） | BE 路径（`SubstanceLiquidBlockEntity.evolve`） |
|---|---|---|
| 周期/预算 | 每 20 tick 最多 64 个 `ContentField` 位置；`EVAPORATION_CURSOR` 按 TreeMap 顺序轮转；**跳过/拒绝也耗一格并推进 cursor**；`field.size()==0` 移除 cursor；单轮未轮到的位置等下一轮（`ceil(C/64)*20` tick 一轮） | 无周期/无 cursor/无每 tick 预算；每次命令/调用只处理当前 BE 的一个 cell |
| 未加载 | 位置 `!level.hasChunkAt` 跳过（cursor 已推进）；`gasPassage` 要求液格与上方格都 `hasChunkAt`；`tryDeposit.preview` 对目标格 `unavailable.blocked`（`getChunkNow==null`）拒绝；目标 `paused` 拒绝；被跳过的位置本次不前移检查，需下一轮 cursor 绕回 | BE 仅在加载区块被 tick/命令访问；`LiquidPhaseChange.deposit` 的 `gasPassage` 仍检查两端 `hasChunkAt`；`tryDeposit.preview` 检查目标 `unavailable`/`paused` |
| 目标拒收（气体接收） | `gasPassage` 失败（上方固体/越界/未加载/conductance=0）；`tryDeposit.preview` 拒收：`committingSource`、目标 `paused`、`unavailable`（chunk 未加载）、amounts 空、温度非有限/≤0、新目标且 `nodes.size()>=budget`、parts 合并/浮点增量校验失败；`consume` 因 `field.cell(pos)!=split.source()` 返回 false | `gasPassage` 失败；`tryDeposit.preview` 同上（含 gasNodeBudget、paused/unavailable）；`consume` 因 `cell!=split.source()`/`isRemoved()`/`level.getBlockEntity!=this` 返回 false |
| 拒收后状态 | 源 cell 不变、无 `clearWaterlogged`/`changed`/`sync`、无气体写入、无 `addLatent`；cursor 仍推进；`transact` 返回 false；可下次轮转重试 | 源 `cell` 不变、方块不变、无 `refresh/sync/setBlock`、无气体写入、无 `addLatent`；返回 false |
| 热容未知/零/NaN | `table==null` 在 `evaporate` 直接 return；`split`/`vaporize` 内 `C_src/C_liq/C_gas/available`：`C_gas<=0`/NaN、`C_tot<=0`/NaN 或 `available` 非有限 → `vaporize` false，无写入/无潜热 | `table==null`/空 cell 返回 false；`probe` 无 compound 时 evaporationRate=0 → 空 split → false；`vaporize` 同上拒绝；`PlasmaEvolution.specific` 对异常返回 NaN（被 `!(gasCapacity>0)` 拒收） |
| 温度越界 | `T' = (C_src*T_s - L)/(C_liq+C_gas)`；`T'` 非有限、`< HeatRules.min`（默认 1.0）、`> HeatRules.max`（默认 5000.0）→ 拒绝整个 split（不 clamp、不部分蒸发）；`T_s` 本身由 `ContentCell` 构造 clamp 到 rules 范围 | 同公式同拒绝；`ContentCell` 仍 clamp；无 `addLatent` |
| 最后一份 | `remaining.empty()` → `C_liq=0`、`T'=(C_src*T_s-L)/C_gas`；通过后 consume `field.put(pos, EMPTY)` 从 `cells` 移除（BE 路径 `cell=EMPTY` 后 `level.setBlock(AIR)`）；`field.size()==0` 时移除 cursor；`clearWaterlogged`/`changed` 仅在成功后 | `remaining.empty()` → `C_liq=0`、T' 校验；consume `cell=EMPTY`；成功后 `refresh()` 设 composition=EMPTY，`setBlock(AIR,3)`（BE 被移除）再 `addLatent`；`LiquidCellIndex` 移除依赖 BE 清除路径 |
| 嵌套事务 | `FluidCheckpoint.transact` 在 `exchanging` 已为 true 时 `begin()` 返回 false → 整次不执行（不蒸发、不扣气、不记潜热）；`try/finally` 恢复 `exchanging=false`；`save` 在 `exchanging` 中抛异常 | BE 路径不用 `transact`；无嵌套检查 |

## 6. 存档/事务边界（不得称原子提交）

- `FluidCheckpoint` 是单一 `SavedData`（`elesora_fluids`），内部包含 `field`（`ContentField`：`ContentField.cells`/`displaced`/`native_owners`）、`reservoirs`（`ReservoirHeat`）、`gas`（`GasSavedData`：`GasGrid.inventory()` 节点/parts）、`heat`（`HeatLedger.latent/environment`）、`environment`（`ContentLedger`）；`FluidCheckpoint.save`（`:197-210`）把这五段写进同一 NBT compound。Field 蒸发路径的 `field.put`、`nodes.put`、`HeatLedger.latent += L` 都只改内存对象，之后由 vanilla `SavedData` 保存调度写盘（`FluidPart.setDirty` 将 dirty 传播到 `FluidCheckpoint`，`FluidPart.java:5-22`）；`transact` 仅设置内存 `exchanging` 阻止同线程重入/保存快照，`finally` 复位，**不写 WAL、不落盘、不提供回滚或崩溃恢复**；`FluidCheckpoint.save` 在 `exchanging` 时直接抛异常，`isDirty` 在 `exchanging` 时返回 false（只是保护快照时点）。
- `SubstanceLiquidBlockEntity` 的 `cell`/`properties`/`composition` 等随**方块实体 NBT/区块数据**保存，方块 `LEVEL`/`AIR` 属于区块方块状态；它们与 `FluidCheckpoint`（独立 SavedData 文件）是**不同存储/文件边界**。BE 路径 `evolve` 不调用 `FluidCheckpoint.transact`；顺序是 consume 改 `cell` → `nodes.put` 写气体（FluidCheckpoint）→ `setBlock`/`sync` 改区块/网络 → `addLatent` 改 HeatLedger（FluidCheckpoint）；保存中断/崩溃/重载时不能保证区块数据与 `elesora_fluids` 一致（可能气体已写而 BE/方块/潜热未保存，或反之），不得称为原子提交。
- Field 路径虽在同一 `FluidCheckpoint` 对象内改 `field`/`gas`/`heat`，但仍是内存顺序写；若同一 tick 之后保存前崩溃，最多保存上一次完整快照或下一次快照中的一致对象（取决于 vanilla 保存实现，未运行验证）；`transact` 期间 `setDirty`？`FluidPart.setDirty` 调 `owner.setDirty()`，`FluidCheckpoint` 是 SavedData，`setDirty` 正常；`isDirty` 返回 false 仅当 `exchanging=true` 时被外部查询，`save` 会抛异常。`FluidCheckpoint.save` 中途若某段抛异常，写入失败行为未验证（不属于本切片）。
- 跨网络同步：Field 路径成功位置由 `syncChanged`/`LiquidFieldManager.sync` 发 `LiquidFieldPayload`；BE 路径 `sync`/`notifyClients` 发 BE 数据包与 `syncLevel` 改 `LEVEL`；均在主体内存修改之后，客户端显示属于下游，不写入账本（R6）。

## 7. 静态风险与交强模型/H-G1/H-G3 的问题（未改代码）

1. **相变热容权重跳变导致温度/拒收异常**：`C_src` 与 `remaining` 用 `phaseSpecific.liquid=4.0`，而 `C_gas` 用 `phaseSpecific.gas=1.0`（`HeatCapacity` + `heat.json`）。`T'=(C_src*T_s-L)/(C_liq+C_gas)` 中 `C_src` 是**源液体全部容量**，即使只汽化一部分，剩余液体+气体容量之和通常小于 `C_src`（同质量气体容量只有液体的约 1/4），因此部分汽化且 L 不大时 `T'` 可能高于 `T_s`；最后一份/全部汽化时 `C_liq=0`、`T'=(C_src*T_s-L)/C_gas`，若 `T_s` 较高，即使扣除 L 仍可能超过 `HeatRules.max=5000` 被整单拒绝（或产生相变“升温”）。这是模型用固定标量 `phase_specific` 定义热容的结果，需 H-G1/H-G3 定合同；本切片不调整权重/公式。
2. **潜热只按原子摩尔×全局标量**：`LatentHeat.energy = atomMoles * latent_scale(200)`，无物种/键能/相态差异；`latentEnergy` 与 `condense`/`FormThermal` 的 `latentDelta` 共用；模型裁决（H-G1）前不改为物种焓或数据表。
3. **蒸发速率/路径不一致**：field 路径 `fraction = min(0.25, 0.4 * 0.05) = 0.02` 且只用 `PhaseResolver`（`temperature=cell.temperature`, `pressure=上方节点总压`）；BE 路径 `fraction = 0.4 * evaporationRate`（0.02..0.4，含 `ReactionEngine` phase channel 速率），`evolve` 目前只由 `/elesora evaporate` 命令/测试触发，ticker 不自动调用。两者共享 `vaporize` 但入口频率/速率/相判据不同；是否统一交 H-G1/后续设计。
4. **上方压力读取依赖体积缓存**：两路径的相态/速率判定用 `gasPressureAt(上方)`，其 `volumeAt` 对新建/未缓存节点默认 1.0（G-E14）；目标上方格可能已有气体节点/液体/非满方块（`gasPassage` 只验导通，`tryDeposit` 不拒绝液体/非满占据），气液同格/上方重叠属 G-E14/强模型几何合同。加热/相判据与目标接收口径需明确。
5. **顺序与失败回滚缺口**：`GasGrid.tryDeposit` 在 `nodes.put(candidate)` **之前**调用 `consume`（`GasGrid.java:534-537`）；Field 路径 consume 先改 `field`（删/缩 cell），BE 路径先改 `cell`，再写 gas，最后 `addLatent`/方块/同步。若 `consume` 返回 false，gas 不写且液体不变（正常拒收）；但若 `nodes.put` 之后/`addLatent`/方块更新/保存阶段抛异常或进程中断，存在“液体已扣、气体/潜热/方块状态未落盘或未更新”的部分状态；没有日志/回滚/事务日志。BE 路径跨区块 NBT 与 FluidCheckpoint 两个存储，尤其不能宣称原子提交。
6. **引用相等 consume 检查**：`field.cell(pos) != split.source()` 与 `cell != split.source()` 使用对象身份；若在 split 与 commit 之间有同值但不同实例替换（重入/事件/其它系统），会保守拒收而非误扣；反之同一实例被外部修改字段（record 不可变，字段引用替换才变）当前应安全；运行需确认单线程内无其它写入覆盖路径。
7. **热容未知/异常**：`vaporize` 只处理 `<=0`/NaN/非有限 `Q_avail`；若 `HeatCapacity.of` 或 `CompoundMetrics` 对畸形 composition 抛运行时异常，`vaporize` 无 try/catch（`FluidCheckpoint.transact` 的 finally 会复位 `exchanging`，但异常会沿命令/调用传播；写入前抛出则无状态变更）；`specific` 捕获 `RuntimeException` 返回 NaN，`HeatCapacity.of` 本身不捕获；`table==null` 在 field `evaporate`/BE `evolve` 提前返回，但在 `LiquidReaction.release` 直接 `deposit` 不经过 `vaporize` 的容量判定。异常路径未运行验证，仅静态。
8. **直接 `deposit` 路径绕过热量计算**：`LiquidReaction.release` 调 `LiquidPhaseChange.deposit(level,pos,table,taken,before.temperature())`（`LiquidReaction.java:449`）不调用 `vaporize`，不扣液/气显热、不按容量重算温度、不记 `latent`/`environment`；与 `evaporate` 路径的潜热/温度合同不一致，需强模型确认反应释放是否也应走相变热量结算。
9. **账本闭合条件**：上述 `cells + gas + latent` 守恒代数依赖：`vaporize` 容量/潜热与实际 `HeatLedger.report` 使用同一 `HeatCapacity`/`PlasmaEvolution.capacity`/`HeatRules` 口径；`remaining` 实际写入 ContentField/BE 并被 `HeatLedger.report.cells` 纳入（ContentField cells、displaced、`LiquidCellIndex.loadedCells`、`LiquidCellArchive.unloadedHeat`；BE cell 通过 `LiquidCellIndex` 读取，`evolve` 成功后 `refresh`/`setBlock(AIR)` 是否及时更新索引需运行验证）；目标已有气体节点合并路径正常容量（无 NaN/回退）；未引入电离能/环境项。任何一项不满足都可能使 report 总和不守恒，不能仅凭公式声称实测守恒。
10. **无 `ContentLedger`/环境账往来**：field 路径只改 `HeatLedger.latent`，无 `HeatLedger.addEnvironment`；物质侧从 `ContentField` 转到 `GasGrid`，无单独的 `ContentLedger` 环境/转移记录（`ContentLedger.environment` 是另一套物质摩尔账，未在此路径更新）；R3 质量追溯与跨持有者提交属强模型范围。

## 8. 待执行验收案例（G-E18 要求，用户授权后执行；本轮未运行）

统一记录字段：`run_id | commit | 世界种子/规则快照 | 路径(field/BE) | 源坐标/容器 | 源 cell S: V_s,n_i,T_s,phase | 速率函数 f_i 与 vapor n_i^v、atoms_v | C_src,C_liq,C_gas,C_tot,L,T'=Q_avail/C_tot | 目标上方节点/方块/加载状态/occupancy | 返回值/committed | 终态液体(cell/BE/blockstate/LEVEL)、终态气体节点(parts,moles,T)、latent/env/cells/gas 前后报告、差值 | 同步/日志/截图 | 结果/备注`。所有值记录实际测量/服务端快照，不预填；验证前后必须校验 `Δ(cells+gas+latent+environment)`，但若模型契约未定（§7）把差异标为待裁决而非直接判失败。

1. **E18-A 正常部分蒸发（field）**：在 `ContentField` 放置单组分可蒸发液体（选择实际世界表/规则中 `PhaseResolver` 在 `T_s`、上方 `P` 下为 GAS 的物种/条件），液格上方为空气、chunk 已加载、gas node 预算充足；记录 `S`、`C_src/C_liq/C_gas`、`L`、`T'` 预期；调用/等待 `tick` 的 `gameTime%20==0` 执行 `evaporate`；验证返回/液体体积摩尔减少 `n_i^v`、上方新节点物种 identity/formula/温度 `T'`（或与已有节点混合）、`HeatLedger.latent` 增加 `L`、`cells`/`gas` 变化与公式一致、`environment` 不变、`changed` 同步一次；再运行下一轮验证无重复扣量/重复计潜热。
2. **E18-B 最后一份蒸发**：把源 cell 设为仅一次 `split` 即 `remaining.empty()`（或多次后最后一份），分别测 field 与 BE 命令路径；记录 `C_liq=0`、`T'=(C_src*T_s-L)/C_gas` 实际是否落在 `[min,max]`；通过时验证 `ContentField.cells` 移除/`field.size()==0` 游标移除/`clearWaterlogged`，BE 路径 `cell=EMPTY`、`composition=EMPTY`、`setBlock(AIR,3)`、BE 移除/`LiquidCellIndex` 与 `HeatLedger.report` 保持一致；未通过（`T'` 越界）验证完整拒收（源 cell/方块/气体/潜热均不变）。
3. **E18-C 目标拒收**：逐项独立构造并记录：
   - 上方为固体/未加载/越界（或 `conductance=0`）使 `gasPassage=false`；
   - 上方目标格 `paused`（未加载 chunk 状态不一致场景）或 `unavailable`（`getChunkNow=null`）；
   - gas 节点预算已满且上方无既有节点（`tryDeposit.preview` 拒收）；再把 budget 提高验证重试成功一次；
   - split 后、consume 前替换源 cell（同值不同实例）或移除 BE/方块，使 `consume=false`；
   - 上方已有节点且预算满（既有目标合并应被允许，验证不误拒收）。
   每个子项验证：返回值 false、源液体/方块、目标气体、`latent/environment`、`changed/sync` 均无变化；随后满足条件重试只成功一次、无双重扣量/潜热。Be 路径同步测无 `FluidCheckpoint.transact` 的失败无写入。
4. **E18-D 热容/物质量未知**：构造/加载使 `table==null`、未知/畸形 species（`CompoundMetrics`/`HeatCapacity` 返回 0 或抛异常，或 `PlasmaEvolution.specific` 返回 NaN/≤0 的物种）、空 composition/空 cell；记录 `evaporate/evolve` 提前返回或 `vaporize` 拒收（`!(capacity>0)`/`!finite(available)`），确认不写气体、不改液体/方块/账本、不出现未捕获异常导致命令/保存状态异常；若 `HeatCapacity` 抛异常，记录并结合 `FluidCheckpoint.save`/`exchanging` 状态判断是否有毒化风险（静态 §7.7）。
5. **E18-E 温度越界**：分别令 `T' < HeatRules.min`（如 `C_src*T_s - L <= 0` 或极小）、`T' > HeatRules.max`（高 `T_s` 部分/全部汽化或相权重跳变触发）、`Q_avail` 为非有限（构造 NaN 容量/温度，若可）；验证整单拒收、不 clamp、不部分蒸发、不写气体/不记 latent；记录与模型预期的差异，作为 H-G1/H-G3 证据（不在此切片调参）。
6. **E18-F 未加载边界**：在复制世界让液格或上方格所在 chunk 卸载（/远距移动），执行/等待 field 轮转：验证 `!hasChunkAt` 跳过、cursor 已推进、不写气体/不扣液体/不记潜热；`gasPassage` 对单边未加载返回 false；恢复加载后等待 cursor 绕回或再次触发，验证能蒸发一次；BE 路径让目标 chunk 未加载/paused 状态到 `tryDeposit.preview` 拒收，恢复后重试成功；记录区块加载/卸载时刻与 cursor 位置。
7. **E18-G 预算轮转与调度**：在 `ContentField` 放 `C > 64` 个（例如 65/128/129）可蒸发位置，记录 `cells` 数量与 cursor 起始；执行一次 20 tick 窗口验证最多 64 个位置被检查（跳过/空/未加载也占预算并推进 cursor）且仅成功项进入 `changed/sync`；按 `ceil(C/64)` 轮次验证所有位置各被尝试一次/成功项不漏不重；再放入第二个位置跨越 cursor 边界验证 wrap；记录 `field.size()==0` 时 cursor 清除；对比 `EVAPORATION_BUDGET/INTERVAL` 与 `form_kinetics`/gas budget 在满节点预算时的行为；记录 UI/性能但不作通过替代。
8. **E18-H 跨持有者/存档边界（待授权且复制世界）**：Field 路径成功后在保存前/保存中/重载/正常重启/模拟保存中断后检查 `ContentField`、`GasSavedData`、`HeatLedger`（同一 `elesora_fluids`）与 BE 路径的区块 NBT（`SubstanceLiquidBlockEntity.cell`+方块状态）是否一致；验证 `FluidCheckpoint.save` 在 `exchanging` 时抛异常、嵌套 `transact` 返回 false；记录任何“液体已扣但气体/潜热/方块未同步/未落盘”的组合为已知非原子风险（不能以正常重启/内存事务当作断电恢复通过）。不得修改存档来伪造成功日志。

## 9. 结论

- `LiquidFieldTicker.evaporate` 是每 20 tick、每轮最多 64 格的自动路径：按 cursor 遍历 `ContentField`，跳过未加载/空/过小/无导通/无 vapor 的位置（cursor 都推进），用 `fraction=min(0.25, 0.4*0.05)` 与 `PhaseResolver`（液温+上方气压）split，在 `FluidCheckpoint.transact`（内存重入/保存防护，非事务）内调 `vaporize`；成功后 `field.put`（可能移除或缩小）、气体写入上方节点、`addLatent(+L)`、`clearWaterlogged`、`syncChanged`。`SubstanceLiquidBlockEntity.evolve` 仅在命令/测试调用，使用 `0.4*evaporationRate`（0.02..0.4，含 ReactionEngine phase 通道）、无 transact、失败/成功更新 BE cell/方块/通道；共享同一 `vaporize` 公式与 `deposit`/`tryDeposit` 接收端。
- 温度/潜热静态公式为 `L=max(0,atoms_v)*200`、`T'=(C_src*T_s - L)/(C_liq+C_gas)`，先判 `C_tot>0,C_gas>0,Q_avail finite,T'∈[HeatRules.min,HeatRules.max]`，失败整单拒收；正常成功时 `cells+gas+latent` 显热代数闭合、环境账不变（`HeatLedger.addEnvironment` 未调用），但依赖容量口径与成功写入/无异常/无跨文件丢失；液体相/气相热容权重（4 vs 1）可使 T' 高于 T_s 或越界，潜热为全局标量，属 H-G1/H-G3 待裁决，本切片不改模型。
- 分文件存储：Field 路径的 `ContentField`/`GasSavedData`/`HeatLedger` 同在 `elesora_fluids` SavedData，`transact` 只在内存防重入/防保存快照；BE 路径的 cell/方块状态在区块数据，与 SavedData 分文件；保存中断/崩溃不保证一致，不称为原子提交。
- 本轮只输出静态审计与待执行案例，未修改生产代码/规则/数据，未运行任何测试、命令或客户端。§8 全部案例与 §7 风险验证待用户明确解除暂停后执行。
