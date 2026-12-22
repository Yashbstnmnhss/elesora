# 普通模型静态审计：G-E04 气体扩散、湍流、平流、浮力、节点预算与拒收（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD badf66e`。未修改生产代码/规则，不调整输运模型。前置证据：`docs/work/g-e01-gas-state-audit.md`、`docs/work/g-e05-gas-thermal-audit.md`、`docs/work/g-e13-gas-heat-source-temp-audit.md`。

## 1. 常量、规则与钳制

`GasGrid` 常量（`GasGrid.java:16-29`；均为代码常量，非 datapack 字段）：

| 常量 | 值 | 用途 |
|---|---|---|
| `MIN_AMOUNT` | `1e-6` | 节点/移动最小保留量、`ventBoundary` 移除阈值、`entrain`/`advect` 下限。 |
| `MIN_TRANSFER` | `0.004` | 真空目标的新增节点最低移动量（非孤立微量）；同时是 `isolatedTrace` 的节点量门槛。 |
| `EPSILON` | `1e-5` | 各类移动量/预算阈值（`entrain`/`advect`/`diffuse` 跳过）。 |
| `PRESSURE_FLOW` | `0.012` | `diffuse` 的 bulk 压力流系数（实际再乘 `0.5`）。 |
| `PRESSURE_ACCEL` | `0.002` | `advect` 压力梯度力系数。 |
| `BUOYANCY_ACCEL` | `0.25` | `advect` 浮力加速度系数。 |
| `DENSE_REFERENCE` | `0.08` | `effectiveDensity` 浓度饱和参考量。 |
| `VELOCITY_DRAG` | `0.86` | 每 tick 速度更新阻尼乘数。 |
| `MAX_VELOCITY` | `0.18` | 速度矢量的模长上限。 |
| `CRITICAL_DISSIPATION` | `0.05` | `ventBoundary` 临界量附加耗散系数（见 G-E05）。 |
| `BODY_THRESHOLD` / `BODY_MERGE_GAP` | `1e-5` / `2.5` | `bodies()`/`transportBodies()` 与 body 合并；`ventBoundary` 作用域。 |
| 方向表 `DIRECTIONS` | `(+x,-x,+y,-y,+z,-z)` | `diffuse`/`advect` 邻接遍历固定顺序；`entrain` 另有横向表 `(+x,-x,+z,-z)`。 |

规则/配置（`GasRules.java:7-26`、`gas.json`、`GasGrid.configure:312-321`、`:335-357`）：
- `diffusion` 默认 0.05，钳制 `[0.01,0.4]`；`turbulence` 默认 0.004，钳制 `[0,0.05]`；`entrainment` 默认 0.8，钳制 `[0,4.0]`；`buoyancy` 默认 0.6，钳制 `[0,1.0]`；`atmosphere_density` 默认 0.5，钳制 `[0,2.0]`；`critical_amount` 默认 0.006，钳制 `[1e-3,0.2]`；`ambient_pressure` 默认 1.0，`max(0,...)`；`min_free_volume` 默认 0.02，钳制 `[0.002,0.5]`。
- 节点预算：`FieldManager.applyConfig` 从 `Config.GAS_NODE_BUDGET`（`Config.java:9-11`，默认 4096，范围 32..8192）写入 `particleBudget`；`FieldState.tick:133` 每 tick `gas.setBudget(FieldManager.particleBudget())`；`GasGrid.setBudget` `max(1,budget)`（`:323-325`）。
- `configure` 不读取 `throttle_cooling`（G-E05 已记录为兼容字段）；`GasGrid.decayPerTick` 默认 0 且生产无 `setDecay` 调用；实际配置衰减由 `FieldState.ventAndPush` 处理（见 §2.9）。

## 2. 每 tick 的顺序与单步公式

`FieldState.tick()`（`FieldState.java:126-152`）的输运相关部分按以下固定顺序执行；前一步改变后一步读取的状态。

### 2.1 加载边界与障碍位移（`FieldState.java:133-139, 316-349`；`GasGrid.java:467-495`）

1. `refreshAvailability(this::unavailable)`：`unavailable(x,y,z) = level.getChunkSource().getChunkNow(x>>4,z>>4)==null`。`GasGrid.moveAvailability(paused→nodes, blocked=false)` 与 `(nodes→paused, blocked=true)`（`GasGrid.java:467-485`）把未加载/已加载节点在 `nodes` 与 `paused` 间移动；移动时删除 `volumes`、`velocities` 对应 key（`:473-484`）；节点内容与温度保持。`paused` 不参与 tick/transport，但仍保留在 `inventory()`（`:458-465`）。
2. `displaceBlockedGas()`（`FieldState.java:333-349`）：遍历 `gas.nodes()`（活跃 TreeMap 顺序）；若节点当前格 `solidForGas` 为真，则按 `GAS_DIRECTIONS` 固定顺序 `(+x,-x,+y,-y,+z,-z)` 找第一个非 `solidForGas` 邻格调用 `gas.relocate(x,y,z,tx,ty,tz)`。`relocate`（`GasGrid.java:1302-1314`）：目标 `unavailable` 或 `paused` 时拒绝；先从 `nodes` 移除源节点，再 `mergeInto(nodes, target..., node.amount(), node.temperature(), node.parts(), node.temperature())`（整节点移动/合并，保留温度/parts，可能触发 G-E13 CE-1 混合回退）。若六邻均为 solid，节点留在原格；该函数不做 conductance 检查（仅相邻格），不检查节点预算（先移除源，最大节点数不增）。
3. `gas.tick(...)` 前设置 `thermalBudget=2; prepareThermalProbes()`（`FieldState.java:137-139`；隔热探针/缓存见 `docs/work/g-e05-gas-thermal-audit.md`，不属输运但影响源温）。

### 2.2 `GasGrid.tick` 初始化和温度松弛（`GasGrid.java:791-836`）

- `tickHeatExchange=0`；`nodes` 为空则 `volumes.clear()` 并返回（`:793-797`）。
- `volumes.clear()`；对每个活跃节点 `volumes[key] = clamp(minFreeVolume,1, volume.at(x,y,z))`（`:798-805`）；`volume` 来自 `FieldState.freeVolume`。未在 `nodes` 中的格（含本 tick 新生成目标）此时没有 `volumes` 条目，`volumeAt` 返回 `max(minFreeVolume, volumes.getOrDefault(key, 1.0))`（`:1298-1300`），即默认为 1.0。
- 构造 `next = new HashMap<>(nodes.size()*2)`（`:806`）；对每个旧活跃节点：`scale=1-decayPerTick`（生产 0）、`amount=node.amount()*scale`、`parts=scaleParts(node.parts(),scale)`；`T_loc = temperatureAt(center)`，`T_next = T + (T_loc-T)*clamp(gasRelaxation(node),0,1)`（若 `T_loc` 非有限/≤0 保持 T）；计算 `tickHeatExchange` 前后内能差；`mergeInto(next, same x,y,z, amount, T_next, parts, ambient)`（`:807-835`）。因此 **`next` 是松弛后的节点副本，`nodes` 仍保留松弛前的旧快照**。
- 之后：`for (Node node : nodes.values()) diffuse(node, next, ambient, conductance)`（`:837-839`）；`nodes.clear(); nodes.putAll(next)`（`:840-841`）；`advect(ambient, conductance)`（`:842`）；`entrain(ambient, conductance)`（`:843`）；最后若 `volume!=null`，对 `nodes` 中缺失 `volumes` 条目的 key（本 tick 新节点）用 `volume.at` 钳制补录（`:844-848`）。

### 2.3 扩散、湍流与压力 bulk（`GasGrid.java:1057-1132`）

对 **旧 `nodes` 快照** 中每个源节点 `node`（TreeMap 顺序），如果 `!(node.temperature()>0) || !finite` 跳过（`:1058-1060`）。`isolatedTrace = node.amount() < MIN_TRANSFER && isolated(node)`（`isolated` 检查旧 `nodes` 中六邻是否无节点，`:1048-1055`）。

对固定顺序 `DIRECTIONS = (+x,-x,+y,-y,+z,-z)` 的每个方向 `(tx,ty,tz)`：

```
c   = conductance.between(node, target)        // 0 时跳过
srcP = pressureOf(node)                        // 旧 node: n_total*T_old*R/volumeAt(src)
tgt  = nodes.get(key(tx,ty,tz))                // 旧 nodes 快照，不是 next
tgtP = tgt==null ? 0 : pressureOf(tgt)
pressureFlow = (srcP > ambientPressure && tgtP < srcP)
             ? (srcP - tgtP) * PRESSURE_FLOW * 0.5 : 0.0
bulk = max(0, pressureFlow) * c

mobility = clamp(1/sqrt(max(0.15, density(node))/0.5), 0.35, 2.2)
thermal  = pow(clamp(ambient/300.0, 0.4, 2.0), 1.5)
srcV = volumeAt(node.x,node.y,node.z)          // volumes 缓存
tgtV = volumeAt(tx,ty,tz)

for each species i in node.parts():
    n_eq = tgtPar_i==null ? 0
         : tgtPar_i.moles * tgt.temperature()/node.temperature() * srcV/tgtV
    partMove = max(0, n_s_i - n_eq) * diffusion * 0.5 * c * mobility * thermal
             + n_s_i * turbulence * c
             + n_s_i / node.amount * bulk
    moved_i += partMove (scaled part via parcel.scale(partMove/n_s_i))
movedAmount = Σ moved_i
if (movedAmount <= 0) skip
if (tgt == null && movedAmount < MIN_TRANSFER && !isolatedTrace) skip
limit = node.amount - min(MIN_AMOUNT, node.amount/6)   // 保留至多 MIN_AMOUNT
if movedAmount > limit: 按 limit/movedAmount 缩放 moved 并重算 movedAmount
if (movedAmount <= 0) skip
第二次相同的 MIN_TRANSFER 门槛检查
source = next.get(srcKey)                      // 松弛后的源，非旧 node
if source != null: move(next, source, tx,ty,tz, moved, ambient)
```

要点：
- **扩散项**只在源节点相对同分压目标“更浓”时为正：`n_eq` 为达到同分压（相同 `P_i = n_i T R / V`）目标所需摩尔；`max(0, n_s_i - n_eq)` 是超出部分；再乘 `diffusion*0.5*c*mobility*thermal`。`mobility` 由源**混合密度**决定（轻气体移动率更高，`clamp` 0.35..2.2）；`thermal` 由 `ambient`（局部环境温度，非节点温）决定，硬编码参考 `300.0`，`clamp` 0.4..2.0 再 1.5 次方。
- **湍流项** `n_s_i * turbulence * c` 是对每个方向按源物种摩尔比例的无条件份额（不比较分压/温度），因此即使目标分压更高也会向每个可通方向输运；六方向合计最多约 `6*turbulence*amount`（受后续 limit/move 扣减约束）。
- **压力 bulk 项**仅当 `srcP > ambientPressure` 且 `tgtP < srcP`，为 `(srcP-tgtP)*0.012*0.5*c`，再按物种在源节点内的摩尔分数 `n_s_i/node.amount` 分摊到各物种，与物种身份/扩散率无关。
- 目标温度 `tgt.temperature()` 只出现在 `n_eq`（影响扩散量），不参与携带温度；`move` 使用 `source.temperature()`（详见 §2.4）。
- **旧快照依赖**：整个 `diffuse` 使用 `nodes`（松弛前）计算源/目标压力、温度、parts、`moved`；但 `move` 的 `source` 取自 `next`（松弛后）且 `next` 可能已被前序方向/前序节点修改。`moved` 从旧 `node.parts()` 生成，`move` 再按 `source` 当前 parts 缩放；后来方向仍用旧源量/旧目标 `nodes`（含初始 `tgt==null`），而 `next` 目标可能已累积气体；因 `move` 的 target 用 `next.get`，后续合并/预算基于新状态。方向顺序 `+x,-x,+y,-y,+z,-z` 与源节点/目标节点顺序因此影响有限源下的分配。
- `move` 使用 `next.size() >= budget` 拒收新目标；`diffuse` 本身没有额外预算检查（见 §2.7）。

### 2.4 原子移动与混合（`GasGrid.java:1014-1046`、`49-78`、`85-122`）

`move(next, source, x,y,z, requested, ambient)`：
1. 拒收条件（`:1017-1020`）：目标 `unavailable.blocked(x,y,z)`；目标 key 在 `paused`；`target == source`；`target == null && next.size() >= budget`；`!Double.isFinite(source.temperature())`。任一成立直接 `return`（无部分移动）。
2. 对 `requested` 每个物种：`available = source.parts().get(species)`；`n = min(available.moles(), entry.moles())`；校验浮点 `existing+n`、`available-(available-n)` 收敛误差 ≤ `n*1e-9`（`:1031-1037`）；不满足跳过该物种；`accepted.put(species, available.scale(n/available.moles()))`；累计 `amount`（`:1038-1039`）。若 `amount<=0` 或 `amount+target.amount` 非有限，返回。
3. `mergeInto(next, x,y,z, amount, source.temperature(), accepted, ambient)`：目标按热容加权混合（详见 G-E13/G-E05；回退路径风险见 G-E13 CE-1）；新目标直接采用 `source.temperature()`；电离能按 accepted parts 合并。
4. `subtract(next, source, accepted)`：逐 part 扣减 `moles/volume/ionized/ionizationEnergy`（`max(0, ...)`）并保留 `source.temperature()`；剩余为空移除源 key；否则 `normalizeVolume`（`volume=moles/amount`）（`GasGrid.java:49-78`）。

### 2.5 平流与浮力（`GasGrid.java:928-1012`）

`advect(ambient, conductance)` 在扩散后 `nodes` 上执行（TreeMap 顺序；`next = new HashMap<>(nodes)`）：

对每个节点 `node`：
```
P      = pressureOf(node)                                  // 旧 nodes 快照（此时为 post-diffuse）
fY     = (atmosphereDensity - effectiveDensity(node)) * buoyancy * BUOYANCY_ACCEL
effectiveDensity(node) = atmosphereDensity
                       + (node.density - atmosphereDensity) * min(1, node.amount / DENSE_REFERENCE)

for each dir in DIRECTIONS:
    c = conductance.between(node, dirTarget); if c<=0 continue
    nP = nodes.get(dirTarget)==null ? 0 : pressureOf(neighbor)
    grad = (P > ambientPressure) ? (P - nP) * c * PRESSURE_ACCEL : 0
    force += dir * grad
forceY += fY

v = (velocities[key] or {0,0,0})
v = (v + force) * VELOCITY_DRAG
if |v| > MAX_VELOCITY (0.18): scale to MAX_VELOCITY
velocities[key] = v
if |v| <= 0.005: continue
total = |v.x|+|v.y|+|v.z|
if total <= 1e-4: continue
budget = min(0.30, |v| * 0.6)

for axis = 0,1,2 (x,y,z 固定顺序):
    component = v[axis]; if |component| < 1e-3: continue
    sign = component>=0 ? +1 : -1
    tx,ty,tz = neighbor in sign direction along axis
    c = conductance.between(node, neighbor); if c<=0 continue
    moved = node.amount * budget * |component|/total * c   // 用旧 node.amount！
    if moved <= EPSILON: continue
    source = next.get(srcKey)                              // 当前 next（可能已减少/被先入气体混合）
    if source==null || source.amount<=EPSILON: continue
    moved = min(moved, source.amount - MIN_AMOUNT)
    if moved <= EPSILON: continue
    parts = scaleParts(source.parts(), moved/source.amount())
    move(next, source, tx,ty,tz, parts, ambient)
```
- **浮力**只作用于 `y` 轴：`fY = (atmosphereDensity - effectiveDensity)*buoyancy*0.25`；`effectiveDensity` 随节点浓度 `min(1, amount/0.08)` 在环境密度与该节点混合密度之间插值。`node.density` 是 `blendedDensity`（按摩尔加权的物种密度视图）。
- **压力梯度力**只在 `P > ambientPressure` 时对每方向应用 `(P - neighborP)*c*0.002`；无邻居时 `neighborP=0`。`force` 是六方向矢量叠加，`advect` 对 x/y/z 分别累加分量（`direction[axis]*grad`）。
- 速度先全部更新再按固定轴顺序移动；速度用旧 `node` 压力/密度计算，但实际移动以 `next.get(srcKey)` 当前内容缩放；同一节点后续轴移动使用同一 `node.amount` 名义量，实际被 `source.amount` 上限约束；目标同 key 先入气体影响后续 `move` 的混合/预算。`velocities` 在 `advect` 末尾 `retainAll(nodes.keySet())`，只保留当前活跃节点 key 的速度；新目标格若在 tick 开始无节点，本 tick 未获得速度条目，下一 tick 从零开始（没有速度惯性随气体迁移）。

### 2.6 卷吸（`GasGrid.java:856-922`）

`entrain(ambient, conductance)` 在平流后 `nodes` 上执行（`next = new HashMap<>(nodes)`），仅当 `entrainment > 0`：

```
对每个 node（TreeMap 顺序）:
  v = velocities.get(key(node)); if v==null continue
  rise = |v.y|; if rise < 0.005 continue
  share = min(0.25, entrainment * rise)
  budget = node.amount * share
  if budget <= EPSILON continue
  open = 0
  for lateral dir (+x,-x,+z,-z):
    if conductance.between(node, lateral) <= 0 continue
    target = nodes.get(lateral)                         // 旧 nodes 快照
    if target != null && target.amount >= node.amount*0.7 continue
    open++
  if open == 0 continue
  perFace = budget / open
  for lateral dir (same order):
    if conductance <= 0 continue
    target = nodes.get(lateral)                         // 仍用旧 nodes 快照
    if target != null && target.amount >= node.amount*0.7 continue
    source = next.get(srcKey)                           // 当前 next
    if source==null || source.amount <= EPSILON: break  // 注意是 break
    moved = min(perFace * conductance, source.amount - MIN_AMOUNT)
    if moved <= EPSILON continue
    parts = scaleParts(source.parts(), moved/source.amount())
    move(next, source, tx,node.y,tz, parts, ambient)
```
- 驱动仅垂直速度 `|v.y|`；横向速度不触发卷吸；侧向位移总预算 `<= min(0.25,entrainment*rise)*node.amount`；`0.7` 目标量条件用旧 `nodes` 快照；目标占用/源剩余用当前 `next`；`break` 在某面源耗尽时终止后续面；方向顺序 `+x,-x,+z,-z` 影响分配。

### 2.7 节点预算与拒收点汇总

| 入口/方法 | 预算/拒收行为 | 代码位置 |
|---|---|---|
| `GasGrid.setBudget` | `budget=max(1,budget)`；`FieldState.tick` 每 tick 从 `Config.GAS_NODE_BUDGET` 刷新。 | `GasGrid.java:323-325`；`FieldState.java:133` |
| `preview`/`tryDeposit` | 拒绝：`committingSource`、目标在 `paused`、`unavailable.blocked`、空 `amounts`、`temperature` 非有限或 ≤0、目标不存在且 `nodes.size() >= budget`、amount ≤0/非有限；`tryDeposit` 先预览再在 consume 回调成功才写入 `nodes`。 | `GasGrid.java:526-541,567-606` |
| `tryDistribute` | `targets` 为空/非有限/≤0 拒绝；重复地址拒绝；每新增目标消耗 `available = max(0,budget-nodes.size())`，不足整批返回 false；任一点 preview 失败整批失败；成功 `nodes.putAll(staged)`。 | `GasGrid.java:544-565` |
| `move` | 目标 `unavailable`、`paused`、`target==source`、目标不存在且 `next.size() >= budget`、源温非有限时拒绝；目标为既有节点时不受预算新增限制；逐物种浮点校验失败跳过该物种；总量无效返回。 | `GasGrid.java:1014-1046` |
| `diffuse` | 源温非有限/≤0 跳过；`conductance<=0` 跳过；`tgt==null` 且 `movedAmount<MIN_TRANSFER && !isolatedTrace` 跳过；按 `limit=node.amount-min(MIN_AMOUNT,node.amount/6)` 缩放并二次检查；最终经 `move` 预算/拒收。 | `GasGrid.java:1057-1132` |
| `advect` | 速度阈值 `speed<=0.005`、`total<=1e-4`、单轴 `|component|<1e-3`、`moved<=EPSILON` 跳过；`source` 空/`<=EPSILON` 跳过；`moved` 截到 `source.amount-MIN_AMOUNT`；最终经 `move`。 | `GasGrid.java:928-1012` |
| `entrain` | `entrainment<=0`/空节点跳过；无速度/`rise<0.005`/`budget<=EPSILON`/`open==0` 跳过；每面 `moved<=EPSILON` 跳过；源耗尽 `break`；最终经 `move`。 | `GasGrid.java:856-922` |
| `relocate` | 目标 `unavailable`/`paused` 拒绝；先移除源再 `mergeInto`，不做预算检查（节点数不增或减少）；无 conductance 检查。 | `GasGrid.java:1302-1314` |
| `refreshAvailability`/`moveAvailability` | 源/目标 chunk `getChunkNow==null` 决定暂停/恢复；移动时移除 `volumes`/`velocities`；恢复 `paused→nodes` **不检查预算**，也不检查目标格是否 solid（只按 chunk 可用性）。 | `GasGrid.java:467-485` |
| `load` | 仅接收 `amount>0 && finite` 的存档节点放入 `nodes`/`paused`；**不检查节点预算**，旧档/预算调小后活跃节点数可超过 `budget`。 | `GasGrid.java:487-495`；`GasSavedData.java:41-79` |
| `ventBoundary`（tick 后） | 按 `open` 面数比例移除/缩放 OPEN body 节点；低于 `MIN_AMOUNT`/`criticalAmount*0.02` 删除；不把移除量转给邻居；详见 G-E05。 | `GasGrid.java:1387-1437`；`FieldState.java:154-171` |

预算语义补充：
- 预算按活跃 `nodes.size()` 计（`GasGrid.size()` `:363-365`），`paused` 不计入但 `inventorySize()` 包含两者；恢复未加载节点可使活跃数超预算。
- `move` 的 `next.size()` 是移动前 `next` map 的活跃节点数；当 `next.size()==budget` 时，即使本次移动会把源节点移空（`subtract` 之后会移除源 key），`move` 仍在写目标前因 `target==null && next.size()>=budget` 拒绝，因此满预算时单个节点无法经 `diffuse/advect/entrain` 扩散到空邻格；`relocate` 因先移除源而可在满预算时移动节点。
- 预算满时仍可向已有节点合并/混合（无上限检查）；`preview`/`move` 使用当前 map 大小，顺序上较早的移动可能占满新增槽位，后续移动只能合并或被拒；`load`/恢复绕过使上限非硬不变量。

### 2.8 邻接导通与自由体积（`FieldState.java:316-409`；`GasGrid.java:1294-1300`）

- `solidForGas(pos)`（`:320-331`）：目标/源 chunk `!hasChunkAt` → true；门/活板门/栅栏门 → `!OPEN`；否则 `isCollisionShapeFullBlock`。
- `conductance(from,to)`（`:370-383`）：任一格 `solidForGas` → 0；仅六邻接（`direction(from,to)`）；`gapFrom = 1 - coverage(from, dir)`，`gapTo = 1 - coverage(to, opposite)`；`conductance = max(0, gapFrom*gapTo)`。`coverage`（`:392-409`）：solid 为 1；`collisionShape` 为空为 0；否则按方向轴累加各 AABB 截面面积并 `min(1, area)`。
- `freeVolume`（`:351-368`）：空气 1.0；否则 `shapeVolume(collisionShape)`，若 ≤0 依次尝试 `getShape`、`getVisualShape`；均 ≤0 返回 1.0；否则 `clamp(1 - volume, 0.02, 1.0)`。`GasGrid` 的 `volumes` 写入时再钳制到 `[minFreeVolume,1.0]`；`volumeAt` 默认 1.0（新节点/未缓存时）。
- 未加载边界：`solidForGas` 对 `!hasChunkAt` 返回 true，`conductance` 为 0；`refreshAvailability` 使用 `getChunkNow==null` 把节点暂停；`move`/`relocate`/`preview` 拒绝 `paused`/`unavailable` 目标。由于 `hasChunkAt` 与 `getChunkNow` 判定口径不同（G-E01/G-E02 已记录），加载过渡期可能出现节点仍在活跃 `nodes` 但 `conductance` 对邻格为 0/或目标暂停的边界行为，需运行确认。
- `FieldState.gasPassage(from,to)`（`:385-390`）用于外部查询：要求两端非越界、双方 `hasChunkAt` 且 `conductance>0`。

### 2.9 tick 后边界汇与实体推力（非气体输运，但改变下 tick 输入）

- `ventAndPush()`（`FieldState.java:154-171`）：`rules.boundaryVent() || decay>0` 时，对 `gas.transportBodies(conductance)` 中 `sealOf(body)==OPEN` 的 body 执行 `ventBody`（若配置 decay>0）和/或 `ventBoundary`（`boundary_vent=true`）；移除/缩放节点并记环境热账（详见 G-E05）。移除后节点/体积在下 tick 反映；`SEALED`/`LARGE` body 跳过。
- `pushAtNodes()`（`:173-206`）：节点压力 `>1.6` 且邻格 `conductance>0`、`gradient=pressure-neighborPressure>0.4` 时，对节点 AABB 内实体施加推力 `strength=min(0.015, gradient*0.002*conductance)` 及轻组分升力 `max(0, atmosphereDensity-density)*0.0015`；只影响实体运动，不改变气体库存/温度（R6 渲染/实体下游，不是库存写回）。这些硬编码阈值（`1.6`、`0.4`、`0.002`、`0.015`、`0.0015`）不在 datapack 规则中，属于可配置性/模型观察项。

## 3. 顺序依赖与静态风险清单

1. **松弛/扩散快照错位**：`GasGrid.tick` 先构建松弛后的 `next`（`GasGrid.java:806-835`），随后 `diffuse(node, next, ...)` 仍从旧 `nodes` 取源/目标 `amount/temperature/parts/压力`（`:837-839`），但 `move` 的 `source` 来自 `next`（松弛后温度/parts）且 `next` 被前序方向/节点修改。`diffuse` 的 `n_eq`、压力 bulk、`moved` 名义量来自旧状态，实际扣减/携带温度来自 `next` 新状态；在生产 `decayPerTick=0` 时摩尔/parts 不变、温度已更新，源携带温度被 `move` 取为松弛后温度，但 `n_eq` 用松弛前目标/源温度。是否设计意图需强模型确认；当前不修改。
2. **方向/节点/轴顺序偏置**：`DIRECTIONS`、`advect` 轴顺序 `x→y→z`、`entrain` 横向顺序 `+x→-x→+z→-z` 以及 `nodes` TreeMap 固定顺序共同决定有限源体/预算下的分配；`diffuse` 同节点多方向都使用旧源/旧目标，但逐次 `move` 扣减 `next` 源并合并 `next` 目标；目标先入气体影响后续 `move` 混合与预算；顺序改换会改变逐节点结果。
3. **新目标在 tick 中途的 `volumes` 默认 1.0**：`volumes.clear` 后只为 tick 初活跃节点填充；`diffuse/advect/entrain` 中 `volumeAt` 对新 key 默认 1.0，tick 末尾才按 `freeVolume` 补录（`:798-805,844-848`）；同 tick 后续步骤（如 advect 的压力/浮力/移动）对新节点使用 1.0 体积而非实际方块自由体积，且新节点 `volumes` 在下一 tick 才刷新；`volume` 回调为 `FieldState.freeVolume` 的碰撞形状体积近似，非物理多孔精确体积。
4. **满预算时单节点无法向空格扩散**：`move` 在 `subtract` 之前检查 `next.size()>=budget`（`:1017-1019`），满预算时持有单个源节点的气体不能转移到空邻格（即使源会被移空）；只能合并到已有节点或由 `relocate`（先移除源）移动；恢复暂停节点绕过预算检查（`:467-485`），`load` 也未限制（`:487-495`）。
5. **`Map.copyOf`/parts 遍历顺序**：`node()` 用 `Map.copyOf(parts)`（`:139-143`）；`diffuse`/`move`/`subtract` 迭代 `parts`，浮点求和与 `scaleParts`/`mergeParcel` 顺序依赖该 map 的迭代顺序；`TreeMap` 节点顺序固定，但 Java 规范不保证 `Map.copyOf` 迭代顺序；对舍入/预算/写入顺序的确定性影响属静态风险（不影响单物种简单情形）。
6. **扩散/湍流/bulk 公式边界**：湍流项对每个可通方向无条件移动 `n_s_i*turbulence*c`，即使目标分压更高；bulk 按源总压差生成并按摩尔比例分摊到各物种，不区分物种扩散率；`thermal=pow(clamp(ambient/300,0.4,2.0),1.5)` 使用全局 ambient（首个玩家/出生点）与硬编码 300；`mobility` 用源节点混合密度；这些是当前模型公式，需 H-G1/H-G3 明确单位/物理含义，不在本切片调整。
7. **`advect` 速度/压力快照**：压力梯度与浮力使用旧 `nodes`（post-diffuse），移动以 `next` 当前源量缩放；多节点同 tick 移入同一目标按源节点顺序合并；新目标格无速度惯性，速度只保留在活跃源 key；`velocities` 在 `advect` 末尾 `retainAll` 清理；`entrain` 使用平流后新速度，只取 `|v.y|`。
8. **矢量/方向偏差**：`advect` 仅按 `component` 绝对值分配分支比例，符号仅决定方向；轴向移动顺序导致 x 轴先消耗源，y/z 轴使用同一旧 `node.amount` 名义量再被 `source.amount` 截断；速度超上限按模长缩放，速度衰减为每 tick `0.86`（无时间步长可配置）。
9. **实体推力与边界汇**：`pushAtNodes` 阈值/强度硬编码（非 datapack）；`ventBoundary` 以 OPEN body + `conductance` 开放面求和，而 `sealOf` 用 `solidForGas` 扫描，口径差异和实体/体素形状可能影响移除；属于 G-E04 下游输入，分别记录。
10. **未验证项**：以上均为源码静态阅读；没有运行数值/守恒/预算/边界测试。待用户授权后按 G-E04/E05/E09 计划验证：方向顺序敏感用例、满预算新增拒绝/合并、`paused↔nodes` 恢复超预算、加载过渡 `hasChunkAt`/`getChunkNow`、新节点体积首 tick 默认 1.0、不同体素方块 conductance、实体推力阈值等。

## 4. 结论与边界

- 已逐步骤给出扩散/湍流/压力 bulk、平流/浮力/速度、横向卷吸、障碍位移、节点预算与各拒收门槛的源、目标、公式与代码位置；未改任何输运逻辑或常量。
- 该审计仅证明代码路径与静态公式/顺序依赖，不证明数值稳定、质量/能量守恒、无重复转移或玩法可探索；相关运行验证、模型参数裁决与未加载边界验证均待用户解除测试/游戏暂停后执行。
