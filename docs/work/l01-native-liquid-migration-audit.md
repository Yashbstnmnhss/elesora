# 普通模型静态审计：NEXT/L01 原版源格与流水迁移到 ContentField 的调用链（2026-12-22）

状态：只读静态审计；按 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 与当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 11c085b`。未修改生产代码/数据。L01 仅回答“入口、预算、重试、失败时原视图”；跨持有者复制/丢失、恢复协议、旧储层余额归属升级强模型（L03/L04/L05/N01）。

## 1. 扫描、接触与迁移的入口总览

| 入口 | 触发 | 方法 | 预算/限流 | 失败/重试 |
|---|---|---|---|---|
| 区块加载扫描队列 | `ChunkEvent.Load`（Elesora 注册 `NativeLiquidBridge::chunkLoaded`，`Elesora.java:166`）→ `NativeLiquidBridge.chunkLoaded`（`NativeLiquidBridge.java:57-68`） | `ContentField.get`、`LiquidRemovalReceipts.loaded`、`NativeLiquidReceipts.loaded`、`SCANS` 中 `queued` 去重后 `pending.addLast(new Cursor(chunkPos))` | 每区块一个 Cursor；`queued` 为 `ChunkPos.asLong` 集合 | 队列保留在 `WeakHashMap<ServerLevel,ScanQueue>` 内存；区块卸载/重载不自动扩展，重新加载事件可再次入队（若已在 `queued` 则不重复） |
| 每 tick 扫描 | `LiquidFieldTicker.tick` 开头 `NativeLiquidBridge.scanLoaded(level)`（`LiquidFieldTicker.java:43-44`）；`Elesora` 每服务器 tick 对所有维度执行（`Elesora.java:184-193`） | `scanLoaded`（`NativeLiquidBridge.java:70-148`）：先 `LiquidRemovalReceipts.recover`、`NativeLiquidReceipts.recover`，再处理 `SCANS` | `SCAN_BUDGET=1024` 次 section/格访问/ tick；`SCAN_BATCHES=1` 个 `nativeSource` 候选/ tick；`CONVERSION_BUDGET=32` 转换/tick；`CONTACT_BUDGET=128` visited/tick；`BODY_BUDGET=128` 体素 | 见 §2；`ElementTableHolder.get()==null` 时直接返回、队列保留；`getChunkNow` 为 null 时 `cursor.unavailable <200` 重排队尾，达到 200 则从 `queued` 移除并丢弃光标 |
| 邻接接触扫描 | `LiquidFieldTicker.tick` 选择 `ContentField.after(CONTACT_CURSOR, CONTACT_POSITION_BUDGET=20)` 的已加载 field 位置（`LiquidFieldTicker.java:50-57`）：先 `InfiniteWaterSupply.tickField`，再 `NativeLiquidBridge.contact(level,pos)`；以及自有 `SubstanceFlowing.tick` 内 `NativeLiquidBridge.contact(server,pos)`（`SubstanceFlowing.java:47`） | `contact`（`NativeLiquidBridge.java:167-177`）：六邻接 `claim(level,next)`（`visited` 集合，最多 128/tick）→ `convert(level,next)`，失败则 `Reservoir.releaseDown(level,next)` | 每 tick 20 个 field 位置轮转（`ContentField.after`）；`CONTACT_BUDGET=128` visited/tick；`CONVERSION_BUDGET=32/tick`（在 `convert` 内） | `claim` 失败（预算或已访问）跳过；`convert` 失败原方块保留，只尝试 `releaseDown`；无独立重试队列，后续 field 轮转/流体 tick/区块扫描再触发 |
| 原版流体 tick | `WaterloggedFluidMixin.tick`（`FlowingFluid.tick` HEAD，`WaterloggedFluidMixin.java:24-42`）先 `NativeLiquidBridge.tick(server,pos)`；再 `Reservoir.tickLegacy(server,pos,state)`；再 `WATERLOGGED==true` 取消；`spreadTo` HEAD 取消 field 非空或 `InfiniteWaterSupply.interceptNativeCreation` | `NativeLiquidBridge.tick`（`:179-220`）→ `refreshNativeProjection` / `convert` / `InfiniteWaterSupply.promoteNative` / `scheduleTick` | `claim` 与 `convert` 共用 `Probe` 的 `visited<=128` 与 `converted<=32`/tick；`tick` 自身无额外循环 | 见 §3；失败通常保留原方块；`UNKNOWN` 重新 scheduleTick(1..delay) 以便下一 tick 重试；非 source `promoteNative` 失败重新 scheduleTick；source 未转换 scheduleTick(pos,fluid,1) |
| 交互前预处理 | `LiquidBucketInteraction.pour/fill`（`LiquidBucketInteraction.java:161,215`）、`LiquidCarrier`（`:26,65`）、`CompoundSampleItem`（`:35`）调用 `NativeLiquidBridge.prepareInteraction(server,pos)`（`:222-226`） | `prepareInteraction` 仅 `hasChunkAt && !isOutsideBuildHeight` 时 `convert(level,pos)`，忽略返回值 | 无独立预算；受 `Probe.converted<=32` 限制（不调用 `claim`/visited） | 失败不创建 field cell、原方块保留；不安排重试；后续交互/tick 再触发 |
| 区块回执恢复 | `chunkLoaded`（`:62-63`）加载两类 receipt；`scanLoaded` 每 tick 调 `LiquidRemovalReceipts.recover`（`BUDGET=64`）与 `NativeLiquidReceipts.recover`（`BUDGET=32`） | 见 §4；回执存储于区块 `ElesoraComponents.EXCHANGES` 数据 | 32/64 条每 tick | 见 §4 |
| 遗留储层 tick | `Reservoir.tickLegacy`（`Reservoir.java:372-400`）：`entryAt` + `hasStoredAt` 后，volume<=0 清 representative/方块；非 source `promoteLegacy`；`createAdjacent`、`releaseDown`/`releaseSides` | 属旧储层的原版源格/流水表现与迁出路径；只由 `WaterloggedFluidMixin.tick` 或扫描 fallback 触发 | `releaseSides` 用 `LiquidBatch.spread`；`releaseDown` 只处理下方空出口；无显式每 tick 预算（在 tick 内单次） | 失败保留原方块/储层；`move || created` 时 scheduleTick 重新触发；旧储层状态/归属细节见 L03/L05 |

## 2. 区块扫描 `scanLoaded` 的逐步行为（`NativeLiquidBridge.java:70-148`）

1. **入口检查**：先恢复两类回执（见 §4）；`queue == null || pending.isEmpty() || ElementTableHolder.get()==null` 返回（表为空时不消耗队列，后续 tick 重试）。
2. **预算**：`budget=SCAN_BUDGET(1024)`，`batches=SCAN_BATCHES(1)`，`remainingChunks=pending.size()`。
3. **取块**：`getChunkNow(cursor.x,cursor.z)`；null 时 `cursor.unavailable` 加 1，`<200` 则 `addLast(cursor)`，否则 `queued.remove(chunkPos)` 并丢弃该 cursor（不修改方块/视图；若之后该区块再加载会重新 `ChunkEvent.Load` 入队，但未加载期间不会重试）。
4. **section 快跳**：inner while `budget>0 && batches>0 && cursor.section<sections.length`；若 `offset==0 && !section.maybeHas(nativeSource)` 则 `section++`、`offset=0`、`budget--` 继续（不逐格检查）。否则取当前 `offset` 的 `(x,z,y)`，`offset++`（到 4096 进下一 section），`budget--`。
5. **候选判定**：`nativeSource(state)`（`:150-153`）= `((LiquidBlock && !(SubstanceLiquidBlock)) || LiquidFieldManager.waterlogged(state)) && state.getFluidState().isSource()`。**只扫描 source 流体**；flowing 流体块不在 `nativeSource` 候选内（其清理只在 `convert` 的 body 连同 source 处理时发生）。每发现一个 `nativeSource` 先 `batches--`（`SCAN_BATCHES=1` 所以本 tick 不再处理第二个候选）。
6. **候选分支**：
   - `field.nativeOwned(pos)`：调用 `refreshNativeProjection(level,pos)`（`:400-412`）：若 `nativeFluid==null || !field.cell(pos).empty() || !hasChunkAt` 直接返回；若当前方块仍是未发明流体类型匹配的 vanilla `LiquidBlock`（非 Substance）→ `setBlock(AIR,3)` 并 `ReservoirBody.invalidate`。该 `setBlock` 经 `LevelLiquidProjectionMixin.setBlock` HEAD：`nativeOwned` 位置记录 `recordProjectionChange`（旧 source 匹配 nativeFluid、新方块不再匹配→`NativeLiquidReceipts.record`，`:421-434`）；移除物理方块但保留 field cell/nativeOwned 标记，若 cell 为空则 `LevelLiquidProjectionMixin.getFluidState` 投影为 EMPTY（原版外观由 mixin 控制）。若 cell 非空则物理方块保持，仅由投影覆盖 fluidstate。
   - `rule = Reservoir.entryAt(level,pos)`（`Reservoir.java:608-620`：若 `field.nativeOwned || !field.cell(pos).empty()` 返回 null；取 `level.getFluidState(pos)` 为空返回 null；遍历 `ReservoirRules` 的 `matches(fluid, entry.fluid())`；支持 `#tag` 或流体 id）。`rule==null` ⇒ `ownership=UNKNOWN`（仅用于判断 `old`），不调用 `convert`、不改方块，光标继续；后续重试仅能靠该 chunk 再次加载/其它入口，不会因规则 reload 自动重新扫描（静态缺口）。
   - `ownership` 由 `ReservoirHeat.ownership(level, rule, pos)`（`ReservoirHeat.java:357-393`）：
     * 若没有任何 stored key 前缀匹配 rule.fluid → `UNOWNED`；
     * `resolveKey(level,rule,pos)` 在 stored keys 中解析（`ReservoirBody.body` 体素/代表格/大水体多 key → null 或 UNKNOWN 条件）；`key` 存在于 `stored` → `OWNED`；
     * 否则构建 `ReservoirBody.body` 与 `closedLoadedBody`（要求非 large、成员非空、每个成员 `hasChunkAt` 且流体 matches、每个越界相邻之外 `hasChunkAt` 且相邻匹配流体必须在成员集合，否则 false → `UNKNOWN`）；再检查所有匹配前缀的 stored key 代表格：null 或 representative 在当前 body members 内或 `candidate.equals(body.key())` → `UNKNOWN`；否则 `UNOWNED`。
   - 若 `old && stored != null && stored.volume()<=0`：`Reservoir.tickLegacy(level,pos,candidate.getFluidState())`（清代表格/方块等，详见 §3/遗留）。
   - 否则若 `rule != null && ownership != UNKNOWN`：
     * `probe(level).converted >= CONVERSION_BUDGET` 或 `!old && ReservoirHeat.compositionOf(rule).empty()`：把 `cursor.section = sectionIndex; cursor.offset = offset`（**回退到当前候选前**）并 `break`；cursor 随后因 `section<sections.length` 重新 `addLast`，下一 tick 再试。若 compositionOf 为空会每 tick 重试一次并消耗一次 `batches--`，无日志。
     * 否则 `convert(level,pos)`（见 §2.1）。若 `!converted && old && stored != null && hasLegacyOutlet(level,pos)`（`hasLegacyOutlet` 检查 DOWN/NORTH/SOUTH/WEST/EAST 是否存在 `Reservoir.emptyOutlet`/`sideOutlet`）→ `Reservoir.tickLegacy`。
   - `convert` 返回 false 且非上述 legacy fallback：方块/视图保持不变，扫描 cursor 前进；是否在后续 tick 重试取决于 `NativeLiquidBridge.tick`（若流体 tick 仍调度）、邻接 `contact` 或区块重载，不在扫描队列内保留该点。
7. **循环结束**：若 `cursor.section < sections.length` 重新入队尾，否则 `queued.remove(chunkPos)`（该区块本轮扫描结束；不按周期重新扫描，除非区块再次加载或接触/tick 路径触发）。

### 2.1 `convert` 的分支与失败时修改（`NativeLiquidBridge.java:243-377`）

前置：`!hasChunkAt || isOutsideBuildHeight || field.nativeOwned(pos) || !field.cell(pos).empty()` → false（无修改）；`probe.converted >= CONVERSION_BUDGET` → false（无修改）。取 `before=level.getBlockState(pos)`、`fluid=before.getFluidState()`。

**A. waterlogged 分支** `LiquidFieldManager.waterlogged(before)` → `convertContained(level,pos,before)`（`:436-...)`：
- `rule = entryAt(level,pos)`、`volume = ContentCapacity.of(state,level,pos)`；`rule==null || volume<=0` → false。
- `ownership`：UNKNOWN → false（无修改）；OWNED → `Reservoir.previewMixture(level,pos,volume)`，失败/commit 失败 false；成功后 `moveRepresentative(level,rule,pos)`、`cell=withdrawal.result().cell()`；UNOWNED → `cell=ContentCell.fromVolume(ElementTableHolder.get(), ReservoirHeat.compositionOf(rule), volume, rule.temperature())`，empty→false。
- 成功：`ContentField.get(level).put(pos,cell)`；若 `cell.moles().size()!=1 || !cell.moles().containsKey(natural(compositionOf(rule))) || cell.volume() < volume -1e-9` 则 `LiquidFieldManager.clearWaterlogged(level,pos)`（把 WATERLOGGED 属性设 false，flags 2）；然后 `LiquidFieldManager.sync(level,pos)`；返回 true 后 `probe.converted++`。
- 注意：`convertContained` **不调用 `field.claimNative`**，因此纯天然满格 waterlogged 方块保持 `WATERLOGGED=true` + field cell 但 `nativeOwned=false`；混合/不足量会清 `WATERLOGGED` 属性但保留方块（方块可能变为普通方块，不替换为空气/fluid）。失败（rule/ownership/preview）不修改水流/方块，`convert` 返回 false。
- 成功返回 true 时在 `NativeLiquidBridge.tick` 中因 `waterlogged` 或方块变化返回 true，取消本次 vanilla `FlowingFluid.tick`；`WaterloggedFluidMixin` 之后也会因 WATERLOGGED 取消。

**B. 非 waterlogged 普通流体**：
- 要求 `before.getBlock() instanceof LiquidBlock && !(before.getBlock() instanceof SubstanceLiquidBlock) && !fluid.isEmpty()`，否则 false。
- `rule=entryAt` null → false；`ownership`：
  * `OWNED` → `fluid.isSource() && convertLegacySource(level,pos,rule)`：`convertLegacySource`（`:378-398`）要求 `ReservoirHeat.detachable`、`storedKey!=null`、`Reservoir.previewMixture(level,pos,FULL)` 且 commit 成功；再 `moveRepresentative`、`field.claimNative(pos,rule.fluid(),key)`、`field.put(pos,withdrawal.result().cell())`、`probe.converted++`、`ReservoirBody.invalidate`、`LiquidFieldManager.sync`。失败不改。扩张预算：`convert` 外层已有 `probe.converted>=32` 拦截。
  * 非 OWNED（UNOWNED）→ 构建 `body`（BFS）：
     - 起始 `pos`；队列六邻；`current` 状态 `Reservoir.matches(state.getFluidState(),rule.fluid())` 否则跳过；`body.size() >= BODY_BUDGET(128)` → `complete=false; break`；若 `current` 不是 vanilla `LiquidBlock`/是 Substance/`field.cell(current)` 非空 → `complete=false; continue`；`body.put`；`fluidState.isSource()` 则 `sources++`；遍历六邻：越界继续；`!hasChunkAt(next)` → `complete=false; continue`；若 `Reservoir.matches(level.getFluidState(next),rule.fluid())` 且相邻跨 chunk（`next.x>>4 != pos.x>>4 || z>>4 != pos.z>>4`）→ `complete=false; continue`；否则同 chunk 匹配流体邻居入队。
     - `sources==0`：若 `!complete` 返回 false（不改）；否则对 `body` 每格（原状态仍等于 `entry.value`）`setBlock(AIR,2)`，受 `probe.converted<32` 限制；返回 `removed`。这是纯 flowing 体清理路径（无 source 不转 field）。
     - `sources>0`：若 `sources > CONVERSION_BUDGET - probe.converted` → `complete=false`。`composition=ReservoirHeat.compositionOf(rule)`；`cell=ContentCell.fromVolume(table,composition,FULL,rule.temperature())`；empty→false（不改）。
     - **`ReservoirHeat.discardUnwritten(level,rule)`**：删除该流体前缀下未在 `stored` 中的 `states`/`representatives`（任何“已存在但未写回 stored”的内存态被丢弃；强模型/存储协议范围，此处只记录调用顺序）。
     - 遍历 `body`：跳过非 source 条目；`probe.converted>=32` → break；若当前 world blockstate != 进入 body 时快照 → continue；`field.claimNative(current,rule.fluid(),"")`；`field.put(current,cell)`（每个 source 均写入**满格 1.0 的同一个 cell 对象内容**，不按 body 体积/各格分配）；`probe.converted++`；`LiquidFieldManager.sync`。
     - 若 `complete`：再次遍历 body，对非 source 且当前 blockstate 仍等于快照的条目 `setBlock(AIR,2)`（清理原 flowing 外观）。
     - 返回 true。注意：**即使 `complete=false`（超过 BODY_BUDGET、跨区块、未加载邻居、遇到非 LiquidBlock/Substance/已有 field cell、或 source 数超过转换预算），已遍历到的 source 仍会被 claimNative + put field cell**；flowing 块不清理。因此单次失败/预算限制下可能处于“部分 source 已迁入、其余原版方块仍在、flowing 未清”的中间态，没有回滚；下一次进入该位置的路径（扫描不再重复该区块、接触/tick）是否补全会影响外观/重复归属，交强模型/L04/L05 核查。
- 失败时原视图：`convert` 在真正调用 `field.claimNative/put/setBlock` 前检查失败会保持方块与 `FluidState` 原样（水位/方块状态在 `LevelLiquidProjectionMixin` 下对非 nativeOwned 仍由 vanilla 区块返回）；一旦开始写入，没有事务回滚（部分成功即保留）。

## 3. 流体 tick 入口 `NativeLiquidBridge.tick` 与 `WaterloggedFluidMixin`（`NativeLiquidBridge.java:179-220`）

`WaterloggedFluidMixin.tick` 在 `FlowingFluid.tick` HEAD 按顺序：
1. `NativeLiquidBridge.tick(server,pos)` 为 true → 取消原版 tick；`Reservoir.tickLegacy` 为 true → 取消；当前方块 `WATERLOGGED==true` → 取消；否则允许 vanilla `FlowingFluid.tick` 继续。

`NativeLiquidBridge.tick` 分支：
- `field.nativeOwned(pos)` → `refreshNativeProjection`（见 §2）：若 cell 空则移除物理方块并记录 `NativeLiquidReceipts`，返回 true 取消原版 tick；若 cell 非空返回 true（不改方块/视图）。
- 非 `LiquidBlock` 且非 `waterlogged`，或 `SubstanceLiquidBlock` → false（不拦截）；随后 mixin 的 `WATERLOGGED` 或 vanilla tick 自行处理。
- `claim(level,pos)` 成功 → `convert(level,pos)`；若 converted 且（原 waterlogged 或方块已变）返回 true（取消）。`claim` 使用 `Probe.visited`（128/tick/level），已访问/超预算返回 false，跳过此路径；不增加 `probe.converted`（除非 convert 内成功）。
- `before` 为 waterlogged → 返回 false；随后 mixin 因 WATERLOGGED=true 取消原版 tick（`Reservoir.tickLegacy` 先尝试旧储层）。
- `rule=Reservoir.entryAt(level,pos)` null → false（不取消；无规则流体走 vanilla tick）。
- `ownership`：OWNED → false（交给下一个 `Reservoir.tickLegacy`；不取消，若 tickLegacy 返回 true 则由 mixin 取消）；UNKNOWN → `scheduleTick(pos,fluid,max(1,delay))` 并返回 true（取消本次，下一 tick 重试）。这里的 `ownership` 对未加载/多 key 等返回 UNKNOWN，可能持续被重调度（不改方块，原视图由 vanilla 保留）。
- 非 source（`!before.getFluidState().isSource()`）：`InfiniteWaterSupply.promoteNative(level,pos)`；成功则返回 true 取消（`promoteNative` 调用 `fill`，纯 anchor 水 + 两个相邻纯源/支撑条件满足时把 field/实体补满并 `claimNative`/`ContentLedger`/`HeatLedger` 记账，失败不写入）；失败则 `scheduleTick(pos,fluid,max(1,delay))` 并返回 true（取消本次，下一 tick 重试；原方块保留）。
- source 且 UNOWNED：`scheduleTick(pos,fluid,1)` 并返回 true（取消本次，下一 tick 再试）；注意这里没有直接 `convert`，要依靠 `convert` 已失败或已成功返回？实际上 `WaterloggedFluidMixin.tick` 调用 bridge.tick 时，`claim/convert` 已在前面尝试；若 convert 成功且方块变化返回 true 先返回；否则 source UNOWNED 走到末尾 scheduleTick(1) 返回 true，取消原版 source 扩散，由调度 tick 反复重试（受 `claim` visited/convert budget 限流）；若 `claim` 因本 tick 预算耗尽失败，反复 scheduleTick(1) 直到下一 tick 预算重置。
- `spreadTo` HEAD：若服务器 `ContentField.cell(pos)` 非空 → 取消；否则 `InfiniteWaterSupply.interceptNativeCreation(server,pos,fluid)` 为 true → 取消。`interceptNativeCreation`（`InfiniteWaterSupply.java:87-105`）仅 `state.isSource()`、anchor 流体 rule 匹配、目标空气/vanilla LiquidBlock（非 Substance）时调用 `fill(level,pos,null)` 并取消原版生成；`fill` 检查 anchor 水规则、目标状态、`targetBefore` air/nativeFlow/projection、两侧水平相邻纯水源/纯 field source/legacy source 且至少 2 个、下方支撑（实心/纯液 source/legacy）后，按缺失体积 `ContentCell.fromVolume` + `LiquidTransfer.credit` 补全，写入 `field.claimNative`（nativeFlow 时）+`field.put` 或 `SubstanceLiquidBlockEntity.setCell`，并调用 `ContentLedger.addEnvironment`/`HeatLedger.addEnvironment` 记账；失败不改。
- `LevelLiquidProjectionMixin.setBlock` 对 `nativeOwned` 位置保护原版液体覆盖（`allowNativeProjection` 仅允许写入与 nativeFluid 匹配的 vanilla LiquidBlock）并对投影变化调用 `recordProjectionChange` 记录 receipt；`getFluidState` 对 nativeOwned 位置按 field cell 投影为 `EMPTY` 或 `SUBSTANCE getSource/getFlowing`（见 G-E06/N02 审计），普通空气 field cell 不投影；因此迁移后物理方块是否移除和投影共同决定“原视图是否保留”。

## 4. 回执（receipt）与恢复路径

### 4.1 `NativeLiquidReceipts`（`NativeLiquidReceipts.java`）

- 存储：`record(level,pos,before,reservoir)`（`:26-39`）在 `level.hasChunkAt(pos)` 时取 `LevelChunk.getData(ElesoraComponents.EXCHANGES)` 的 `elesora_native_liquid_receipts` 子 compound，按 `pos.asLong()` 写入 `pos/reservoir/block(NbtUtils.writeBlockState(before))`，`chunk.setUnsaved(true)`；无 reservoir 字符串或未加载直接返回（不记录）。
- 记录入口：`NativeLiquidBridge.recordProjectionChange`（`LevelLiquidProjectionMixin.setBlock` HEAD）当 nativeOwned 位置旧 block 是匹配 nativeFluid 的 vanilla LiquidBlock source 且新状态不再匹配；以及 `NativeLiquidBridge.refreshNativeProjection` 移除物理方块时经 mixin 触发；无其它调用点（静态搜索）。
- 加载：`chunkLoaded` 调 `loaded(level,chunk)`：`chunk` 若含 EXCHANGES 且有该 KEY，按 `getAllKeys().sorted()` 读 pos/reservoir/block，压入每维度 `PENDING` 队列；`block` 缺/类型错跳过；不删除 chunk 内条目（**每次区块加载都会重新入队同一批 receipt**）。
- 恢复：`scanLoaded` 每 tick 调 `recover(level)`，每次预算 `BUDGET=32`。逐条 `queue.removeFirst()` 后：
  * `!level.hasChunkAt(pos)` → continue（条目已从内存队列移除，不重排队；下次区块加载事件重新 loaded 才再来）；
  * `field.nativeOwned(pos) || !field.cell(pos).empty()` → continue（不恢复、覆盖 field 资产）；reservoir 非空且 `!ReservoirHeat.hasStoredKey(level,reservoir)` → continue；当前方块非 air → continue；
  * 读取 `NbtUtils.readBlockState`，要求 restored 是 vanilla `LiquidBlock`（非 Substance）且 source；`level.setBlock(pos,restored,2)` 成功才 `ReservoirBody.invalidate` + `scheduleTick(pos,restoredFluid,1)`。
  * 无论是否 setBlock 成功/条件跳过，都未显式清 chunk data 中的 receipt key；失败项只在内存队列丢弃，区块重载时会再次从 chunk data 重新排队；恢复成功后方块非 air 使后续跳过。`PENDING` 队列空清维度；不存在 receipt 过期/删除逻辑（静态缺口）。
- 重试/预算：仅 32/tick；队列无 `unavailable` 重试；条件不满足即丢弃该次入队。恢复产生的原版 source 下一次流体 tick 会再次走 `NativeLiquidBridge.tick`（nativeOwned 仍有标记？该位置若之前有 nativeOwned 标记且 field cell 空，恢复后 `tick` 第一分支 `nativeOwned→refreshNativeProjection` 可能立即再次移除方块并重记 receipt，形成“恢复→再次移除”的循环候选；取决于 field cell/nativeOwned 状态，需运行/强模型核查；静态风险）。
- 未记录 `reservoir` 时 `record` 返回；多数 `claimNative(...,"")` 的迁移位置 reservoir 为空串，`field.nativeReservoir` 返回 ""，仍可记录 receipt（`record` 仅拒绝 null，不拒绝空串）。

### 4.2 `LiquidRemovalReceipts`（`LiquidRemovalReceipts.java`）

- 属于 `SubstanceLiquidBlockEntity` 移除/重建 journal 回执，不是原版源格扫描迁移；但 `chunkLoaded`/`scanLoaded` 同样处理，L01 记录其调用与预算边界：
  * `record(level,pos,state)`：`state.revision()<=0 || level.restoringBlockSnapshots || !hasChunkAt` 返回；若 `level.captureBlockSnapshots` 则队列 `PENDING`（内存，不写 chunk），否则 `store(journal, chunk, receipt)`：`journal.retire(pos,generation,revision,false)` 成功后写 chunk data `elesora_liquid_removal`。
  * `loaded`：从 chunk data 按 key 排序读 `pos/generation/revision`，仅保留 key 与坐标/区块匹配的条目入队（`loaded=true`）。
  * `recover`：每 tick `BUDGET=64`；`queue.removeFirst()` 后 `getChunkNow(pos>>4,z>>4)==null` 直接 `continue`（**丢弃该 receipt**，不重新入队；若之前 `loaded=true` 且 chunk data 未被删，下次 chunk load 可重新 loaded；若 `loaded=false` 未 store 则丢失）；若目标已是同 generation 的 `SubstanceLiquidBlockEntity` 跳过；`loaded=false` 调 `store`；`loaded=true` 检查 chunk data revision 匹配后 `journal.retire(...,true)`，失败但 `journal.canForget` 时从 chunk data 删除该 key 并 `setUnsaved(true)`。属于 L04/L05/强模型恢复协议范围，不据此声称 crash-safe。

## 5. 入口/重试/失败行为与未决静态风险

1. **扫描只覆盖 source**：`nativeSource` 要求 `state.getFluidState().isSource()`；纯 flowing 原版水不会进入 scan 候选（只有作为 source 的 body BFS 成员或 `NativeLiquidBridge.tick` 的 promoteNative/legacy 路径涉及）。`Reservoir.entryAt` 对 `nativeOwned`/已有 field cell 返回 null；`convert` BODY BFS 只允许同 chunk（邻居跨 chunk 设 complete=false 不继续），`BODY_BUDGET=128`；因此大水体/跨区块水体只能部分/分次处理，源格逐个 claimNative+put full cell 与 flowing 清理分离，存在中间态。
2. **预算细节**：`SCAN_BUDGET=1024`（按 section 跳过/格计数）、`SCAN_BATCHES=1`（每 tick 最多一个 source 候选）、`CONVERSION_BUDGET=32`（每 tick 每维度 `Probe.converted`，tick 变重置）、`CONTACT_BUDGET=128`（每 tick visited 集合，含 scan? `contact` 与 `tick` 共用 Probe；`scanLoaded` 的 `convert` 不调用 `claim`，但 `Probe.converted` 仍共用）、`BODY_BUDGET=128`、回执 `32/64`；`Probe` 按 gameTime 惰性重置。Cursor 在 `getChunkNow` 失败 200 次被丢弃；扫描预算/转换预算耗尽时 cursor 保留当前/候选位置重排队尾；`ElementTableHolder` 为空直接返回不丢队列；`rule==null`/ownership UNKNOWN 或 convert false（无 legacy outlet）不重排队同一候选。
3. **失败/部分成功**：`convert` 前置检查失败不改物理/视图；waterlogged `convertContained` 对 OWNED preview/commit 失败不改，UNOWNED 成功=field.put（不 claimNative），混合/不足量会清 WATERLOGGED 但保留方块；普通 `convert` 在 body 收集后、`discardUnwritten` 之后开始逐个写 source cell，部分转换无回滚；`complete=false` 时仍写已收集 source 且不删 flowing；`probe.converted>=32` 时扫描 cursor 回退候选；`NativeLiquidBridge.tick` 对 UNKNOWN/非 source promoteNative 失败/source UNOWNED 用 `scheduleTick` 重试；交互 `prepareInteraction` 无重试调度。原版外观由物理方块+`LevelLiquidProjectionMixin` 投影共同决定，不能在缺运行证据时断言“失败时原视图一定完全保留”（中间态/投影覆盖/waterlogged 属性变化需实测）。
4. **回执风险**：`NativeLiquidReceipts.loaded` 每次区块加载重复入队且 `recover` 不清 chunk data 条目；恢复条件失败/未加载/被 field 占用/非 air 时内存队列直接丢弃当次条目（等下次区块加载重来）；`record` 依赖 `ElesoraComponents.EXCHANGES` 区块数据与 `PlayerFluidExchange` 同书；`LiquidRemovalReceipts.recover` 对 `getChunkNow==null` 直接丢弃 receipt（未持久化的 pending 丢失风险）；均属 L04/L05/强模型恢复协议，不声称原子提交/崩溃安全。
5. **归属判定**：`ReservoirHeat.ownership` 依赖 `ReservoirBody.body` 与 `closedLoadedBody`（large body、未加载邻居、代表格缺失/在 body 内/多 stored key 冲突 → UNKNOWN）；`ReservoirHeat.resolveKey` 对大水体/多 key/未加载代表格返回 null；这些分支在扫描中 skip/不转换、在 tick 中重新调度；旧储层 OWNED 需 `detachable`+`storedKey`+`previewMixture.commit`，并移动 representative；`discardUnwritten` 在 UNOWNED body convert 前丢弃未写回的 stored states；旧储层余额/热归属详见 L03/L05。
6. **原地观察/测试待执行**：需用户授权后在复制世界验证——新加载区块含单源/多源/流水/跨区块水体/waterlogged 台阶楼梯/含源大水体、区块卸载重载、扫描预算耗尽与游标重试、/reload 后规则变化、bucket/carrier 交互触发 `prepareInteraction`、legacy storage OWNED/UNKNOWN、`claimNative`/`refreshNativeProjection` 与 projection mixin 后的实际方块/fluidstate、`NativeLiquidReceipts`/`LiquidRemovalReceipts` 重载与恢复条件、以及“失败/部分成功时客户端/服务端看到的原视图”。以上均未运行。
