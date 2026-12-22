# 普通模型静态审计：G-E01 气体状态、规则、持久化与生产调用者（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md`/`docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行测试、GameTest、smoke 或客户端。基线 `HEAD a50db37`。不把静态调用表写成已验证物理/守恒结论。

## 1. 状态与身份/单位

| 项目 | 实际代码位置与含义 |
|---|---|
| 运行期所有者 | `container/FieldState.java:44` 持有 `private final GasGrid gas = new GasGrid()`；`FieldManager.state(ServerLevel)` 按维度 `ResourceKey<Level>` 缓存 `FieldState`（`FieldManager.java:16,39-41`）。 |
| 活跃节点 | `GasGrid.java:33` `Map<Long, Node> nodes = new TreeMap<>()`，key 为 `key(x,y,z)` 位置整数；`GasGrid.Node` 保存 `x,y,z, amount, temperature, color, density, parts`。`paused` 保存未加载/不可用快照。 |
| 节点数量与组成 | `Node.amount` 是各 part `moles` 之和；`parts` 是 `Map<GasSubstance, GasParcel>`，按完整 `GasSubstance`（含 `SpeciesIdentity` 计数/结构哈希，以及 formula/color/density 展示视图）分开，不按颜色合并。`GasParcel` 含 `moles`、`volume`、`ionizedMoles`、`ionizationEnergy`；`normalizeVolume` 将 `volume` 设为 `moles / total`（为节点内份额，不是 m³；节点自由体积由 `GasGrid.volumeAt`/`freeVolumeAt` 与 `GasRules.minFreeVolume` 处理）。 |
| 派生量与单位 | `GasGrid.partialPressure(parcel,temperature,volume)` = `moles * temperature * gasConstant / max(minFreeVolume, volume)`；`pressure(amount,temperature)` 同样使用 `idealPressure(...,1.0)`；温度使用 K 模型量，`ThermoHolder.get().gasConstant()` 来自热规则。未发现持久 `pressure` 字段。 |
| 汇总接口区分 | `pressuresBySpecies` 返回逐 `GasSubstance` 的局部压力和（半径内节点相加）；`neutralPressuresBySpecies` 仅中性分压；`partialPressure(...String formula...)` 按显示式子匹配；`dominantFormula`/`speciesAt` 也是式子/显示聚合；不把半径内不同节点的聚合称为单点总压（仪表使用 `PressureGaugeBlockEntity` 的 `nodeAt` 单节点路径，见 §4）。 |
| 颜色/密度 | `Node.color`/`density` 由 `blendedColor`/`blendedDensity` 从各 part 汇总，是显示视图；`GasSubstance.synthetic` 的空 identity 用于合成/调试气体，不用于推断化学身份。 |

## 2. 规则与配置

- `materialize/gas/engine/GasRules.java` 定义数据包规则字段：`ambient_pressure`、`diffusion`、`turbulence`、`entrainment`、`buoyancy`、`atmosphere_density`、`critical_amount`、`boundary_vent_rate`、`throttle_cooling`、`min_free_volume`、`boundary_vent`、`plasma{transition_width, ionization_rate, recombination_rate, energy_per_mole}`。
- 当前 `data/elesora/rules/gas.json`：`ambient_pressure=1.0`、`diffusion=0.05`、`turbulence=0.004`、`entrainment=0.8`、`buoyancy=0.6`、`atmosphere_density=0.5`、`critical_amount=0.006`、`boundary_vent_rate=0.003`、`throttle_cooling=0.5`、`min_free_volume=0.02`、`boundary_vent=true`、`plasma=(600,0.05,0.08,10000)`。
- `GasRulesHolder` 是静态当前规则 holder；`FieldState.tick` 每次调用 `gas.configure(GasRulesHolder.get())`、`gas.setBudget(FieldManager.particleBudget())`、`gas.refreshAvailability(this::unavailable)`，再执行 `tick/displace/thermal/plasma/vent/render`（`FieldState.java:134-178`）。
- 交接文档明确：旧 `throttle_cooling` 字段仅保留读取兼容、当前不再生效；本节不把该字段调用写成已实现节流模型。

## 3. 持久化位置与生命周期

- `GasSavedData`（`materialize/gas/engine/GasSavedData.java`）是气体维度快照：`nodes` 是 `List<GasGrid.Node>`；`save` 写 `x,y,z,amount,temperature,color,density`，每个 part 写 `moles,volume,ionized,ionization_energy,formula,color,density` 及 `SpeciesIdentity`（counts/structure_hash）。
- `load` 对电离字段做存在性/类型/有限性/非负/`ionized<=moles`/零值配对校验；无 `parts` 的旧节点回退为单个 synthetic part（使用 `amount`、颜色、密度）。
- `FluidCheckpoint`（`materialize/FluidCheckpoint.java`）将 `GasSavedData` 作为 `gas` 子段保存到 `elesora_fluids` 维度 `<level>/data/elesora_fluids.dat`（version 2）；`load`/`migrateVersionOne` 读取 `gas` 段，旧 `elesora_gas`/`elesora_liquid` 等由 `get(level)` 的旧档迁移入口读取。`isDirty` 合并 `gas.needsSnapshot()`。
- `FieldState` 构造时先 `gas.refreshAvailability(this::unavailable)`，再 `GasSavedData.get(level).bind(gas)`；`bind` → `applyTo` → `GasGrid.load(nodes)`，`load` 将 `node.amount > 0 && finite` 的节点按 `unavailable.blocked` 分入活跃或 `paused`。`FieldState.tick` 中每 tick `refreshAvailability` 并运行 `gas.tick(...)`；`FieldManager.saveAll` 只 `GasSavedData.get(level).setDirty()`。
- 静态边界：这是维度级 `GasSavedData` 快照与区块/液体实体/玩家文件分离的机制；不证明跨文件原子提交、真实断电顺序或区块级确认。`GasGrid.clear()` 清空 `nodes/paused/velocities`，`volumes` 缓存未在同一语句清除（静态观察，未改生产）。

## 4. 生产调用者与孤立/只读入口

- 写入/接收：
  - `FieldState.inject`/`FieldManager.vent`/`injectGas` → `GasGrid.inject` → `tryDeposit`（`GasGrid.java:497-525`）；`preview` 校验非有限/非正数量、温度、预算与不可用/暂停节点，`tryDeposit` 先预览、再执行 `consume` 回调、最后写入 `nodes`（失败不写）。
  - `FieldState.collectGas`/`FieldManager.absorbGas*`/`gasPartialPressure`/`gasSpeciesAt` → `GasGrid.absorb*`（含 `absorbExact`、`absorbIdentityExact` 精确身份路径）。
  - `LiquidPhaseChange.deposit`（`LiquidPhaseChange.java:68-78`）把液→气批次写入 `FieldManager.state(level).gasGrid().tryDeposit(...)`；`FormThermal` 相变在 `FormThermal.java:126,171` 调用 `tryDeposit`；`FormReaction.java:244` 调用 `tryDistribute`；`PlasmaInteractions.java:58` 调用 `depositHeat`；`LiquidFieldManager`/`LiquidFieldTicker` 通过 `FieldManager` 与 `FieldState` 读/写蒸发与采样。
- 读/显示：
  - `PressureGaugeBlockEntity.java:47-48`：`FieldManager.state(serverLevel).gasGrid().nodeAt(sample)`，读取单个采样节点总压/温度/逐物种分压并限制最多 3 个物种（ui 显示，未在本次运行验证）。
  - `HeatLedger.report`（`HeatLedger.java:62`）遍历 `gas.inventory()` 计算气体显热/电离能；`ContentLedger.audit`（`ContentLedger.java:102`）取 `gasGrid().totalMoles()`。
  - `FieldState` 的 `renderGas`/`sendHaze`/`sendGasRender`/`plasmaAt` 等读取 `gas.bodies()/nodes()` 生成客户端展示/sync（只读路径，不把渲染写回库存）。
  - `Elesora.java` 命令/调试入口通过 `FieldManager` 或 `FieldState` 注入/清除/查询气体。
- 孤立或主要是审计/测试入口：`GasGrid.partMoles`、`compact`/若干 `sample*` 查询、`setThrottleCooling` 等需按调用点逐个核实；`FieldState.gasGrid()` 暴露给同包/测试读取，不能仅凭方法存在当作生产玩法接线。

## 5. 未验证与交强模型边界

- 本次仅静态核对：未验证扩散/湍流/平流/浮力/节点预算的数值行为、温度松弛与电离能量收支、气体与液体/区块/玩家的跨存储保存顺序、真实重启或断电恢复。
- 现有代码/new handoff 明确 `throttle_cooling` 旧固定降温已停用；`GasExperimentTest` 旧断言与新基线冲突，待用户授权后处理。
- 需实机/运行验证的项目：同温同体积分压可加、同式不同结构身份扣量、等分压异温异体积、反向分压、微量/湍流、边界拒收、仪表测点/窄屏/多人同步。未获测试许可前全部标“待执行”。
