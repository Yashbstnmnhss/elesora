# 普通模型静态审计：G-E12 气场遍历、邻接查询、同步与可配置预算的静态成本（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行任何单测、GameTest、smoke、命令、客户端或性能剖析（profiler/timing/GC/网络抓包均未执行）。基线 `HEAD 08b1382`。本轮未修改生产代码、规则或配置；G-E12 允许“已证明语义不变的局部维护”，但本切片只记录成本模型与候选，不做未经运行/性能验证的优化。原版 `ServerLevel.sendParticles` 行为来自本地 1.21.1 NeoForge 源码 jar（`net/minecraft/server/level/ServerLevel.java:1258-1274`）。

## 1. 符号与范围

| 符号 | 含义 |
|---|---|
| `N` | `GasGrid.nodes` 活跃节点数（`GasGrid.size()`）；`GasGrid.bodies()/tick/diffuse/advect/entrain/advancePlasma/pushAtNodes/渲染`只遍历活跃节点。 |
| `P_node` / `P` | 单节点 `parts` 数 / 全部节点 `parts` 总数（`Σ P_node`）；平均 `K = P/N`。`parts` 是 `Map<GasSubstance,GasParcel>`（`GasGrid.Node`），每个物种一个 part；无 parts 数硬上限。 |
| `N_p` | `paused`（未加载）节点数；`inventory()` 含 `N+N_p`，但 tick/输运/渲染不遍历 `paused`（`refreshAvailability` 例外）。 |
| `B` | `GasGrid.Body` 数（连通分量 + bbox gap≤2.5 合并后的气团数）。 |
| `U` | 所在维度在线玩家数（`level.players()`）。 |
| `H` / `S` | `HeatField heat` 源数 / `systemHeat` 源数；`FieldState.temperatureAt` = `heat` 遍历 + `systemHeat` 遍历（`HeatField.temperatureAt` 对每个源调用 `contributionAt`）。 |
| `F` | 已加载 `FormBlockEntity` 数（每个方块实体每 tick 被 vanilla ticker 调用 `FormThermal.tick`）。 |
| `C` | `ContentField` 液体位置数（`LiquidFieldTicker.evaporate` 每 20 tick 轮转最多 64 格）。 |

每 tick 服务端入口：`Elesora` 的 `ServerTickEvent.Post`（`Elesora.java:184-200`）先 `FieldManager.tick(server)`（`FieldManager.java:49-54`，对 `server.getAllLevels()` 每个 `FieldState.tick()`），随后逐 level 调 `FinishInteractions.flush`、`LiquidFieldTicker.tick`、`FormItemHeat.tick`、`FormThermal.tickWorld`；gas 相关主链路在 `FieldState.tick()`（`FieldState.java:126-152`）。

## 2. 每 tick 主链路逐阶段成本

### 2.1 `FieldState.tick()` 总览（`FieldState.java:126-152`）

| 顺序 | 调用 | 频率 | 静态主要成本 | 预算/限制 |
|---|---|---|---|---|
| 1 | `anchor()` + `AmbientSampler.sample` | 每 tick | O(1) 玩家/出生点 + 采样；非 gas | 无 |
| 2 | `scan()` | 每 40 tick（`SCAN_INTERVAL=40`，`FieldState.java:35,129-132`） | 对每个玩家扫描 `(2*SCAN_RADIUS+1)^3 = 17^3 = 4913` 个方块位置：`hasChunkAt`、`scanned.add(pos.immutable())`、`BindingSolver.heatOf(getBlockState(pos))`；重建 `heat` 列表 | `SCAN_RADIUS=8` 硬编码；无按玩家数/热源数上限，`heat` 大小受扫描内匹配 HeatSpec 数量影响 |
| 3 | `gas.setBudget/configure`、`refreshAvailability` | 每 tick | 配置 O(1)；`refreshAvailability` 遍历 `paused` 与 `nodes` 两 map（`N+N_p`），逐节点 `getChunkNow(x>>4,z>>4)`（`FieldState.unavailable`）；移动节点时移除 `volumes`/`velocities` | 无每 tick 上限；节点预算不限制恢复时的活跃数 |
| 4 | `displaceBlockedGas()` | 每 tick | `gas.nodes()` 返回 `List.copyOf`（`GasGrid.java:367-369`）→ 分配 O(N) 快照；每节点 `solidForGas`（chunk+blockstate+碰撞满格判断）；仅被阻挡节点再试最多 6 邻格（每格 new BlockPos）并 `relocate`（整节点 `mergeInto`，O(P_node)） | 无预算 |
| 5 | `prepareThermalProbes()` | 每 tick | 再取 `gas.nodes()`（第二次 O(N) 快照）；取最多 2 个节点轮转调用 `gasRelaxation`；缓存命中 O(1)；未命中做 `EnclosureScanner.probe(512,16)`（最多 512 interior × 6 邻居 + 每 interior 6 方向墙检查）并写缓存 | `thermalBudget=2` 硬编码（`FieldState.java:137-139`）；每次探测最多 512 格/曼哈顿距离 16；探测结果缓存 TTL 20 tick；`thermalProbes` 超 4096 清空 |
| 6 | `gas.tick(...)` | 每 tick | 见 §2.2 | 节点预算 `budget` 在新增目标时检查；`gas.tick` 内无节点数硬上限 |
| 7 | `HeatLedger.addEnvironment(-gas.tickHeatExchange())` | 每 tick | O(1) 标量加减 | 忽略 `<=1e-9` |
| 8 | `gas.advancePlasma(...)` | 每 tick | 见 §2.4；即使 `sourceRate=0` 仍逐节点调用 `sourceTemperature`（`FieldState` 传 `temperatureAt`） | 只遍历活跃节点；无预算 |
| 9 | `ventAndPush()` | 每 tick | 见 §2.5；`boundary_vent` 默认 true 时会 `transportBodies` + `sealOf` + `ventBoundary`，并 `pushAtNodes` | 密封/隔热缓存 TTL 20；无每 tick seal 探测数上限 |
| 10 | `renderGas()` | 每 tick | 见 §2.6 | body `amount≥0.01`，samples 3..12；`GAS_RENDER_ALPHA` config |
| 11 | `sendHaze()` | 每 5 tick | 见 §2.7 | 周期 5、距离阈值平方 36、半径 3 硬编码 |
| 12 | `sendGasRender()` | 每 2 tick | 见 §2.8 | 距离 32、limit 192 硬编码 |
| 13 | `systemHeat.clear()` | 每 tick | O(S) 清空 | 下次 `scan` 前 heat 保留 |

### 2.2 `GasGrid.tick`（`GasGrid.java:791-850`）

按执行顺序：

1. **体积刷新**：`volumes.clear()`；对每个活跃节点调用 `FieldState.freeVolume(x,y,z)`（`:798-805`）。`freeVolume`（`FieldState.java:351-368`）：`getBlockState`；空气快速返回 1.0；非空气依次取 `getCollisionShape`、`getShape`、`getVisualShape` 的 AABB 体积（最多 3 次 shape 查询，`shape.toAabbs`）并 clamp `[0.02,1]`。`volumes` 为 `HashMap<Long,Double>`，每节点一次 put。
2. **构建松弛后的 `next`**：`next = new HashMap<>(N*2)`（`:806`）；遍历旧 `nodes`（`:807-836`）：
   - `scaleParts(node.parts(), scale)`：每节点新建 `LinkedHashMap` + 缩放每个 parcel（O(`P_node`) 分配）。
   - `thermalSource.applyAsDouble(node)` → `FieldState.temperatureAt(center)`：遍历 `heat`（H）+ `systemHeat`（S）计算并四舍五入（`HeatField.temperatureAt` 每次调用 `Math.round`）。每节点 O(H+S)。
   - `relaxation.applyAsDouble(node)` → `FieldState.gasRelaxation`：先查 `thermalProbes`；命中 O(1)；未命中因 `thermalBudget=0`（`prepareThermalProbes` 后设置，见 §2.1）直接返回基准率，不探测（`FieldState.java:228-239`）。
   - 若 `table!=null`：`PlasmaEvolution.internalEnergy(node, table)`（`capacity` 遍历 parts + `specific` 缓存查表 + 电离能和）和 `PlasmaEvolution.capacity(parts, table)`（再次遍历 parts）以及电离能循环（`:825-829`）→ O(`P_node`)。
   - `mergeInto(next, 同坐标, ...)`（`:834-835`）：`next` 初始为空，所以仍会分配 `merged`/`normalized` 两个 `LinkedHashMap` 与 `node()` 的 `Map.copyOf`（`GasGrid.java:85-143`）→ 每节点 O(`P_node`) 分配。
3. **扩散**：`for (Node node : nodes.values()) diffuse(node, next, ...)`（`:837-839`），源/目标 `nodes` 仍为旧快照；见 §2.3。
4. **提交**：`nodes.clear(); nodes.putAll(next)`（`:840-841`）O(N) 重建 TreeMap。
5. **平流/浮力**：`advect(...)`（`:842`）；见 §2.3。
6. **卷吸**：`entrain(...)`（`:843`）；见 §2.3。
7. **新节点体积补录**：`nodes` 中缺失 `volumes` 的新 key 调 `volume.at`（`:844-848`）→ 每个新节点一次 `FieldState.freeVolume`（最多 3 次 shape 查询）。

总体：每 tick 基础开销 `O(N*(P_node + H + S))` 加扩散/平流/卷吸的移动开销，且每节点至少分配 `scaleParts`、`merged`、`normalized`、`Map.copyOf`、`next` 条目等短命对象。

### 2.3 扩散、平流、卷吸的循环成本（`GasGrid.java:856-1132`）

**`diffuse(node, next, ambient, conductance)`（`:1057-1132`）**：对旧活跃节点 `N` 每个执行（跳过非有限/≤0 温度）：

- 若 `amount < MIN_TRANSFER(0.004)`，`isolated(node)` 查六邻（6 次 map lookup）。
- 对固定 6 方向（`DIRECTIONS`）：
  - `conductance.between(...)` → `FieldState.conductance`（§3 成本放大）。
  - `target = nodes.get(...)`（旧快照）；`sourcePressure = pressureOf(node)` **在方向循环内每方向重算**（`:1072`），`pressureOf(target)` 视存在性。
  - `thermal = pow(clamp(ambient/300,...),1.5)` 与 `mobility = 1/sqrt(...)` **在方向循环内每方向重算**（`:1079-1081`），二者对同一 `node`/`ambient` 在 6 方向内不变。
  - 分配 `moved = new LinkedHashMap<>()`（每个可通过方向）；遍历 `node.parts()`（`P_node`）计算 `partMove` 并 `mergeParcel`/`scale`；若 `movedAmount>limit` 再分配 `capped` map 二次遍历 parts（`:1112-1121`）。
  - 通过阈值后取 `source = next.get(srcKey)` 调 `move(next, source, ..., moved)`（`:1127-1130`）：`move`（`:1014-1046`）分配 `accepted` map，遍历 `requested` parts 做浮点校验与 `available.scale`，再 `mergeInto`（`merged`/`normalized`/`Map.copyOf`）+ `subtract`（`left`/`normalizeVolume`/`node` 分配，`:49-78`）→ 每个实际移动方向 O(`P_node`) 额外 2-3 层 map 分配。
- 最坏（6 方向均可通且都移动）每个节点：6 次 conductance + 6 次 `pressureOf(node)` + 6×`P_node` 扩散扫描 + 最多 6×`P_node` `move/subtract` 处理；分配 6 个 `moved`（+可能 `capped`）、6 个 `accepted`、多次 merged/normalized/copy。典型空旷空气中 conductance 多为 0/1 简化但仍逐方向调用。

**`advect(ambient, conductance)`（`:928-1012`）**：

- `next = new HashMap<>(nodes)` 复制当前 map（O(N)）。
- 遍历 `nodes`（N）：`pressureOf(node)` 一次；6 方向各 `conductance.between` + `nodes.get` + `pressureOf(neighbor)`；更新 `velocities`（`computeIfAbsent` 分配 `double[3]`）；速度更新/限幅。
- 若速度 >0.005 且分量 >1e-3：按 x/y/z 顺序最多 3 个轴：每个轴再次 `conductance.between`、按当前 `next.get(key)` 生成 `scaleParts(body parts)`（O(`P_node`) 分配）并 `move`（O(`P_node`) 分配与合并）。因此上升/高速节点最多 **9 次 conductance/节点**（6 梯度 + 3 轴移动）+ 3 次 move 分配。
- 末尾 `velocities.keySet().retainAll(nodes.keySet())` O(N)。

**`entrain(ambient, conductance)`（`:856-922`）**：仅 `entrainment>0`：

- `next = new HashMap<>(nodes)`（O(N)）。
- 对每个有速度且 `|v.y|≥0.005` 的节点：第一轮横向 4 方向各 `conductance.between` + `nodes.get` 计 `open`；第二轮横向 4 方向再各 `conductance.between` + `nodes.get`（重复查询）；每面移动使用 `scaleParts(source.parts())` + `move`（O(`P_node`)）。因此每个上升节点最坏 **8 次 conductance/节点** + 最多 4 次 move/part 分配。

**候选移动源/目标与 `move` 的预算**：`move` 检查目标 `unavailable`/`paused`/`target==source`/`next.size()>=budget`/源温有限；`accepted` 逐 species 做浮点可逆性校验（`Math.abs(...) > n*1e-9` 时丢弃该 species）；`mergeInto` 预热容混合/回退、`subtract` 逐 part 扣减与 `normalizeVolume`。`move` 不做 `next.size()` 的总体节点数增加以外的隐藏上限；新目标创建受 `budget` 限制，既有目标合并无上限。

### 2.4 `advancePlasma`（每 tick，`GasGrid.java:371-384`；`PlasmaEvolution.java:97-156`）

- 遍历全部活跃 `nodes`（N）；对每个节点调用 `sourceTemperature.applyAsDouble(old)`。**即使 `FieldState` 传入 `sourceRate=0.0`，Java 参数仍被求值**（`GasGrid.java:378-379`），所以每 tick 多做 `N` 次 `FieldState.temperatureAt`（再遍历 H+S 个热源）。
- 每节点 `PlasmaEvolution.advance`：`capacity(node, table)` 遍历 parts（`specific` 有按 `SpeciesIdentity` 缓存）；构造 `ArrayList(entrySet)` 并按 `identity().key()` 排序（每个 key 生成字符串，O(`P_node log P_node`)）；对每个非 synthetic part 调 `CompoundMetrics.of(table, counts).energy()`；构建 `Change` 列表、`parts` `LinkedHashMap` 与 `Map.copyOf`（O(`P_node`) 分配）。即使节点温度远低于等离子阈值或 `sourceRate=0`，这些每节点 parts 处理仍执行（没有快速跳过路径）。
- 总体每 tick `O(N*(H+S+P_node log P_node))` + N 个 node/Map 分配。

### 2.5 `ventAndPush` 与 `sealOf`/`pushAtNodes`（`FieldState.java:154-206,284-310`）

`ventAndPush`：
- 若 `GasRules.boundaryVent() || FieldManager.particleDecay()>0`（`boundary_vent` 在 `gas.json` 默认 `true`）：
  - `gas.transportBodies(this::conductance)`（`GasGrid.java:1325-1363`）：`components(conductance, 0.0)` 对每个活跃节点做 BFS，每个相邻非空节点都调用一次 `conductance.between(...)`（最多 6N 次 `FieldState.conductance`，含对角重复）；大 OPEN 空间里通常全部连成一个 body；返回 `List<Body>` 与每 body `List.copyOf(members)`。
  - 对每个 body：`sealOf(body)`（`:284-310`）用 `body.nodes().getFirst()` 为缓存 key；命中 `sealedExpiry`（TTL 20 tick）直接返回；未命中执行 `EnclosureScanner.probe(this::solidForGas, center, 8192, 48)`：最多访问约 8192 个 interior/边界节点，每个访问 6 个邻居（`neighbors` 每次调用 `List.of(...)` 并创建 6 个 `BlockPos`）；`solidForGas` 每个邻居做 chunk/blockstate/碰撞形状判断。**没有每 tick 的 seal 探测次数预算**；body 数量多或缓存失效时，单 tick 可触发多次最多 8192 格探测。`sealedCache.size() >= gas.budget()` 时调用 `invalidateSeals()` 一次性清空 `sealedCache/sealedExpiry/thermalProbes`。
  - `Seal.OPEN` 的 body：若 `decay>0` 调 `ventBody`（遍历 body 节点按比例缩放 parts，O(body nodes × `P_node`) 分配）；若 `boundaryVent` 调 `ventBoundary`（`:1387-1437`）：对 body 每个节点再次 6 方向 `conductance.between`（再最多 6×body nodes 次 conductance）+ `nodes.containsKey` 判开放面；`open>0` 时 `scaleNode` 缩放（O(`P_node`) 分配）。`SEALED`/`LARGE` 跳过 vent 循环但仍先算了 `sealOf` 的 BFS。
- `pushAtNodes()`（`:173-206`）：`for (Node node : gas.nodes())` **又一次** O(N) `List.copyOf` 快照；每节点 `pressureOf(node)`。仅 `pressure>1.6` 的节点进入：在节点循环内 `new int[][]{{...}}` 分配 6 个方向数组（每节点分配一组）；对 6 方向各 `conductance`（最多 6×高压力节点）+ 邻居 `pressureOf`；`gradient>0.4` 时构造 `AABB` 并 `level.getEntitiesOfClass(Entity.class, box)`（每次潜在世界实体查询）后 `entity.push`。无每 tick 高压力节点或实体查询上限。

### 2.6 `renderGas`（每 tick，`FieldState.java:447-494`）

- 每 tick `gas.bodies()` 一次：`components(null, BODY_THRESHOLD=1e-5)`（BFS 六邻接，每节点 6 次 map 查找，不做 conductance 查询）+ `mergeBodies`（`:172-202`）：`while(changed)` 双层循环比较所有 body 对 bbox `gap`，若 `gap<=2.5` 则合并并重建 `body(members)`；每轮合并后从头重扫。无合并时一次 `O(B^2)` bbox 比较；最坏合并序列 `O(B^3)` 次比较 + 合并时 `Σ members` 的 `body()` 聚合。
- 每个 `amount≥0.01` 且非空 body：`samples = min(12, max(3, round(amount*2)))`；每个 sample 用 `level.random` 随机选 body 内节点（非确定视觉）；`ionizedFraction(node)` O(`P_node`)；`isPlasmaAnchor(node)` 查 `level.getBlockState`+`BindingSolver.plasmaAnchorOf`（按 BlockState 缓存，`BindingRules` 变更时清空）；`pointBlocked` 做 `getBlockState` + `getCollisionShape` + `toAabbs`，被挡时 `freePoint` 最多 9 次 `pointBlocked` 偏移测试；`velocityAt` O(1)。
- 每个 sample 调用一次 `level.sendParticles(GasParticleOptions, x,y,z, 1, ...)`。原版 1.21.1 `ServerLevel.sendParticles`（`ServerLevel.java:1258-1274`）每次调用新建一个 `ClientboundLevelParticlesPacket` 并遍历该 level 全部玩家逐个 `sendParticles(player,...)` 做距离检查。因此每 tick 最多约 `Σ_body min(12,...)` 次粒子包构造与 `× U` 次玩家距离检查/发送，规模依赖 body 数与玩家数（空 body/低于阈值/高电离跳过时更少）。

### 2.7 `sendHaze`（每 5 tick，`FieldState.java:496-530`）

- 开头 `if (level.getGameTime() % 5 != 0) return;`；每 5 tick 每个在线玩家 `U`：
  - **在玩家循环内调用 `gas.bodies()`**（`:500-503`）：每个玩家都重新做一次完整 `components + mergeBodies` BFS/合并，而不是全玩家共享一份 body 列表；当 `U` 个玩家时每 5 tick 做 `U` 次 bodies 计算。
  - 遍历 bodies 查最近 body（bbox clamp 平方距离 `<36.0`）。
  - `gas.sampleAmount(player.x, player.y+1, player.z, 3.0)`（`:521` → `GasGrid.java:1134-1148`）遍历**全部活跃节点** `N`（不按空间索引裁剪），每个玩家 O(N) 距离计算。
  - 每玩家发送一次 `GasHazePayload`（即使无 body 也发送 alpha=0 的包）。

### 2.8 `sendGasRender`（每 2 tick，`FieldState.java:532-568`）

- 仅偶数 gameTime；每个在线玩家 `U`：
  - **在玩家循环内调用 `gas.nodes()`**（`:541`）：`gas.nodes()` 返回 `List.copyOf(nodes.values())`，每个玩家每 2 tick 复制一份 O(N) 节点列表。
  - 遍历全部活跃节点（N）过滤 `amount≥0.004` 且到玩家中心距离平方 `≤32²`，放入 `nearby` 列表。
  - 对 `nearby`（设 K 个）按距离平方排序 `O(K log K)`；按序遍历跳过 `isPlasmaAnchor`（blockstate+cache），最多取 192 个；对每个取 `ionizedFraction` O(`P_node`) 并构建 `Cell`。
  - `List.copyOf(cells)` 分配并 `PacketDistributor.sendToPlayer` 每玩家一次（空列表也发送）。

### 2.9 保存与快照路径

- `FieldManager.saveAll`（`FieldManager.java:56-60`）在 `ServerStoppingEvent`/`ServerStoppedEvent` 对每个 level `GasSavedData.get(level).setDirty()`；`FluidCheckpoint.isDirty()`（`FluidCheckpoint.java:144-147`）返回 `!exchanging && (super.isDirty() || gas.needsSnapshot())`，其中 `gas.needsSnapshot()` 为 `live != null && (live.inventorySize()!=0 || !nodes.isEmpty())`（`GasSavedData.java:30-32`，O(1)）。因此只要存在任意气体节点/暂停节点，`FluidCheckpoint` 在原版每次调用 `isDirty()` 时都会报告 dirty（具体原版自动保存频率由 vanilla 调度决定，本次未测/未在模组侧节流）。
- 真正保存时 `FluidCheckpoint.save`（`:197-210`）调用 `gas.save`（`GasSavedData.java:82-116`）：先 `live.inventory()`：`paused` 为空时返回 `nodes()` 即 `List.copyOf` 复制 O(N)；`paused` 非空时 `new TreeMap<>(paused)` + `putAll(nodes)` + `List.copyOf` 复制 O(N+N_p)；随后逐节点、逐 part 写 NBT（`x,y,z,amount,temperature,color,density` + `parts` 的 moles/volume/ionized/ionization_energy/formula/color/density/identity），O((N+N_p)*K) 次 NBT 分配。`GasSavedData.capture` 无生产调用（全局检索仅定义）。
- 同一次 `FluidCheckpoint.save` 还序列化 `field/reservoirs/heat/environment`；gas 部分无分批/大小上限/异步，保存耗时随 `(N+N_p)*K` 线性增长；本轮未测保存停顿时长。

## 3. 邻接查询成本放大：`FieldState.conductance`/`solidForGas`/`coverage`

`FieldState.conductance(from,to)`（`FieldState.java:370-383`）：

1. `solidForGas(from)` 与 `solidForGas(to)`（`:373`）：每个 `solidForGas`（`:320-331`）先 `hasChunkAt`，再 `getBlockState` + 门/活板门/栅栏门判断 + `isCollisionShapeFullBlock(level,pos)`。若任一为固体则返回 0（短路径）。
2. 方向检查后 `coverage(level.getBlockState(from), from, dir)` 与 `coverage(level.getBlockState(to), to, dir.opposite())`（`:380-381`）。`coverage`（`:392-409`）内部**再次调用 `solidForGas(pos)`**（`:393`）；非固体则 `getCollisionShape` + `shape.toAabbs()` 循环计算投影面积。因此一次成功（非固体）`conductance` 最多：
   - 4 次 `solidForGas`（每次 1 次 chunk 查询 + 1 次 getBlockState + 碰撞满格判断）；
   - 2 次额外 `getBlockState`；
   - 2 次 `getCollisionShape` + 2 次 `toAabbs`。
- 同一 (cell, direction) 的 `conductance` 在单 tick 内会被 `diffuse`、`advect`、`entrain`、`transportBodies`、`ventBoundary`、`pushAtNodes`（以及液体蒸发的 `gasPassage`）分别重复调用，**没有每 tick/每状态的 conductance 缓存**。`FieldState.gasPassage`（`:385-390`）另加两端 `isOutsideBuildHeight` 与 `hasChunkAt` 检查后调 `conductance`。
- `FieldState.freeVolume`（`:351-368`）在 `GasGrid.tick` 体积刷新（N 节点）与新节点补录（N'-N）中每节点调用；非空气方块最多 3 次 shape 查询与 `toAabbs`。
- `FieldState.gasRelaxation`/`sealOf` 的 `EnclosureScanner.probe`（`EnclosureScanner.java:16-80`）对每个 dequeued interior 节点调用 `neighbors(current)`（`:82-84`），每次 `List.of(...)` 并创建 6 个 `BlockPos`；`solid.test` 在 `sealOf` 中是 `solidForGas`（每邻居 chunk/blockstate/碰撞判断）。`sealOf` 的探测上限 8192/deep 48，`gasRelaxation` 512/deep 16。
- `NeighborNotifyEvent` 监听（`Elesora.java:237-241`）对任意服务端 level 的邻居更新调用 `FieldManager.invalidateSeals(notified)` → `FieldState.invalidateSeals()`（`FieldState.java:208-212`）**清空 `sealedCache`、`sealedExpiry` 与 `thermalProbes`**；没有合并/节流。频繁方块更新（红石、流体、活塞、火等任何 neighbor update）后，下一个 tick 的 `sealOf`/`gasRelaxation` 会全部重新探测。另 `sealOf` 的 `sealedCache.size() >= gas.budget()` 也会触发 `invalidateSeals()`，同时清掉热探针缓存。

## 4. 跨系统 gas 查询/遍历（非 `FieldState.tick` 内但会周期或事件触发）

| 入口 | 触发/频率 | 成本 | 预算/备注 |
|---|---|---|---|
| `FormThermal.tickWorld`（`FormThermal.java:204-218`）→ `tickWorldNow`（`:220-270`） | `Elesora.java:190` 每 server tick 调用；仅 `gameTime % solidify_interval_ticks == 0`（`form_kinetics.json` 为 20）执行 | 先 `ContentField.get(level).snapshot()` 遍历 liquid 格（预算内最多 16）；随后 `new ArrayList<>(FieldManager.state(level).gasNodes())`：`gasNodes()` 先 `List.copyOf` O(N)，外层 `new ArrayList` 再复制一次 O(N)；`nodes.sort(x,y,z)` O(N log N)；只有 liquid 循环未耗尽预算才到达此排序，gas 节点处理共享 `solidify_budget=16`，每处理节点遍历 `node.parts()` 选 dominant（O(`P_node`)）并可能 `depositGas` → `gasSpeciesAt`（O(N*K) 半径扫描）+ `absorbGasIdentityExact`（半径扫描）。 | `solidify_interval_ticks=20`、`solidify_budget=16` 来自 datapack；即使预算耗尽前只处理少量节点，`gasNodes` 复制与排序仍按全部活跃节点 `N log N` 执行（若预算先在 liquid 循环用尽则提前 return，不排序 gas）。 |
| `FormBlock` ticker → `FormThermal.tick(level,pos,state,entity)`（`FormBlock.java:25-33`，`FormThermal.java:467-493`） | 每个已加载 `FormBlockEntity` 每 tick 被调用；`relax_interval_ticks=20` 时做热松弛/`tryTransition`；`reaction_interval_ticks=40` 时调 `FormReaction.reactAt` | 每 `F` 个 form block 每 40 tick 调一次 `reactAt`：`gasFormulaAt` → `dominantFormula` 扫描半径内全部活跃节点（O(N*K)？dominantFormula 遍历全部 `nodes.values()` 并按公式合并 O(N*K)）；`gasSpeciesAt` 再扫描全部节点 O(N*K)；`environment` 再调 `gasSpeciesAt` O(N*K)；`gasPressureAt` O(1)；候选成立后 `absorbGasIdentityExact` 半径扫描 O(N*K)；`releasePartner`/`releaseGas` 走 `tryDeposit`。 | 无全局每 tick 限制 `F` 的 query 预算；`form_kinetics.json` 的 `reaction_radius=2.0` 仅是距离过滤，扫描实现仍遍历全部节点（`speciesAt/dominantFormula` 线性遍历）。 |
| `FormItemHeat.tick`（`FormItemHeat.java:21-74`） | `Elesora.java:189` 每 tick，gate `relax_interval_ticks=20` 后 `tickNow` | 每 20 tick 遍历所有玩家背包/护甲/副手/鼠标 + `level.getAllEntities()` 物品实体；每玩家/实体调 `temperatureAt`（O(H+S)）；`overheatItem` 可能走 `tryDeposit` 气化（气体写入）。 | 无显式预算；非气体节点全表扫描除非 overheat 气化。 |
| `LiquidFieldTicker.evaporate`（`LiquidFieldTicker.java:34-35,63-65,155-213`） | 每 20 tick（`EVAPORATION_INTERVAL=20`） | `ContentField.after(cursor, 64)` 轮转最多 64 个已加载液体格；每格 `hasChunkAt`、`gasPassage(pos,above)`（conductance 查询）、`gasPressureAt` O(1)、`LiquidPhaseChange.split`/`vaporize`（HeatCapacity/capacity parts）、`deposit` 先再次 `gasPassage` 再 `tryDeposit`（preview/merge parts）。 | 64 格/20 tick 硬编码（`EVAPORATION_BUDGET=64`）；每格 1-2 次 conductance + O(`P_node`) 相变/合并；`SubstanceLiquidBlockEntity.condense` 目前仅由 `/elesora condense` 命令（`Elesora.java:1700`）与测试调用，不在每 tick 路径。 |
| `HeatLedger.report`（`HeatLedger.java:60-90`） | 相变/反应/冷凝等流程调用时 | `GasGrid.inventory()` 复制活跃+暂停 `N+N_p` 节点，遍历 parts 计算容量/电离能（`PlasmaEvolution.capacity` 缓存查表 + parts 循环）；O((N+N_p)*K) 且分配节点列表。 | 无节流；由调用方流程触发（非每 tick 固定）。 |
| `PressureGaugeBlockEntity`（`GaugeBlockEntity.tick` 每 20 tick 服务端读一次，`PressureGaugeBlockEntity.read` `:37-85`） | 每 20 tick 每压力表 | `nodeAt` O(1)，排序 node.parts（`K` 个 part，`K log K`），前 3 个 `partialPressureAt` O(1) + 其余累计 `partialPressureAt`（每个 `nodes.get` O(1) 但循环所有 parts）；`level.hasChunkAt` O(1)。 | 与 `N` 无关（除单节点 `P_node`）；无全球遍历。 |
| 调试命令 `/elesora world field`（`Elesora.java:995-1010`） | 手动执行 | `temperatureAt`（H+S）、`gasAmountAt` radius 4（`sampleAmount` 遍历全部 N）、`gasPressureAt` O(1)、`bodyCount()` 与 `bodySummary()` 各自调用一次 `gas.bodies()`（两次完整 body 计算）、`particleCount` O(1)。 | 仅手动；一次性 `O(N + 2*bodyCost)`。 |
| 调试命令 `/elesora gas rooms [radius]`（`Elesora.java:1857-1875`） | 手动执行，默认 radius 10 | `GasCompartmentGraph.build` 扫描 `(2r+1)^3` 盒（r=10 时 9261 格），每非固体格 BFS 六邻接并调用 `cells.conductance`（每边一次 `FieldState.conductance`）；`thermos` 遍历 `field.gasNodes()`（O(N) 复制）与 compartments。 | 仅手动；无自动 tick 影响，但 radius 参数可控，大半径成本立方增长。 |

## 5. 可配置预算与硬编码限制对照

### 5.1 可配置项（config / datapack）

| 项 | 位置/默认 | 实际作用与成本边界 |
|---|---|---|
| `Config.GAS_NODE_BUDGET` | `Config.java:9-11`：默认 4096，范围 32..8192；`FieldManager.applyConfig` 读入 → `FieldState.tick:133` 每 tick `gas.setBudget(...)` | 约束 `preview`/`move`/`tryDistribute` 新增新节点（`target==null && next.size()>=budget` 拒绝）；不限制既有节点合并、`load`/`paused→nodes` 恢复后活跃数、单节点 parts 数、body 数。也被 `sealOf` 用作 `sealedCache` 清空阈值。 |
| `Config.GAS_MASS_DECAY` | `Config.java:13-15`：默认 0.0，范围 0.0..0.2 | 仅当 `>0` 时 `ventAndPush` 对 OPEN body 调用 `ventBody`（额外 body×nodes×parts 缩放）；默认 0 时跳过 `ventBody`。不控制遍历预算；语义上是质量汇，不能当作性能开关改变守恒。 |
| `Config.GAS_RENDER_ALPHA` | `Config.java:17-19`：默认 0.7，范围 0.1..1.0 | 只影响 `renderGas` alpha 上限；不减少粒子调用次数/遍历。 |
| `GasRules`（`gas.json`） | `boundary_vent=true`（影响 `ventAndPush` 是否执行 `transportBodies`/`sealOf`/`ventBoundary`）、`boundary_vent_rate=0.003`、`diffusion/turbulence/entrainment/buoyancy/atmosphere_density/critical_amount/min_free_volume/plasma` | `boundary_vent=false && decay=0` 可跳过 `transportBodies` 及边界 vent，但 `pushAtNodes` 仍执行；其余参数改变输运/相变数学，不是遍历预算。`gasNodeBudget` 是唯一节点规模上限。 |
| `form_kinetics.json` | `relax_interval_ticks=20`、`reaction_interval_ticks=40`、`solidify_interval_ticks=20`、`solidify_budget=16`、`reaction_radius=2.0`、`reaction_budget=8`、`diffusion_gradient_budget=8` | 控制 Form 系统查询/反应间隔与预算；`solidify_budget` 同时限制 liquid snapshot 与 gas 节点处理总数（共享）；`reaction_radius` 仅距离过滤，不改变 `gasFormulaAt/gasSpeciesAt` 的线性全表扫描成本。 |
| `LiquidFieldTicker` | `EVAPORATION_INTERVAL=20`、`EVAPORATION_BUDGET=64`、`CONTACT_POSITION_BUDGET=20`（代码常量） | 仅液体场蒸发/接触轮转；gas 相关是每格 1-2 次 conductance 与 O(`P_node`) 相变/合并。 |

### 5.2 硬编码成本相关常量（未进 config/datapack）

`FieldState`：`SCAN_INTERVAL=40`、`SCAN_RADIUS=8`（`17³=4913` 格/玩家/次，`:35-36`）；`thermalBudget=2`（`:137-139`）；`gasRelaxation` probe `512/16`、缓存 TTL 20 tick/容量 4096（`:241-281`）；`sealOf` probe `8192/48`、TTL 20 tick（`:284-309`）；`sendHaze` 周期 5、`bestDistance=36.0`（平方距离即 <6 格）、`radius=3.0`（`:497-523`）；`sendGasRender` 周期 2、`32.0*32.0`、`limit=192`、`amount<0.004`（`:533-562`）；`renderGas` `amount<0.01`、samples 3..12、alpha/scale 上限（`:453-460`）；`pushAtNodes` 压力阈值 `1.6`、梯度阈值 `0.4`、限幅 `0.015`/`0.0015`（`:177-196`）；`H` 扫描源无硬上限（受 `scan` 发现数量影响）。

`GasGrid`：`BODY_THRESHOLD=1e-5`、`BODY_MERGE_GAP=2.5`（`:26-27`）；`MIN_AMOUNT=1e-6`、`MIN_TRANSFER=0.004`、`EPSILON=1e-5`；`DIRECTIONS` 6 方向；`body()` 不复制/缓存 report；`gas.nodes()` 每次 `List.copyOf`（`:367-369`）；`advancePlasma` 每节点 sourceTemperature 回调（`:378-379`）。

## 6. 规模依赖汇总（静态上界/主导项）

- **每 tick `gas.tick`**：N 节点体积刷新 O(N) block/shape 查询（空气 1 次 getBlockState）；松弛/热账 O(N*(P_node + H + S)) + 每节点多次 map/node 分配；`diffuse` 最多 6N conductance + O(6N*`P_node` + move 分摊) 处理 + 6N 个 `moved` map；`advect` 6N conductance + 最多 3N move；`entrain` 升速节点最多 8N conductance + 4N move 分摊；合计 conductance 调用可到约 **6N(diffuse)+6N(advect)+3N(axis move)+8N(entrain) = 23N** 次/ tick（若所有节点可移动/可通；实际因 `conductance<=0`/速度阈值减少），每次通过随机 4 次 `solidForGas` + 2 次 shape/AABB；且同 cell 对在同 tick 被多步重复查询无缓存。
- **components/body 遍历**：每 tick `renderGas` 调一次 `gas.bodies()`（BFS 6N lookup + mergeBodies `O(B²)` 到 `O(B³)`）；`ventAndPush` 在 `boundary_vent=true` 时调一次 `transportBodies`（BFS + 最多 6N edge conductance）；每 5 tick `sendHaze` 每玩家各调一次 `gas.bodies()`（`U` 倍！）并 `sampleAmount` 每玩家 O(N)。不含手动 `bodyCount/bodySummary`、命令调用。
- **每 20/40 tick 扫描**：`FieldState.scan` 每 40 tick `U*4913` 次位置检查 + `pos.immutable()` 与 `heatOf`；`sendGasRelaxation` 每 tick 最多 2 次 512 格 probe（缓存命中/未命中取决于热源覆盖与 `invalidateSeals`）；`sealOf` 每 body 到期/失效时最多 8192 格 BFS（无每 tick 次数上限）；`NeighborNotify` 使所有缓存立即失效，可把稳态成本拉回每次方块更新后全量重探。
- **`advancePlasma`**：每 tick N 次 `temperatureAt`（即使 `sourceRate=0`，因参数求值）+ N 次 parts 排序/过滤，O(N*(H+S+P_node log P_node))。
- **同步/网络**：`renderGas` 每 tick 每 body 最多 12 次 `ServerLevel.sendParticles`；按 1.21.1 源码每次构造 1 个粒子包并遍历 U 个玩家（最多约 `12B` 次包构造与 `×U` 次距离/发送判断/ tick，实际 sample 取整与 body 阈值后可能更少）；`sendHaze` 每 5 tick 每玩家 1 个自定义 payload（含空包）+ 每玩家一次 bodies/sample；`sendGasRender` 每 2 tick 每玩家 `gas.nodes()` 复制 + 全表过滤 + 最多 192 Cell payload（含空包）。
- **跨系统周期性**：`FormThermal.tickWorld` 每 20 tick `O(N log N)`（`gasNodes` 复制 + sort，排序在 liquid 预算未耗尽时进行）；`FormBlockEntity` 每 40 tick `F × O(N*K)`（`reactAt` 最多 3 次半径全表扫描 + 吸收扫描）；`LiquidFieldTicker.evaporate` 每 20 tick 最多 64 格×(2 conductance + 相变)；`FieldState.pushAtNodes` 每 tick O(N) 复制 + 高压节点 6 conductance/实体查询。
- **保存**：只要气体存在，`FluidCheckpoint.isDirty()` 返回 true（`gas.needsSnapshot()`），`GasSavedData.save` 每次保存复制 `(N+N_p)` 节点并序列化所有 parts O((N+N_p)*K)；实际原版保存周期未测；列表大小无上限（除节点预算未约束 load/paused）。

## 7. 语义不变的局部维护候选（仅记录，未实施）

以下为静态可证或低风险的方向，但需用户授权后做测试/性能验证再考虑；本轮没有改生产代码，尤其不能以性能为由丢微量、跳过能量结算、或降低保存保障：

1. `GasGrid.diffuse` 把 `sourcePressure = pressureOf(node)`、`thermal`（`pow(clamp(ambient/300,...),1.5)`）、`mobility`（密度开方）提升到 6 方向循环外（节点/ambient/volume 在单节点扩散过程中不变），只保留 target 相关计算；语义逐表达式等价，节省 6×重复算术。未改。
2. `FieldState.sendHaze` 把 `gas.bodies()` 移出玩家循环（当前在 `for (ServerPlayer)` 内每个玩家重算一次）；同一 tick 内无 gas 变更（renderGas 后无状态写），一份 bodies 供所有玩家使用；同理 `sampleAmount` 仍每玩家 O(N)（可按玩家一次，但已有）。未改。
3. `FieldState.sendGasRender` 把 `gas.nodes()` 复制移到玩家循环外（同一 tick 无节点写），避免 U 份 O(N) 快照；过滤/排序按玩家保留。未改。
4. `FieldState.displaceBlockedGas`/`prepareThermalProbes`/`pushAtNodes` 多次 `gas.nodes()`（每次 `List.copyOf`）可改为一次快照或只读迭代接口；`pushAtNodes` 方向数组提到静态常量；语义不变但改公共/内部 API 需测试。未改。
5. `advancePlasma` 在 `sourceRate == 0` 时调用方/内部跳过 `sourceTemperature` 回调（`PlasmaEvolution` 已把 `heating = max(...) * rate`，rate=0 时结果恒 0；只要保持 NaN/边界等价），可消除每 tick N 次热场遍历；需保留非零 rate 行为。未改。
6. `EnclosureScanner.neighbors` 每节点 `List.of`+6 `BlockPos` 分配可改为固定顺序的无分配遍历（保持 N/S/E/W/up/down 顺序与 `escapes`/`interior` 语义）；需测试确认 BFS/输出顺序不变。未改。
7. `GasGrid.bodies` 在一次 `FieldState.tick` 内 `renderGas` 与 `sendHaze`（同 tick 后调用）可共享同一 body 快照；跨 tick 不可缓存（输运/vent 会改变节点）。未改。
8. `mergeBodies` 的 O(B²)/O(B³) 全部 body 对比较可考虑空间哈希/按 bbox 邻域预筛；但合并顺序影响 body 合并结果与确定性，非显然语义等价，交性能/设计后续，不在本切片尝试。
9. 保存批量化/上限/节流会改变持久化保障与 dirty 语义（`FluidCheckpoint.isDirty`），G-E12 明确禁止以降低保存保障优化；保持原样并列为运行期测量项。

## 8. 未测项与结论

- **未测项（全部待用户授权）**：每 tick 实际耗时与 1%/最坏峰值；GC 分配速率与对象堆压力；`EnclosureScanner`/conductance 的 chunk/blockstate/shape 实际开销；`NeighborNotify` 频率对 seal/thermal 重探的影响；高 N（接近/超 4096 预算）、高 B、`U` 多人、`F` 多 FormBlockEntity、`C` 多液体格下的扩展曲线；`ServerLevel.sendParticles`/自定义 payload 的网络包量与带宽；保存 `FluidCheckpoint.save` 停顿与 NBT 大小；客户端渲染/粒子开销；`/elesora gas rooms` 大半径延迟；以上均未运行任何测试/命令/客户端/性能剖析。
- **结论**：静态成本主要随活跃节点数 `N`、每节点 parts 数、conductance 邻接查询次数（每 tick 可达约 23N 级，且每次放大为多次 block/shape 查询）、body 数 `B`（`sendHaze` 每玩家重算 bodies、`mergeBodies` 最坏 O(B³)）、玩家数 `U`（`sendHaze`/`sendGasRender`/`sendParticles` 广播）、热场源数 `H+S`（每节点松弛 + `advancePlasma` 零 rate 仍求值）、以及 FormBlock/液体跨系统的全表扫描而增长。节点预算只覆盖新增目标；扫描/隔热/密封/推送/渲染/保存均有硬编码阈值或没有每 tick 上限；`boundary_vent`/`gasNodeBudget`/`form_kinetics` 等可调项并不构成完整成本预算。本轮未修改任何代码或数据，所有运行/性能验证待授权后按本清单与既有验收案执行。
