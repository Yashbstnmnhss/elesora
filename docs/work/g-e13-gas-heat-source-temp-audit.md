# 普通模型静态审计：G-E13 热交换、节点混合与扩散/平流源温逐行符号核对（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 21a3c02`。本轮未修改生产代码/规则，未添加任何补偿环境账。前置证据：`docs/work/g-e05-gas-thermal-audit.md`、`docs/work/g-e01-gas-state-audit.md`。所有反例均为源码符号推导，未做运行复现。

## 1. 符号与恒等式

| 符号 | 定义 |
|---|---|
| 源节点 `s`，目标节点 `t` | 单格节点；源/目标可能同格（混合前）或不同格（输运），温度分别为 `T_s`、`T_t`。 |
| 物种 `i`，比热 `c_i` | `c_i = specific(table, i)`：真实物种为 `HeatCapacity.of(table, counts, "gas") = mass*phase_gas*(1+energy_scale*energy/atom)`；`synthetic` 为 `density*phase_gas`（`PlasmaEvolution.java:53-83`、`HeatCapacity.java:23-37`）。`c_i` 可能为 `NaN`（真实物种异常/热容非正），`table==null` 时 `capacity(..., table)=0`。 |
| 源/目标热容 | `C_s = Σ_i n_{s,i} c_i`，`C_t = Σ_i n_{t,i} c_i`；对 parts 子集同样按 `C(ΔP)=Σ_i n_{Δ,i} c_i`。 |
| 电离能 | `E_s = Σ_i ε_{s,i}`（`GasParcel.ionizationEnergy`），`E_t` 同理；`GasParcel` 缩放/合并时 `ε` 与 `ionizedMoles` 随 `moles` 线性变化（`GasParcel.java`、`GasGrid.scaleParts` `:260-270`）。 |
| 内能 | `U_s = C_s T_s + E_s`，`U_t = C_t T_t + E_t`；与 `PlasmaEvolution.internalEnergy`（`:85-87`）及 `HeatLedger.report.gas`（`HeatLedger.java:60-75`）一致（正常 table/parts）。 |
| 移动子集 | `ΔP`：`n_{Δ,i} = α_i n_{s,i}`，`C_Δ = Σ n_{Δ,i} c_i`，`E_Δ = Σ ε_{Δ,i}`；`0≤α_i≤1`。 |
| 环境账 | `E_env`：`HeatLedger.environment` 标量；`FieldState.tick` 是气体显热/等离子与 `E_env` 的主要接线点。 |

单节点正常恒等式：`U = C*T + E`；混合正常路径 `U_after = U_s + U_t`；输运正常路径 `U_s' + U_t' = U_s + U_t`（见 §3）。

## 2. 逐行路径核对

### 2.1 `FieldState.tick` 总编排（`FieldState.java:126-152`）

| 行 | 动作 | 热/账影响 |
|---|---|---|
| `:128` | `ambient = AmbientSampler.sample(level, anchor())` | 每 tick 以首个玩家/出生点为 anchor 重采环境温度（全局单值，进入 `heat.temperatureAt` 的 `ambient`）。 |
| `:129-132` | 每 40 tick `scan()` 清空并扫描玩家半径 8 的 `HeatSpec` | 只读热场源；不改气体；扫描范围外热源消失。 |
| `:133-136` | 配置 gas、刷新可用性、`displaceBlockedGas()` | `displaceBlockedGas` 在 `gas.tick` 之前调用 `relocate`（§2.8），可能发生节点混合。 |
| `:137-139` | `thermalBudget=2; prepareThermalProbes(); thermalBudget=0;` | 预探测最多 2 个节点的隔热状态并写 20 tick 缓存；之后 tick 中未命中缓存的节点不探测。 |
| `:140-142` | `gas.tick(ambient.temperature(), conductance, freeVolume, node->temperatureAt(center), gasRelaxation)` | 见 §2.2–§2.7；温度松弛 + 输运 + 混合。 |
| `:143` | `HeatLedger.addEnvironment(level, -gas.tickHeatExchange())` | **唯一**对气体 `tick` 整体热变化的显式环境入账；见 §2.2。 |
| `:144-146` | `advancePlasma(table, node->temperatureAt(center), 0.0)`；`addEnvironment(-plasmaHeat)` | 见 §2.10；生产 `sourceRate=0`，`plasmaHeat=0`。 |
| `:147` | `ventAndPush()` | 见 §2.12；OPEN body 衰减/边界移除时 `addEnvironment(+removed)`。 |
| `:151` | `systemHeat.clear()` | `systemHeat` 每 tick 清空，不持久化。 |

### 2.2 温度松弛与 `tickHeatExchange`（`GasGrid.java:791-850`）

- 每个活跃节点（`nodes`，不含 `paused`）：
  - `scale = 1 - decayPerTick`（生产 `decayPerTick=0`，`setDecay` 无生产调用）；`amount' = amount*scale`；`parts' = scaleParts(parts, scale)`（`:807-816`）。
  - `T_loc = temperatureAt(node 中心)`；`rate = clamp(gasRelaxation(node),0,1)`；`T_next = T + (T_loc - T)*rate`（`:817-822`）；若 `T_loc` 非有限/≤0 则 `T_next=T`。
  - `before = U(node)`；`after = C(parts')*T_next + E(parts')`（`:823-833`）；仅当 `before`、`after` 均有限时 `tickHeatExchange += after - before`。
  - `mergeInto(next, x,y,z, amount', T_next, parts', ambient)`（`:834-835`）；对已有 `next` 同 key 才走混合（新 `next` 初始空，正常单节点无混合）。
- 随后 `diffuse` 遍历原 `nodes` 写入 `next`（`:837-839`）；`nodes = next`（`:840-841`）；`advect`（`:842`）、`entrain`（`:843`）。
- 源温/目标温/转移热容：此步“源”是局部热场 `T_loc`（`heat` + `systemHeat`，由 `FieldState.temperatureAt` 决定，`HeatField.temperatureAt` 取整 0.01），目标温是节点 `T`，转移热容 `C(parts')`；`E_env += -(after-before) = before-after`。
- 无真实热源热容/墙体温度反馈；`T_loc` 是只读势函数。若 `table==null` 或 `C` 为 `NaN`，`before/after` 非有限，温度仍改变（`:820-822`）但 `tickHeatExchange` 不记录（反例 CE-2）。

### 2.3 节点混合 `mergeInto`（`GasGrid.java:85-122`）

- 合并 `existing.parts()` 与传入 `parts`（`mergeParcel` 将同 `GasSubstance` 的 `moles/volume/ionized/ionizationEnergy` 相加，`:80-83`）；`total = Σ merged.moles()`（`:100-105`）；`normalizeVolume` 只重算 `volume = moles/total`，保持 `moles/ionized/ionizationEnergy`（`:124-137`）。
- 温度：
  - `C1 = capacity(existing, table)`；`C2 = capacity(parts_incoming, table)`（`:110-112`）。
  - 若 `C1,C2` 有限且 >0：`T_mix = (T1*C1 + T2*C2)/(C1+C2)`（`:114-115`）。
  - 否则：`T_mix = (T1*amount1 + T2*amount2)/(amount1+amount2)`（`:116-119`）。
- 初始源温/目标温：传入调用者给的 `temperature`（`T2`）与 `existing.temperature()`（`T1`）；转移热容 `C2`（传入 `parts`）与目标 `C1`；电离能 `E_ion = E1 + E2` 直接相加；环境账：**无**调用。
- 正常容量路径下 `T_mix* (C1+C2) + E1+E2 = (C1 T1+E1)+(C2 T2+E2)`，显热与电离能守恒；`ambient` 参数在 `mergeInto` 内未使用。
- 回退路径（`table==null` 或任一 `C` 为 `NaN`/≤0）使用摩尔加权，不同比热时显热不守恒且无环境账（反例 CE-1）。

### 2.4 输运原子操作 `move` / `subtract`（`GasGrid.java:1014-1046` / `49-78`）

- `move(next, source, targetPos, requested, ambient)`：
  - 拒绝条件：目标 `unavailable.blocked` 或 `paused`、`target == source`、目标为空且 `next.size() >= budget`、源温非有限（`:1017-1020`）；失败直接返回，无部分写入。
  - 对每个请求 part：`n = min(available.moles(), requested.moles())`；校验浮点 add/sub 一致性（`:1033-1037`）；`accepted.put(species, available.scale(n/available.moles()))`（`:1038`）。`GasParcel.scale` 同时缩放 `moles/volume/ionizedMoles/ionizationEnergy`。
  - `mergeInto(next, x,y,z, amount, source.temperature(), accepted, ambient)`（`:1044`）→ 目标混合（§2.3）。
  - `subtract(next, source, accepted)`（`:1045`）：逐 part `moles'=moles-taken`、`volume'=volume-taken.volume`、`ionized'=max(0, ionized-taken)`、`energy'=max(0, energy-taken)`（`:56-59`）；保留 `source.temperature()` 不变（`:76-77`）；`normalizeVolume` 重算份额（`:77`）。
- 源温/目标温：初始源温 `T_s = source.temperature()`，目标温 `T_t = target.temperature()`（若无目标则为新建节点直接 `T_s`）；转移热容 `C_Δ = capacity(accepted, table)`；电离能 `E_Δ = Σ accepted.ionizationEnergy`；环境账无。
- 正常容量路径收支：
  - 源：`C_s' = C_s - C_Δ`，`T_s' = T_s`，`E_s' = E_s - E_Δ` ⇒ `U_s' = U_s - (C_Δ T_s + E_Δ)`。
  - 目标：`C_t' = C_t + C_Δ`，`E_t' = E_t + E_Δ`，`T_t' = (C_t T_t + C_Δ T_s)/(C_t+C_Δ)` ⇒ `U_t' = U_t + (C_Δ T_s + E_Δ)`。
  - 合计 `U_s' + U_t' = U_s + U_t`；无环境账是正确的（内部转移）。
- 注意：`move` 的 `ambient` 参数未使用；若目标混合走回退路径，仍假定上述守恒（反例 CE-1）。

### 2.5 扩散 `diffuse`（`GasGrid.java:1057-1132`）

- 仅对 `node.temperature()>0 && finite` 的活跃源节点执行（`:1058-1060`）。
- 对六方向计算 `conductance`；源/目标压力 `pressureOf`；`bulk = max(0, sourcePressure-ambientPressure && targetPressure<sourcePressure ? ... : 0) * conductance`（`:1072-1078`）。
- 每 species：
  - 等效摩尔：`equivalentMoles = targetParcel.moles * target.temperature()/node.temperature() * sourceVolume/targetVolume`（`target==null` 时为 0，`:1090-1093`）。
  - `partMove = max(0, parcel.moles - equivalentMoles) * diffusion * 0.5 * conductance * mobility * thermal`（`:1094-1095`，`thermal = pow(clamp(ambient/300,0.4,2.0),1.5)` `:1079`）`+ parcel.moles*turbulence*conductance`（`:1096`）`+ parcel.moles/node.amount*bulk`（`:1097-1099`）。
  - 按 `parcel.scale(partMove/parcel.moles())` 放入 `moved` 并累计 `movedAmount`（`:1100-1104`）；低于阈值/超预算 `limit = amount - min(MIN_AMOUNT, amount/6)` 时裁剪（`:1106-1123`）。
- 对 `next` 中的当前源调用 `move(next, source, tx,ty,tz, moved, ambient)`（`:1127-1129`）。
- **源温**：始终是 `move` 传入的 `source.temperature()`（即 `node.temperature()` 或同 tick 中已混合的 `next` 源温）；**目标温只用于 `equivalentMoles` 计算移动量，不用于携带温度**；转移热容/电离能由 `moved` 子集决定；环境账无。正常路径守恒见 §2.4。
- 静态注意：`thermal` 使用硬编码 `300`；`turbulence`/`bulk` 无论目标分压高低均随源温输运（模型设计，不是热账错误）；源 `node` 取自原 `nodes` 快照而写入 `next`，同 tick 多方向连续移动通过 `next` 扣减源，能量守恒依赖 §2.3/§2.4。
- 若 `source.temperature()` 在 §2.3 混合后为原始目标/源混合温，则后续方向携带该混合温；这仍是同一节点当前内能对应的温度，正常路径无额外源/汇。

### 2.6 平流 `advect`（`GasGrid.java:928-1012`）

- 遍历 `nodes`（原快照）：`pressure = pressureOf(node)`；`forceY = (atmosphereDensity - effectiveDensity(node))*buoyancy*BUOYANCY_ACCEL`；六方向 `gradient = pressure > ambientPressure ? (pressure - neighborPressure)*conductance*PRESSURE_ACCEL : 0`（`:934-955`）。
- 速度更新 `velocity = (velocity + force)*VELOCITY_DRAG`、限幅 `MAX_VELOCITY`（`:957-968`）；若速度>阈值，按三轴 budget `min(0.30, speed*0.6)` 逐轴移动原子 `moved = node.amount * budget * abs(component)/total * conductance`（`:977-995`），裁剪到 `source.amount - MIN_AMOUNT`（`:1000`），`parts = scaleParts(source.parts(), moved/source.amount())`（`:1004-1005`），`move(next, source, target, parts, ambient)`（`:1006`）。
- 源温/目标温：`move` 用 `source.temperature()`；目标混合按 §2.3；电离能按 `parts` 缩放/合并；环境账无。`pressure`/`neighborPressure` 用原 `nodes` 快照，`source = next.get(key)` 为当前 `next` 状态（可能含本 tick 其他节点先移入的混合气）。
- 静态注意：逐轴连续移动使用 `node.amount()`（原快照）计算名义 `moved`，实际由 `source = next.get` 当前量按比例缩放，仍经 `move` 守恒；无热账。

### 2.7 卷吸 `entrain`（`GasGrid.java:856-922`）

- 只处理 `velocities` 存在且 `|velocity[1]| >= 0.005` 的节点；`share = min(0.25, entrainment*rise)`，`budget = node.amount()*share`（`:862-872`）；统计侧向相邻 `conductance>0` 且目标不满足 `target.amount >= node.amount*0.7` 的开放面数 `open`；`perFace = budget/open`（`:876-894`）。
- 每开放面：`source = next.get(key)`；`moved = min(perFace*conductance, source.amount - MIN_AMOUNT)`；`parts = scaleParts(source.parts(), moved/source.amount())`；`move(next, source, tx,y,tz, parts, ambient)`（`:895-917`）。
- 源温仍为 `source.temperature()`，目标混合/电离/环境同 §2.4；`source` 可能已被前一面扣减，下一面按当前 `source.parts()` 缩放，正常路径守恒；无环境账。

### 2.8 `relocate` 与障碍位移（`GasGrid.java:1302-1314`；`FieldState.java:333-349`）

- `FieldState.displaceBlockedGas` 在 `gas.tick` 前遍历活跃节点，若所在格变为 `solidForGas`，找六方向第一个非 solid 目标调用 `gas.relocate`。
- `relocate` 拒绝目标 `unavailable` 或 `paused`；从 `nodes` 移除源节点，调用 `mergeInto(nodes, tx,ty,tz, node.amount(), node.temperature(), node.parts(), node.temperature())`（`:1312-1313`）。
- 源温=目标传入温=`node.temperature()`；若目标已有节点则触发混合（§2.3），转移热容/电离能=整个节点；环境账无。由于发生在 `gas.tick` 之前，且 `tickHeatExchange` 在 `gas.tick` 内重置（`:793`），若 `mergeInto` 回退路径造成能量差，该差额不会被 `tickHeatExchange`/环境账看到（反例 CE-1 的一个触发场景）。

### 2.9 注气与合并 `inject` / `tryDeposit` / `preview`（`GasGrid.java:517-541, 567-606`）

- `inject(substance, x,y,z, amount, temperature)` → `tryDeposit(floor...)` → `preview`。
- `preview` 校验 `amount>0&&finite`、`temperature>0&&finite`、`committingSource`/paused/unavailable/budget 等；若目标已有节点 `prior`，以 `parts`（新气体 `GasParcel(amount,1.0)`）调 `mergeInto` 混合（`:575-590`），返回混合候选；`tryDeposit` 仅在 `consume` 成功后将候选写入 `nodes`（`:526-541`）。
- 源温=`temperature`（调用者给定，非热场）；目标温=`prior.temperature()`；转移热容=`capacity(parts, table)`；电离能=新气体 parcel 的电离能（`inject` 的基础构造默认 `GasParcel` 电离为 0，见 `GasParcel`）；环境账无。正常容量路径守恒，回退路径见 CE-1；外部来源能量（谁提供了注入气体的显热/电离能）不在 GasGrid 内记账（由调用者/相变/液气流程负责，跨系统审计另列）。

### 2.10 等离子/电离 `advancePlasma` + `PlasmaEvolution.advance`

- `FieldState.tick:144-145` 以 `sourceRate=0.0`、`sourceTemp=node->temperatureAt(center)` 调用 `GasGrid.advancePlasma`；`GasGrid` 遍历活跃节点（不含 paused），按身份 key 排序后调用 `PlasmaEvolution.advance`（`PlasmaEvolution.java:97-156`）。
- 初始源温 `T_source = temperatureAt(center)`，目标温 `T_node = node.temperature()`；`heating = max(0,T_source-T_node)*sourceRate`，`externalHeat = heating*C`（`:109-112`）；生产 `sourceRate=0 ⇒ heating=0, externalHeat=0`。
- 转移热容 `C = capacity(node, table)`；电离能变化 `ΔE_ion = Σ_i (added_i*energyPerMole - released_i)`，其中 `added_i = ionize_i*scale`，`released_i = ε_i*(recombine_i/ionized_i)`；`requestedEnergy=Σ ionize_i*energyPerMole`，`releasedEnergy=Σ released_i`，`scale = min(1, available/requestedEnergy)`（`available=max(0,(T-HeatRules.min)*C)+releasedEnergy`，`:127-138`）；最终温度 `T' = temperature + (releasedEnergy - requestedEnergy*scale)/C`（`:147`）。
- 环境账：`GasGrid.advancePlasma` 返回 `Σ externalHeat`；`FieldState` 调 `addEnvironment(-plasmaHeat)`（`:146`）。生产路径 `plasmaHeat=0`；若外部启用 `sourceRate>0`，则加热项 `externalHeat` 由环境账扣减，内部电离/复合相抵（正常规则边界内）。
- 源温只参与可选外部加热；生产真正改变温度的是内部 `released - requested` 项；`synthetic` 不参加电离目标（`target=0`，`:121-126`）；`finalTemperature>0` 才提交，否则整个节点保持原样返回（`:148-150`）；无 `min/max` 钳制。反例/缺口见 §4 CE-6（边界与诊断）与 G-E05 审计。

### 2.11 弹射物加热 `depositHeat` + `PlasmaInteractions`

- `GasGrid.depositHeat`（`:401-452`）：校验 `energy>0&&finite`、`0<radius<=32`、`accepts!=null`；收集半径内活跃 `nodes` 且 `accepts` 通过、`capacity>0&&finite` 的节点，`total=ΣC`；`rise=energy/total`；对每节点 `T'=T+rise`，校验有限且 `>T`，累计 `applied += C*(T'-T)`；要求 `|applied-energy|<=energy*1e-9` 才提交全部 staged，否则返回 0；成功返回 `applied`。
- 初始源温：无（直接给能量 `energy`）；目标温各节点 `T`；转移热容 `C_node`；电离能不变；结果温 `T+energy/C_total`；`PlasmaInteractions.java:58-61` 调 `HeatLedger.addEnvironment(level, -accepted)`。
- 若 `paused`/未加载/`accepts` 拒绝导致无节点，返回 0 且环境账 `-0` 无变化；来源能量（弹射物/绑定装置）未在气体账本中扣减；`accepts` 由 `clearPath` 生成，拒绝不透明节点；静态缺口见 §4 CE-4。

### 2.12 衰减/边界汇 `ventAndPush` / `ventBody` / `ventBoundary`

- `FieldState.ventAndPush`（`:154-171`）仅对 OPEN body（`sealOf` 基于 `solidForGas` 封闭扫描）且 `boundaryVent||decay>0`：
  - `decay = FieldManager.particleDecay()`（配置默认 0.0）若 >0：`removed = gas.ventBody(body, decay)`，`HeatLedger.addEnvironment(+removed)`。
  - `rules.boundaryVent`：`removed = gas.ventBoundary(body, 0.003, conductance)`，`HeatLedger.addEnvironment(+removed)`。
- `ventBody`（`:1365-1385`）：`scale=1-min(0.5,fraction)`；对每当前节点 `internal=U(current)`；`internal` 非有限则 `continue`（**不缩放**）；`removed += internal*(1-scale)`；`scaleNode` 按 `scale` 缩放 `parts`（`moles/volume/ionized/ionizationEnergy` 同步乘 scale），温度不变（`scaleNode`:249-258、`scaleParts`:260-270）。
- `ventBoundary`（`:1387-1437`）：对节点统计六方向 `conductance>0` 且目标格无活跃节点的 `open` 面和；`exposure=min(1,open/6)`；`fraction=rate*exposure`；若 `amount<criticalAmount` 加 `(1-amount/criticalAmount)*CRITICAL_DISSIPATION`；`fraction=min(0.8,fraction)`；`internal` 非有限则 `continue`；若 `amount*scale <= MIN_AMOUNT` 或 `<= criticalAmount*0.02`，`removed += internal` 并移除节点；否则 `removed += internal*(1-scale)` 并缩放节点。温度始终不变。
- 初始源温=`node.temperature()`；目标为环境账（无目标温）；转移热容 `(1-scale)*C`；电离能 `(1-scale)*E_ion`；结果温不变；`E_env += removed`（显热+电离能合计，无单独电荷/电离账）。若 `internal` 非有限（table 空/NaN），汇被跳过，质量/能量保留在气体（反例 CE-5，未修改）。

## 3. 符号收支汇总表（正常容量路径）

| 操作 | 初始源温 | 目标温 | 转移热容 | 电离能 | 结果温 | 环境账 `ΔE_env` | 守恒/备注 |
|---|---|---|---|---|---|---|---|
| 温度松弛 `GasGrid.tick:791-850` | `T_loc`（热场+系统热，0.01取整） | `T_t` | `C(parts')` | 随 `decayPerTick` 缩放（生产 0，不变） | `T_t + rate*(T_loc-T_t)` | `-(after-before)` = `before-after` | 正常容量有限时气体+环境总和不变；仅对活跃节点、单个汇总标量；table/NaN 时跳过账。 |
| 节点混合 `mergeInto:85-122` | 传入 `T_2`（输运源温/注入温） | 既有 `T_1` | `C_2` | `E_1+E_2` 直接相加 | `(C1*T1+C2*T2)/(C1+C2)`，否则摩尔加权 | 无 | 正常容量路径守恒；摩尔回退不守恒（CE-1）。 |
| 原子移动 `move/subtract:1014-1046/49-78` | `T_s` | `T_t` | `C_Δ` | `E_Δ` 随 parts 缩放/扣减 | 源保持 `T_s`；目标按 §2.3 混合 | 无 | 正常路径 `U_s+U_t` 不变（§2.4 代数）。 |
| 扩散 `diffuse:1057-1132` | `source.temperature()` | 目标用于 `equivalentMoles` 及混合 `T_t` | `C(moved)` | `E(moved)` | 由 `move` 决定 | 无 | 传输量由等效分压/湍流/bulk 决定，非携带目标温；正常守恒。 |
| 平流 `advect:928-1012` | `source.temperature()`（`next` 当前） | 目标 `T_t` | `C(moved轴)` | `E(moved轴)` | 由 `move` 决定 | 无 | 力/速度用旧 `nodes` 快照；逐轴移动正常守恒。 |
| 卷吸 `entrain:856-922` | `source.temperature()` | 目标 `T_t` | `C(moved)` | `E(moved)` | 由 `move` 决定 | 无 | 横向预算份额；正常守恒。 |
| 障碍位移 `relocate:1302-1314` | `node.temperature()` | 目标 `T_t`（若有） | 整节点 `C_node` | 整节点 `E_node` | 按 §2.3 混合或新建 | 无 | 在 `gas.tick` 前发生；回退异常不进入 `tickHeatExchange`。 |
| 注气 `tryDeposit/preview:526-606` | 调用者 `temperature` | 既有 `T_t` | 新气体 `C_new` | 新 gas parcel 电离能（基础 0） | 按 §2.3 混合 | 无（GasGrid 内） | 调用者/相变需自记来源能量；回退见 CE-1。 |
| 等离子内部 `PlasmaEvolution.advance:97-156` | `T_source` 仅加热项（生产 `sourceRate=0`） | `T_node` | `C` | `ΔE_ion = requested*scale - released` | `T + (released - requested*scale)/C` | 生产 0；外部加热时为 `-externalHeat` | 内部 `C*T+E_ion` 相抵；`available` 下限 `HeatRules.min`；无 min/max 温度钳制/电离环境账。 |
| 弹射物加热 `depositHeat:401-452` | 无（`energy` 输入） | 各接受节点 `T` | 各 `C_node` | 不变 | `T + energy/ΣC_accept` | `-accepted`（`PlasmaInteractions:58-61`） | 只活跃/可见节点；无接受则无账；来源能量未记。 |
| 配置衰减 `ventBody:1365-1385` | `T_node` | 无（环境） | `(1-scale)*C` | `(1-scale)*E_ion` | 保持 `T_node` | `+removed=internal*(1-scale)` | OPEN body；默认 `decay=0`；`internal` 非有限则跳过。 |
| 边界逸散 `ventBoundary:1387-1437` | `T_node` | 无（环境） | `(1-scale)*C` 或全部 | `(1-scale)*E_ion` 或全部 | 保持 `T_node` | `+removed` | OPEN body；`fraction` 含临界耗散、上限 0.8；非有限跳过。 |

## 4. 反例与符号推导（不添加补偿环境账）

以下反例仅用于交给强模型/H-G3 裁决；不在本切片修改代码或向 `HeatLedger` 注入补偿项。

### CE-1 混合回退路径的显热不守恒（`mergeInto:110-119`）

取同格混合两个部分的显式符号：既有物种 `A`、新入物种 `B`，摩尔量 `n_A,n_B`，每摩尔热容 `c_A≠c_B`，温度 `T_A≠T_B`；设 `C_A=n_A c_A`，`C_B=n_B c_B`。

- 正常容量路径应为：
  - `T_cap = (n_A c_A T_A + n_B c_B T_B)/(n_A c_A+n_B c_B)`
  - `U_cap_after = (n_A c_A+n_B c_B) T_cap = U_before`。
- 回退路径（`table==null` 使 `capacity(...,table)=0`，或任一 `capacity` 为 `NaN`/≤0）：
  - `T_mol = (n_A T_A + n_B T_B)/(n_A+n_B)`
  - `U_mol_after = (n_A c_A+n_B c_B) T_mol`
  - `ΔU = U_mol_after - (n_A c_A T_A + n_B c_B T_B) = [n_A n_B (c_A - c_B)(T_B - T_A)] / (n_A+n_B)`。
- 只要 `c_A≠c_B` 且 `T_A≠T_B` 则 `ΔU≠0`；`mergeInto` 无 `HeatLedger.addEnvironment`，`relocate`/`inject` 又可在 `gas.tick` 前或独立于 `tickHeatExchange` 发生；结果是 `HeatLedger.report` 中 `gas` 项变化而 `environment` 项无对应反向变化，账本总和改变。
- 触发场景：`ElementTableHolder.get()==null` 时进行合成气体注入/混合/relocate（`PlasmaEvolution.capacity` 直接返回 0）；或真实物种 `HeatCapacity.of` 抛异常/非正导致 `specific` 返回 `NaN`（`PlasmaEvolution.java:70-77`）。需 H-G1/H-G3 决定“无效容量时拒绝混合/保留分离/如何记账”，本轮不擅自补偿。

### CE-2 温度松弛改变温度但 `tickHeatExchange` 跳过环境账（`GasGrid.java:820-833`）

设某活跃节点热容 `C>0`，温度 `T`，`T_loc` 与 `rate>0`；若 `ElementTableHolder.get()==null`（`before=ionizationEnergy(node)`、`after=ionizationEnergy(parts')`，温度不计入）或 `capacity(parts')` 为 `NaN`（`before/after` 非有限）：

- 温度仍按 `:820-822` 变为 `T' = T + rate*(T_loc-T)`；`tickHeatExchange` 不累加（或只累计电离项），`FieldState.tick:143` 的 `addEnvironment` 无对应显热项。
- 预期显热变化 `ΔU_sensible = C*(T'-T) = C*rate*(T_loc-T)`（`C` 按 `HeatLedger.report` 的 density fallback 或正常容量）；`gas` 账面变化而 `environment` 无反向变化，账本总和不闭合。
- 该场景不只在坏存档；在数据包加载顺序/table 暂缺窗口调用 `FieldState.tick` 即可出现（具体运行条件待授权验证）。

### CE-3 单标量 `tickHeatExchange` 的净额抵消（逐节点不可追溯）

`GasGrid.tick` 仅维护一个 `double tickHeatExchange`（`:793,831`），对两个活跃节点 `1,2` 若分别有 `q_1>0`（升温），`q_2=-q_1`（等量降温），则 `tickHeatExchange=0`，`FieldState.tick:143` 的 `addEnvironment(0)` 实际不做任何记录（`HeatLedger.addEnvironment` 对 `|delta|<=1e-9` 直接返回，`:93-96`），但两个节点各自与环境发生了 `q_1` 的热交换。账本总量看似闭合，逐节点/逐步骤的环境热交换证据被抵消；R3“每步可追溯”需要按节点/方向的诊断或分项记录（属强模型/诊断设计，本轮未加日志或改账）。

### CE-4 `depositHeat` 未接受能量/来源能量无账

`PlasmaInteractions.impact` 计算弹射物能量 `E_source`，调用 `depositHeat` 返回 `accepted∈[0,E_source]`，然后只做 `HeatLedger.addEnvironment(-accepted)`（`PlasmaInteractions.java:58-61`）。若半径内无活跃节点或 `accepts`（`clearPath`）全部拒绝/部分拒绝，`accepted` 为 0（或小于 `E_source`）：

- 气体账本无变化，环境账 `-accepted`（部分接受时正好抵消气体增加），但 `E_source - accepted` 既未进入气体也未进入任何账本；若弹射物/来源能量本身不在 `HeatLedger.report` 的其他项（`cells/reservoirs/solids/items` 不包含弹射物能量），账本没有体现该能量去向。
- `depositHeat` 还会跳过 `paused`（未加载节点），`clearPath` 用 `getChunkNow`/射线可见性过滤；属于外部来源能量合同缺口，需 H-G3/H-G4 设计来源账，不应在气体端补环境项假装守恒。

### CE-5 容量不可得导致汇（vent/decay）被跳过

`ventBody:1377-1380` 与 `ventBoundary:1422-1424` 在 `PlasmaEvolution.internalEnergy(current, ElementTableHolder.get())` 非有限时 `continue`，不缩放/不移除节点。与 `HeatLedger.report` 在 `table==null` 时使用 density fallback 计算 gas 项、以及生产 `FieldManager.particleDecay` 仅在 OPEN body 应用的组合下：

- 配置衰减/边界逸散在 `table==null` 或 `capacity=NaN` 时对相应节点不起作用，节点质量/能量保留；不是“凭空产生/消失”，但与“开放边界是唯一汇”的预期行为不一致，且没有 WARN/诊断计数；需在 H-G3/G-E21 确认加载顺序/容错合同，本轮不修改。

### CE-6 等离子边界温度与截断（补充缺口，非账本补偿项）

- `PlasmaEvolution.advance` 的可用热为 `available = max(0,(T-HeatRules.min)*C)+releasedEnergy`（`:136-137`），仅允许把显热用至 `HeatRules.min`；最终温度只校验 `>0` 且不应用 `HeatRules.clamp(min,max)`（`:147-150`）；若 `requestedEnergy` 被 `scale` 截断后仍满足代数相抵，内部 `C*T+E_ion` 不变；但 `HeatRules` 的温度上下界与 `available` 组合属于模型语义，需 H-G3/H-G1 确认（不属“补环境账”能解决的问题）。
- `finalTemperature` 非有限/≤0 时整个节点变更丢弃并返回原节点（`:148-150`），不会部分提交；该保护本身避免账本半写。

## 5. 结论与移交

- 正常容量且 `table` 可用的路径中，`move/subtract/mergeInto` 的显热与电离能守恒成立（§2.4 代数），`diffuse/advect/entrain/relocate` 均经 `move` 携带源温并由目标热容混合；环境账不参与内部输运是正确的；`ventBody/ventBoundary` 的移除能量与 `addEnvironment(+removed)` 符号一致；松弛/等离子/外部加热的符号与 `HeatLedger.addEnvironment` 接线在 `FieldState.tick` 明确。
- 仍存在 CE-1/CE-2/CE-3/CE-4/CE-5 等静态反例/缺口，属于热容无效/表缺失容错、逐节点可追溯性、外部来源能量账与边界汇前置条件；按 G-E13 要求只记录并移交 H-G3/H-G4/H-G1，**未添加补偿环境账**，未改生产代码、测试或数据，未运行任何验证。待用户授权后可按 G-E05/G-E09 验收案与 H-G3/H-G1 合同补运行证据。
