# 普通模型静态审计：G-E23 `EnclosureThermal` 内部格/墙面几何与 `EnclosureWallSavedData` 共享墙、增删、未加载边界及墙体热容归属（2026-12-22）

状态：只读静态审计 + 待执行验收案例；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 5015a74`。未修改生产代码、规则、数据或文档（除本证据与覆盖表）。所有结论来自源码符号阅读；未做真实服务器重启、区块加载/卸载或共享墙实验。前置证据：`docs/work/g-e06-gas-boundary-enclosure-audit.md`、`docs/work/g-e05-gas-thermal-audit.md`、`docs/work/g-e14-free-volume-node-creation-audit.md`、`docs/work/g-e19-gas-relaxation-insulation-audit.md`。

## 1. 结论摘要

- **生产接线现状**：静态检索全仓库，`EnclosureThermal.classify`、`wallHeatCapacity`、`loadWall`、`saveWall` 以及 `EnclosureWallSavedData` 的唯一调用来自 `ContainerResolver.reactorSystem(ServerLevel,...)`（`ContainerResolver.java:47-52`，内部 `loadWall`）与测试；而 `reactorSystem(ServerLevel,...)` 自身没有生产调用者（grep 仅定义处）且 `ThermoSystem.exchangeWithWall` 仅 `InsulationModelTest` 调用。生产 `FieldState` 只通过 `EnclosureThermal.isInsulating` 读取 `#elesora:insulating` 方块 tag（`FieldState.java:260`），走自己的 `gasRelaxation`/`sealOf`，不调用 `classify`/墙体状态。`EnclosureWallSavedData`/墙体热容/`ThermoSystem` 墙状态目前是**未接入玩法循环的估算 API + 测试夹具**，不能称为已接入的容器/反应器热系统。
- **墙体热容归属**：`wallHeatCapacity` 从 `enclosure.interior()` 的 6 邻格取非 interior 格组成唯一 `walls` 集合（按坐标排序），每个非空气墙格按 `FormBlockEntity.composition`（`FormHeat.capacity`）或 `Block.asItem()`→`CompositionStore.get(itemId)`→`HeatCapacity.of(..., "solid")` 计入一次总容量；**没有按墙面面积/朝向/共享次数分摊，没有体积/厚度/隔热/密封检查**。相邻两个 enclosure 各自把所有包含的同一面墙块完整计入，同一物理墙的热容被重复计数，且两边的 `WallState` 仅通过几何键隔离、互不共享温度。
- **几何键**：`Enclosure.geometryKey()` = `minX,minY,minZ|width,height,depth|cell=1.0000`（`Enclosure.java:43-51`），不含 `sealed`、interior 形状/数量/障碍、墙面方块/材质/数量、加载状态、维度（SavedData 按 level 分存储）。同 bbox 不同内部形状/不同墙面材质共享键；增删墙若 bbox 不变键不变，容量变化时保留旧温度；几何扩展/缩小产生新键，旧条目成为永不清理的孤儿（除非显式 `EnclosureWallSavedData.clear`）。`Enclosure.open` 的 bbox 固定为 `BlockPos.ZERO`，所有 open 空间若用于墙体状态都会碰撞到同一键。
- **增删/失效**：`EnclosureWallSavedData` 无版本、无方块变化监听、无区块加载/卸载清理、无 TTL、无孤儿回收；`state()` 首次以 `defaultTemperature` 建档，已有同 id 且容量差 `>1e-9` 时**只更新容量并保留旧温度**；`setTemperature` 写入的容量仅向下钳制 `>=0`，温度不校验/不钳制；`load` 不校验 finite/负容量/重复 id/缺失列表。唯一主动清空入口是测试/管理显式调用 `clear()`。
- **未加载/越界边界**：`EnclosureThermal.classify` 在任意墙面 `isOutsideBuildHeight` 或 `!hasChunkAt` 时立即返回 `CONDUCTIVE`（保守）；`wallHeatCapacity` **不检查** `sealed`、`interior`、`hasChunkAt`、越界或截断/泄漏标志，直接对墙坐标 `level.getBlockState(pos)`，可能触发未加载区块访问或把越界 void air 静默跳过；`loadWall`/`saveWall` 也不校验加载/密封/几何有效性。`loadWall` 的默认温度来自 `FieldManager.temperatureAt(level, enclosure.min())` 热场值，无未知态标记。
- **测试覆盖缺口（均未运行，仅静态）**：`EnclosureWallGameTests` 用手工构造的单格六面石墙验证容量、加载/保存温度 412、几何键隔离与 NBT roundtrip；`H1WbEnvironmentEnclosureGameTests` 验证破墙/恢复后容量与 401 温度保留、chunk 内存卸载重载（日志明确 `level_saved_data_memory_not_server_restart`）；未覆盖共享墙、同 bbox 不同 interior、墙改材质保 bbox 的温度语义、未加载墙面 `wallHeatCapacity/loadWall`、孤儿状态、非有限/坏档载入或真实服务器重启。

## 2. 类型与调用链静态核对

### 2.1 `Enclosure` / `EnclosureScanner` 内部格与 bbox

- `Enclosure`（`Enclosure.java:9-52`）record 字段：`sealed, volume, scanned, escapePoints, min, max, interior`；`open(escapes, interior)` 固定 `sealed=false, volume=64, scanned=64, min=max=BlockPos.ZERO`（`:14-17`）；`of(...)` 为 `sealed=true, escapePoints=List.of(), min/max/interior`（`:19-21`）；`empty(start)` 为 `sealed=false, min=max=start, interior=List.of()`（`:23-25`）；`width/height/depth = max-min+1`（`:27-37`）；`suitableAsReactor = sealed && volume in [2,512]`（`:39-41`）；`geometryKey(cellSize)` 仅拼接上述字段与 `%.4f` 的 cellSize（`:47-51`）。
- `EnclosureScanner.probe(solid, start, maxVolume, maxDistance)`（`EnclosureScanner.java:16-80`）：若 `solid.test(start)` 直接返回 `Probe(Enclosure.empty(start), false, false, false)`；否则对非 solid 邻格做六邻接 BFS（`neighbors` 顺序 N/S/E/W/up/down，`:82-84`），`visited` 为 `HashSet<BlockPos>`，`interior = List.copyOf(visited)`（顺序不保证）。`current.distManhattan(start) > maxDistance` → `leak=true`，最多记 8 个 escapes，不展开该节点；`visited.size() > maxVolume` → `truncated=true`，同样不展开；否则更新 min/max（仅对实际展开处理的 current，`:52-57`）并检查 6 邻格，solid 邻格置 `sawSolid=true` 不加入 visited。结束 `escapes.isEmpty()` 才 `Enclosure.of(visited.size(), visited.size(), min, max, interior)`，否则 `Enclosure.sealed=false` 并带 escapes（`:75-79`）；返回 `Probe(enclosure, truncated, leak, sawSolid)`。
- 结果语义：`sealed()` 仅等价于 `escapes.isEmpty()`；`leak`/`truncated` 为 true 时因已写入 escapes 所以 `sealed=false`（但 `escapePoints` 最多只保留 8 个，不影响 sealed 判定）；`sawSolid` 仅记录是否遇到过实体邻格，不决定是否为密闭实体房间。手工构造的 `Enclosure`（如 `Enclosure.of` 或 `new Enclosure(...)`）可绕过 scanner，不保证 sealed/interior/bbox 自洽。
- 生产调用：`FieldState.gasRelaxation`（`FieldState.java:241-250`）用 `probe(solidForGas, start, 512, 16)` 并检查 `sealed && !truncated && !leak && !unknown && interior 非空`；`FieldState.sealOf`（`:284-310`）用 `probe(solidForGas, center, 8192, 48)` 并把 `sealed→SEALED`、`!sawSolid||leak→OPEN`、其余 `LARGE`。两者均不使用 `EnclosureThermal.classify`/墙体状态（G-E19/G-E06）。`EnclosureThermal.classify` 与 `wallHeatCapacity` 的调用点不在生产 tick/事件/渲染/命令路径中。

### 2.2 `ContainerResolver` / `ThermoSystem` 墙状态 API

- `ContainerResolver.reactorSystem(Enclosure, Ambient, ThermalBoundary)`（`ContainerResolver.java:42-45`）构造 `Boundary.SEALED`（若 `enclosure.sealed()`）或 `SEMI`，传入 `thermal/ambient.temperature()/ambient.pressure()/enclosure.volume()` 的 `ThermoSystem`。重载 `reactorSystem(ServerLevel, Enclosure, Ambient, ThermalBoundary)`（`:47-52`）调用前者后 `EnclosureThermal.loadWall(level, enclosure, system)`。全仓库 grep：该 `ServerLevel` 重载仅定义，无调用（测试 `SystemTest` 只调 3 参版本）；`loadWall` 仅该重载 + `EnclosureWallGameTests`/`H1WbEnvironmentEnclosureGameTests` 调用；`saveWall`/`wallHeatCapacity` 仅测试调用；`classify` 无任何调用。
- `ThermoSystem`（`ThermoSystem.java:8-193`）字段 `wallHeatCapacity=0`、`wallTemperature=NaN`（`:18-19`）；`wallHeatCapacity()`（`:76-78`）返回字段；`wallTemperature()`（`:80-82`）在 `NaN` 时回退 `temperature`；`setWallState(heatCapacity, temperature)`（`:84-87`）把容量 `Math.max(0, ...)`（NaN 时 `Math.max` 仍 NaN）并保存温度（不校验）；`exchangeWithWall(internalCapacity, rate)`（`:89-103`）在 `wall<=1e-9 || inner<=1e-9` 返回 0，否则以 `equalized=(T_inner*C_inner+T_wall*C_wall)/(C_inner+C_wall)`、`nextInner=T_inner+(equalized-T_inner)*fraction`、`heat=C_inner*(nextInner-T_inner)` 更新本 system 的 `temperature` 与 `wallTemperature`，返回 `heat`；**不写 `EnclosureWallSavedData`、不读/改任何世界方块或其它 system**。`exchangeWithWall` 仅 `InsulationModelTest` 静态引用。`ThermoSystem.relaxTowards` 只做内部温度向 ambient 松弛，同样无墙账持久化。
- 因此当前“墙热容/墙温”生命周期是：调用方自行 `loadWall` 从 SavedData 拷贝进单个 `ThermoSystem` → 若调用方自行调用 `exchangeWithWall`，改动仅留在此瞬态对象 → 自行 `saveWall` 回写几何键；没有生产调用装配这条链，且两个不同 `ThermoSystem` 即使对应同一物理墙也不会自动同步。

## 3. `EnclosureThermal` 逐函数核对

### 3.1 `classify(ServerLevel, Enclosure)`（`:32-62`）

1. `!enclosure.sealed()` → `ThermalBoundary.CONDUCTIVE`。
2. `interior = new HashSet<>(enclosure.interior())`；嵌套遍历每个 interior 格的 `Direction.values()`（6 向）：
   - 邻格在 interior 内跳过；
   - 否则若 `level.isOutsideBuildHeight(wall) || !level.hasChunkAt(wall)` → **立即返回 `CONDUCTIVE`**（不继续统计，不把剩余墙当未知/隔热）；
   - `state = level.getBlockState(wall)`；`state.isAir()` 跳过；
   - `total++`；`isInsulating(state)`（仅 `state.is(#elesora:insulating)`，`:64-66`）则 `insulating++`。
3. `total == 0` → `CONDUCTIVE`；否则 `insulating * 2 >= total ? INSULATING : CONDUCTIVE`（过半即可，含相等）。

细节：
- 统计单位是 **interior×方向面**，不是唯一墙块。同一墙块若邻接多个 interior 格/面会被多次 `total++`/`insulating++`；外角/薄墙会放大出现次数。与 `wallHeatCapacity` 的 `Set<BlockPos> walls` 去重口径不同。
- `classify` 只检查 `sealed()` 布尔，不检查 `truncated/leak/sawSolid`（手工构造 sealed=true 可绕过）、不检查 `interior` 非空（空则 total=0→CONDUCTIVE）、不检查 air 之外的墙体是否为满碰撞实体（仅 tag）。`total` 中计入非空气但非 tag 的所有方块；空气墙被跳过，可能使总数为 0 或把少数 tag 墙占比抬高。
- 不检查 `enclosure.min()/max()` 当前是否加载；只检查墙面 chunk。未加载边界在循环中任何一次命中就立即 `CONDUCTIVE`，属于保守结果，但一旦有未加载墙它不会报告部分/未知原因。
- 无生产调用；`FieldState.gasRelaxation` 另有一套“全墙必须 insulating + sealed + !truncated/leak !unknown”判定，`EnclosureThermal.classify` 的“过半”结果与气体隔热、`ContainerKind` 硬编码隔热可能不一致（G-E19 已记）。

### 3.2 `wallHeatCapacity(ServerLevel, Enclosure)`（`:87-127`）

1. `level == null || enclosure == null` → 0；`ElementTableHolder.get()` 为 null 或元素表为空 → 0。
2. `interior = new HashSet<>(enclosure.interior())`；`walls = new HashSet<>()`；对每个 interior 格的 6 邻格，不在 interior 内的 `neighbor.immutable()` 加入 walls（**Set 去重**）。
3. `ordered = new ArrayList<>(walls)`，按 `x,y,z` 升序排序后遍历，保证同一 enclosure 内求和顺序确定。
4. 每个 wall 坐标：`state = level.getBlockState(pos)`；`state.isAir()` 跳过；否则：
   - 若 `level.getBlockEntity(pos) instanceof FormBlockEntity entity && !entity.composition().empty()` → `total += FormHeat.capacity(table, entity)`（`FormHeat.java:94-99`：`HeatCapacity.of(table, entity.composition().counts(), "solid")`）；
   - 否则 `itemId = BuiltInRegistries.ITEM.getKey(state.getBlock().asItem())`；`counts = CompositionStore.get(itemId)`；若 `!counts.isEmpty()` → `total += HeatCapacity.of(table, counts, "solid")`；否则静默不计。
5. 返回 `total`。

归属/几何/加载特征：
- **无密封/加载/越界检查**：不检查 `enclosure.sealed()`、`suitableAsReactor()`、`hasChunkAt(pos)`、`isOutsideBuildHeight(pos)`、`interior` 顶点 bbox 是否闭口、`Probe.truncated/leak`（Enclosure 本身不携带这些，除了调用方另行持有 Probe）。墙格在未加载 chunk 时 `level.getBlockState(pos)` 没有显式加载守卫（可能触发区块访问/同步加载路径）；在建筑高度外返回 void air，被 `isAir()` 跳过（静默 0），与 `classify` 的 `CONDUCTIVE` 保守拒绝不同。
- **无墙块数量/面积/朝向/共享权重**：每个唯一坐标墙块全量计一次容量；形状/朝向/厚度不影响（一个完整方块和 slab/门/火把只要作为邻格非 air 且有组成，都按对应 item/FormBlockEntity 容量全计；空气跳过）。没有 `isInsulating`、`solidForGas`、碰撞形状、`Porosity`、`InsulationModel` 参与。
- **组成来源优先级**：`FormBlockEntity` 非空 composition 优先于 `state.getBlock().asItem()` 物品组成（即使该方块有物品）。未知/无物品（`asItem()` 为 AIR 或 `CompositionStore` 无条目）或零组成静默跳过，无 WARN/未知值；`HeatCapacity.of` 依据 `HeatCapacity` 规则与元素表，可能为 0。
- **共享墙重复计数**：`walls` 是相对单个 enclosure 的集合；相邻两个 enclosure 的 interior 不同、各自 walls 集合都包含同一物理墙块；两边的 `wallHeatCapacity` 各自计入其完整容量，没有任何 owner、分区、半权或跨房间去重。
- **性能**：每次 `loadWall`/`saveWall`（当 system 容量 ≤1e-9 时）都会重新收集/排序墙并逐墙查 BE/物品组成；无缓存。调用仅测试/API，当前生产无每 tick 成本。

### 3.3 `loadWall` / `saveWall`（`:68-85`）

- `loadWall(level, enclosure, system)`：计算 `capacity=wallHeatCapacity`；`ambient=FieldManager.temperatureAt(level, enclosure.min())`（`FieldManager.java:62-63` 转发到该维度 `FieldState.temperatureAt(min+0.5)`，返回热场读数，未加载 min 不禁止）；`state = EnclosureWallSavedData.get(level).state(enclosure, capacity, ambient)`；`system.setWallState(state.heatCapacity(), state.temperature())`；返回 state。即使 enclosure 未密封/墙未加载/容量为 0 也会为几何键建档并调用 `setWallState`（容量 0 时 `exchangeWithWall` 返回 0）。
- `saveWall(level, enclosure, system)`：`capacity = system.wallHeatCapacity() > 1e-9 ? system.wallHeatCapacity() : wallHeatCapacity(level, enclosure)`；`temperature = system.wallTemperature()`；写 `EnclosureWallSavedData.get(level).setTemperature(enclosure, capacity, temperature)`；返回新 `WallState(capacity, temperature)`。若 system 携带旧容量/非有限值，直接写回该几何键（不重算校验）；不检查加载/几何变化。
- 无自动保存/失效钩子：除非外部调用 `saveWall`，`exchangeWithWall` 后的墙温不会持久化；`saveWall` 不更新原 system 的 wallHeatCapacity（若回退重算与 system 当前不同）。

## 4. `EnclosureWallSavedData` 存储与增删语义

- 身份/线程：`NAME="elesora_enclosure_walls"`，`STATES="states"`（`EnclosureWallSavedData.java:14-16`）；`get(ServerLevel)` 使用该 level 的 `DataStorage.computeIfAbsent(new SavedData.Factory<>(new, load), NAME)`（`:23-27`）→ **每维度独立 SavedData/NBT**，不保存维度字段，不跨维度共享；`states` 为 `TreeMap<String, WallState>`（按几何键字典序）。
- `WallState(double heatCapacity, double temperature)` record（`:18-19`）无校验构造器；容量/温度可为 NaN/Infinity/负数。
- `state(enclosure, capacity, defaultTemp)` 委托 `state(enclosure.geometryKey(), ...)`（`Enclosure.java:43-45` 默认 `cellSize=1.0`，格式 `min|width,height,depth|cell=1.0000`）。
- `state(String id, heatCapacity, defaultTemperature)`（`:33-49`）：
  - `capacity = Math.max(0.0, heatCapacity)`（若 NaN 仍为 NaN）；
  - 无现有条目 → `WallState(capacity, defaultTemperature)` 写入并 `setDirty`；
  - 已有条目且 `|existing.heatCapacity - capacity| > 1e-9` → `WallState(capacity, existing.temperature())` 覆盖、`setDirty`（**保留旧温度**，即使是不同几何/不同墙体材料造成容量变化）；
  - 容量差 ≤1e-9 → 直接返回 existing（不改容量/温度），即使几何已变化或墙体材质不同但容量相同。
- `setTemperature(enclosure, heatCapacity, temperature)`（`:51-61`）：构造 `WallState(Math.max(0, heatCapacity), temperature)`，若与旧 state `!equals` 则替换并 `setDirty`；温度/非有限不校验。
- `clear()` / `clear(ServerLevel)`（`:63-74`）：清空整表并标脏；仅显式/测试调用；无按几何键/区域 prune，无方块变化、区块卸载、世界卸载自动清理。
- `load(CompoundTag, registries)`（`:76-85`）：从 `tag.getList("states", TAG_COMPOUND)` 读每个 entry 的 `id/capacity/temperature`，直接 `states.put`；未校验：
  - 缺 list/非 compound → 空表；
  - `id` 缺失/空/重复 → 空 key 或后写覆盖前写；
  - `capacity`/`temperature` 非有限/负数/0 → 原样保留；
  - 无 `version`/结构完整性校验（与 `FluidCheckpoint` 的版本/坏档拒绝不同）；无 `setDirty` 标记。
- `save(tag, registries)`（`:87-100`）：按 TreeMap 顺序写 `states` list，字段 `id/capacity/temperature`；无版本字段。`NBT roundtrip` 仅能保存当前 JSON 样式 double，不能保存“未知/失效/所有权/共享权重”等语义。
- 生命周期：`EnclosureWallSavedData` 是独立 `SavedData`（非 `FluidCheckpoint` 的一部分，不在蒸发热账事务内）；`clear()` 只清内存并标脏，下次保存写空表；没有测试/生产在方块更新时失效该缓存。

## 5. 共享墙、几何碰撞与增删场景静态推演

### 5.1 共享墙（两个相邻房间）

- 房间 A interior `I_A`、房间 B interior `I_B`（例如相隔一格厚墙 `W`）；`I_A`/`I_B` 不连通，`EnclosureScanner` 各自发现不同 bbox/min → 不同 `geometryKey`。`W` 对 A、B 都在各自 `walls` 中（从各自 interior 的邻格收集），`wallHeatCapacity(A)` 与 `wallHeatCapacity(B)` 各自包含 `W` 的完整 `HeatCapacity`。
- `loadWall(A,...)` 建立 id_A `WallState(C_A, ambient_A)`；`loadWall(B,...)` 建立 id_B `WallState(C_B, ambient_B)`；两者都含 W 容量。之后调用方分别 `exchangeWithWall`/`saveWall`，墙温度各自独立且都各自演化；没有任何机制把 W 的热容/温度在 A、B 之间共享或按面拆分。若两边初始温度不同，同一物理墙在数据中被赋予两个互相矛盾的温度/容量，且物理总热容被计为 `C_A+C_B`（至少把 W 重复计一次；外露墙面也各自计）。
- 若共享墙被破坏/替换但 bbox 不变：两边下一次 `wallHeatCapacity` 都按当前方块重算（容量可能降/升），`state()` 以各自旧温度 + 新容量更新；若 bbox 改变则生成新 key，旧状态保留在 SavedData 中成为孤儿；若两面空间合并成一个 enclosure，仅新 bbox key 被使用，旧两个 key 不再访问但仍保存。
- 对于 `classify`，共享墙邻接 A 和 B 的多个 interior 面会按面重复计入各房间的 `total/insulating`；A/B 各自输出 `ThermalBoundary` 独立。`EnclosureThermal.classify` 无生产调用，不驱动 `gasRelaxation`（后者按自身全墙判定与房间缓存，G-E19）。

### 5.2 几何键碰撞/同 bbox 不同内部

- `geometryKey` 只用 min+width/height/depth+cellSize（`:47-51`）；以下情况都共享同一 id：
  1. 同 bbox 但内部形状不同（如内部有实心柱/台阶/障碍，`interior` 集合不同；或 scanner 从不同起点得到不同连通 interior 但 bbox 相同）；
  2. 同 bbox 但墙体方块材质/数量/容量不同（外表面 bbox 相同）；
  3. 手工/旧数据 `Enclosure` 的 sealed/volume/interior/escape 不同但 min/max 相同；
  4. **`Enclosure.open(escapes, interior)`** 的 min/max 固定 `BlockPos.ZERO`（`Enclosure.java:14-17`），所有 open enclosure（不论实际扫描起点/范围/内部）都得到 `0,0,0|1,1,1|cell=1.0000`；若任何代码对 open enclosure 调 `loadWall/state/setTemperature`，全部碰撞到同一槽位。当前生产无调用 `loadWall` 于 open enclosure（无生产调用），但 API 语义允许。
  - `Enclosure.empty(start)` 的 min=max=start，`width=height=depth=1`，多个相同 `start` 的 empty 也会共享该点 bbox 键；若调用方对未密封/空 enclosure 调用 `wallHeatCapacity`（walls 由 interior 空集生成 → 0），`state(...,0,default)` 仍会为键建档，任何同点 bbox 的闭合/其它 enclosure 也可能碰撞。
- 同 bbox 不同内部/墙体容量却不同：`state()` 若容量差 >1e-9 会用新容量覆盖并**保留旧温度**（旧几何的温度历史被移植到新几何）；若容量差 ≤1e-9（如两种不同材料同容量或空气/未知都 0），连容量/状态都视为同一，直接返回旧 state。`saveWall` 直接 `setTemperature` 写入相同键，无几何校验/旧键删除。
- `cellSize` 只存在 `geometryKey(double)` 重载中，当前唯一调用 `geometryKey()` 固定 1.0；其它 cellSize 若未来使用会改变键，但 SavedData 无 cellSize 字段/迁移。格式 `%.4f` 依赖 Locale.ROOT，避免 locale 小数差异。

### 5.3 增删/重启/清理

- 墙方块增删/替换（不改 bbox）：键不变；下次 `loadWall` 重算容量；`state()` 容量不同时保留旧温度；`saveWall` 用 system 当前墙温覆盖。没有方块更新监听自动重算/失效；若无人调用 `loadWall/saveWall`，SavedData 中状态停在旧值不变。`EnclosureWallSavedData` 无 TTL/访问时间，旧条目可长期保留。
- 几何扩展/收缩/移动：bbox 变化 → 新键 → 首次 `state()` 用此次 `ambient` 作为新墙温（不会继承旧墙状态）；旧键不删除、不迁移、不标记孤儿；房间拆除后旧键仍存在；原位置重建同 bbox 时会读到旧温度（若容量差 ≤1e-9 完全复用；容量不同则保留旧温）。
- 主动清理只靠 `clear()`/`clear(level)`（测试/管理）；无 `prune`、无按维度/区块删除；`EnclosureWallSavedData` 随 level 卸载由 vanilla SavedData 正常保存，但内存中条目无别的驱逐路径。`FluidCheckpoint.transact`/`invalidateSeals`（G-E21/G-E19）均不触碰此 SavedData。
- 真实服务器重启/保存中断：该 SavedData 独立于区块与 `elesora_fluids` 保存；`H1WbEnvironmentEnclosureGameTests` 明确记录 `level_saved_data_memory_not_server_restart`，仅验证 chunk 内存卸载/重载，不等于服务器重启或崩溃一致性；未运行任何重启测试。

## 6. 未加载、越界与未密封边界

| 场景 | `classify` | `wallHeatCapacity` / `loadWall` / `saveWall` | 依据 |
|---|---|---|---|
| 墙面跨出建筑高度 | 立即 `CONDUCTIVE` | 不检查越界；`getBlockState` 返回越界 void air → 跳过容量（静默 0 该墙）；`loadWall` 仍可建档/写温度 | `EnclosureThermal.java:45-47,110-114` |
| 墙面所在 chunk 未加载 | 立即 `CONDUCTIVE` | 无 `hasChunkAt`/`getChunkNow` 守卫；`level.getBlockState(pos)` 直接访问，可能触发 chunk 加载/同步访问；无“未知墙”语义 | `EnclosureThermal.java:45,111,120`；`FieldState` 的 `unavailable` 不在此使用 |
| interior 起点/最小点 chunk 未加载 | 不直接检查 min/max；只查墙面 | `loadWall` 默认温度 `FieldManager.temperatureAt(min)` 照常读热场（未加载热源不扫入，但无未知标记）；仍按当前可能过期的数据建档 | `EnclosureThermal.java:70-74`；`FieldManager.java:62-63` |
| `!enclosure.sealed()` / `Enclosure.open` | 直接 `CONDUCTIVE` | `wallHeatCapacity` 不检查 sealed，仍按 interior 邻格（open 的 interior 通常空→0；手工传 interior 会计算）；`loadWall` 仍可建档；open 键固定 ZERO 可能碰撞 | `EnclosureThermal.java:33-35,87-94`；`Enclosure.java:14-17` |
| `Probe.truncated/leak` | `classify` 只查 `sealed()`（scanner 对 leak/truncated 通常已置 sealed=false，但手工构造可绕过） | `wallHeatCapacity` 不接收 Probe，无 truncated/leak 概念；可能对部分/不完整 interior 仅按现有 interior 计算墙容量 | `EnclosureScanner.java:38-51,75-79`；`EnclosureThermal.java:32-35,95-104` |
| 墙是非满碰撞/非固体（门开、火把、台阶、液体、火） | 非空气即 `total++`，只按 `isInsulating` tag 计数；开着的门不因 `solidForGas` 被排除（classify 不调用 `solidForGas`） | 非空气且有组成即计 `HeatCapacity.of(..., "solid")`，与是否满碰撞/隔热/可透过无关；未知/无组成跳过 | `EnclosureThermal.java:48-55,110-124` |
| 加载/越界/空间变化后旧状态 | 每次即时扫描，无缓存；结果反映当前方块/加载状态 | SavedData 不自动失效/清理；仅下一次显式 `loadWall`/`saveWall` 触碰；旧键长期保留 | `EnclosureWallSavedData.java:29-68` |

补充：`FieldState` 自己的 `gasRelaxation` 对 `!hasChunkAt/isOutsideBuildHeight` 设 `unknown=true` 并拒绝隔热（G-E19），而 `sealOf` 的 `solidForGas` 把 `!hasChunkAt` 当实体；`EnclosureThermal.classify` 返回 `CONDUCTIVE` 与两者都不同。三套热/密封边界目前互不复用、无统一未知态合同。

## 7. 墙热容/温度归属缺口与交强模型问题（未改代码）

1. **共享墙重复热容**：`wallHeatCapacity` 按各 enclosure 的墙面邻格集合独立全量求和；相邻 enclosure 共享墙块没有 owner/去重/面积分摊/半权；`WallState` 也不按坐标存墙温而是按 enclosure 几何键存整体墙温。物理上同一墙块只有一个热容/温度，当前数据模型允许同一墙被多个房间各自重复计容、温度分叉。若未来接入 `ThermoSystem`/液体/气体热交换，需强模型/H-G3 定义墙热容归属、共享墙分摊/多房间耦合、墙内温度场/分层模型与能量守恒账；本轮不得擅自加权/拆分或加补偿账。
2. **温度与几何解耦**：`geometryKey` 仅 bbox/cellSize；同 bbox 改墙材质/内部形状/容量时旧温度被保留，可能把旧热量分摊到新容量（若容量改变时的物理应为等温混合或重置，需合同）；同 bbox 不同内部（如内部有障碍/多腔室）共享同一套 `WallState`；`Enclosure.open` 全为 ZERO 键是明确的碰撞源（若开放容器误用状态 API）。
3. **增删无失效/无孤儿回收**：方块变化、房间破坏、区块卸载/重载、世界重启（未测）等场景无自动重算/清理；旧键永不删除，`clear` 仅显式/测试；无版本/所有权/区块位置校验。若用于玩法，长期世界会积累过期条目；重建旧房间会复活旧温度。
4. **未加载/越界边界不一致**：`classify` 保守 `CONDUCTIVE`，`wallHeatCapacity` 不查加载/越界直接 `getBlockState`（可能加载区块或静默漏算），`loadWall` 仍可写入状态；`FieldState` 气体隔热/密封另有口径。需要统一未知态（未知不等于导电/可导热/零容量）并禁止为未加载几何生成默认墙温，这属 H-G1/H-G3/强模型合同。
5. **非有限/坏档与温度无校验**：`WallState` 构造、`setTemperature`、`load` 均接受 NaN/Infinite/负容量/负温度/任意温度；`state()` 对 NaN 容量（`Math.max(0, NaN)` 仍 NaN）可建坏状态；`load` 对重复 id 后写覆盖、空 id、缺失 list 静默接受，无版本/坏档拒绝。`ThermoSystem.exchangeWithWall` 若 `wallTemperature=NaN` 会传播 NaN（`Math.max(0, ...)` 对 NaN 保留 NaN）；`wallTemperature()` 仅对字段 NaN 回退内部温度，但若 `temperature` 本身非有限同样传播。需定义合法域/坏档策略（强模型/持久化协议），不在本切片改。
6. **接线与语义漂移**：`docs/systems/DECISIONS.md:495` FM17 称“enclosure 壁状态持久化：几何键保存 T_wall/C_wall，loadWall/saveWall 经 ContainerResolver.reactorSystem(ServerLevel,...) 接线 已实现”；静态调用图显示 `reactorSystem(ServerLevel,...)`、`classify`、`loadWall`/`saveWall`/`EnclosureWallSavedData` 无生产调用者，`exchangeWithWall` 仅单测，实际是 API/测试级实现而非已接入玩法循环。若把它表述为玩法功能完成会误导后续依赖；本轮只记录，未改 DECISIONS/文档。
7. **与气体隔热/容器分类的关系**：`EnclosureThermal.classify` 用“非空气墙过半 tag”得 `INSULATING`，`gasRelaxation` 用“全墙 tag + sealed/!truncated/!leak/!unknown”得隔热率，`ContainerKind` 又硬编码部分容器隔热；`wallHeatCapacity` 不读 `isInsulating`/`Porosity`，`ThermoSystem` 墙热容没有与真实材料/厚度/孔隙率关联。三者若未来合流需统一合同与数据规则；当前 `classify`/墙状态无生产消费者，修改优先级由强模型/设计决定。
8. **性能**：当前无生产调用，`loadWall/saveWall` 的墙集合构建/排序/逐墙 BE+组成查询仅测试/潜在 API 成本；若未来每 tick/每容器调用需缓存/失效策略，但不能以跳过能量结算/降低保存保障做优化（G-E12 约束）。

## 8. 既有测试与文档（仅静态引用，均未运行）

| 测试/文档 | 已覆盖内容 | 未覆盖/限制 |
|---|---|---|
| `EnclosureWallGameTests.wallStatePersistsAndReloadsByGeometry`（`EnclosureWallGameTests.java:22-76`，未运行） | 在 `interior` 手工放置六面 STONE，构造 `new Enclosure(true,1,1,List.of(),interior,interior,List.of(interior))`；`clear` 后 `wallHeatCapacity>0`；`loadWall` 容量匹配；`setWallState(capacity,412)`+`saveWall` 后新 system `loadWall` 墙温 412；平移 2 格的 shifted 房间不同键墙温不等于 412；SavedData `save/load` NBT 后 `state(enclosure,capacity,0.0).temperature()==412`；末清 block/state | 仅单格房间/纯 STONE；未调用 scanner 验证真实闭合；未测共享墙/墙增删同 bbox/未加载/坏档/孤儿；`new Enclosure` 手工可信假设 |
| `H1WbEnvironmentEnclosureGameTests.enclosureQueriesFollowWallBlocksAndChunkReload`（`H1WbEnvironmentEnclosureGameTests.java:104-224`，未运行） | 建 3×3×3 室内房间；`probe` sealed/volume 27/suitableAsReactor；容量>0；`loadWall` 后设 401 并 `saveWall`；破墙后 scanner open/leak/escape；补墙后 sealed 且容量同前，`loadWall` 墙温 401 保持；chunk `save` 后等待卸载（`getChunkNow==null`），再 `getChunkAt` 重载，墙块/容量/墙温 401 仍匹配；结束时 `clear` block/state；日志记录 `savedDataScope=level_saved_data_memory_not_server_restart` | 仅 chunk 内存卸载/重载，明确不等于真实服务器重启；未测历史读墙时未加载 chunk；未测共享墙/多房间/墙改材质保 bbox；未测 scan 判定（直接调 `wallHeatCapacity/loadWall`） |
| `EnclosureTest.geometryKeyUsesOriginBoundingBoxAndCellSize`（`EnclosureTest.java:12-27`，未运行） | 验证同 min/max+cellSize 相同键（即使 sealed/interior 不同）、平移/加宽/不同 cellSize 键不同 | 只测字符串键；未测真实 interior 形状/墙体变化/共享墙/碰撞打开 ZERO；未测状态行为 |
| `SystemTest`/`InsulationModelTest`（未运行） | `SystemTest.reactorSystemUsesEnclosureBoundary` 调 3 参 `reactorSystem` 验证 boundary/thermal；`InsulationModelTest` 测 `setWallState`/`exchangeWithWall` 的温度加权与总能量守恒式 | 不涉及 `ServerLevel`/SavedData/真实方块/加载边界/共享墙；`exchangeWithWall` 生产零调用 |
| `docs/systems/DECISIONS.md:495` FM17 | 声称 enclosure 壁状态持久化按几何键保存 T_wall/C_wall 并经 `ContainerResolver.reactorSystem(ServerLevel,...)` 接线“已实现” | 静态调用图显示无生产消费者；属接线/完成度表述漂移，仅记录未改 |
| `docs/DESIGN.md:2538,2546,2649` | 描述 reactor 预览使用 `EnclosureScanner.scan`/`EnclosureThermal.classify`/`reactorSystem(enclosure,ambient,thermal)` 构造显示系统、状态不持久化累积 | 与当前 `ContainerResolver` 仓库调用图（无生产调用）一致显示为设计/旧预览说明；FM17 的持久化“已实现”与 DESIGN 的“状态不持久化”需人工统一文档口径，本切片不改 |

## 9. 待执行验收案例（G-E23，用户授权后执行；本轮未运行）

统一记录：`run_id | commit | 世界种子/规则快照（元素表/CompositionStore/HeatCapacity/block tags/SavedData 文件） | 维度/房间坐标/墙方块与材质 | Enclosure: sealed/volume/min/max/interior 数量与形状/escape/truncated/leak（如可得） | wallHeatCapacity 实际值、墙块列表与每个墙块组成来源/容量 | SavedData 键与前后 WallState(C,T)、dirty/保存文件内容 | 调用函数与返回值 | 观察/日志/截图 | 结果与待裁决点`。所有案例先在复制世界进行；不得用静态推导/正常编译/内存 GameTest 冒充运行结果或服务器重启。

1. **E23-A 共享墙双房间**：建两个相邻且有共享 1 格厚墙的闭合房间 A/B，分别经 `EnclosureScanner` 得真实 Enclosure；在授权诊断下调用 `wallHeatCapacity`/`loadWall`/`setWallState`/`saveWall`；记录 A、B 的墙集合与共享墙容量，验证当前静态推演：共享墙在两房间各自完整计入（总容量重复），两键 `WallState` 独立，修改 A 的墙温通过 `saveWall` 后 B `loadWall` 不变化、A 重建 system `loadWall` 可读回；重载/保存后检查 `elesora_enclosure_walls` NBT。此案例用于量化重复计数与温度分叉，不是通过标准；若未来强模型定义分摊/耦合合同再按新合同验收。
2. **E23-B 同 bbox 改墙材质/增删墙**：（a）同 bbox 房间墙从 STONE 换为不同容量材质（或改一堵墙为不同组成但保持 bbox 不变），记录 `wallHeatCapacity` 新值、`loadWall` 后的墙温：静态预期 `state()` 容量差 >1e-9 时更新容量并保留旧温度；容量差 ≤1e-9 时旧状态原样返回；（b）破坏/补回一堵墙但 bbox 不变：验证容量重算、旧温度保留；（c）扩展/缩小/移动一堵墙使 bbox 改变：验证新键以当前 `temperatureAt(min)` 建档、旧键仍存于 SavedData（孤儿），拆除房间后旧键保留，原 bbox 重建时是否复活旧温度；（d）验证无自动方块变化失效（不调 `loadWall` 时 SavedData 不变）。记录每一步键字符串和实际 NBT。
3. **E23-C 同 bbox 不同内部/open 碰撞**：（a）构造两种 interior 形状/障碍不同但 scanner 的 bbox 相同的闭合空间（如内部加实心柱/隔断改变 interior 集合），验证两者 `geometryKey` 相同而 `wallHeatCapacity`/interior 不同：`loadWall/saveWall` 是否共享旧温度或覆盖容量；`classify` 与 `gasRelaxation` 结果差异；（b）对 `Enclosure.open(...)` 或手工构造 `sealed=true` 的 Enclosure 调 `loadWall`/`saveWall`/`state` 状态 API（隔离测试夹具），验证 open 的 min/max=ZERO 导致所有 open 共享 `0,0,0|1,1,1|cell=1.0000` 键；记录是否允许/是否应在 API 层拒绝（设计问题）。不得直接把调试/手工 Enclosure 当作自然游戏房间。
4. **E23-D 未加载与越界边界**：在复制世界让墙面一侧跨入未加载 chunk（或房间贴近建筑高度边界/越界）：分别调用 `EnclosureThermal.classify`（预期遇 `!hasChunkAt`/`isOutsideBuildHeight` 立即 CONDUCTIVE）、`wallHeatCapacity`（观察是否触发 chunk 访问/加载、越界 void air 被跳过、容量是否静默少算）、`loadWall`/`saveWall`（预期仍能建档/写入）；记录 `getChunkNow`/`hasChunkAt`、`FieldState` 气体 `gasRelaxation`/`sealOf` 对照结果；再加载 chunk 后观察状态是否更新/旧键是否保留。不以默认加载或未触发异常当作通过。
5. **E23-E 坏档/非有限/NBT 边界**：在复制世界保存后手工编辑/构造 `elesora_enclosure_walls` NBT（隔离测试夹具）验证：缺失/非列表 `states`、缺 id/空 id、重复 id、负/NaN/Infinity/0 容量与温度、`save/load` roundtrip、旧版本字段缺失；记录 `load` 是否静默接受/覆盖、`state()` 对 NaN 容量（`Math.max(0,NaN)`）与 `setTemperature` 负/NaN、`exchangeWithWall` NaN 传播、`saveWall` 回写行为；确认无版本/坏档拒绝是当前合同缺口，待强模型决定。不要在真实存档上做破坏性编辑。
6. **E23-F 真实重启与区块边界（另行授权）**：若未来允许，在复制世界/专用服务器做正常停服重启与强制终止、房间在未加载远处区块、卸载重载前后检查 `elesora_enclosure_walls`、房间方块/`EnclosureScanner` 结果、墙状态恢复；明确区分当前 GameTest 的“内存 SavedData + chunk 卸载重载”与真实重启/断电；未授权前不执行、不声称通过。
7. **E23-G 接线/玩法化决策（设计先行）**：若后续把墙体热容/墙温接入 `reactorSystem`/`ThermoSystem.exchangeWithWall`/液体/气体/容器热账，先明确 shared wall 归属与分摊、同 bbox 几何/温度语义、未知/未加载状态、无效/坏档策略、热量守恒与环境账接口，并补真实方块/多房间/重启验收；当前仅 API/测试，不能按“已接线玩法通过”记录。不得在本切片或后续小切片擅自加权/丢弃/补偿。

## 10. 结论与边界

- 静态核实：`EnclosureThermal.classify` 基于 `sealed` + interior×6 邻格空气质量/tag 过半判定，遇越界/未加载墙立即 `CONDUCTIVE`，按面计数不去重；`wallHeatCapacity` 按 interior 邻格唯一墙集合去重后逐墙按 `FormBlockEntity` 或物品组成计 `HeatCapacity.of(..., "solid")`，不检查 sealed/加载/越界/隔热/几何，未知/air 静默跳过，共享墙在各房间重复计容；`loadWall`/`saveWall` 通过 `EnclosureWallSavedData` 按 `Enclosure.geometryKey()`（min+bbox+cellSize）保存单套 `(C_wall,T_wall)`，`state()` 首次用 `temperatureAt(min)`，容量变化保留旧温度，`setTemperature`/`load` 不校验数值/重复/坏档，`clear` 仅显式/测试；open enclosure 固定 ZERO bbox 会碰撞；几何变化/拆除/未加载/重启无自动失效/孤儿回收/未知态。
- 生产接线：`EnclosureThermal.classify/loadWall/saveWall/wallHeatCapacity`/`EnclosureWallSavedData`/`ThermoSystem.exchangeWithWall` 无真实玩法调用；唯一 `loadWall` 入口 `ContainerResolver.reactorSystem(ServerLevel,...)` 无生产调用者，`classify` 无任何调用，`exchangeWithWall` 仅 `InsulationModelTest`；生产 `FieldState` 仅用 `EnclosureThermal.isInsulating` 走自有气体隔热/密封逻辑。`EnclosureWallGameTests`/`H1WbEnvironmentEnclosureGameTests`/`EnclosureTest`/`SystemTest`/`InsulationModelTest` 全部未运行；其中 H1Wb 明确仅内存 SavedData + chunk 卸载重载，不等于服务器重启。
- 本轮只做只读静态审计与待执行案例（E23-A～G），未修改生产代码/规则/数据/既有文档，未运行任何单测、GameTest、smoke、命令、客户端或重启/故障实验。共享墙归属/热容分摊、几何键/温度语义、未知与坏档策略交强模型/H-G3/H-G1/持久化协议；所有验收与决策待用户明确解除暂停/授权后执行。
