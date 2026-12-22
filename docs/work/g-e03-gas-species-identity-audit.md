# 普通模型静态审计：G-E03 气体物种身份、结构哈希、变体、名称与颜色流转（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 9896c52`。未修改 codec、协议或生产代码；身份语义待 H-G1 裁决。前置：`docs/work/g-e01-gas-state-audit.md`、`docs/work/g-e02-g-e16-gauge-audit.md`。

## 1. 身份原语与视图字段

### 1.1 `SpeciesIdentity`

`SpeciesIdentity(List<ElementCount> counts, Optional<Long> structureHash)`（`substance/compound/SpeciesIdentity.java:15-25`）：

- 构造时把 `counts` 按 `ElementVariantKey(elementIndex, variantId)`（`ElementVariantKey.java:3-15`）放入 `TreeMap` 合并重复项（`Math::addExact`），输出按 `(elementIndex, variantId)` 排序的 `List`；因此同计数不同输入顺序规范化后相等。
- 拒绝 `variantId < 0`（`:19-21`），但**不拒绝** `count <= 0`、不拒绝 `elementIndex < 0` 或越界（`ElementVariantKey` 只排序；`ElementCount` record 无校验，`ElementCount.java:8-28`）。
- `structureHash` 是 `Optional<Long>`；`SpeciesIdentity.of(Compound)` 取 `compound.composition()` + `Optional.of(compound.structureHash())`（`:28-30`）；无结构来源时为 `Optional.empty()`。
- `key()` 按 canonical counts 顺序拼接 `elementIndex:variantId:count,` 并追加 `#hash`（若 hash 存在）（`:85-92`）。`key()`/`record.equals` 都包含 `structureHash` 与完整 counts（含 `variantId`）。

### 1.2 `GasSubstance`（record：identity + 视图）

`GasSubstance(SpeciesIdentity identity, String formula, int color, double density)`（`materialize/gas/engine/GasSubstance.java:15`）：

| 字段/方法 | 实际语义 | 代码位置 |
|---|---|---|
| `identity` | 唯一身份：`counts`（含 variantId）+ `Optional<structureHash>`。 | `:15` |
| `formula` | 展示/输入视图：由 canonical counts 按元素 `symbol`+count 拼接；**忽略 `variantId` 与 `structureHash`**。 | `of(table, raw)` `:52-94` |
| `color` | 展示视图：按元素 `ElementTint.of(element)` 的计数加权平均；不读 variant/hash。 | `:73-80` |
| `density` | 展示/输运视图：按元素 `cohesion` 推导的质量近似，钳制 `[0.02,2.5]`；不读 variant/hash。 | `:63-88` |
| `synthetic()` | `counts().isEmpty()`；合成调试气体无 counts，靠 `formula/color/density` 区分实例。 | `:115-117` |
| `equals/hashCode` | **非 synthetic**：只比较 `identity`，忽略 formula/color/density；hash 为 `identity.hashCode()`。**synthetic**：先比较 identity，再比较 formula/color/density；hash 为 `Objects.hash(identity, formula, color, density)`。 | `:119-131` |
| `GasSubstance.of(table, identity)` | 依据 identity.counts 重算 formula/color/density 视图，**保留原 identity 的 structureHash 与 variantId**。 | `:24-27` |
| `GasSubstance.of(table, raw)` | 先 `canonical(raw)`（按 elementIndex/variantId 排序合并、丢弃 `count<=0`），再生成视图；构造时使用 `new SpeciesIdentity(counts, Optional.empty())`——**没有结构哈希**。 | `:52-94, 16-18` |
| `GasSubstance(List<ElementCount>, ...)` | 便捷构造同样传 `Optional.empty()`，不携带 structureHash。 | `:16-18` |
| `canonical(raw)` | `TreeMap` 排序合并，`Math.addExact`；只保留 `count>0`。 | `:95-103` |
| `synthetic(color, density)` | `new GasSubstance(List.of(), "", color, density)`。 | `:48-50` |

身份结论（静态）：**非合成气体身份由 `SpeciesIdentity`（counts + variantId + structureHash）决定；式子、颜色、密度不是身份**。`GasSubstance.of(table, raw)` 与 `GasFormula.parse` 产生无结构哈希、主变体（`variantId=0`）的身份；同式异结构/异变体只有在构造时显式带 `SpeciesIdentity`（如 `GasSubstance.of(table, identity)` 或 `new GasSubstance(new SpeciesIdentity(counts, Optional.of(hash)), ...)`) 才保留独立身份。

### 1.3 `ElementCount` / `GasFormula` 的变体与结构限制

- `ElementCount(elementIndex, variantId, count)`：`ElementCount(int elementIndex, int count)` 固定 `variantId=MAIN_VARIANT(0)`（`ElementCount.java:19-26`）；`ElementVariantKey` 以 `(elementIndex,variantId)` 区分变体（`ElementVariantKey.java:3-15`）。
- `GasFormula.parse(table, text)` 只解析元素 symbol 与十进制数字，构造 `ElementCount(matched, count)`（主变体），返回 `GasSubstance.canonical(counts)`（`GasFormula.java:19-59`）；**无法表达结构哈希或非零 variantId**；若世界元素表存在前缀重叠 symbol，解析采用最长匹配（`:32-41`）；数字解析无溢出保护（`:45-50`）。
- `GasSubstance.of` 拼接多 variant 同元素时会产生重复 symbol（如两个 variant 的同一元素连续拼接），且无分隔符；`GasFormula.parse` 会按主变体重解析，不能还原原 variant/hash。因此 `formula` 是展示/命令输入视图，不是身份的往返编码。

## 2. Codec / 协议与持久化静态核对

| 通道 | 字段/格式 | 身份保留与校验 |
|---|---|---|
| `GasSubstance.CODEC`（JSON/DataResult） | `counts`（默认空 list）、`formula`（默认 `""`）、`color`（默认 `0xB8C6D9`）、`density`（默认 0.5）、`structure_hash` 可选（`:39-46`） | 解码后 `new SpeciesIdentity(counts, hash)`（规范化排序/合并、拒绝负 variant）；**保留 formula/color/density 原值，不从 counts 重算**，也不校验 views 与 identity 一致；`counts` 空时 natural synthetic 语义。 |
| `GasSubstance.STREAM_CODEC`（网络） | `SpeciesIdentity.STREAM_CODEC`（header 用 `~size` 标记 hash 存在 + hash long + counts VarInt）+ `writeUtf(formula,64)` + color int + density double（`:29-37`） | 保留 counts/variant/hash；公式长度上限 64；仍传输并信任 views；无版本号但字段顺序兼容既有协议（保持当前字段顺序）。 |
| `SpeciesIdentity.write/read`（NBT） | `write` 写 `structure_hash`（若有）与 `counts` 列表（每元素 `element/variant/count`）（`SpeciesIdentity.java:55-66`）；`read` 校验 `variant` 若存在必须 TAG_INT、`structure_hash` 必须 TAG_LONG，读取缺失 variant 默认 0（`:68-83`） | 保留 hash/variant；**不校验 count 正数、element 索引范围、moles/volume**；`new SpeciesIdentity(...)` 只额外拒绝负 variant。旧档缺 `structure_hash` → `Optional.empty()`；旧档缺 `variant` → 主变体 0。 |
| `GasSavedData`（气体存档） | 每 node 写 `amount/temperature/color/density` 与 `parts` 列表；每 part 写 `moles/volume/ionized/ionization_energy/formula/color/density` 并 `identity.write(part)`（`GasSavedData.java:83-115`）；load 用 `SpeciesIdentity.read(part)` + `new GasSubstance(identity, formula, color, density)`（`:41-79`） | 逐 part identity 保留 isomer/variant/hash 独立；**不校验 formula/color/density 与 identity 一致性、moles/volume 非负有限、node temperature 有限**；`parts` 为空时回退 `GasSubstance.synthetic(node.color,node.density)`（`:69-73`）；重复 `GasSubstance` 用 `GasParcel::merge` 合并（`:67`）。 |
| `FluidCheckpoint` | `gas` 子段随 `elesora_fluids` version 2 保存（见 G-E01 审计）；本切片不审计跨文件原子性 | 协议兼容性静态成立；运行/旧档迁移待授权验证。 |

协议兼容性静态结论：JSON/stream/NBT 均保留 `counts/variant/structure_hash`，未发现结构性字段丢失；但 views 被持久化并在解码时原样恢复，意味着**损坏/篡改存档或旧数据可让 `formula/color/density` 与实际 identity 不一致**；`GasSubstance.equals` 对非合成气体忽略 views，显示/选择/式子查询却使用 views，需 H-G1 明确是否在解码时用 identity+table 重算或校验 views。

## 3. 气场内的身份流转（逐路径）

### 3.1 节点存储、合并、输运与等离子/热账

- `GasGrid.Node.parts` 是 `Map<GasSubstance, GasParcel>`，`node()` 使用 `Map.copyOf(parts)`（`GasGrid.java:139-143`）。`mergeInto`/`mergeParcel` 以 `GasSubstance` 为 key 合并（`GasGrid.java:80-122`）：同 `identity` 的非合成气体合并为同一 part；不同 `structureHash` 或不同 `variantId` 的同式气体保持两个 part；synthetic 以 identity（空 counts）+ formula/color/density 合并/区分。
- `move`/`subtract`/`scaleParts`/`GasParcel.scale/merge` 对 part 身份无改动，随比例缩放 `moles/volume/ionizedMoles/ionizationEnergy`（`GasGrid.java:49-78,260-270`；`GasParcel.java`）；`diffuse/advect/entrain` 的输送量按物种/摩尔/压力处理，不把 formula/color 当 key。
- `PlasmaEvolution.specific` 缓存按 `SpeciesIdentity`（含 hash）作 key，但计算只用 `counts`（`HeatCapacity.of` 元素组成）；`synthetic` 用 `density`（`PlasmaEvolution.java:53-83`）；电离目标对 `synthetic` 跳过（`:121-126`）。
- `GasLedger`/`HeatLedger.report.gas`、`GasSavedData` 按 node.parts 的 identity-key 遍历，不按 formula 合并；`GasGrid.clear()`/`load` 保留 node/parts identity。
- `GasGrid.refreshAvailability`/`paused` 移动整个节点，不改变 parts identity；`GasGrid.inventory()` 返回活跃+paused 节点。

### 3.2 查询与扣减接口（身份 vs 式子）

| 接口 | 匹配依据 | 结果/风险 |
|---|---|---|
| `partialPressureAt(x,y,z,GasSubstance)`（`GasGrid.java:1180-1190`） | exact `GasSubstance` map lookup（非合成按 identity equals） | 同式异结构独立；返回总 moles（含电离）分压；不按 formula 合并。 |
| `neutralPressuresBySpecies`/`pressuresBySpecies`（`:1234-1260`） | `Map<GasSubstance,Double>` 按 exact GasSubstance key 合并；`neutralOnly` 扣除 `ionizedMoles` | 保留同式异结构独立；半径聚合结果不是单节点（G-E01/G-E16）。 |
| `speciesAt`（`:1217-1232`）、`dominantFormula`（`:618-641`）、`partialPressure(...,String formula)`（`:1262-1292`）、`neutralPartialPressure(...,String formula)`（`:1266-1292`） | **按 `formula` 字符串聚合/匹配**，忽略 structureHash/variantId（同式不同结构、不同 variant 都合并） | 仅可作展示/显示式查询；不可作为身份扣量/结构选择依据；`speciesAt` 对 synthetic（formula 为 `""`）会把所有 synthetic 合并在空串键下。 |
| `absorb(x,y,z,r,formula,amount,collected)` / `absorbExact(...,formula,...)`（`:643-680`） | `absorbMatching` 内 `entry.getKey().formula().equals(formula)`；匹配同式不同结构/不同 variant 的所有 parts，按候选节点（距离→key）与 parts（`identity.toString()`→color→density）顺序依次扣减中性摩尔 `moles-ionizedMoles` | 是**按显示式扣量**的接口，会跨结构/variant；`collected` 以 exact GasSubstance 为 key 保留被扣 identity；同式异构可能按顺序被部分/全部扣除。当前生产扣量调用见 §4；`FieldState.collectGas` 走此路径。无 `committingSource` 守卫在 `absorbMatching` 内（`tryDeposit` commit 回调中若重入可改 `nodes`）。 |
| `absorbIdentity` / `absorbIdentityExact`（`:662-686`） | `entry.getKey().identity().equals(identity)`（含 structureHash 与 counts variant） | 精确身份扣量；中性摩尔扣除、保留电离摩尔与电离能；`absorbExact/IdentityExact` 以 `TreeMap<>(nodes)` 快照回滚不足量；`GasSavedData`/`FieldState` 包装见下。 |
| `GasGrid.tryDeposit/tryDistribute`（`:522-565`） | `Map<GasSubstance,Double>` key exact GasSubstance；`preview` 后 `mergeInto` | 保留传入 identity/hash/variant；新节点/合并受预算与阀门约束（见 G-E04）。 |
| `GasGrid.relocate`/`load`/`subtract` | parts key/value 整体迁移或比例缩放 | 不改 identity；`load` 不校验 repeats。 |

### 3.3 生产调用者（谁保留/丢失结构身份）

| 调用点 | 身份来源与流转 | 静态结论/风险 |
|---|---|---|
| `LiquidPhaseChange.deposit`/`vaporize`（`LiquidPhaseChange.java:76-111`） | `vapor` 的 key 是 `CompositionData`（含 `identity`）；`GasSubstance.of(table, key.identity())` 保留 hash/variant；`vaporize` 构造 `GasParcel` 后 `deposit` 按 identity | 液→气保留液体格 identity；`deposit` 通过 `gasPassage` 与 `tryDeposit` 提交（事务见 G-E21）。 |
| `SubstanceLiquidBlockEntity.condense`（`:586-637`） | `neutralPressuresBySpecies` 以 exact `GasSubstance` 为 key；按 `identity.key()` 排序；选择 `chosen` 后 `absorbIdentity(..., chosen.identity(), ...)`；写入 `ContentCell` key `new CompositionData(chosen.formula(), chosen.identity())` | 液气凝聚按 exact identity 选择/扣减/保存；但 `CompoundGenerator.create(table, candidate.counts())` 只按 counts 计算饱和蒸气压（`LiquidVapour.saturationPressure`），未使用 candidate 的 structureHash 代表结构性质；同式异构可独立凝聚但饱和判据同式同值（是否合理交 H-G1）。 |
| `FormThermal.tryTransition`/`overheatItem`（`FormThermal.java:120-175`） | `GasSubstance.of(table, material.identity())` 保留 material identity；`tryDeposit` 按 GasSubstance key 合并 | 气化/沉积保留结构哈希；`material` 来自 `CompositionData`（是否带 hash 取决于来源）。 |
| `FormThermal.saturationLimited`（`:189-200`） | `formula = GasSubstance.of(table, material.counts()).formula()`；`neutralGasPartialPressure(level,pos,2.0,formula)` 按公式聚合 | **按式子汇总所有异构/变体的中性分压**与单一饱和压比较；一个结构的分压可影响另一结构是否被判饱和（显示/相平衡选择口径，非扣量）。 |
| `FormThermal.tickWorldNow` → `depositGas`（`:220-268, 318-365`） | tick 遍历 `node.parts()` 以 `part` 的 `moles` 选定最大物种，但只传出 `formula` 字符串与 `available`；`depositGas` 用 `GasFormula.parse(table,formula)` 得到主变体、无 hash 的 counts，构造 `material`；前置检查 `gasSpeciesAt(...).getOrDefault(material.formula(),0)` 按式汇总；最终 `absorbGasIdentityExact(..., material.identity(), requested)` | **身份丢失/错配风险**：选定时候选 part 的 hash/variant 被丢弃；若气体仅以带 hash 或非主 variant 存在，则 exact absorb 返回 0，固结失败；若同式中另有主变体无 hash 的 part，则可能被前置式汇总判够并扣减该另一结构，而非选定结构。未改行为，交 H-G1/强模型。 |
| `FormReaction.productComposition`（`FormReaction.java:383-393`） | `new CompositionData(GasSubstance.of(table, counts).formula(), counts)`，counts 来自 channel.productAtoms，hash 为空 | 产物 CompositionData 丢失结构哈希（结构身份只能来自配方/约束，不含 graph）；是否应保持/重建 hash 交 H-G1。 |
| `FormReaction.reactAt`（`:397-471`） | `formula = FieldManager.gasFormulaAt`（`dominantFormula` 按 formula 汇总，选最大式）；`available = gasSpeciesAt(...).getOrDefault(formula,0)`（按式汇总）；`GasFormula.parse` 得到无 hash/主变体 partner；`absorbGasIdentityExact(..., partner.identity(), required)` 精确扣减该无 hash 主变体身份 | 可用量/环境按式汇总可能把带 hash/variant 的同式气体算进可用量，但 exact absorb 只扣无 hash 主变体；若只有异构则预检通过但吸收 0 返回 false（安全但不可反应）；若并存无 hash 主变体与异构，可能吸收无 hash 主变体而非用户以为的结构。`FormReaction.environment`（`:478-483`）也按 `gasSpeciesAt` 式子内容喂给反应求解器，环境不区分异构/变体。 |
| `FormReaction.releasePartner`/`releaseGas`（`:205-245`） | `partner` 为空 hash 时 `GasSubstance.of(table, partner.identity())` 释放气体也无 hash；`phase==GAS/else` 分支 | 逆反应释放的气体结构身份来自 partner CompositionData；来自 `reactAt` 的 partner 无 hash，故释放气体无结构哈希；是否有意交 H-G1。 |
| `LiquidReaction.product`（`LiquidReaction.java:419-425`） | `GasSubstance.of(table, counts)` 只由 counts 合成，返回 `CompositionData(substance.formula(), substance.counts())` | 液相反产物生成的主变体无结构哈希；`release` 调 `LiquidPhaseChange.deposit` 时对 `taken`（原液体 cell 的 CompositionData）保留原 identity；产物本身无 hash。 |
| `SubstanceLiquidBlockEntity`/`LiquidFieldTicker`/`Reservoir` 公式展示 | `GasSubstance.of(table, counts).formula()` 等只生成展示式子 | 视图用途，不用于扣量身份（除上述已列路径）。 |
| `PressureGaugeBlockEntity`（`materialize/device/PressureGaugeBlockEntity.java:54-80`） | 使用 node.parts 的 exact GasSubstance entries，排序 `identity().key()`→formula→color；展示 label 为 `formula`，同式追加 `· ordinal`；synthetic label `?` | 身份保留在数据层；**展示标签不显示 structureHash/variant**，`· n` 是展示序号不是结构身份（G-E16 已记录）；同色异密度 synthetic 排序比较器未含 density，可能依赖 `Map.copyOf` 迭代顺序导致并列次序不稳定（静态风险）。 |
| `FieldManager`/`FieldState` API | `absorbGas`（formula）→`GasGrid.absorb(formula)`；`absorbGasExact`（formula）→`absorbExact`；`absorbGasIdentityExact`→`absorbIdentityExact`；`gasSpeciesAt`/`gasPartialPressure`/`neutralGasPartialPressure` 按 formula 聚合；`collectGas` 按 formula 扣减但 collected map 保留 exact GasSubstance | 调用者必须区分 formula-level 与 identity-level；当前生产液/固反应多走 identity-exact/identity 路径，但选择/预检/环境/相平衡多处为 formula-level。 |

## 4. 静态缺口与交 H-G1 的问题（未改代码）

1. **同式异结构在身份层独立，但在式子层合并**：存储/`mergeInto`/`partialPressureAt`/`neutralPressuresBySpecies`/`absorbIdentity` 能保持 isomer/variant 独立；`speciesAt`、`dominantFormula`、`partialPressure(formula)`、`neutralPartialPressure(formula)`、`gasSpeciesAt`、`gasPartialPressure`、`FormThermal.saturationLimited`、`FormReaction.reactAt` 可用量/环境、`GasGrid.absorb(formula)` 均按 formula 聚合。需 H-G1 明确这些接口各自允许的语义，不应将 `formula` 当身份扣量。
2. **式/变体不可逆**：`GasSubstance.formula` 与 `ElementTint`/密度忽略 `variantId`/`structureHash`；`GasFormula.parse` 只产出主变体且无 hash；`ElementCount` 多变体同元素拼接无分隔；`GasSubstance.of(table, counts)` 与 `GasFormula.parse` 会丢失 hash/variant；`FormThermal.tickWorldNow→depositGas` 与 `FormReaction.reactAt` 正是经由此丢失路径，出现“预检按式汇总、扣量按无 hash 主变体”的错配（静态推导，待运行确认）。
3. **反应的 partner 身份**：`FormReaction.reactAt` 以 `dominantFormula`+`GasFormula.parse` 构造 partner（无 hash/主变体）；`productComposition`/`LiquidReaction.product` 产物 `CompositionData` 也无 hash（只含 counts）。需确认反应产物是否应由结构求解/保留反应物 hash，还是有意生成无结构中间态；当前不得自行补 hash。
4. **凝聚饱和判据**：`SubstanceLiquidBlockEntity.condense` 选择与扣量按 exact identity，但 `CompoundGenerator.create(table,candidate.counts())`/`LiquidVapour.saturationPressure` 只按 counts 建化合物，未使用 candidate.structureHash/variant 性质；同式异构有不同的选择键但相同饱和压。需 H-G1/相平衡模型确认。
5. **Codec/存档视图一致性**：`GasSubstance.CODEC`、`STREAM_CODEC`、`GasSavedData.load` 信任持久化的 `formula/color/density` 而不由 identity+table 重算/校验；`GasSubstance.equals` 非合成忽略 views，导致显示/查询与实际身份解耦；`GasSavedData.load` 未校验 `moles/volume` 有限/非负、`temperature` 有限、`SpeciesIdentity.read` 未校验 count/element 范围；`GasSubstance.of(table, raw)` 对部分非法 elementIndex 的条目在视图中跳过但 counts 仍留在 identity；均为静态健壮性风险。
6. **变体/哈希与展示**：同 variant 的同一元素条目会在 formula 中重复 symbol 并可能与前缀符号解析混淆；Gauge 显示同式序号只是排序展示非结构身份；同式同色不同密度 synthetic 排序 tie 导致 `Map.copyOf` 迭代顺序依赖（未改）。
7. **电离/中性查询口径**：`partialPressureAt` 使用 parcel 总 moles（含 `ionizedMoles`），而 `neutralPressuresBySpecies`/`neutralPartialPressure` 用 `moles - ionizedMoles`；压力表 hover 的分压走 `partialPressureAt`（总），凝聚走中性压力。此差异属选中性/总压口径问题，交 H-G1 明确显示与相平衡各自应读哪一个。
8. **协议兼容性边界**：静态看 JSON/stream/NBT 字段保持 identity 信息；若未来修复 views 校验/重算，需保持既有字段名/顺序与旧档缺省（hash 缺失→empty、variant 缺失→0、parts 缺失→synthetic）的读兼容；当前切片未改任何 codec/协议字段。

## 5. 待执行验证（未运行）

- 现有相关测试（仅静态提及，未执行）：`H1Task6GasIdentityGameTests`（isomer 同式两结构 `parts().size()==2`、`speciesAt` 合并 5.0、`partialPressure(formula)` 汇总 vs per-isomer 独立、`collectGas` 保留两结构、凝聚保留 `structureHash`）、`SpeciesIdentityTest`（`GasSubstance.CODEC` roundtrip）、`H1DropGasRejectGameTests`/`H1DropStackBoundaryGameTests`。用户授权后应补：variant 非零与同式异结构的流/NBT roundtrip、损坏 views/counts 的读拒绝或告警、`FormThermal.tickWorldNow`/`FormReaction.reactAt` 对带 hash 气体与同式混合气体的可反应性/扣减对象、saturation/hover/condense 口径、`GasSubstance` synthetic 排序稳定性。
- 本轮未运行任何单测、GameTest、smoke、命令或客户端；不把静态审计/既有测试名当作身份语义已经验证。
