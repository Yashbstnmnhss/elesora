# D25 审计：储层热松弛的热量流

状态：已完成（只读追踪）。基线 `bbe5d5c`。未改任何公式。
选定的流：`ReservoirHeat.tick` 中每个储层状态的热松弛与补给（`ReservoirHeat.java:402-436` → `State.recharged` `:200-222` → `HeatLedger.addEnvironment`）。

## 单位与量纲

- 热账单位是“一致热量单位”（记为 LHU），没有换算成 J 的定义。`HeatLedger.Report` 的每个字段（cells/gas/reservoirs/solids/items/latent/environment）都用同一单位相加（`HeatLedger.java:28-33`）。
- `ReservoirHeat.State.heat` 是 LHU；`effectiveCapacity = heatCapacity × volume / baseVolume`（`:81`）是每 K 的热容；`temperature = heat / capacity`（`:86`）是 K。
- `baseTemperature` 来自 `ReservoirRules.Entry.temperature()`（K）；`recharge` 无量纲，被 `clamp(0,1)`。

## 一步计算的输入与公式（逐项可追踪）

输入：`State(heat, volume, baseVolume, baseTemperature, heatCapacity, recharge, species)`、`ReservoirRules`、`HeatRules`。

`recharged(medium)`（`ReservoirHeat.java:200-222`）：

1. `rate = clamp(recharge, 0, 1)`
2. `available = species[medium] × volume`
3. `delta = max(-available, (baseVolume - volume) × rate)`（体积变化，可负）
4. `nextVolume = volume + delta`
5. `capacity = heatCapacity × nextVolume / baseVolume`
6. `transported = delta × heatCapacity / baseVolume × (delta ≥ 0 ? baseTemperature : temperature())`
7. `mixed = heat + transported`
8. `nextHeat = mixed + (baseTemperature × capacity − mixed) × rate`

第 8 步是向 `baseTemperature` 的凸组合松弛；`tick` 随后：

- `exchanged += nextHeat − previousHeat`（`:427`）
- `HeatLedger.addEnvironment(level, −exchanged)`（`:434`）

## 输出与账目闭合

- 储层账：`HeatLedger.report().reservoirs` 逐状态累加 `state.heat()`（`HeatLedger.java:72-75`），变化量为 `+exchanged`。
- 环境账：`environment` 变化量为 `−exchanged`。
- 因此 `Report.total()` 在这条流上不变（一加一减），可以把每一步归到这条流。

## 未知项与混合项（需要决策，不在本轮改）

1. **同一条环境记账混合两种物理过程**：`exchanged` 同时包含热松弛（第 8 步）和补给介质携带的热量（第 6 步 `transported`）。仅凭账本记录无法把“热交换”与“随介质进入/离开的物质”分开。
2. **环境是共享汇**：`addEnvironment` 还被 `FormThermal`、`FormReaction`、`FormHeat`、`LiquidFieldTicker`、`ReservoirHeat.prune`、`SubstanceLiquidBlockEntity` 写入（全仓 14 处）。记账后单条流的归属不可再还原。
3. **相邻转移路径在温度边界不守恒**：`State.exchangeHeat` 用 `HeatRules.clamp` 把温度限制在 `[min,max]`（默认 1–5000 K，`HeatRules.java:55-57`），再返回 `next × capacity`，超出部分没有写入任何账。调用方 `LiquidFieldTicker.java:235-249` 先给液格记入完整的 `heat`，再用 `exchangeHeat(-heat)` 更新储层；一旦触发截断，液格增加量大于储层减少量，差额凭空出现。是否需要拒绝、回退或记账交强模型。
4. **绝对标定未知**：LHU 与 J 的关系未定，只能验证相对守恒，不能声称现实热量。

## 未覆盖

- 本报告是静态追踪，未运行 `reservoirMediumFollowsDominantSolvent` 等 GameTest，也没有新增断言“环境增量 = −储层增量”；现有测试未覆盖该恒等式。
- 未逐项核对 `prune` 路径（`:332-373`）的 `removedHeat` 记账。
