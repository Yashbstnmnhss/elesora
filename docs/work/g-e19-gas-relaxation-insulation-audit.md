# 普通模型静态审计：G-E19 `FieldState.gasRelaxation`、隔热标签、扫描预算、缓存与方块变化失效（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 3abe7d0`。未修改生产代码、规则或数据。客户端、游戏、性能与缓存时序验证待用户明确授权。前置证据：`docs/work/g-e05-gas-thermal-audit.md`、`docs/work/g-e06-gas-boundary-enclosure-audit.md`、`docs/work/g-e12-gas-traversal-cost-audit.md`。

## 1. 调用链与关键常量

| 位置 | 行为 |
|---|---|
| `FieldState.tick`（`FieldState.java:126-152`） | 每 tick：`scan`（40 tick）后配置文件；`thermalBudget = 2; prepareThermalProbes(); thermalBudget = 0;`（`:137-139`）；随后 `gas.tick(ambient, conductance, freeVolume, node -> temperatureAt(...), this::gasRelaxation)`（`:140-142`）；`advancePlasma`、`ventAndPush` 等；`systemHeat.clear()`。 |
| `prepareThermalProbes`（`:214-226`） | `nodes = gas.nodes()`（`GasGrid.nodes()` 返回 `List.copyOf(nodes.values())`，活跃节点 TreeMap 顺序）；空则 `thermalCursor=0` 返回；`start = floorMod(thermalCursor, nodes.size())`；`count = min(2, nodes.size())`；对 `(start+i) % size` 的 2 个节点调用 `gasRelaxation`；`thermalCursor = (start+count) % size`。 |
| `gasRelaxation`（`:228-282`） | `rules = HeatRules.Holder.get()`；`rate = rules.ambientRelax()`；`start = BlockPos(node)`；`now = level.getGameTime()`；查 `thermalProbes.get(start.asLong())`：若存在且 `expires > now`，返回 `cached.insulated ? rate * clamp(rules.insulationMultiplier(),0,1) : rate`（`:233-236`）。否则 `if (thermalBudget-- <= 0) return rate;`（`:237-239`）——未命中且预算耗尽时**不探测、不写缓存、返回基准率**。预算通过后 `unknown = {false}`，`EnclosureScanner.probe(predicate, start, 512, 16)`（`:241-247`）；predicate：`isOutsideBuildHeight(pos) || !hasChunkAt(pos)` → `unknown[0]=true; return true`（视为实体边界，不扩散到未知区）；否则 `solidForGas(pos)`。`insulated = enclosure.sealed() && !probe.truncated() && !probe.leak() && !unknown[0] && !enclosure.interior().isEmpty()`（`:249-250`）。若仍为 insulated：`interior = HashSet(enclosure.interior())`；对每个 interior 格及 6 邻格 `wall`：若 `interior.contains(wall)` 跳过；否则若 `isOutsideBuildHeight(wall) || !hasChunkAt(wall) || !EnclosureThermal.isInsulating(level.getBlockState(wall))` → `insulated=false` 并 break（`:251-269`）。`if (thermalProbes.size() >= 4096) thermalProbes.clear();`（`:270-272`）。`result = ThermalProbe(insulated, now + 20)`；若 `insulated` 对 `enclosure.interior()` **每个位置** `thermalProbes.put(pos.asLong(), result)`；否则只对 `start.asLong()` 写入（`:273-280`）。返回 `insulated ? rate * clamp(multiplier,0,1) : rate`（`:281`）。 |
| `gas.tick` 消费（`GasGrid.java:817-822`） | `requestedRate = relaxation.applyAsDouble(node)`；`rate = finite(requestedRate) ? clamp(requestedRate,0,1) : 0`；`temperature = finite(localTemperature) && localTemperature>0 ? node.temperature() + (localTemperature - node.temperature())*rate : node.temperature()`。`localTemperature` 来自 `FieldState.temperatureAt`（热场 + systemHeat，四舍五入 0.01）；气体能量变化由 `tickHeatExchange` 记入 `HeatLedger.addEnvironment(-...)`（见 G-E05/G-E13）。 |
| 规则常量（`data/elesora/rules/heat.json`；`HeatRules.java:42-45` 默认） | `ambient_relax = 0.02`、`insulation_multiplier = 0.15`（默认隔热率 `0.02*0.15 = 0.003`）；`phase_specific`、`energy_scale`、`min/max` 等同文件。`insulationMultiplier` 在读取处 `Math.clamp(...,0,1)`（配置 >1 视作 1，<0 视作 0）。 |
| 缓存记录（`FieldState.java:46-56`） | `Map<Long, ThermalProbe> thermalProbes`（HashMap，key=`BlockPos.asLong`）；`record ThermalProbe(boolean insulated, long expires)`；只保存布尔与过期时间，不保存 `insulation_multiplier` 或几何版本；TTL 20 tick（`now+20`）；插入前若 `size >= 4096` 清空整表。 |
| 失效（`:208-212`；`Elesora.java:236-243`；`FieldManager.java:42-47`） | `Elesora` 监听 `BlockEvent.NeighborNotifyEvent`：若 `event.getLevel() instanceof ServerLevel notified`，调 `FieldManager.invalidateSeals(notified)`（同时 `ReservoirBody.invalidate`）→ `FieldState.invalidateSeals()` 清空 `sealedCache`、`sealedExpiry`、`thermalProbes`。另 `sealOf`（`:304-306`）的 `sealedCache.size() >= gas.budget()` 也调用同一 `invalidateSeals()`，因此密封缓存达到节点预算时也会清掉全部隔热缓存。 |
| 扫描器（`EnclosureScanner.java:16-80`） | 从 `start` 六邻接 BFS；`start` 为 solid（predicate true）立即返回 `Enclosure.empty(start)`（`sealed=false, sawSolid=false`）；节点 `distManhattan(start) > maxDistance` → `leak=true`、最多记 8 escapes、不展开；`visited.size() > maxVolume` → `truncated=true`、最多记 escapes、不展开；否则把非 solid 邻居加入 visited。结束 `escapes.isEmpty()` → `Enclosure.of(sealed=true)`，否则 `sealed=false`；`interior = List.copyOf(visited)`（HashSet 顺序不保证）；`neighbors` 每次 `List.of` 创建 6 个 `BlockPos`。 |
| 密封类 `sealOf`（`FieldState.java:284-310`） | 独立于隔热缓存：每 `GasGrid.Body` 以首节点为 key，`EnclosureScanner.probe(this::solidForGas, center, 8192, 48)`；`sealed→SEALED`，`!sawSolid||leak→OPEN`，否则 `LARGE`；缓存 TTL 20 tick；无 unknown 检查（G-E06 已记）。与隔热共用 `invalidateSeals`，但不读写 `thermalProbes` 结果。 |

## 2. 隔热数据与现有规则语言核对

### 2.1 气体隔热实际读取的方块标签

- `EnclosureThermal.INSULATING = TagKey.create(Registries.BLOCK, elesora:insulating)`（`EnclosureThermal.java:26-27`）；`isInsulating(BlockState) = state.is(INSULATING)`（`:64-66`）。
- 数据位于 `src/main/resources/data/elesora/tags/block/insulating.json`：`"replace": false`，values 为 `#minecraft:wool`、`minecraft:hay_block`、`minecraft:dirt`、`minecraft:grass_block`、`minecraft:snow_block`、`minecraft:packed_ice`、`minecraft:blue_ice`。
- 这些默认条目都是完整碰撞立方体（`solidForGas` 的 `isCollisionShapeFullBlock` 通常为 true），因此既能作为 `EnclosureScanner` 的实体边界，也能通过标签检查。资源包/模组可向该方块 tag 追加条目，但只有同时满足 `solidForGas(pos)==true`（满碰撞方块，或特殊门/活板门/栅栏门的关闭状态）才能形成封闭墙；在 tag 中加入非满碰撞方块（如台阶/楼梯/栅栏/玻璃板/雪片）不会自动成为封闭边界，`probe` 会把它当作可穿透格继续扩散（见 §4）。
- `gasRelaxation` 不读取 `ThermoSystem`/`EnclosureThermal.classify`/`EnclosureWallSavedData`/`Porosity`/`InsulationModel`/`ContainerKind`；只调用 `EnclosureThermal.isInsulating` 与 `solidForGas`。

### 2.2 同名但不同的规则/数据（避免混淆）

| 名称/位置 | 实际用途 | 与气体隔热的关系 |
|---|---|---|
| `data/elesora/rules/tags.json` 的 `insulating`（`category: electrical`, `effects: {insulation: 1.0}`, weights `[1,1,1,1,1,1,1,6]`；`TagRules.java:18-20` DEFAULT 同结构） | **元素性质 tag**（绑定/生成元素、`role-coating.json` 的 `tag: insulating`、`organ/fibrous.json` 的 `element_tag: insulating`、`lang` 的 `tag.insulating`） | 不是方块 tag；`EnclosureThermal.isInsulating` 不读取元素/binding tag，不检查方块组成或元素性质。 |
| `potion_insulating.json` / `potion_content.json` | 药水内容/火抗映射 | 与气体隔热无关。 |
| `rules/porosity.json` + `InsulationModel.porosityConductivity` + `PorosityRules`（`InsulationModel.java:9-17`） | `FormProperties` 的结构感知固体有效导热 `k_eff = k_solid*(1-φ)^1.5 + gas_conductivity*φ` | 空气质量/气体松弛不读取 `Porosity`/`InsulationModel`；G-E06 已记录。 |
| `EnclosureThermal.classify`（`EnclosureThermal.java:32-62`） | 容器/`ThermoSystem` 热边界分类：只要求 `enclosure.sealed()`；遍历 interior 邻格墙面，遇到 `isOutsideBuildHeight`/`!hasChunkAt` 返回 `CONDUCTIVE`；跳过 air 墙；统计 `total` 个非空气墙中 `isInsulating` 的数量，`insulating*2 >= total` 即 `INSULATING`（过半），`total==0` 为 `CONDUCTIVE` | 与 `gasRelaxation` 的**全墙**严格判定不同；`gasRelaxation` 不调用 `classify`。`classify`/`loadWall`/`saveWall`/`wallHeatCapacity` 由 `ContainerResolver.reactorSystem`（`ContainerResolver.java:42-52`）使用并附 `ThermoSystem`/`EnclosureWallSavedData` 墙体热容记录；气体松弛不使用墙体热容/温度/几何键。 |
| `ContainerKind`（`ContainerKind.java`） | 工作站容器类别硬编码 `BARREL`/`COMPOSTER` 的 `ThermalBoundary.INSULATING` 等 | 属于工作站容器系统，不影响气体 `FieldState.gasRelaxation`。 |
| `HeatRules`（`heat.json`） | `ambient_relax`、`insulation_multiplier` 等；`RulesReloadListener` 加载后 `HeatRules.Holder.set` | 气体松弛唯一读取的数值规则；`thermalProbes` 只缓存 `insulated` 布尔，改 `insulation_multiplier` 后缓存命中也会立即采用新倍率；`ambient_relax` 同理立即生效（再被 `gas.tick` 钳制 `[0,1]`）。 |

结论：气体隔热目前是**方块 tag 白名单 + 硬编码扫描阈值/预算/缓存 + 单一倍率标量**的 MVP 近似，没有独立的 `rules` 文件或数据类型描述“隔热空间/墙体材料”；tag 为 `data/elesora/tags/block/insulating.json` 的 vanilla tag 文件，`docs/DESIGN.md:13,1826` 已声明其为 MVP 代理、后续应由结构/材料 binding 推导；当前不新增规则语言或数据，维持现状并记录缺口。

## 3. 行为预期矩阵（按 G-E19 要求）

以下“预期”均为源码静态推导；`rate = ambient_relax(0.02)`，`rate_ins = rate * clamp(insulation_multiplier(0.15),0,1) = 0.003`（规则 reload 可改变倍率）。

| 场景 | 扫描器/判定静态结果 | `gasRelaxation` 预期返回 | 缓存写入 | 备注 |
|---|---|---|---|---|
| **完整隔热** | 小型密封空间：所有 interior 格 6 邻格中非 interior 的 `wall` 都 `solidForGas==true` 且 `isInsulating` true；`sealed=true`、`interior` 非空、`visited<=512`、无 escape（无 `leak`/`truncated`）、predicate 未遇越界/未加载（`unknown=false`） | `rate_ins = 0.02*multiplier`（默认 0.003）；`gas.tick` `T_next = T + (T_local-T)*rate_ins`；不是 0 换热，仍按局部热场松弛；热量变化记入 `tickHeatExchange`/环境账 | 对 `interior` 全部格 `asLong` 写 `ThermalProbe(true, now+20)`；同房间其他气体节点在其坐标命中缓存，无需再探测 | 房间需足够小：BFS 访问≤512（`visited.size()>512` 触发 truncated）且任一节点到起点曼哈顿距离≤16（>16 触发 leak）；否则不隔热。 |
| **普通墙（封面但非隔热材料）** | 例：封闭石质/玻璃/门/深板岩墙（满碰撞但不在 `#elesora:insulating` 中，或闭门 `solidForGas==true` 但不在 tag）→ `probe` 仍可能 `sealed=true`、`leak=false`、`truncated=false`、`unknown=false`；进入 wall 循环后 `!isInsulating` → `insulated=false` | `rate`（默认 0.02，普通换热） | 只在 `start` 写 `ThermalProbe(false, now+20)`；interior 其他格子不写，需各自探测 | 与 `EnclosureThermal.classify` 的过半判定不同：即使多数墙隔热，只要有一面非隔热/未知墙，gas 即 `insulated=false`（全墙要求）。 |
| **开口/缺口** | 门/活板门/栅栏门 `OPEN=true` 时 `solidForGas=false`；普通缺口（空气/非满碰撞/玻璃板等）`solidForGas=false` → BFS 穿过缺口继续扩散；通常 `sealed=false`（有 escape）或空间膨胀到超 512/超 16 触发 `truncated/leak`，或连到更大封闭空间后全墙仍可能不满足 | 不满足 `sealed && !truncated && !leak && !unknown && 非空 interior` 或全墙标签 → `insulated=false`，返回 `rate`（普通换热） | 写 `start=false`（即使 BFS 部分扫描后因 truncated/leak 未 sealed）；不写 interior 为 true | 打破封闭后旧缓存可在失效前/20 tick 内残留（见 §5 失效）；`OPEN=false` 的门被 `solidForGas` 当作实体，但通常不在 tag，仍是 `insulated=false`。 |
| **边界未加载/越界** | `probe` predicate 遇到 `isOutsideBuildHeight(pos) || !hasChunkAt(pos)` 时设 `unknown[0]=true` 并返回 true（当实体边界，不扩散、不算 escape）；可能仍 `sealed=true`；wall 循环也显式检查 `isOutsideBuildHeight(wall)||!hasChunkAt(wall)` → `insulated=false` | `rate`（普通换热）；未加载/越界不被当作已确认隔热 | 写 `start=false`（只记起点，不记 interior） | `solidForGas` 对 `!hasChunkAt` 也返回 true，但 predicate 先拦截置 unknown；`unknown` 为局部 `boolean[]` 仅本次探测有效。 |
| **超范围/超预算扫描（EnclosureScanner 限制）** | 房间/连通空间 interior > 512（`visited.size() > maxVolume`）→ `truncated=true` 并记录 escapes；任一节点曼哈顿距离 >16 → `leak=true`、不再展开；两者均使 `sealed=false`（escapes 非空）或至少 `truncated/leak` 为 true；`sawSolid` 不单独决定 | `insulated=false`，返回 `rate`；只有 `sealed && !truncated && !leak && !unknown` 才可能隔热 | 写 `start=false`；不写 interior | 大空间/长走廊/远距离连通空间退化为普通换热；与 `DESIGN.md:13`“未加载或超出探测预算不被当作已确认隔热”一致。注意 `sealOf` 用另一组 8192/48 和不同 sealed 语义（可能 LARGE 不 vent），与气体隔热的范围判定不同。 |
| **超过每 tick 探测预算** | `thermalBudget` 仅在 `prepareThermalProbes` 期间为 2（`:137-139`）；`prepare` 最多选 2 个节点调用 `gasRelaxation`；未命中时 `thermalBudget-- <=0` 返回 `rate` 且不探测、不写缓存。`gas.tick` 松弛阶段 `thermalBudget=0`，所有未缓存节点直接返回 `rate`（不探测） | 被选中的≤2个未缓存节点可能探测；其余节点/未过期缓存命中按缓存；未命中缓存按 `rate`（普通换热） | 仅真实探测的节点写缓存（insulated 写全 interior，否则写 start）；预算不足时不写 | 预测能力：非隔热节点每 20 tick 过期需重探；持续速率约 2 个新 probe/tick ⇒ 稳态约 40 个独立节点的非隔热状态可每 20 tick 刷新；活跃节点 >40 时部分节点在缓存过期后到下轮探测前按 `rate`（隔热折扣间歇丢失，不会误判隔热）。`prepareThermalProbes` 的 round-robin `thermalCursor` 按 `gas.nodes()` 列表大小取模；活跃节点增删会改变列表索引。 |
| **缓存容量/交互** | `thermalProbes` 在插入前 `size >= 4096` 会清空整表；`sealOf` 的 `sealedCache.size() >= gas.budget()`（默认 4096，可配 32..8192）也会调用 `invalidateSeals()` 清空 `sealCache` + `thermalProbes` | 清空后所有节点按未缓存处理：下一 tick 起最多 2 probe/tick，其余返回 `rate` | 清空后重新写入 | 大房间 insulated probe 一次写入 `interior.size()`（≤512）条，可能迅速接近 4096；多个大房间/多节点时清表频率上升；气体密封缓存与隔热缓存相互影响。 |
| **节点位置不是有效空气（固体格滞留等）** | `EnclosureScanner.probe` 首先 `solid.test(start)`；若 `solidForGas(start)` 为 true（固体格节点/未加载等）→ `Enclosure.empty(start)`（sealed=false），后续 `insulated=false` | 返回 `rate`；is 不隔热 | 写 `start=false` | `displaceBlockedGas` 通常会在 tick 前搬走固体格节点，但六邻全 solid 时可能残留（G-E06/G-E14）。 |
| **规则 reload** | `HeatRules.Holder` 替换新规则；方块 tag reload 由 vanilla 更新 tag；`thermalProbes`/`sealedCache` 不因 reload 显式清空（`RulesReloadListener` 无 `invalidateSeals` 调用；除非其间发生 NeighborNotify/容量清空） | `insulation_multiplier`/`ambient_relax` 立即作用于缓存命中的结果（缓存只存布尔）；若 tag 改变但旧缓存未过期/未失效，旧 `insulated=true` 最多沿用至 TTL 20 tick 或失效事件 | 旧缓存过期后按新 tag 重探 | 静态缺口：tag reload 后的短暂陈旧窗口；未运行验证 tag reload 是否触发 NeighborNotify（若无则不立即清）。 |

## 4. 缓存轮询与失效细节

- **轮询**：`prepareThermalProbes` 每 tick 取 2 个节点（`nodes.size()` 可为 1 时 count=1；空时重置 `thermalCursor=0`）；`thermalCursor` 按索引取模推进，节点列表为 `GasGrid.nodes()` 的 TreeMap key 顺序（坐标 `BlockPos.asLong` 排列）。当 `gasRelaxation` 命中未过期缓存时直接返回且不消耗 `thermalBudget`，但 cursor 仍前进。被探测节点若 `insulated=true`，其整个 `interior` 都写入同一缓存，因此同房间其他节点即使未被 cursor 选中也能命中（只要坐标在 interior 内）；一旦过期，cursor 下次扫到该房间任一节点会刷新全房间。
- **TTL**：成功探测缓存 `expires = gameTime + 20`（`ThermalProbe(insulated, now+20)`）；在 `expires > now` 时有效（恰好等于 now 视为过期）。过期后在下一次被 `gasRelaxation` 调用且预算允许前，返回基准 `rate`（未探测、不写缓存）。`gas.tick` 每个节点每 tick 都调用 `relaxation`，因此过期节点在 prepare 探针完成前都会按基准率松弛。
- **失效触发**：
  1. `NeighborNotifyEvent`（任意服务端 level 的邻居通知）→ `FieldManager.invalidateSeals` → `FieldState.invalidateSeals` 清 `sealedCache/sealedExpiry/thermalProbes`（`Elesora.java:236-243`）；没有事件内容/位置比对，任一邻居通知清全维度。
  2. `sealOf` 缓存达到 `gas.budget()` 时调用 `invalidateSeals()`（`:304-306`），连带清空气体隔热缓存。
  3. `thermalProbes.size() >= 4096` 时插入前清空整表（`:270-272`）。
  4. TTL 20 tick 过期（不主动删除 map 条目，访问时判过期；过期条目不清理直到覆盖/清表）。
- **未触发的失效路径（静态观察）**：`refreshAvailability`/`moveAvailability`（区块暂停/恢复）不清理 `thermalProbes`/`sealedCache`；`ChunkEvent.Load/Unload` 未注册清理；`RulesReloadListener` 不清理；方块状态变化若未产生 `NeighborNotifyEvent`（例如某些 flags/direct 修改、仅客户端/视图变更、区块加载重建）不会立即失效；没有按方块坐标/区块事件精准失效，只有全局清空 + TTL。`GasGrid.clear()`、gas 节点清空也不清 `thermalProbes`；`FieldState` 生命周期内 map 保留过期条目。缓存只以 `BlockPos.asLong` 为 key，不绑定房间/维度（`FieldState` 每维度独立，key 在本维度内）或规则/方块状态版本。
- **缓存污染的静态可能**：若旧 `insulated=true` 缓存在 wall 被移除/替换为非隔热方块后、且 20 tick 内未发生 `NeighborNotifyEvent` 且未清表，则该位置节点继续按隔热率松弛直到 TTL 或事件；反向（新形成隔热空间）最多等下一次探测（预算/cursor/缓存过期）。两者均是按 TTL 的近似，不是强一致的几何缓存。运行需验证实际方块变化事件是否总能触发 `NeighborNotifyEvent`（静态不能断言所有写路径）。

## 5. 性能与预算静态评估（未测）

- 每 tick 最多 2 次完整 probe（`thermalBudget=2`）；每次 probe 最多访问 512 个 interior（`visited.size() > 512` 触发 truncated 后停止展开，实际 visited 可到约 513）及每节点 6 邻居 `List.of`+`BlockPos` 分配，约 `512*6` 次 `solidForGas`/`hasChunkAt` 检查；若 `sealed && !truncated && !leak && !unknown` 还需对每个 interior 格检查 6 个方向墙（最多约 `512*6` 次 `getBlockState`+tag 查询），并写 `interior` 条缓存（最多 512）。
- `prepareThermalProbes` 每 tick 先 `gas.nodes()` 复制活跃节点列表 O(N)；`gasRelaxation` 缓存命中只做 HashMap 查找与算术 O(1)；`gas.tick` 每节点调用一次 relaxation（缓存命中或 budget 0 返回基准率）。
- 失效风暴：`NeighborNotifyEvent` 每次清空 `sealedCache`/`sealedExpiry`/`thermalProbes`；频繁邻居更新（红石/流体/火/活塞等）可使每 tick 的 2 probe 与 `sealOf` 的 8192/48 BFS 都从冷缓存开始；`sealOf` 无每 tick 探测数量预算，缓存达到 `gas.budget()` 也会清空气体隔热缓存（G-E12 已记成本，本切片确认对隔热缓存的影响）。
- 规模阈值：对 `N` 个活跃节点、非隔热结果只缓存起点，TTL 20 tick、预算 2/tick 的稳态覆盖约 `40` 个节点；`N>40` 时部分节点必然在部分时间无缓存而退回普通率（隔热折扣间歇丢失）。对完整隔热房间，成功探测一次覆盖全部 `interior` 节点：`prepareThermalProbes` 先调 `gasRelaxation(node1)` 写入 interior 缓存，随后 `gasRelaxation(node2)` 若坐标在该 interior 内则命中新缓存，不再消耗 `thermalBudget`/探测（cursor 仍前进）；缓存过期后扫到任一节点会重新探测并刷新全房间。该机制降低同房间重复探测成本，但不同房间/大空间无共享。
- 静态结论：隔热判定在常见小房间/少节点下成本受 2/tick 与 512/16 上限约束；大房间、多房间、频繁邻居通知、`N>40` 时存在缓存抖动/退回普通换热；无运行 profiler/GC/实测 tick 数据，未验证实际客户端/服务器性能。

## 6. 静态风险与交强模型/维护问题（未改代码）

1. **两套隔热判定并存**：`FieldState.gasRelaxation` 要求 `sealed && !truncated && !leak && !unknown && 非空 && 全墙 isInsulating`；`EnclosureThermal.classify` 只要求 `sealed`（未检查 truncated/leak）并对非空气墙过半（`insulating*2 >= total`）判定 `INSULATING`，`total==0` 为 `CONDUCTIVE`；`ContainerKind` 又硬编码部分容器为 INSULATING；三者在“开口/未加载/混合墙/大空间”下可能给出不同结果。气体不使用 `classify`/`ThermoSystem`/墙体热容；`gasRelaxation` 与 `EnclosureWallSavedData`/`ThermoSystem` 无接线（G-E05/G-E23 范围）。需 H-G3/强模型统一热边界合同。
2. **全墙标签 vs 方块几何耦合**：默认 tag 全是满碰撞方块，但用户/模组可向 tag 添加非满碰撞方块；`solidForGas` 对非满碰撞方块返回 false，导致加了 tag 也不成为边界（空间不 sealed/不可隔热），而反过来满碰撞非 tag 就是普通墙。闭门被 `solidForGas` 当作实体但不在 tag（除非添加），开门不是实体；水浸/方块状态变化按当前状态 tag/碰撞判定；这些“几何+标签”双条件需在数据规则说明，否则内容包作者可能误以为加入 tag 即足够。
3. **缓存失效滞后/TTL**：只由 `NeighborNotifyEvent`（全维度清空）、`sealOf` 容量清空、`thermalProbes` 4096 清空与 TTL 20 tick 控制；直接状态设置、tag reload、区块重载、`refreshAvailability` 暂停/恢复不显式清空；最多 TTL 20 tick 的陈旧（隔热→普通或普通→隔热均可能延迟）；`sealOf` 缓存容量清空也会清掉 `thermalProbes`。需运行验证事件覆盖与 reload/区块边界行为，不能声称“方块变化立即失效”对所有写入路径都成立（`docs/systems/07-materialize.md:17` 的表述是理想目标）。
4. **预算/规模近似**：`thermalBudget=2` 硬编码非 config/datapack；`N>40` 下非隔热缓存无法持续刷新，隔热折扣变成间歇；`prepareThermalProbes` 每 tick 仍会复制 `gas.nodes()` 列表；`thermalProbes` 4096 整表清空在多大房间/多房间下触发频率未测；`gas.tick` 未缓存节点静默退回 `rate`，无 WARN/计数/诊断出口（G-E19 允许审计明确问题，但本切片未添加日志）。
5. **`NeighborNotifyEvent` 全量清空**：高频来自任意方块更新的邻居通知造成密封（8192/48 无每 tick 预算）与隔热（2/tick 512/16）同时冷启动；`invalidateSeals` 名称同时清 `thermalProbes` 耦合了两种缓存；性能影响静态见 G-E12，未运行/未改。
6. **`ThermalProbe` 只存布尔**：`insulation_multiplier`/`ambient_relax` 规则 reload 对已缓存条目立即生效（好），但缺少规则版本/几何版本检查；若未来 tag/方块判定依赖更多状态，需缓存版本化。
7. **边界未加载/越界保守性**：`gasRelaxation` 将 `!hasChunkAt`/越界标 `unknown=true` 且拒绝隔热（保守，好）；但 `sealOf` 对未加载 boundary 把 `solidForGas(!hasChunkAt)=true` 当作实体墙，可能把大空间判为 SEALED/LARGE 并影响 vent；两者不同口径（G-E06 已记）。`FieldState.gasRelaxation` 只对活跃节点调用；暂停节点不松弛、无缓存删改；区块重载 <20 tick 内命中旧缓存的理论窗口需运行确认。
8. **规则语言/数据边界**：气体隔热仅用 block tag + `heat.json` 两个标量；没有 datapack 规则表达式可区分墙面材料/厚度/真实热容/开口面积；`rules/tags.json` 的 `insulating` 是元素性质标签，与方块 tag 同名易混淆（文档/工具提示需注意）；`DESIGN.md:13,1826` 已说明是 MVP 代理。后续若改由 binding/结构推导，需设计先行，不在本切片改。
9. **文档/测试**：`docs/DESIGN.md:13` 与 `docs/systems/07-materialize.md:17` 对“仅完整探测、全边界加载且均为隔热标签的小型空间按 multiplier 减缓”的总体描述与代码主逻辑一致，但“打开缺口或方块变化会失效缓存”应理解为由 `NeighborNotifyEvent`/容量/TTL 驱动，非无条件立即失效；静态检索未发现直接覆盖 `FieldState.gasRelaxation`/`thermalProbes` 的既有测试（`FieldModelTest` 测 `ThermoSystem` 隔热松弛、`EnclosureWallGameTests`/`H1WbEnvironmentEnclosureGameTests` 测墙体热容持久化）；全部未运行。

## 7. 待用户授权执行的验收案例（仅准备，未运行）

每个场景记录：世界种子/commit/规则快照（`heat.json` 的 ambient_relax/insulation_multiplier、tag 文件）、房间坐标与方块组成（含 tag 实际内容）、内部格数/最大曼哈顿距离、起始气体节点金额/温度、局部热场 `temperatureAt`、时间/游戏 tick、前后气体温度与 `HeatLedger`（`tickHeatExchange`/environment）变化、缓存相关日志/探针（若授权添加只读诊断，不先用调试改数据当通过证据）；客户端/渲染仅在获许可后测。

1. **完整隔热（E19-A）**：用默认 tag 内满碰撞方块（如 `#minecraft:wool` 或 `snow_block`）围成小型封闭空间（实际 interior 数量 ≤512、任意内部格到测点曼哈顿距离 ≤16，受控实验如 3×3×3 内空），内部放置已知温度气体与局部热场（合法热源/环境）；验证气体温度每 tick 按 `0.003`（或记录的实际 `rate*multiplier`）指数松弛、`HeatLedger` 记录相应显热/环境变化、与普通封闭房间对照；等待超过 20 tick 验证 TTL 重探后仍隔热（无邻居更新）、`enclosure` 命令应显示 sealed 且符合预期尺寸。
2. **普通墙（E19-B）**：同尺寸房间改用非 tag 满碰撞方块（石头、玻璃、闭门）及混合墙（一面 tag、五面石头）；验证 `gasRelaxation` 退化为普通率 `0.02`（即使 `EnclosureThermal.classify` 可能按过半判 INSULATING，记录两者差异）；墙内全 tag 但加入一个非满碰撞 tag 方块（如资源包/实验把台阶加入 tag）验证几何条件使不封闭/不隔热。
3. **开口/门（E19-C）**：完整隔热房间开 1 格缺口、打开/关闭门/活板门/栅栏门（含 `solidForGas` 的 OPEN 特判），分别在开口前/后测量松弛率与缓存命中；验证开门/缺口不再隔热（或空间扩展到超限），闭门若无 tag 仍不隔热（若加入 tag 验证闭门可作墙）；记录 `NeighborNotifyEvent` 实际触发与缓存清空后前几 tick 的过渡（最多 20 tick/2 probe 预算）。
4. **边界未加载/越界（E19-D）**：在复制世界将房间一侧置于未加载 chunk 边界（或建在建筑高度边界附近），使探测 predicate 遇 `!hasChunkAt` 或 `isOutsideBuildHeight`；验证 `unknown=true` 使 `insulated=false`，不把未加载/越界当隔热；记录区块加载/卸载与 `refreshAvailability` 暂停/恢复前后的行为；若房间未加边界加载器导致强加载，记录实际 chunk 状态，不能把默认/未加载误判成通过。
5. **超范围/截断/泄漏（E19-E）**：建 interior >512 的封闭房间（或内部延伸导致节点到起点曼哈顿距离 >16 的狭长空间），验证 `truncated`/`leak` 使 `insulated=false`、返回普通率、仅缓存起点；与不超过 512/16 的小房间对照，记录 `EnclosureScanner` 的 `truncated/leak/escapes`（如允许只读调试输出/临时诊断，不修改默认模型参数）。
6. **超过预算/大规模（E19-F）**：在控制世界放置 >40 个非隔热活跃气体节点（或 >40 个不同小房间/房间内多节点），记录每 tick 实际被探测节点与缓存命中/过期（需授权只读诊断/日志，不可仅凭客户端温度推断探针次数）；验证部分节点在过期后按普通率松弛、探针按 cursor 轮转、同房间内一次有效探测覆盖 interior 缓存；测试 `thermalProbes.size()>=4096` 与 `sealCache.size()>=gas.budget()` 清表后的退化与恢复时间；记录 tick/GC/性能数据（profiler）但不以牺牲守恒/丢弃气体/降低保存来优化。
7. **方块变化与失效（E19-G）**：在完整隔热房间中分别（a）正常放置/破坏/替换隔热墙（触发 `NeighborNotifyEvent`），（b）通过会/不会触发邻居通知的直接方块状态修改/资源包 tag `/reload` 改动，（c）区块卸载重载/`refreshAvailability` 暂停恢复，（d）`heat.json` `/reload` 改 `insulation_multiplier`/`ambient_relax`；记录缓存是否立即清空、旧隔热结果最多残留多久、倍率变化是否即时作用于缓存命中、失效风暴下 2 probe/tick 的恢复排序；不得把静态 TTL 推导当作事件覆盖验证。
8. **客户端/游戏自然度（E19-H）**：用户授权后由人工观察隔热/普通房间中气体加热/冷却、与仪表温度读数及粒子/视觉变化（结合 G-E17/G-E11）；记录截图/日志；不把静态审计/编译/旧测试名当作客户端或守恒验证。

## 8. 结论

- 静态确认：`FieldState.gasRelaxation` 对活跃节点先查 `thermalProbes`（TTL 20 tick，key=坐标）；未命中且仅有 `prepareThermalProbes` 的每 tick 2 次预算时做 `EnclosureScanner.probe(512,16)`；仅当 `sealed && !truncated && !leak && !unknown && interior 非空` 且 `interior` 每个非内部邻格（6 向）均加载/非越界且 `EnclosureThermal.isInsulating`（`#elesora:insulating` block tag）时判 `insulated=true`，返回 `ambient_relax * clamp(insulation_multiplier,0,1)`（默认 0.02*0.15=0.003）；否则返回 `ambient_relax`（0.02）；`gas.tick` 将最终率钳制 `[0,1]` 并以 `T += (T_local-T)*rate` 松弛，仍通过 `tickHeatExchange`/环境账记录。insulated 结果缓存全部 interior 坐标，非 insulated 只缓存起点；4096 条清表；`NeighborNotifyEvent` 全量清空两套缓存；`sealOf` budget 清空亦清空隔热缓存。
- 数据/规则：仅使用 vanilla 格式 block tag `data/elesora/tags/block/insulating.json`（默认 `#minecraft:wool`、hay_block、dirt、grass_block、snow_block、packed_ice、blue_ice，均满碰撞方块）与 `rules/heat.json` 的 `ambient_relax`/`insulation_multiplier`；`rules/tags.json` 的 `insulating` 是元素性质 tag，`porosity.json`/`InsulationModel` 用于结构材料导热，`EnclosureThermal.classify`/`ThermoSystem`/`EnclosureWallSavedData` 为另一套含墙体热容的容器热边界，均不是气体松弛逻辑；没有可表达房间隔热的独立规则语言。
- 主要静态缺口：全墙严格 vs classify 过半、无真实墙体热容/绝热（仍有 15% 换热）、block tag+几何双条件、仅 NeighborNotifyEvent+TTL+容量清空导致的失效滞后、每 tick 2 probe 与 >40 节点/TTL 冲突、4096 清表与 seal budget 联动、规则/tag reload 未显式清缓存、未加载边界在 gasRelaxation 保守拒隔热而在 sealOf 可能被当实体墙；均交 H-G3/强模型/后续数据规则设计，本轮未改代码/数据，未运行任何测试、命令、客户端或性能剖析。
