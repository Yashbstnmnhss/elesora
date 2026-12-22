# 普通模型静态审计：G-E05 气体温度松弛、热容混合、节流近似、显热与环境账（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 3c5c3d9`。未修改生产代码或规则。下列“风险/缺口”均来自源码静态核对，未做数值运行验证；能量/绝热/节流设计问题交 H-G3/H-G4，单位/规则一致性问题交 H-G1。

## 1. 事实来源与规则常量

| 项 | 源码/数据位置 | 审计记录 |
|---|---|---|
| 气体状态字段 | `GasGrid.Node`（`GasGrid.java:1451-1458`）、`GasParcel` | `Node.temperature` 为节点温度；`GasParcel` 持有 `moles/volume/ionizedMoles/ionizationEnergy`。 |
| 热规则 | `data/elesora/rules/heat.json`；`HeatRules.java` | `phase_specific.gas=1.0`、`energy_scale=0.08`、`standard=300.0`、`min=1.0`、`max=5000.0`、`ambient_relax=0.02`、`insulation_multiplier=0.15`、`conduction=0.25`、`biot_max=0.1`。 |
| 气质规则 | `data/elesora/rules/gas.json`；`GasRules.java` | `throttle_cooling=0.5` 仍在 JSON/record 中；`plasma=(transition_width=600, ionization_rate=0.05, recombination_rate=0.08, energy_per_mole=10000)`；`boundary_vent=true`、`boundary_vent_rate=0.003`、`min_free_volume=0.02`、`ambient_pressure=1.0`。 |
| 热力学常数 | `data/elesora/rules/thermodynamics.json`；`ThermoRules.java` | `standard_temperature=293.0`；`gas_constant=0.012`；`phase_weights.plasma_base=2600.0`、`plasma_energy=220.0`。 |
| 环境温度 | `AmbientSampler.java`；`FieldState.tick`/`anchor` | `AmbientSampler` 内部 `STANDARD_TEMPERATURE=293.0`、`TEMPERATURE_SLOPE=40.0`、biome 参考 `0.46`；雨天/雪/固体扣减；`FieldState.tick` 每 tick 以 `anchor()`（首个玩家或共享出生点，`FieldState.java:596-602`）采样一次 `ambient`（`:128`）。 |
| 局部热场 | `FieldState.heat`/`systemHeat`/`scan` | `heat` 在 `scan()`（`:604-623`）清空后按玩家周围 `SCAN_RADIUS=8` 扫描 `BindingSolver.heatOf`；`SCAN_INTERVAL=40`（`:35-36,129-131`）；`systemHeat` 由 `FieldManager.pushSystemHeat`/`addSystemHeat` 添加（`FieldState.java:592-594`、`FieldManager.java:123-130`），每 tick 末尾 `systemHeat.clear()`（`FieldState.java:151`）。`HeatField.temperatureAt` 把总和四舍五入到 0.01（`HeatField.java:21-27`）。 |
| 环境能量账 | `HeatLedger.java`；`FluidCheckpoint.java` | `HeatLedger.Report` 由 `cells/gas/reservoirs/solids/items/latent/environment` 组成；气体项见 §2；`environment`/`latent` 为标量并随 `elesora_fluids`（version 2）保存（`FluidCheckpoint.java` save/load、`HeatLedger.java:124-136`）。注意 `HeatLedger.environment` 是能量账，与 `ContentLedger.environment` 的物质摩尔账不同。 |

## 2. 热容、内能与显热账（GasGrid / PlasmaEvolution / HeatLedger）

### 2.1 比热/热容模型

- `PlasmaEvolution.capacity(node, table)` = `Σ_i n_i * specific(table, species_i)`（`PlasmaEvolution.java:33-51`）；`specific`（`:53-83`）：
  - 缓存键：`substance.identity()`；缓存失效条件为 `ElementTable`、`HeatRules` 或 `ElementMass.revision()` 变化（`:53-61`），上限 4096（`:78-81`）。
  - `synthetic()` 物种：`substance.density() * phaseSpecific("gas")`（`:62-64`），不查真实元素/结构。
  - 非 synthetic：`HeatCapacity.of(table, substance.counts(), "gas")`（`:69-82`）；`HeatCapacity.of` 公式（`HeatCapacity.java:23-37`）为 `metrics.mass() * phaseSpecific("gas") * (1 + energy_scale * metrics.energy()/atoms)`，`table`/空组分为 `0.0`；抛异常或非有限/非正时 `specific` 返回 `NaN`（`:70-77`）。
- `PlasmaEvolution.internalEnergy(node, table) = capacity(node, table) * node.temperature() + Σ_i parcel.ionizationEnergy()`（`PlasmaEvolution.java:85-95`）。
- `HeatLedger.report(level).gas`（`HeatLedger.java:60-75`）遍历 `FieldState.gasGrid().inventory()`（活跃 + `paused`，`GasGrid.java:458-465`）：`capacity = table==null ? 0 : PlasmaEvolution.capacity(node, table)`；每个 part 加 `ionizationEnergy`；`table==null` 时按 `moles * substance.density() * gasPhase` 累加到 `capacity`；最后加 `capacity * node.temperature()`；若 `parts` 为空则加 `node.amount()*node.density()*gasPhase*node.temperature()`。因此 `report.gas` 与单节点 `internalEnergy` 在正常 table/parts 下一致；包含暂停（未加载）节点。

### 2.2 温度松弛（每 tick）

`FieldState.tick()` 调用链（`FieldState.java:126-152`）：

1. `gas.configure(GasRulesHolder.get())`、`gas.setBudget(FieldManager.particleBudget())`、`gas.refreshAvailability(this::unavailable)`（`:133-135`）；`displaceBlockedGas()`（`:136`）。
2. `thermalBudget = 2; prepareThermalProbes(); thermalBudget = 0;`（`:137-139`）。
3. `gas.tick(ambient.temperature(), this::conductance, this::freeVolume, node -> temperatureAt(node.x()+0.5,...), this::gasRelaxation)`（`:140-142`）。
4. `HeatLedger.addEnvironment(level, -gas.tickHeatExchange())`（`:143`）。
5. `gas.advancePlasma(ElementTableHolder.get(), node -> temperatureAt(node.x()+0.5,...), 0.0)`（`:144-145`）；`HeatLedger.addEnvironment(level, -plasmaHeat)`（`:146`）。
6. `ventAndPush()`（`:147`）→ 渲染/同步（`:148-150`）→ `systemHeat.clear()`（`:151`）。

`GasGrid.tick` 内松弛公式（`GasGrid.java:791-835`）：

- 节点选择 `temperatureAt(node 中心)` 作为 `localTemperature`；`rate = clamp(gasRelaxation(node), 0, 1)`；`T_next = T_old + (localTemperature - T_old) * rate`（`:817-822`）；若 `localTemperature` 非有限或 <=0，则保持 `T_old`。
- `gasRelaxation(node)`（`FieldState.java:228-282`）以 `HeatRules.ambientRelax()`（0.02）为基准；若节点被判定 `insulated`，改为 `rate * clamp(insulation_multiplier,0,1)`（0.003）；否则为 0.02。
- `insulated` 判定：用 `EnclosureScanner.probe(..., start, 512, 16)`，要求 `sealed && !truncated && !leak && !unknown && !interior.isEmpty()`，且 `interior` 每一格的所有边界邻格均为 `EnclosureThermal.isInsulating`（`#elesora:insulating` 方块标签，标签文件列出 `#minecraft:wool`、`hay_block`、`dirt`、`grass_block`、`snow_block`、`packed_ice`、`blue_ice`）；越界/未加载/非标签方块都使 `insulated=false`（`:249-267`）。结果缓存在 `thermalProbes`（键为节点/内部格 `asLong`，TTL `now+20`），上限 4096 条（`:233-236,270-280`）。
- 探针预算/缓存静态行为：`prepareThermalProbes` 每 tick 最多预探测 2 个节点（`thermalCursor` 轮转，`:214-226`）；随后 `thermalBudget=0`，`gas.tick` 对每个节点调用 `gasRelaxation`：缓存命中直接返回缓存倍率；缓存未命中且 `thermalBudget-- <=0` 时直接返回基准 `rate`（不探测、不写缓存，`:237-239`）。因此未轮转到的节点及缓存过期后尚未重探测的节点按未隔热基准率处理；节点数多时（约 >2×20 个）可能出现探针滞后/间歇隔热，具体规模与运行表现待测。
- 速率近似而非绝热：即使 `insulated=true`，仍保留 `ambient_relax * insulation_multiplier`（默认 0.003）向局部热场温度松弛，不是零换热；且没有使用真实墙体热容/墙体温度反馈（`EnclosureWallSavedData`/`EnclosureThermal.classify/loadWall/saveWall` 是另一套墙体状态，`gasRelaxation` 只调用 `EnclosureThermal.isInsulating` 判断标签，不读写 `ThermoSystem`/`EnclosureWallSavedData`；参见 `EnclosureThermal.java:32-126`）。`docs/GAS-EMERGENCE-HANDOFF.md` §2 已声明无真实墙体热容/完全绝热。

### 2.3 热交换记录与环境账符号

`GasGrid.tick` 在松弛/衰减缩放前后计算（`GasGrid.java:823-833`）：

```
before = internalEnergy(node_old, table)                 // 旧 parts、旧温度
after  = capacity(parts_scaled, table) * T_next + Σ ionizationEnergy(parts_scaled)
tickHeatExchange += after - before
```

- 对 `decayPerTick`：`GasGrid.tick` 开头按 `scale = 1 - decayPerTick` 缩放 parts/amount（`:808-816`）；生产路径从未调用 `setDecay`（全局检索仅声明/定义，无生产调用；`FieldManager.particleDecay` 走 `FieldState.ventAndPush`，见 §5），所以生产 `tickHeatExchange` 主要记录温度松弛显热变化；若未来启用内部 `decayPerTick`，该差值同时包含衰减带走的显热+电离能，并再经 `addEnvironment(-tickHeatExchange)` 记入环境。
- `FieldState` 用 `HeatLedger.addEnvironment(level, -tickHeatExchange)`：气体能量增加 `+q` 时 `tickHeatExchange=+q`，环境账 `-q`；气体能量减少 `-q`（冷却）时环境账 `+q`；`report.total = cells+gas+reservoirs+solids+items+latent+environment` 因这两项互为相反数而账面相加为零（前提是 before/after 有限、表存在）。
- 关键边界：`HeatLedger.environment` 只是每维度 `double` 标量（`HeatLedger.addEnvironment` 忽略 `|delta|<=1e-9`，`:93-100`），不是具有热容/温度/空间分布的真实环境；`localTemperature` 来自 `heat`/`systemHeat` 的只读计算，松弛不会改写 `HeatField`，也不消耗热源功率或更新墙体温度。环境可无限吸收/供给能量（取决于局部热场与松弛方向），不能称为封闭/绝热/能量守恒实测。

## 3. 节点混合、输运源温与热容守恒

### 3.1 混合温度（`mergeInto`）

`GasGrid.mergeInto`（`GasGrid.java:85-122`）合并同格 parts 后：

```
C1 = capacity(existing, table)
C2 = capacity(parts_incoming, table)
T_mix = (T1*C1 + T2*C2) / (C1+C2)      // 若 C1,C2 有限且 >0
else   T_mix = (T1*amount1 + T2*amount2) / (amount1+amount2)
```

- 正常路径下比热按身份/摩尔可加（`capacity` 线性），混合按热容加权等价于显热守恒；parts 的 `ionizationEnergy` 通过 `mergeParcel`/`GasParcel.merge` 相加（`GasGrid.java:80-83`、`GasParcel.java`），`normalizeVolume` 只重算份额（`:124-137`），不改变温度/电离能。合并本身**没有** `HeatLedger.addEnvironment` 调用，即默认混合不产生环境热账，只依赖公式守恒。
- 回退路径：只要任一 `capacity` 返回 `NaN`（例如未知/非法结构使 `HeatCapacity.of` 抛异常，`PlasmaEvolution.java:70-77`）或 `table==null`（`capacity` 返回 0），条件失败后按摩尔数加权混合；不同物质的每摩尔热容可能不同，此时混合前后显热可能不同且没有环境账补偿。`GasSavedData.load` 未校验 `temperature`/`density`/`moles` 的有限性（仅校验电离字段，`GasSavedData.java:41-79`），异常存档可引入非有限 `temperature`，`GasGrid.load` 仅要求 `amount>0&&finite`（`GasGrid.java:487-495`），后续热账可能被污染；此处单列为静态缺口，不擅自改校验。

### 3.2 输运移动的源温

- `move(next, source, x,y,z, requested, ambient)`（`GasGrid.java:1014-1046`）从 `source` 扣减 `accepted`，以 `source.temperature()` 作为入目标温度调用 `mergeInto`；`subtract`（`:49-78`）保留源节点 `source.temperature()`，只按比例扣减各 part 的 moles/volume/ionized/ionizationEnergy 并重新 normalizeVolume。部分移出后源温度不变、每份气体携带源温度；目标按 §3.1 热容加权混合。移动本身不调用环境账（`ambient` 参数在 `move` 内未参与温度计算，仅透传未用）。
- `diffuse`（`:1057-1132`）按物种以等效摩尔（`targetParcel.moles * target.temperature/node.temperature * sourceVolume/targetVolume`，即同压条件）计算扩散量，另加 `turbulence` 与 bulk 压力流；最终均通过 `move` 携带 `node.temperature()`。其中 `thermal = pow(clamp(ambient/300.0,0.4,2.0),1.5)`（`:1079`）使用局部环境温度与**硬编码 300**，仅影响扩散速率，不改变气体温度；`ambient` 来自 `FieldState.tick` 的 `ambient.temperature()`。
- `advect`（`:928-1012`）计算压力/浮力速度后按轴 `scaleParts` 移出并通过 `move` 携带源温；`entrain`（`:856-922`）同理按横向份额移出。`relocate`（`:1302-1314`）也以 `node.temperature()` 走 `mergeInto`。这些路径假设移动/混合能量守恒，无独立逐节点的热交换明细账（只有一个汇总 `tickHeatExchange` 且只覆盖 `tick` 主循环的缩放/松弛前后，不含 `diffuse/advect/entrain` 的混合细节）。
- 静态风险：`mergeInto` 的 `Map.copyOf(parts)`（`GasGrid.java:139-143`）遍历顺序不保证，且 `PlasmaEvolution`/`HeatLedger` 求热容按 parts 累加；浮点求和顺序可能影响末位；不构成本切片改动。

## 4. 等离子/电离能账（`PlasmaEvolution` + `GasGrid.advancePlasma` + `depositHeat`）

- 生产调用：`FieldState.tick` 在松弛之后调用 `gas.advancePlasma(table, node -> temperatureAt(...), 0.0)`（`FieldState.java:144-145`）；`sourceRate=0.0`，因此 `PlasmaEvolution.advance` 的加热项 `heating = max(0, sourceTemperature - T)*rate` 恒为 0、`externalHeat=heating*capacity=0`（`PlasmaEvolution.java:108-112`）；返回集合后 `HeatLedger.addEnvironment(-0.0)` 实际无操作（`addEnvironment` 还忽略 `<=1e-9`）。外部温度驱动的等离子热输入在现有生产链路中未启用。
- `GasGrid.advancePlasma`（`GasGrid.java:371-384`）遍历所有活跃节点（不含 `paused`），逐个调用 `PlasmaEvolution.advance(old, table, ThermoHolder.get(), GasRulesHolder.get().plasma(), sourceTemp, sourceRate)`，直接 `entry.setValue(result.node())`，累加 `externalHeat` 返回。
- `PlasmaEvolution.advance`（`:97-156`）流程：
  1. 要求节点温度有限且 >0、`capacity>0` 且有限，否则原样返回、外热 0（`:99-107`）。
  2. 对每 part 按 `heating` 更新临时 `temperature`（当前生产 0）（`:109-112`）。
  3. 按身份 `identity().key()` 排序 parts（`:113-115`）；非 synthetic 物种计算阈值 `threshold = thermo.weight("plasma_base") + CompoundMetrics.energy() * thermo.weight("plasma_energy")`（规则中为 2600 + 220*energy，`:122-125`）；`target = clamp((T - threshold)/transitionWidth, 0, 1)`，synthetic 的 `target=0`（`:121-126`）。
  4. `desired = moles*target - ionizedMoles`；`ionize = max(0,desired)*ionizationRate`；`recombine = max(0,-desired)*recombinationRate`；`released = ionizedMoles>0 ? ionizationEnergy*(recombine/ionizedMoles) : 0`；`requestedEnergy += ionize*energyPerMole`、`releasedEnergy += released`（`:127-134`）。
  5. 可用热 `available = max(0, (T - HeatRules.min)*capacity) + releasedEnergy`；若请求电离能超过可用则 `scale = available / requestedEnergy`（`:136-138`）。
  6. 写入每 part：`ionizedMoles' = clamp(ionized + added - recombine, 0, moles)`；`ionizationEnergy' = max(0, ionizationEnergy + added*energyPerMole - released)`；`T' = T + (releasedEnergy - requestedEnergy*scale)/capacity`（`:139-147`）。
  7. 对结果要求 `finalTemperature` 有限且 >0，否则放弃整个节点变更并返回原节点、外热 0（`:148-150`）；正常则返回新节点（`:151-152`）。
- 静态能量代数：`C*T + E_ion` 在步骤 6 中若 `added*energyPerMole` 与 `added` 对应、`released` 等于扣减电离能，则 `C*ΔT = released - requested*scale` 与 `ΔE_ion = requested*scale - released` 相抵，内部总能量保持（忽略浮点舍入/step 6 clamp 到 0 的截断，`:143-145` 对反应用到负数/超过 moles 的 clamp 可能使 `added` 与实际计入的 `ionizationEnergy` 不完全一致；此时未另记环境账，属于边界风险）。`available` 限制使 `T` 不低于 `HeatRules.min`（默认 1.0）以下可用显热；最终只检查 `>0.0`，未钳制回 `HeatRules.min/max`；阈值/速率/能量常量属于模型假设，不声称非理想等离子物理。
- 外部路径 `GasGrid.depositHeat(x,y,z,radius,energy,table,accepts)`（`GasGrid.java:397-452`）：
  - 输入校验 `energy>0&&finite`、`0<radius<=32`、`accepts!=null`；收集半径内 **活跃 `nodes`** 且 `accepts` 通过、`capacity>0&&finite` 的节点；按 `rise = energy / Σcapacity` 给每个节点 `T += rise`，校验 `Σ capacity*rise` 与 `energy` 差 ≤ `energy*1e-9`，否则整批放弃返回 0；成功 `nodes.putAll(staged)` 返回 `applied`。
  - `PlasmaInteractions.impact` 是生产调用者（`PlasmaInteractions.java:58-61`）：对命中点调用 `depositHeat`，随后 `HeatLedger.addEnvironment(level, -accepted)`；即气体吸收 `accepted` 能量记入环境减少 `-accepted`。`depositHeat` 跳过 `paused`/未加载路径；未被任何节点接受的能量（`accepted=0`）没有被写入气体，也没有在 `depositHeat` 内追索来源能量；`accepts` 还会按 `clearPath` 过滤，丢弃部分能量只返回实际接受量；这些来源/未接受项不构成完整外部能量账。
  - 无其他生产调用（全局检索仅此一处生产调用；测试/接口不在此列）。

## 5. 逸散、衰减与边界移除的能量去向

`FieldState.ventAndPush()`（`FieldState.java:154-171`）仅在 `rules.boundaryVent() || decay>0` 时，对 `gas.transportBodies(conductance)` 中 `sealOf(body) == Seal.OPEN` 的气体体执行（`sealOf` 用 `EnclosureScanner` 按 `solidForGas` 判定 SEALED/OPEN/LARGE，缓存 20 tick，`FieldState.java:284-310`）：

- **配置质量衰减**：`decay = FieldManager.particleDecay()` 来自 `Config.GAS_MASS_DECAY`（默认 0.0，范围 0..0.2，`Config.java:13-15`）；若 `decay>0`，调用 `gas.ventBody(body, decay)`，随后 `HeatLedger.addEnvironment(level, removedEnergy)`（`FieldState.java:162-163`）。`ventBody`（`GasGrid.java:1365-1385`）对 body 中当前仍存在的节点按 `scale=1-min(0.5,fraction)` 等比例缩放 `parts`（`GasParcel.scale` 同步缩放 moles/volume/ionized/ionizationEnergy，`GasGrid.java:249-270`），温度不变，返回 `internalEnergy(current)*(1-scale)`；环境能量账同步增加被移除气体的显热+电离能。
- **边界逸散**：若 `rules.boundaryVent()` 为 true，调用 `gas.ventBoundary(body, rate=0.003, conductance)`，环境账增加移除能量（`:165-166`）。`ventBoundary`（`GasGrid.java:1387-1437`）对每个节点计算六方向 `conductance>0` 且格内无其他节点的“开放面”总和 `open`；`exposure=min(1, open/6)`；`fraction=rate*exposure`；若 `current.amount() < criticalAmount(0.006)` 再累加 `(1-amount/criticalAmount)*CRITICAL_DISSIPATION(0.05)`；`fraction=min(0.8,fraction)`；若缩放后 `amount <= MIN_AMOUNT(1e-6)` 或 `<= criticalAmount*0.02`，则移除整个节点并返回完整 `internalEnergy`，否则缩放到 `scale=1-fraction` 并返回 `internal*(1-scale)`；`scaleNode` 保持温度不变。
- 生产 `GasGrid.decayPerTick` 始终为 0（`setDecay` 无生产调用，`GasGrid.java:327-329`）；因此 `GasGrid.tick` 中的衰减缩放不生效，实际配置衰减只在 `FieldState` 的 OPEN body 路径执行。若未来外部调用 `GasGrid.setDecay`，`tick` 内的缩放与 `ventAndPush` 的 `ventBody` 可能对同一节点顺序作用两次，需明确所有权；当前仅记录静态耦合。
- 与 `Seal` 的关系：`SEALED`/`LARGE` 的 body 跳过衰减与边界逸散；`sealOf` 用 `solidForGas`（碰撞满方块/门等状态）扫描，而 `ventBoundary` 的开放面用 `conductance`（含非满方块的空隙）；不同判定口径可能影响哪些 body/面被视为开放，需实机/测试核实，不在本审计修改。
- 这些移除把带电/电离能量一并计入 `HeatLedger.environment` 标量，没有单独的电荷/电离物种环境账；R3 的“开放边界逸散是唯一汇”需要在运行级核对质量/能量双账，本静态审计不证明守恒。

## 6. 节流近似（`throttle_cooling`）

- `gas.json` 仍有 `throttle_cooling: 0.5`；`GasRules` record 与 `STRICT_CODEC` 仍读取 `throttle_cooling`（`GasRules.java:7-26`）。
- `GasGrid.configure(GasRules)`（`GasGrid.java:312-321`）只复制 diffusion/turbulence/entrainment/buoyancy/atmosphereDensity/criticalAmount/ambientPressure/minFreeVolume，**没有**读取/设置 `rules.throttleCooling()`；`GasGrid.setThrottleCooling(double)` 标注 `@Deprecated` 且方法体为空（`:331-333`）。
- 全局检索未发现其他生产代码读取 `rules.throttleCooling()` 或调用 `setThrottleCooling`；旧单测 `GasExperimentTest.throttlingThroughOrificeFlowsAndCools`（`src/test/java/com/agsl/elesora/materialize/gas/GasExperimentTest.java:75-127`）仍设置 `setThrottleCooling(2.0)` 并断言冷却温差 `cooledMin < idealMin - 0.05`，在当前空实现下预计与新基线冲突；按 `docs/GAS-EMERGENCE-HANDOFF.md` §2/§5 与 G-E15，用户授权前不运行、不改断言，且不能声称已有 μJT/等焓节流模型。

## 7. 账本事件汇总（符号收支）

令单节点显热+电离能 `U = C*T + E_ion`，`ΔU` 为气体内部能量变化，`E_env` 为 `HeatLedger.environment`：

| 事件 | 气体侧 | 代码调用 | 环境账变化 | 备注 |
|---|---|---|---|---|
| 温度松弛/冷却或升温（含 `decayPerTick` 若启用） | `U_after - U_before = q` | `GasGrid.tick` 计算 `tickHeatExchange=q`（`GasGrid.java:823-833`）；`FieldState.tick` `addEnvironment(-q)`（`FieldState.java:143`） | `E_env -= q` | `q` 为单标量汇总；`before/after` 非有限或 table null 时跳过；无热源功率扣减/墙体热容；垫片忽略小量。 |
| 等离子电离/复合（无外部加热） | 内部 `C*T` 与 `E_ion` 互换，`U` 保持（clamp 边界除外） | `GasGrid.advancePlasma(...,sourceRate=0)`（`FieldState.java:144-145`）；`PlasmaEvolution.advance` | `plasmaHeat=0`，`addEnvironment(-0)` 无实际变化 | 仅活跃节点；`synthetic` 不电离；最终温度校验 `>0`，无 min/max 钳制；反应用 clamp 可能造成微小不一致。 |
| 外部加热（sourceRate 路径） | `heating = max(0,T_source-T)*rate`；`externalHeat=heating*C`（未在生产启用） | `PlasmaEvolution.advance` `:109-112`；`GasGrid.advancePlasma` 返回 `heat` | `addEnvironment(-heat)`（仅 `FieldState` 路径） | 当前生产 `sourceRate=0`，实际为 0。 |
| 弹射物命中加热气体 | `depositHeat` 按容量加权给 `T += energy/ΣC`，成功应用量 `accepted=energy` | `GasGrid.depositHeat` `:397-452`；`PlasmaInteractions.java:58-61` | `-accepted` | 只加热活跃、路径可见节点；失败/未接受不扣来源能量；不覆盖 `paused`。 |
| 配置质量衰减（OPEN body） | 节点等比例缩放，`T` 不变，移除 `U*(1-scale)` | `FieldState.ventAndPush` → `gas.ventBody`；`FieldState.java:162-163`；`GasGrid.java:1365-1385` | `+removed` | 生产默认 `decay=0`；`GasGrid.decayPerTick` 独立且未启用。 |
| 边界逸散（OPEN body） | `fraction` 缩放或整节点移除，返回移除 `U` | `FieldState.java:165-166`；`GasGrid.ventBoundary`:1387-1437 | `+removed` | `exposure=min(1,open/6)`，`fraction<=0.8`，小量触发临界耗散；`Seal` 为 SEALED/LARGE 跳过。 |
| 节点间扩散/平流/卷吸/重定位 | 部分气体以源温移动，目标按容量混合；`U` 应守恒（正常容量路径） | `GasGrid.diffuse/advect/entrain/move/mergeInto` | 无 | 若容量回退为摩尔加权或非有限温度，可能无账补偿；纯移动无逐节点账本更新；`tickHeatExchange` 不含这些步的分解。 |
| 注气/相变 deposit/液气交换 | 新节点/新增 part 带入给定温度与电离能 | `GasGrid.tryDeposit/tryDistribute/preview`；调用方如 `LiquidPhaseChange`/`FormThermal` | **GasGrid 内无环境账**；由调用方在其流程中记环境/ latent（不在本审计展开） | 不能仅凭 `GasGrid` 断言全系统能量闭合；跨系统交易/保存边界的守恒属强模型范围。 |
| 账本报告 | `HeatLedger.report.gas` 汇总 `inventory()`（活跃+paused） | `HeatLedger.java:60-75` | 读 `HeatLedger.environment` | `table==null` 用 density fallback；`parts.isEmpty()` 用 node density fallback；`environment`/`latent` 随 `elesora_fluids` 持久化；`balanceSensible` 只用于其他转化路径（`HeatLedger.java:102-106`），不进入气体 tick。 |

## 8. 交 H-G3/H-G4/H-G1 的静态缺口与待测项（未改生产）

1. **环境/绝热定义（H-G3）**：气体与 `HeatLedger.environment` 标量交换显热，无真实环境热容/温度反馈；`insulated` 只是把 `ambient_relax=0.02` 乘 `0.15`（仍非零），且探针只检测全边界是否 `#elesora:insulating`，未接入 `EnclosureWallSavedData`/`ThermoSystem` 墙体热容。需强模型明确热边界、环境是否为无限热库、绝热判据与墙体账。
2. **探针预算与缓存造成的间歇近似（H-G3/性能）**：每 tick 仅 2 个新探针、TTL 20 tick，未命中缓存后退回基准率；节点多/缓存过期/`invalidateSeals` 后可能间歇失去隔热折扣；`thermalProbes` 4096 上限清空。仅静态推导，需运行验证规模效应。
3. **局部热场口径（H-G3/H-G1）**：`ambient` 取第一个玩家/共享出生点 biome，而非每节点/biome 局部；`scan` 每 40 tick 仅扫描玩家半径 8 的 `HeatSpec` 方块；`systemHeat` 每 tick 清空；`HeatField` 输出按 0.01 取整；热源不因气体吸热而消耗能量。需定义“局部环境温度/热源影响范围/预算轮转”的玩法合同。
4. **标准温度/常数分叉（H-G1/H-G3）**：`AmbientSampler.STANDARD_TEMPERATURE=293.0`、`thermodynamics.standard_temperature=293.0`、`heat.standard=300.0`、`GasGrid.diffuse` 硬编码 `ambient/300.0`；不同入口基准不一致；需统一规则来源并确认单位（模型单位不标 SI）。
5. **容量无效/`table==null` 的账本缺口（H-G1/H-G3）**：`PlasmaEvolution.specific` 失败返回 `NaN`、table null 时 capacity=0；`GasGrid.tick` 的 `before/after` 有限检查失败会跳过 `tickHeatExchange`；`mergeInto` 回退到摩尔加权温度且无环境补偿；`GasSavedData.load` 未校验 `temperature/density/moles` 有限性，坏存档可污染 `HeatLedger.report`/tick（仅静态观察，未改校验/未测试坏档）。
6. **等离子细节（H-G3）**：`available=(T-HeatRules.min)*C+released` 允许电离消耗显热至模型下限；`available` 不足按比例 `scale`；`ionizedMoles`/`ionizationEnergy` 的 `clamp` 与 `requestedEnergy*scale` 在极端边界可能不严格相等（`:136-147`）；synthetic 不电离；生产 `sourceRate=0` 无外部加热路径。需设计确认能量/温度边界与电离物种环境账。
7. **外部加热/来源能量（H-G3/H-G4）**：`depositHeat` 只加热活跃可见节点，失败/未接受能量不追索来源账；`PlasmaInteractions` 只记 `-accepted`；没有 projectile/绑定热源账的静态出处验证。`depositHeat` 与 `HeatLedger.environment` 的配对是否覆盖所有来源需强模型确认。
8. **衰减/边界汇（H-G3）**：`ventBody` 仅 OPEN body 生效、整节点 `scaleNode` 保持 T；`ventBoundary` 临界耗散与 `exposure` 参数、`Seal`/`conductance` 口径差异；内部 `GasGrid.decayPerTick` 未配置，但若外部启用可能与 `ventBody` 叠加；移除能量统一进 `HeatLedger.environment`，电离能一并进入环境能量，无电荷/电离组分账。上述属开放边界汇定义与守恒验证范围。
9. **验证缺口（待用户授权）**：无运行记录可证明：同节点松弛前后 `U`/`tickHeatExchange` 与环境账闭合、不同热容混合守恒、电离/复合内部能量闭合、`depositHeat` 精确 `energy` 分配、绝热缓存行为、`HeatLedger.report` 在活跃/paused/重载后的闭合、或 `GasExperimentTest` 旧断言的当前结果。所有运行级验收待授权后按 `docs/GAS-EMERGENCE-HANDOFF.md` §5 及 G-E13/G-E15 后续执行；本审计未执行任何测试/游戏。
