# 普通模型静态审计：G-E02 / G-E16 仪表读取、同步与客户端显示链路（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 的暂停测试/游戏要求，未运行单测、GameTest、smoke 或客户端。基线 `HEAD f81e51d`。本次未修改生产代码；以下“风险/缺口”均来自源码静态核对，不是已复现缺陷，运行验证全部标为待执行。

## 1. 实际测点与范围（G-E02 验收项）

| 仪表 | 实际服务端测点 | 数值来源与范围 | 刷新与同步 |
|---|---|---|---|
| 压力表 `PressureGaugeBlockEntity` | `read()` 取 `pos.relative(blockState.getValue(GaugeBlock.FACING))`（`PressureGaugeBlockEntity.java:39`），即仪表朝向的相邻一格；随后取该格整数坐标的 `GasGrid.nodeAt(sample.x, sample.y, sample.z)`（`:47-48`）。不是半径聚合，不使用 `FieldState.gasPressureAt(float)` 的坐标 floor 路径。 | 总压 = `grid.pressureOf(node)`（`:82`）；逐物种分压 = `grid.partialPressureAt(sample.x, sample.y, sample.z, species)`（`:69`），与总压处于同一节点；气体温度 = `node.temperature()`（`:53`）。`min()=0.0`、`max()=0.1`（`:88-95`），`fraction` 钳制到 `[0,1]`，`TIERS=5`（`GaugeBlockEntity.java:28,72-82`）。 | 仅服务端 `GaugeBlockEntity.tick`（`GaugeBlockEntity.java:39-57`）：客户端直接返回；`timer` 初始 0 所以首 tick 立即读，之后每 `UPDATE_INTERVAL=20` tick 读一次；`tier` 变化时 `setBlock(... UPDATE_ALL)`，每 20 tick 执行 `setChanged()` 与 `sendBlockUpdated(... UPDATE_CLIENTS)`。 |
| 温度计 `ThermometerBlockEntity` | `read()` 同样取 `pos.relative(FACING)`（`ThermometerBlockEntity.java:21`）。 | `FieldManager.temperatureAt(serverLevel, sample)`（`:22`）→ `FieldState.temperatureAt(sample.x+0.5, ...)` = `heat.temperatureAt(ambient.temperature(), ...) + systemHeat.temperatureAt(0.0, ...)`（`FieldState.java:625-627`；`FieldManager.java:62-63`）。`min()=250.0`、`max()=900.0`（`ThermometerBlockEntity.java:28-35`）。 | 同一个 `GaugeBlockEntity.tick` 20 tick 节奏与 `sendBlockUpdated`；不包含额外网络字段。 |

结论：压力表显示的是单节点值，不是 `pressuresBySpecies`/`gasPartialPressure` 的半径聚合；未把多节点分压和称为单点压力。压力与分压公式都走 `GasGrid.partialPressure` / `idealPressure`（`GasGrid.java:159-170`），使用同一节点 `volumeAt`（`:1298-1300`，下限 `minFreeVolume`），但仪表显示精度与单位尚未裁决（见 §5）。

## 2. 服务端读取与显示细分（G-E16）

### 2.1 压力表读取分支

`PressureGaugeBlockEntity.read()`（`:37-85`）顺序执行：

1. `available = level.hasChunkAt(sample)`；`present=false; parts=List.of(); otherPressure=0.0`（`:40-43`）。
2. 若 `!available` → 返回 `0.0`（`:44-46`）。此时 `details()` 为空，`value()` 返回 `elesora.gauge.unavailable`（`:109-113,117-119`）。
3. 若测点区块已加载，取 `FieldManager.state(serverLevel).gasGrid().nodeAt(...)`（`:47-48`）；`node == null` → `present` 保持 false，返回 `0.0`（`:49-51`）；`details()` 返回 `elesora.gauge.gas.empty`（`:120-122`）。
4. 有节点时 `present=true`，记录 `gasTemperature=node.temperature()`（`:52-53`）。
5. 物种排序：按 `moles` 降序，再按 `identity().key()`、`formula()`、`color()` 升序（`:54-59`）。排序是确定性的（非随机），但 `.key()` 的内部格式需按身份实现核对，未在本次展开。
6. 标签计数：`synthetic ? "" : formula()` 统计每个显示式子的出现次数（`:60-64`）。
7. 遍历所有 part：前 3 个进入 `displayed`；第 4 个起累加其 `partialPressureAt` 到 `otherPressure`（`:67-73,79`）。
8. 展示标签：`synthetic` 或空白式子 → `"?"`；若同 `formula` 计数 > 1，追加 `" · " + ordinals.merge(formula, 1, ...)`（`:74-78`）。序号按“排序后的展示顺序”分配，只在前 3 个展示项上递增；第 4 个同式物种只进 `otherPressure`，不占序号。
9. `parts = List.copyOf(displayed)`（`:81`），返回 `grid.pressureOf(node)`（`:82`）。

显示文本：
- `label()` = `elesora.gauge.pressure`（`:103-106`）。
- `value()` = `available ? translatable("elesora.gauge.value", String.format("%.4g", reading)) : translatable("elesora.gauge.unavailable")`（`:109-113`）。
- `details()`：有节点时首行 `elesora.gauge.gas.temperature`（`%.1f` K），随后每个展示 part 为 `elesora.gauge.gas.part`（标签 + `%.4g` 压力），`otherPressure > 0.0` 时追加 `elesora.gauge.gas.other`（`%.4g`）（`:116-135`）。
- `describe()` = `Component.literal("pressure %.2f  (tier %s)")`（`:98-101`），用于服务端右键 `player.displayClientMessage`（`GaugeBlock.java` `useWithoutItem`）和控制台 tier 日志（`GaugeBlockEntity.java:52-53`）。

### 2.2 温度计读取分支

`ThermometerBlockEntity.read()`（`:19-25`）不检查测点区块是否已加载，也不判断是否存在气体节点，直接返回 `FieldManager.temperatureAt(serverLevel, sample)`。`value()` 始终为 `elesora.gauge.value.temperature` + `String.format("%.1f", reading) + " K"`（`:49-52`）；`describe()` 为英文 literal `"temperature %.1f K  (tier %s)"`（`:38-41`）。新放置的方块实体 `reading` 默认 `0.0`，首次服务端 tick 后才更新；客户端在收到同步前同样读到旧值/`0.0`。

### 2.3 网络同步字段与生命周期

- `GaugeBlockEntity.getUpdateTag` 只写 `reading`（`:60-64`）；`getUpdatePacket` 为 `ClientboundBlockEntityDataPacket.create(this)`（`:67-70`）。
- `PressureGaugeBlockEntity.getUpdateTag` 在父类基础上追加 `gas_available`、`gas_present`、`gas_temperature`、`gas_other` 与 `gas_parts`（元素 `label`/`pressure`，最多 3 个）（`:138-153`）；`loadAdditional` 读回同一组键，并把 `gas_parts` 截断到 3（`:156-169`）。
- `ThermometerBlockEntity` 没有覆写 `getUpdateTag`/`loadAdditional`，客户端只拿 `reading`。
- 落盘：`GaugeBlockEntity.saveAdditional` 只写 `reading`（`:111-114`），`loadAdditional` 只读 `reading`（`:117-120`）；`PressureGaugeBlockEntity` 不落盘 `gas_*` 展示快照。
- 静态结论：同步包本身不携带可转移库存，字段是只读展示快照；但 `reading`（含派生压力）确实写入方块实体 NBT，与 `docs/BUGS.md` 已记录的 R1 已知边界一致，旧测试 `H1WbGaugeObservationGameTests.java:420` 也把它标为 `defect=R1_derived_pressure_persisted_in_block_entity_nbt`。世界/区块重新加载后、首次 20 tick 刷新前，可能显示上次落盘的过期读数。

## 3. 客户端显示链路

- `GaugeHover` 是 `@EventBusSubscriber(value = Dist.CLIENT)` 的只读渲染器（`GaugeHover.java:22-24`）：
  - `onRightClick(PlayerInteractEvent.RightClickBlock)` 仅在客户端记录 `pinnedPos = event.getPos().immutable()` 与 `pinnedAt = System.currentTimeMillis()`（`:36-46`），不写方块实体或气体库存。方法开头 `event.getLevel();` 是一句未使用返回值的调用（死语句）。
  - `render(RenderGuiEvent.Post)`：跳过无世界/无玩家、隐藏 GUI、打开容器界面、F3 调试界面（`:48-58`）；目标来自准星命中的仪表方块实体，否则若 pin 未过期且同坐标仍是仪表方块实体则用 pin（`:69-89`）。hover 时 `alpha=255`，否则 `pinAlpha()` 在 500ms 内从 255 线性淡出，总 pin 时长 `PIN_MILLIS=3000`（`:95-105`）。
  - 布局：文本宽度取 label/value/details 的最大宽度并限制到 `screenWidth - 8 - PADDING*2 - ICON - GAP`（`:113-118`）；details 用 `font.split` 折行，最大行数 `maxDetails = (screenHeight - 48 - PADDING*2)/lineHeight - 2`，超出时截断列表并把最后一行替换为 `"…"`（`:123-129`）；面板在准星右侧，放不下时翻到左侧，最后钳制到屏幕内（`:131-145`）。
  - 绘制：背景/边框/顶部强调色 + `textures/gui/property/{pressure,temperature}.png` 图标（`graphics.blit`），再用 `plainSubstrByWidth` 画 label/value 与折行 details（`:146-169`）。强调色按 `gauge.icon()` 字符串硬编码为压力蓝/温度橙（`:146`），不参与数值计算。
- 服务端右键 `GaugeBlock.useWithoutItem` 调 `player.displayClientMessage(gauge.describe(), false)`，所以准星 hover（客户端 `GaugeHover`）与右键聊天（服务端 `describe()`）走两套格式；后者是客户端本地化前的英文 literal。

## 4. 语言与旧测试期望漂移

- 仪表相关语言键在 `en_us.json`（`:58-66,140,143,144`）与 `zh_cn.json`（`:31-39,138,141,142`）均存在，键集合与占位符一致（本轮静态核对全部 lang 键 146/146、占位符一致、代码 55 个字面翻译键无缺失）。
- `describe()` 未走 `Component.translatable`：英文环境下输出 `"pressure 0.00  (tier 1/5)"` / `"temperature 0.0 K  (tier 1/5)"`，中文客户端右键仍显示英文。属于 G-E07 可领取的“多语言参数/单位标签”候选；本次未改，避免在未授权测试时同时扩大显示契约面。
- `H1WbGaugeObservationGameTests` 的静态期望与当前实现存在已知漂移（本轮未运行、未修改测试）：
  - `:231` 仍按 `String.format("%.2f", updatedPressure.reading())` 断言 `elesora.gauge.value` 首个参数；当前 `PressureGaugeBlockEntity.value()` 使用 `%.4g`（`:110-111`）。
  - `:330` 断言无数据新放置压力表 `value()` 首个参数为 `"0.00"`；当前 `available=false` 时返回 `elesora.gauge.unavailable`，没有参数，`firstArg()` 得到 `""`。
  - `:363-364` 仍断言 `describe()` 精确等于 `"pressure 0.00  (tier 1/5)"` 且不含 `"unknown"`；当前 `describe()` 仍是这个英文 literal（`PressureGaugeBlockEntity.java:98-101`），但 `noDataGaugesCurrentlyFormatZeroInsteadOfUnknown` 的方法名/记录字段（`:325,361`）描述的是旧“无未知状态”基线。
  - `:420` 的 `pressureGaugeNbtCurrentlyPersistsDerivedReading` 与当前 `GaugeBlockEntity.saveAdditional` 写 `reading` 一致。
  - 温度计 `:284-286` 附近断言的 `"temperature 0.0 K ..."`、`"%.1f"`、`"elesora.gauge.value.temperature"` 与当前温度计一致。
  - 语言测试 `:440-492` 检查的 9 个旧键及 `%s`/`%s K` 格式仍存在，不包含新增的 `elesora.gauge.unavailable`/`gas.*` 键。

## 5. 静态风险与待裁决缺口（未改生产代码）

1. **派生读数落盘（R1）**：`reading` 落盘，包含压力表派生压力；重新载入后到首次刷新前可能显示过期值。已在 `docs/BUGS.md` 记为已知边界，旧测试也明确标 defect；需强模型/维护者决定是移除落盘还是明确仅作 UI 缓存并立即失效。
2. **未加载测点判定口径**：压力表用 `level.hasChunkAt(sample)`（`:40`），`FieldState.unavailable` 用 `level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null`（`FieldState.java:316-318`）。区块加载/卸载过渡期两者可能不一致：`hasChunkAt=true` 但 `getChunkNow=null` 时节点在 `GasGrid.paused`，`nodeAt` 只查活跃 `nodes`（`GasGrid.java:608-610`），会显示 `"No recorded gas here"` 而不是 `"Sample unavailable"`。需实机/统计验证。
3. **空节点的零值与未知语义**：`available=true, present=false` 时 `reading=0.0`，`value()` 用 `%.4g` 得到 `"0.000"`，而 `details()` 同时说 `"No recorded gas here"`；无气体记录是否应显示未知（而非 0）需按 H-G1/实验玩法合同统一。`H1WbGaugeObservationGameTests` 旧基线也记录了此缺口。
4. **温度计缺少未知/未加载区分**：`ThermometerBlockEntity` 无 `available/present` 字段，`FieldManager.temperatureAt` 不查 `sample` 区块是否已加载，也不区分环境温度/当前气体温度；新放置或未同步时为 `0.0 K`。这与新交接“既有状态不能证明某量时显示未知”的原则存在缺口，任何修正都需要同步字段与旧测试契约变更，建议纳入 G-E07/G-E16 后续明确设计。
5. **同式不同结构只以序号区分**：`PressureGaugeBlockEntity` 对相同显示式子的不同 `GasSubstance` 追加 `" · 1/2/..."`（`:74-78`），序号来自按 `moles` 降序 + identity key 排序后的展示顺序，不是结构身份哈希/结构描述；各物种摩尔量变化或并列排序变化时序号可能互换。第 4 个起只合计到 `otherPressure`，无法单独看出是哪一结构。`G-E16` 要求“不把编号当结构身份”，当前实现未将序号声明为身份，但 UI 也不能让玩家据此稳定对应结构，需设计展示语言（或 hover 展开）。
6. **合成/调试气体标签**：`synthetic` 物种 label 固定为 `"?"`，多个 synthetic part 会显示 `"? · 1/2/3"`；按交接要求不假定合成气体有可信式子，这是刻意保留的未知表达，但应与真实物质区分文案/说明。
7. **总压与分压可加性的静态前提**：仪表总压用 `pressureOf(node)` = `node.amount * T * R / volumeAt`（`GasGrid.java:1213`、`idealPressure` `:168-170`），分压用各 `parcel.moles()` 同一温度/体积计算（`:159-162`、`:1180-1190`）。`mergeInto`/`normalizeVolume` 在写入时令 `node.amount = Σparcel.moles`（`:85-137`），因此正常情况下二者应可加；但 `GasGrid.load` 直接接收存档节点（`:487-495`）未重算总量，作弊/旧档/异常 NBT 下可能出现总量与分项不一致，需运行级校验与容错。压力单位仍为模型量，不在本次擅自定义（H-G1）。
8. **描述文本的本地化与格式统一**：`describe()` 是英文 literal、压力 `%.2f` 而 hover `value()` 为 `%.4g`、压力文本无单位；右键聊天和 hover 的精度/语言不一致。属于 G-E07 候选，但压力显示单位/精度合同依赖 H-G1，不在暂停期擅改。
9. **`GaugeHover` 布局/状态风险**：pin 状态是静态字段，只存 `BlockPos` 不绑维度/世界（`:29-30,86-89`），切换维度/服务器/断开后同坐标若有仪表会在 3 秒内复用旧 pin；使用客户端 `System.currentTimeMillis()` 而非 tick/游戏时间，暂停菜单/时间跳变行为未验证；`onRightClick` 对任意右键（含手持物品使用）都会 pin；截断只替换最后一行且可能丢掉后续 details，窄屏/长中文/UI 缩放的实际布局待授权后人工验证；`onRightClick` 开头 `event.getLevel();` 为死语句。
10. **刷新延迟与多人**：每 20 tick（约 1 秒）同步一次，测点/温度变化后客户端最长约 1 秒才更新；tier 变化时的 `setBlock(UPDATE_ALL)` 与随后 `sendBlockUpdated` 是否造成额外客户端重建/闪烁需实机观察；多人、远距离观察者、区块边界和维度切换未验证。
11. **口径残留**：`GaugeBlockEntity` 类注释仍写 “8-step (or 5-step)”，实际 `TIERS=5`、`GaugeBlock` 注释也写 8-step；`AGENTS.md` 要求源码不写注释，属陈旧注释清理候选，不影响行为。

## 6. 待执行验收（需用户解除测试/游戏暂停后）

- 单测/GameTest：按当前格式更新或替换旧 `H1WbGaugeObservationGameTests` 的 `%.2f`/`"0.00"` 期望；覆盖无数据、未加载/加载过渡、1/3/4+ 物种、同式不同结构、合成气体、NBT 重载过期读数与温度计首次放置。
- 客户端人工观察：准星 hover 与右键 describe 的中英文、单位/精度、窄屏/UI 缩放/多行截断、pin 淡出、维度切换、玩家远近与多人同步；本轮未执行任何一项，也不把静态检查视为通过。
