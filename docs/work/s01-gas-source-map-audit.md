# 普通模型静态审计：NEXT/S01 气体 engine → presentation、仪表与网络的压力/分压/温度来源（2026-12-22）

状态：只读静态审计；按 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 与当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 3107e18`。未修改生产代码/数据；S01 只读梳理来源并确认压力是派生量，不新增持久压力；可修的只读显示已在 G-E07 等完成，本切片未发现需要直接改的只读接线（除已在 G-E02/BUGS 记录的 `reading` 落盘例外）。

## 1. Engine 数据模型：压力不是存储字段

| 状态/类型 | 实际字段 | 是否存压力 | 代码位置 |
|---|---|---|---|
| `GasGrid.Node` | `x,y,z,amount,temperature,color,density,parts` | **否**；`temperature` 为节点温度（持久化），`color/density` 为混合视图 | `GasGrid.java:1451-1458` |
| `GasParcel` | `moles,volume,ionizedMoles,ionizationEnergy` | **否**；`volume` 为节点内份额，不是压力 | `GasParcel.java:3-15` |
| `GasGrid` 运行字段 | `nodes/paused/velocities/volumes`、`ambientPressure`（规则阈值标量）、`minFreeVolume`、规则标量 | **否**；`volumes` 是每 tick 从 `FieldState.freeVolume` 填充的自由体积缓存（新 key 默认 1.0，G-E04 已记录） | `GasGrid.java:31-47,791-805,1294-1300` |
| `GasSavedData` NBT | node：`x,y,z,amount,temperature,color,density,parts`；part：`moles,volume,ionized,ionization_energy,formula,color,density` + `SpeciesIdentity` | **否**；无 pressure/partial/ambient 字段 | `GasSavedData.java:41-116` |
| `FluidCheckpoint` | 保存 `gas` 子段与 `heat`/`environment`/`field`/`reservoirs` | 无独立压力；气体只按 `GasSavedData` 保存 | `FluidCheckpoint.java` save/load |
| `HeatLedger` | `cells/gas/reservoirs/solids/items/latent/environment` | `gas` 是容量*温度+电离能，不是压力 | `HeatLedger.java:60-90` |

### 1.1 总压/分压派生入口

- `idealPressure(moles, temperature, volume) = moles * temperature * gasConstant / volume`（`GasGrid.java:168-170`；`gasConstant = ThermoHolder.get().gasConstant()`，`:155-157`）。
- `partialPressure(parcel,T,V)`：`idealPressure(parcel.moles(), T, max(minFreeVolume, V))`（`:159-162`）。
- `partialPressureAt(x,y,z,GasSubstance)`：单节点 `nodeAt` → `node.parts().get(substance)` → `partialPressure(parcel, node.temperature(), volumeAt(x,y,z))`（`:1180-1190`）；非合成身份按 exact `GasSubstance`，包含全部 moles（含电离）。
- `pressureOf(Node)` = `idealPressure(node.amount(), node.temperature(), volumeAt(...))`（`:1213-1215`）；`pressureAt(x,y,z)` 对 float 坐标取 floor 节点后同上（`:1208-1211`）。
- `pressuresBySpecies`/`neutralPressuresBySpecies`（`:1234-1260`）：半径内每节点按 `GasSubstance` 求 `idealPressure(max(0, moles - (neutralOnly?ionizedMoles:0)), node.temperature, volumeAt(node))` 后相加；半径聚合不是单节点（G-E01/G-E16）。
- `partialPressure(formula)`/`neutralPartialPressure(formula)`（`:1262-1292`）：按 `formula` 字符串匹配后半径内相加；与身份级 `partialPressureAt` 区分（G-E03）。
- `sampleTemperature(x,y,z,radius)`（`:1191-1206`）：半径内按 `node.amount` 加权平均 `node.temperature()`，四舍五入到 0.01；无节点返回 0.0。`FieldState.gasTemperatureAt` 暴露此值（`FieldState.java:642-644`）。
- `GasGrid.volumeAt`/`freeVolumeAt`（`:1294-1300`）：`max(minFreeVolume, volumes.getOrDefault(key, 1.0))`；`minFreeVolume` 来自 `GasRules.configure`（`[0.002,0.5]`）。`volumes` 在 `GasGrid.tick` 开头清空并只为活跃节点由 `FieldState.freeVolume` 填充；因此压力是“当前 tick 的 moles/temperature/free-volume”派生视图，缺缓存时用 1.0。
- `GasGrid.body()`（`:204-247` 附近）汇总 amount/体积/温度/颜色/密度，不存压力；`GasCompartmentGraph.thermos` 在查询时另算 `pressure = amount * average * R / max(1, compartment.volume())`（`GasCompartmentGraph.java:156-166`），用的是格数 volume 而非 `GasGrid.volumeAt`，与仪表/engine 压力口径可能不同（G-E06 已记；仅 `/elesora gas rooms` 调试）。

### 1.2 温度来源

- 气体节点温度 `Node.temperature`：由 `GasGrid.tick` 的热松弛/输运/等离子/注入更新（G-E05/G-E13），持久化于 `GasSavedData`。
- 环境/系统热场温度 `FieldState.temperatureAt(x,y,z)`（`:625-627`）：`heat.temperatureAt(ambient.temperature(),x,y,z) + systemHeat.temperatureAt(0,x,y,z)`；`HeatField.temperatureAt` 把和四舍五入到 0.01（`HeatField.java:21-27`）；`ambient` 由 `AmbientSampler.sample(level, anchor())` 每 tick 采一次；`heat` 每 40 tick 扫描玩家周边 `HeatSpec` 方块；`systemHeat` 由 `FieldManager.pushSystemHeat` 添加、每 tick 末尾清空（G-E05）。
- 气体压力与温度的单位均为模型量（`gas_constant` 来自 `thermodynamics.json` 0.012 等），不标 SI；H-G1 单位裁决未做。

## 2. Presentation（只读下游）链路

### 2.1 服务端 `FieldState` 生成 → payload

| 入口 | 频率/范围 | 读取的 engine 字段 | 发送字段/去向 |
|---|---|---|---|
| `renderGas`（`FieldState.java:447-494`） | 每 tick（`FieldState.tick:148`） | `gas.bodies()`（`Body.amount/volume/color/nodes`）；门槛 `body.amount>=0.01`；浓度 `amount/max(1,volume)`；alpha `min(0.50, GAS_RENDER_ALPHA*(0.16+conc*0.6))`；scale `min(0.72,0.28+conc*0.35)`；samples `clamp(round(amount*2),3,12)`；随机取 body 内节点（跳过 `ionizedFraction>0.02` 或 `isPlasmaAnchor(node)`）；位置抖动/freePoint；driftY 由 `(atmosphereDensity-node.density)*0.03` 或 `velocity[1]*0.35`，driftX/Z 随机 | `GasParticleOptions(r,g,b,alpha,scale,driftX,driftY,driftZ)` → `level.sendParticles`；客户端 `GasParticle` 用 RGB/alpha/quadSize/lifetime=40+rand40/无重力/friction .96 绘制粒子；**不发送压力/温度/分压** |
| `sendHaze`（`:496-530`） | 每 5 tick | 玩家距离每个 `gas.bodies()` 的 clamp bbox 平方距离 `<36.0`（变量名 bestDistance 初值 36.0，即约 6 格平方；不是 36 格）；无 body 发 `(1,1,1,0)`；本地 `gas.sampleAmount(player x,y+1,z,radius=3)`；alpha `min(0.45,0.5*local/(2+local))`；颜色取 `best.color()` | `GasHazePayload(r,g,b,alpha)` → `ClientPayloadBridge/ GasFog`；仅颜色/透明度，无压力/温度/分压 |
| `sendGasRender`（`:532-568`） | 每 2 tick，逐在线玩家 | 活跃 `gas.nodes()`（跳过 `amount<0.004`）距玩家中心平方 `<=32^2`；按距离平方排序、limit 192；跳过 `isPlasmaAnchor(node)`；alpha `min(0.30,0.05+node.amount*0.12)`；size `min(1.6,0.9+node.amount*0.3)`；ionized `GasGrid.ionizedFraction(node)`（Σionized/amount）; color `node.color` | `GasRenderPayload.Cell(x,y,z,color,alpha,size,ionized)`；**没有 pressure/temperature/partial/species identity** |
| `plasmaAt`（`FieldState.java:584-590`） | 按调用 | `isPlasmaAnchor(pos)`（绑定 `BindingSolver.plasmaAnchorOf(state)`）与 `gas.inventoryNodeAt(pos)`（活跃优先、否则 paused）；`PlasmaView.of` 求 ionizedMoles/ionizationEnergy 和 | `PlasmaView(anchored,mobileIonizedMoles,mobileIonizationEnergy)`；无压力/温度；无独立网络 payload 注册（A07/S01 静态检索无生产网络消费者） |

`GasRulesHolder` 的 `atmosphereDensity` 是渲染粒子 drift 的规则值；`Config.GAS_RENDER_ALPHA` 是渲染透明度运行时 config；二者都不参与库存/压力计算。粒子/云是渲染下游（R6），即使粒子、haze、gas volume 不可见也不代表库存消失；反之不生成库存。

### 2.2 网络与客户端呈现

- `ModNetworking.register`（`platform/network/ModNetworking.java:15-30`）协议版本 `"4"`；`playToClient` 注册 `GasHazePayload`、`GasRenderPayload`（以及 BindingSnapshot/ElementTable/LiquidField/Firework），均在 `context.enqueueWork` 调用 `ClientPayloadBridge`；`ClientPayloads.setup`（`presentation/client/ClientPayloads.java:17`）绑定 `GasFog::accept`、`GasVolumeState::accept` 等；`ClientPayloadBridge` 无消费者时 noop。
- `GasHazePayload`（`materialize/gas/presentation/GasHazePayload.java`）：仅 4 float RGBA；`GasRenderPayload`（`GasRenderPayload.java`）：`cells` 每项 `x,y,z,color,alpha,size,ionized`，仅 varint/float/int 编码；两者均**没有压力、分压、温度、身份/名称字段**。
- `GasVolumeState.accept`（`presentation/client/GasVolumeState.java:23-50`）：按坐标合并 cell，更新 color/targetAlpha/targetSize/targetIonized；未见到的旧 cell 把 targetAlpha 设 0（渐隐）；`update(deltaTicks)` 以时间常数 `FADE_TAU_TICKS=1.6` 做 `1-exp(-dt/1.6)` 缓动；`GasVolumeRenderer.onRender`（`GasVolumeRenderer.java:35-97`）在 `RenderLevelStageEvent AFTER_TRANSLUCENT_BLOCKS` 每帧取 `GasVolumeState.cells()`，用粒子图集 big_smoke_0..11 或 ionized>0.02 时按 `blue>red*1.15` 选 soul_fire_flame/flame 绘制 quad；坐标 jitter 由坐标 hash 决定；`GasVolumeState.clear`/`GasFog.clear` 在 `TooltipComponents.onLogout`（`TooltipComponents.java:31-42`）调用；`GasFog` 仅按 payload RGBA 在 `ViewportEvent.ComputeFogColor/RenderFog` 调整，条件 `alpha>0.01`、`FogType.NONE`/`FOG_TERRAIN`。
- 粒子类型 `GasParticles.GAS` 注册 `GasParticleOptions`（`content/GasParticleOptions.java`）的 `CODEC/STREAM_CODEC` 只含 RGB/alpha/scale/drift；`GasParticle` 不读压力/温度；客户端粒子由 `level.sendParticles` 驱动，与 `GasRenderPayload` 是两套独立展示路径。
- 静态风险：所有 presentation 透明度/尺寸来自 `amount`/浓度/`GAS_RENDER_ALPHA`，不是压力或温度；`ionized` 只按 `ionizedFraction` 决定 glow，不由温度直接驱动；`GasRenderPayload` 不含温度/分压/身份，客户端无法据此显示压力分压；`renderGas` 跳过 `ionizedFraction>0.02` 或 plasma anchor 节点的粒子而 `sendGasRender` 跳过 plasma anchor 节点（`GasVolumeRenderer` 仍可显示 ionized cell 的 glow 若来自非 anchor 节点）；`sendHaze` 仅在 body 距离 `<sqrt(36)=6` 格内时选取且 alpha 由本地半径 3 的 amount 决定（无 body 发送零 alpha），显示缺失不能反推无气体；`GasFog`/`GasVolumeState` 是客户端静态状态，`LoggingOut` 清理，维度切换不清理（仅依赖后续 payload/清除，需运行验证）；`GasVolumeState.update` 使用 `event.getPartialTick().getRealtimeDeltaTicks()`，暂停/卡顿视觉时间行为未验证；客户端不写回 engine 库存（R6 静态符合）。

## 3. 仪表与网络同步

### 3.1 压力表 `PressureGaugeBlockEntity`

- **服务端测点/读数**（`PressureGaugeBlockEntity.java:37-85`）：`sample = pos.relative(state.getValue(FACING))`；`available = level.hasChunkAt(sample)`；`grid = FieldManager.state(serverLevel).gasGrid()`；`node = grid.nodeAt(sample)`（活跃节点）；`present=node!=null`；`gasTemperature = node.temperature()`；`parts` 按 `moles` 降序/identity.key/formula/color 排序，前 3 项每项 `grid.partialPressureAt(sample,species)`，后续合计 `otherPressure`；返回总压 `grid.pressureOf(node)`。
- **同步**：`GaugeBlockEntity.getUpdateTag` 写 `reading`（`GaugeBlockEntity.java:60-64`）；`PressureGaugeBlockEntity.getUpdateTag`（`:138-153`）追加 `gas_available`、`gas_present`、`gas_temperature`、`gas_other`、`gas_parts[label,pressure]`（最多 3）；`getUpdatePacket` 为 `ClientboundBlockEntityDataPacket.create(this)`；`GaugeBlockEntity.tick` 每 `UPDATE_INTERVAL=20` server tick 读取一次、`setChanged`、`sendBlockUpdated`；客户端不 tick/不重算。`loadAdditional` 读取这些字段供 hover（`:155-169`）。
- **显示**：`label()` = `elesora.gauge.pressure`；`value()` = 可用时 `elesora.gauge.value` + `%.4g reading`，否则 `elesora.gauge.unavailable`；`details()` = 气体温度 `%.1f` K、最多 3 项分压 `%.4g`、`otherPressure>0` 时 `elesora.gauge.gas.other`；`describe()` = G-E07 本地化 `elesora.gauge.describe.pressure`（`%.2f` + tier）；`GaugeHover` 客户端只读绘制（label/value/details/图标/accent），右键 pin 只客户端静态状态（G-E02 审计）。
- **持久化例外**：`GaugeBlockEntity.saveAdditional`（`:111-114`）将 `reading` 写入方块实体 NBT，压力表的 `reading` 是派生的总压，热电偶的 `reading` 是热场温度；这是已登记 R1/`docs/BUGS.md` 的已知边界（G-E02 审计记录，旧测试 `pressureGaugeNbtCurrentlyPersistsDerivedReading` 标注 defect）；**气体账本本身没有压力字段**，但仪表读数快照会落盘，需强模型/后续修复决定。
- **网络**：不使用 `ModNetworking` 的自定义 payload；走原版 `ClientboundBlockEntityDataPacket`。值/分压为 server 计算单节点快照，不按身份/公式重算；无压力持久入 GasSavedData。

### 3.2 温度计 `ThermometerBlockEntity`

- **服务端读数**（`ThermometerBlockEntity.java:18-25`）：`sample=pos.relative(FACING)`；返回 `FieldManager.temperatureAt(serverLevel,sample)` = `FieldState.temperatureAt` = `heat.temperatureAt(ambient)+systemHeat.temperatureAt(0)`，**不是 `GasGrid.node.temperature()`**；即使没有气体/未加载（`temperatureAt` 不查气体节点），也返回热场温度（G-E02 审计）。
- **同步**：未覆写 `getUpdateTag`；仅 `GaugeBlockEntity` 的 `reading`（`GaugeBlockEntity.java:60-64`）随 20 tick 更新包发送；无 `available/present/unknown` 字段。`saveAdditional` 同样写 `reading`（温度）到 NBT。
- **显示**：`label()` `elesora.gauge.temperature`；`value()` `elesora.gauge.value.temperature` + `%.1f` K；`describe()` G-E07 本地化 `elesora.gauge.describe.temperature`；`icon()` `"temperature"`；`GaugeHover` 只读显示；无压力/分压字段。

### 3.3 其他只读查询/调试来源

- `FieldManager.gasFormulaAt` / `gasSpeciesAt` / `gasPartialPressure` / `neutralGasPartialPressure`（`FieldManager.java:84-116`）委托 `FieldState`/`GasGrid` 的 formula-level 查询；仅读、不写库存（G-E03/G-E08 已细分身份）。
- `GasCompartmentGraph.thermos` 在 `FieldState.compartments`（`FieldState.java:717-721`）查询时派生 compartment 压力（`amount*average*R/max(1,volume)`），`gasContacts` 记录 node 压力/温度；仅 `/elesora gas rooms` 调试命令（`Elesora.java:1857-1875`）输出，未持久化、未网络同步。
- `HeatLedger.report.gas` 用 `GasGrid.inventory()`（含 paused）与 `HeatCapacity`/电离能计算能量报告，不求解压力；`ContentLedger.audit` 用 `totalMoles()`；`Elesora /elesora world field` 打印 `temperatureAt`/`gasPressureAt`（单节点 floor 坐标）/`gasAmountAt(radius4)/bodies/particles`；均为只读调试。
- `PlasmaView` 仅 `anchored`+ionized/ionization energy，无压力/温度/网络接线（`FieldState.plasmaAt` 返回，无 builtin payload）。

## 4. 结论与待办

- **已证实（静态）**：pressure/partial pressure 在 `GasGrid` 中完全按需派生，`GasGrid.Node`/`GasParcel`/`GasSavedData`/`FluidCheckpoint` 无压力字段；温度来自节点 `temperature`（经热模型维护并持久化）或热场 `temperatureAt`（显示/环境），两套温度用途不同；presentation（粒子/haze/gas volume）和自定义网络 payload 仅携带颜色/透明度/尺寸/电离率等只读视图，不含压力/温度/分压，不写回账本。
- **例外/缺口**：`GaugeBlockEntity.saveAdditional` 将 `reading`（压力表为派生总压）持久化到方块实体 NBT（R1 已知缺陷）；仪表通过独立原版 BE 包同步，不是 `ModNetworking` 的自定义 payload；`GasCompartmentGraph` 压力口径与 `GasGrid.volumeAt` 不同；presentation 的可见性与数值来自 amount/浓度/ionized，不能反推压力；温度计读热场而非气体节点温度且无未知态；`GasRenderPayload` 不含温度/分压/身份；`GasFog`/`GasVolumeState` 客户端状态在登出清空但维度切换、长时间无包、暂停/卡顿表现需运行验证。
- **本轮未改代码/数据**：G-E07 已处理描述文案本地化；S01 没有新增需要立即改的只读显示接线。先前 G-E02/G-E16 记录的仪表未知态、压力显示单位/精度、`reading` 落盘、H-G1 单位/测点裁决继续保留。所有运行/客户端渲染、网络与多人验证待用户授权后执行。
