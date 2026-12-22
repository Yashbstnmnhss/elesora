# 普通模型静态审计：G-E14 新节点自由体积刷新、节点创建时机与气液占据（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 53d097f`。未修改生产代码、规则或数据；未新增局部显示诊断。液体排挤气体的几何与联合结算、自由体积守恒语义交强模型/H-G1/H-G3；前置证据 `docs/work/g-e01-gas-state-audit.md`、`docs/work/g-e04-gas-transport-audit.md`、`docs/work/g-e06-gas-boundary-enclosure-audit.md`、`docs/work/g-e11-gas-render-audit.md`、`docs/work/g-e12-gas-traversal-cost-audit.md`。

## 1. 自由体积公式与缓存

| 项 | 源码 | 实际语义 |
|---|---|---|
| 缓存字段 | `GasGrid.volumes`（`GasGrid.java:35`，`HashMap<Long,Double>`） | 每 key 为 `BlockPos.asLong` 的已钳制体积；只保存活跃节点/历史 key 的缓存值。 |
| 实时计算 | `FieldState.freeVolume(x,y,z)`（`FieldState.java:351-368`） | `getBlockState`；`isAir()` → 1.0；否则依次取 `getCollisionShape(level,pos)`、`getShape(level,pos)`、`getVisualShape(level,pos,CollisionContext.empty())` 的 `shapeVolume`（AABB 体积和）；仍 `<=0` → 1.0；否则 `clamp(1 - volume, 0.02, 1.0)`。**无 `hasChunkAt`/`isOutsideBuildHeight` 守卫**（G-E06 已记）。 |
| 读取 | `GasGrid.freeVolumeAt(x,y,z)` → `volumeAt`（`GasGrid.java:1294-1300`） | `max(minFreeVolume, volumes.getOrDefault(key, 1.0))`。**未命中 key 恒为 1.0**（不是 `minFreeVolume`，也不是“未知”）；`minFreeVolume` 由 `GasRules.configure` 钳制 `[0.002,0.5]`（`GasGrid.java:312-321`）。 |
| 写入（tick 初） | `GasGrid.tick`（`:798-805`） | `volumes.clear()`；对当前每个活跃节点 `volumes.put(key, max(minFreeVolume, min(1.0, volume.at(...))))`。只填充本 tick 开始时活跃的节点。 |
| 写入（tick 末） | `GasGrid.tick`（`:844-848`） | `advect`/`entrain` 结束后，对当前 `nodes` 中缺失 `volumes` 条目的 key 执行 `computeIfAbsent`，调用 `volume.at` 并钳制；只补 `gas.tick` 内新建的节点。 |
| 空网格 | `GasGrid.tick`（`:793-797`） | `nodes.isEmpty()` 时 `volumes.clear()` 并提前返回。 |
| 节点/清除 | `GasGrid.moveAvailability`（`:467-485`）、`relocate`（`:1302-1314`）、`clear`（`:497-501`） | `moveAvailability` 把节点移入/移出 `paused` 时删除 `volumes` 与 `velocities`（`:481-482`）；`relocate` 删除源 `velocities`（`:1311`）但**不删除 `volumes`**；`clear()` 只清 `nodes/paused/velocities`，**不清 `volumes`**（G-E01 已记）。 |
| 压力派生 | `GasGrid.pressureOf`（`:1213-1215`）、`partialPressureAt`（`:1180-1189`）、`diffuse`（`:1082-1083`）、`pressuresBySpecies`/`partialPressure(formula)`（`:1254-1255,1287-1288`）、`pressureAt`（`:1208-1211`） | 全部走 `volumeAt` 缓存；即压力在 tick 中读取的是 `volumes` 的缓存或默认 1.0，而非每次实时调用 `FieldState.freeVolume`。 |

`volume.at` 回调来自 `FieldState.tick:140` 的 `this::freeVolume`。`freeVolume` 只依赖方块状态几何，不读取 `ContentField`/液体体积/`Porosity`/温度；`Generic` 的 `solidForGas` 判断见 §5。

## 2. 节点创建时机与 `volumes` 生命周期

节点只能由 `GasGrid.mergeInto`（`GasGrid.java:85-143`，经以下入口）或 `load` 创建。逐项列出创建/更新时 `volumes` 的实际状态：

| 入口 | 调用时机 | 新/旧 key 的 `volumes` 行为 | 自由体积可读时机与风险 |
|---|---|---|---|
| `GasGrid.load(List<Node>)`（`:487-495`），由 `GasSavedData.bind/applyTo`（`GasSavedData.java:25-28,118-120`）调用 | `FieldState` 构造（`:58-63`）：先 `gas.refreshAvailability(this::unavailable)`，再 `GasSavedData.get(level).bind(gas)`；`load` 按当前 `unavailable` 把节点分到 `nodes`/`paused` | `load` 先 `clear()`（不动 `volumes`），随后只 `nodes/paused.put`；新 `FieldState` 的 `volumes` 初始为空；若复用已有 Grid 调用 `load`，旧 `volumes` 仍保留 | 首个 `FieldState.tick` 前 `freeVolumeAt`/`pressureOf` 对活跃节点返回默认 1.0；首个 tick 的 `gas.tick` 开头清空并填充所有活跃节点。`paused` 节点直到加载并 `refreshAvailability` 后再下一 tick 填。 |
| `displaceBlockedGas` → `GasGrid.relocate`（`FieldState.java:333-349`；`GasGrid.java:1302-1314`） | 每 tick 在 `prepareThermalProbes`/`gas.tick` **之前**；对 `solidForGas(pos)` 的活跃节点按固定方向找第一个非固体邻格整节点搬移 | `relocate` 删除源 key 的节点/速度（不删 `volumes`）；目标 `mergeInto` 直接写 `nodes`（不更新 `volumes`） | 紧接着 `gas.tick` 开头 `volumes.clear()` 并为本 tick 所有活跃节点重新填；因此在 `FieldState.tick` 内搬移后的体积在本 tick 松弛前即按新方块状态重算（源 key 旧缓存被 clear）。若在 tick 外调用 `relocate`（当前生产仅 `displaceBlockedGas`），目标/源的 `volumes` 不会更新。 |
| `GasGrid.tick` 松弛阶段 `mergeInto(next, 同坐标)`（`:807-836`） | 每 tick 活跃节点 | 同坐标 key 在 tick 初已填 `volumes`，值来自 `volumes.put`（`:800-804`），松弛阶段不重算 | 本 tick 内松弛/扩散/advancePlasma 使用 tick 初体积；若方块状态在 tick 中被其它逻辑改变（本 tick 尚未执行到后续系统/事件），本 tick 内仍用旧缓存，直至下一 tick 开头。 |
| `GasGrid.move` via `diffuse`（`:1057-1132`） | `gas.tick` 内，基于旧快照向 6 方向移动；写 `next` map | 目标已有 key：`volumes` 若有则用 tick 初/已有值；目标**新 key**：`volumes` 无条目 → `volumeAt` 默认 1.0；tick 末 `computeIfAbsent` 才补真实 `freeVolume` | `diffuse` 的 `n_eq` 计算（`:1091-1093`）读取源/目标 `volumeAt`：同 tick 新建目标被当作 1.0；但移动后的 `move` 不做压力计算，下一阶段 `advect` 读取 `pressureOf` 时该新 key 仍无缓存 → 1.0，直至 tick 末补录后再应用在 `vent/push/render` 及下一 tick 压力读取。 |
| `GasGrid.move` via `advect`（`:928-1012`） | `gas.tick` 扩散提交后；`nodes=next` 后执行 | `advect` 读 `pressureOf(node)`/邻居压力使用现有 `volumes`；`move` 建新 key 仍无缓存 → 1.0；移动后 tick 末补录 | 新 key 在本 tick advect 的压力/浮力/速度计算中按 1.0 体积；与 `diffuse` 相同，`entrain` 不使用体积但依赖 `conductance`；tick 末补实际值。 |
| `GasGrid.move` via `entrain`（`:856-922`） | `gas.tick` 最后阶段 | `move` 新建 key 同样无 `volumes` 条目（用 1.0）；tick 末 `computeIfAbsent` 补录 | `entrain` 本身不用体积算移动量，但新 key 在 tick 结束前 `pressureOf` 若被调用仍为 1.0；tick 末补全。 |
| `GasGrid.preview/tryDeposit/tryDistribute/inject`（`:503-606`） | 外部调用：`FieldState.inject`/`FieldManager.injectGas`/`vent`、命令；`FormThermal` 液/固→气（`:126-129,171-178`）；`LiquidPhaseChange.deposit`（蒸发/反应释放）；`FormReaction.releaseGas` 等 | 只 `nodes.put`/`putAll` 新/合并 candidate；**不写 `volumes`**。已有 key 的 `volumes` 仍为上次 tick 缓存（可能过期）；新 key 无条目 | 若在 `FieldState.tick` 的 `gas.tick` **之后**发生（`Elesora` ServerTickEvent.Post 顺序：`FieldManager.tick` 先跑，随后逐 level `FinishInteractions.flush`、`LiquidFieldTicker.tick`（蒸发）、`FormItemHeat.tick`、`FormThermal.tickWorld`，`Elesora.java:184-195`），新节点未经过 `gas.tick` 末尾补录，**在当前 tick 余下时间及下一 tick 开始前所有 `pressureOf/partialPressureAt/gasPressureAt` 都按 V=1.0 计算**；下一 tick `gas.tick` 开头 `volumes.clear()` 并为活跃节点填实际体积。命令/事件在 tick 间注入同理，直到下一次 `gas.tick`。 |
| `GasGrid.tryDistribute`（`:544-565`） | `FormReaction.releaseGas` 等 | 先 `preview` 所有目标，成功 `nodes.putAll(staged)`；`volumes` 不变 | 与 tryDeposit 同：新 key 在下次 `gas.tick` 前默认 1.0；多个目标每个都按默认 1.0 进行任何后续压力查询。 |
| `GasGrid.refreshAvailability`（`:467-485`） | 每 `FieldState.tick` 开头（`:134`）；构造器（`:61`）；`FieldState` 创建时 | 对 `paused→nodes`/`nodes→paused` 移动的每个节点删除 `volumes` 与 `velocities`（`:481-482`） | 恢复（paused→nodes）后本 tick 的 `gas.tick` 开头重新填实际体积；进入 paused 后 `freeVolumeAt`/压力查询若按坐标调用返回默认 1.0（无“暂停/未知”区分）。 |
| `GasGrid.clear()`（`:497-501`） | `/elesora gas clear`（`Elesora` 命令 → `FieldState.clearGas`）、`load` 前 | 清 `nodes/paused/velocities`，**不清 `volumes`** | `clear` 后下一次 `gas.tick` 若 `nodes.isEmpty()` 在 `:793-797` 会 `volumes.clear()`；但同一 tick 内后续调用 `freeVolumeAt`（或新节点在同一坐标创建时 `volumeAt`）可能读到旧 `volumes` 缓存，直到下一次 `gas.tick`。仅数值缓存，不复活节点/库存。 |
| `ventBoundary`/`ventBody`/`scaleNode`/`subtract` 删除节点（`:260-258,1365-1437,49-78`） | `gas.tick` 后 `ventAndPush` / 移动时源耗尽 | 删除 `nodes` key 时不删除 `volumes` 条目（`ventBoundary` 只删 `velocities`；`scaleNode` 仅 `target.remove`） | 被删 key 的 `volumes` 残留到本 tick 结束/下 tick `volumes.clear()`；只影响坐标级 `freeVolumeAt` 查询或同 tick 同坐标重建时复用旧值，不影响已删节点（`nodeAt` 为 null）。 |
| `GasGrid.tick` 内 `nodes` 新建后 tick 末填充（`:844-848`） | 每 tick 结束 | 仅对当前 `nodes` 中无 `volumes` 的 key `computeIfAbsent` 调 `volume.at` | 修复本 tick 内输运新建节点的体积；但**不覆盖外部 `tryDeposit` 在 gas.tick 之后创建的新节点**（本 tick 已结束，等下一 tick 开头）。 |
| `GasGrid.setDecay/configure` 等 | 每 tick 配置 | 不改 `volumes`；`minFreeVolume` 变化只影响 `volumeAt` 的下限与下次 tick 写入钳制，不改已缓存值（`volumeAt` 仍 `max(minFreeVolume, cached)`） | 规则 `/reload` 改 `min_free_volume` 后，旧缓存值 < 新下限时读取会采用新下限，但不会立即重算方块几何。 |

## 3. 传输中缓存 vs tick 后读取（G-E14 重点区分）

- **传输中缓存**：`GasGrid.tick` 在第 798-805 行先清空 `volumes` 并只对 tick 初活跃节点填充；随后 `diffuse`（`:1082-1083`）/`advect`（`:934,948-949` 调用 `pressureOf`）/`entrain` 过程中，新生成的目标 key 直到 tick 末 `:844-848` 才有条目，期间 `volumeAt` 返回默认 **1.0**。`diffuse` 的等效摩尔 `n_eq` 使用 `sourceVolume/targetVolume`，同 tick 新目标/新源的体积为 1.0；`advect` 的压力梯度对同 tick 新节点同样按 1.0 体积。源节点的 `volumes` 在 tick 初填充后在整个 `gas.tick` 内不更新（即便节点被合并/移动），所以 `pressureOf` 基于旧缓存与当前 `amount/temperature`（`amount/temperature` 变化，V 缓存固定到下一 tick）。
- **tick 后读取**：`FieldState.tick` 结束后，`gas.tick` 已在末尾为本 tick 内新建的活跃节点补充 `freeVolume`，此后同 tick 的 `ventAndPush`（`ventBoundary` 的 `conductance` 用几何，不用 `volumes`；`pushAtNodes` 的 `pressureOf` 用补录后体积）、`renderGas`/`sendHaze`/`sendGasRender`（渲染只用 amount/color/ionized，不用体积）、仪表（每 20 tick 读 `pressureOf/partialPressureAt`）以及下一 tick 开始前的外部查询读到的是**补录后的实际体积**（前提是节点由 `gas.tick` 输运创建）。
- **外部创建在 gas.tick 之后**：`tryDeposit`/`tryDistribute`（蒸发 `LiquidFieldTicker.evaporate` 在 `FieldManager.tick` 之后；`FormThermal.tryTransition/overheatItem` 也在后；反应释放等）在 `gas.tick` 已结束后写 `nodes`，没有经过 `:844-848` 的末尾补录；因此这些新节点在**下一次 `gas.tick` 开头**（`:798-805`）才获得实际自由体积，期间所有以 `volumeAt` 派生压力/分压的读取（`gasPressureAt`、`pressureAt`、`pressureOf`、`partialPressureAt`、`FieldState.gasTemperatureAt` 不含体积；`ReservoirBody.averagePressure` 的 `gasPressureAt` 等）按 **V=1.0** 计算。若其所在格实际为部分占据方块/非空气（见 §5），压力会先按完整 1.0 格算，直到下一 tick 修正；反之若实际 V=1.0（空气/液体方块）则无差异。命令/注入同理直到下次 `gas.tick`。
- **`volumeAt` 默认值不是未知态**：`freeVolumeAt` 返回 `max(minFreeVolume, getOrDefault(key,1.0))`，无法区分“未加载/暂停/刚创建尚未缓存/真正体积 1.0 的满格空气”；`FieldState.unavailable` 的 `getChunkNow` 只用于 `GasGrid` 活跃/暂停迁移和 `move`/`preview` 目标拒绝，`volumeAt` 本身不检查 chunk/paused。`PressureGaugeBlockEntity.read` 通过 `grid.nodeAt` 只读活跃节点，因此暂停节点的压力表显示为“无记录”（`present=false`），但 `gas.freeVolumeAt(pausedCoord)` 仍返回 1.0；`inventoryNodeAt` 可返回 paused 节点（`plasmaAt` 用），但 `pressureOf` 不检查节点归属。
- **压力读取时序**：任一新节点在创建当 tick 之后的仪表刷新（20 tick 周期）若恰好早于下次 `gas.tick`（例如命令/交互事件在 tick 之间创建气体后立即触发查询），可能读到 V=1.0 派生值；正常 `FieldState` 每 tick 开头 `gas.tick` 会先填体积，故最多影响创建后的同一 tick/事件窗口，无跨 tick 持续错误。静态推导，未运行复现。

## 4. 未加载与暂停边界

| 场景 | 行为 | 代码 |
|---|---|---|
| 活跃节点所在 chunk 不再 `getChunkNow` | `FieldState.tick` 开头 `refreshAvailability` 把它从 `nodes` 移到 `paused`，并删除其 `volumes`/`velocities`；此后不参与 `gas.tick`/扩散/平流/卷吸/等离子/vent/渲染/仪表 `nodeAt`；保留在 `inventory()`（`GasSavedData.save` 会保存；`HeatLedger.report.gas` 纳入） | `FieldState.java:134,316-318`；`GasGrid.java:458-485,1329-1363`（`components` 只读 `nodes`） |
| 暂停节点恢复 | 下一次 `refreshAvailability` 若 `unavailable==false` 移回 `nodes`，删除旧的 `volumes/velocities`（`:481-482`），随后本 tick `gas.tick` 开头 `volumes.clear()` + 按当前方块重新填充所有活跃节点 | `GasGrid.java:467-485,798-805` |
| 读取暂停/未加载坐标的自由体积或压力 | `freeVolumeAt`/`volumeAt` 返回默认 1.0（除非另有残留缓存）；`pressureAt`/`nodeAt` 只从活跃 `nodes` 取节点，未加载/暂停返回 0 或 null；`pressureOf(pausedNode)` 若调用方自行传入 `inventory()` 节点会按 `volumeAt` 默认 1.0 计算（当前调用方 `HeatLedger` 不算压力；仪表只取活跃 `nodeAt`） | `GasGrid.java:608-615,1208-1215,1294-1300` |
| chunk 加载过渡/`getChunkNow` vs `hasChunkAt` | `refreshAvailability`/`move`/`preview` 用 `getChunkNow`（`unavailable`）；`solidForGas`/`condense`/`gasPassage` 等用 `hasChunkAt`；G-E02/G-E06 已记口径差异；`FieldState.freeVolume` 自身没有 `hasChunkAt`/越界守卫，只依赖调用时节点已被 `getChunkNow` 视为活跃，若加载过渡/方块变更出现竞态则可能走 `getBlockState` 区块加载路径；仅静态记录 | `FieldState.java:316-331,351-368,385-390` |
| `GasGrid.load` 首次加载 | `FieldState` 构造先设置 `unavailable` 并按 `getChunkNow` 把存档节点分到 `nodes/paused`；`volumes` 未填；首个 `FieldState.tick` 之前的状态与“默认 V=1.0”一致，首个 tick 开头补填活跃节点 | `FieldState.java:58-63`；`GasGrid.java:487-495`；`GasSavedData.java:25-28,118-120` |
| 区块卸载发生于 tick 之间 | 下一 tick 开头的 `refreshAvailability` 才暂停；此前若外部查询 `nodeAt`/`pressureOf` 仍可能访问仍列在 `nodes` 中的节点（缓存 V 仍为上次 tick 值），无即时卸载 hook；静态边界 | `FieldState.java:134`；`GasGrid.java:467-485` |
| `clear()` 后 | `/elesora gas clear` 只清 `nodes/paused/velocities`，不即时清 `volumes`；下一 tick 空网格 early-return 会 `volumes.clear()`；当前 tick 内 `freeVolumeAt` 可能读旧值；`pressureAt` 因无节点返回 0 | `GasGrid.java:497-501,793-797` |

## 5. 气液占据的实际数据与缺口（G-E14 交强模型）

### 5.1 气体几何判定与体积

- `FieldState.solidForGas(pos)`（`FieldState.java:320-331`）：未加载 chunk → true；门/活板门/栅栏门看 `OPEN`；否则 `state.isCollisionShapeFullBlock(level,pos)`。**液体方块（原版 `LiquidBlock` 与 `SubstanceLiquidBlock`）**：`LiquidBlock.getCollisionShape` 仅在 `CollisionContext.isAbove(STABLE_SHAPE,...)` 且 `LEVEL=0` 且可站立时返回碰撞盒，默认/空 context 返回空；`LiquidBlock.getShape` 恒空（`LiquidBlock.java:81-87,137-139`，G-E06 已核对）；`SubstanceLiquidBlock` 不覆写这两个方法（`SubstanceLiquidBlock.java:21-102` 仅覆写 BE/ticker/neighbor/pickup/onRemove）。因此 `solidForGas` 对液体方块为 **false**（不阻挡气体，也不触发 `displaceBlockedGas` 排挤）。
- `FieldState.freeVolume`（`:351-368`）对液体方块：`state.isAir()` false；collision shape 空 → `getShape` 空 → `getVisualShape`（默认 collision，空）→ `volume<=0` → 返回 **1.0**。即气体与满/部分液体方块同格时自由体积仍为完整 1.0 格（再经 `minFreeVolume` 下限）。
- 对 `ContentField` 液格（通常方块仍是空气/可替换空气/非流体方块）：`getBlockState(pos).isAir()` 为 true → 直接 **1.0**；即使该格有 0.2/0.8 体积液体（`ContentCell.volume`）、多层液体或 `Reservoir` 库存，`freeVolume` 完全不读 `ContentField.cell(pos).volume()`/`ContentField`/`ContentCapacity`/`ReservoirHeat`。
- 对 waterlogged 方块：`FieldState.freeVolume` 只按方块 `BlockState` 的碰撞形状/视觉形状算体积（如台阶/楼梯按碰撞 AABB 体积），不读取 `WATERLOGGED` 属性、含水液体体积或 `ContentField` 单元；`LevelLiquidProjectionMixin` 仅投影流体状态，不改变 blockstate 碰撞体积。满碰撞方块即使 waterlogged 也被 `solidForGas=true`（气体不能进入）；非满碰撞方块气体 void 按 collision shape 计算，与其中水量无关。
- 对完全固体格中滞留节点（`displaceBlockedGas` 六邻皆 solid 时）：`freeVolume` collision 体积 1.0 → `1-1=0` 后 `Math.max(0.02, ...)` → **0.02**，再经 `GasGrid.tick` `max(minFreeVolume, 0.02)`；气体并非 V=0（压力被限制在有限值），同时 `conductance` 因 `solidForGas` 两侧 true 为 0，节点无法输运；属于静态几何边界（G-E06 已记滞留节点，本切片补充 V=0.02 下限事实）。

### 5.2 液体放置/流动是否排挤气体

- 静态检索 `LiquidPlacement.java`、`LiquidFieldManager.java`、`ContentField.java`、`ContentCapacity.java`、`SubstanceLiquidBlock.java`、`SubstanceFlowing.java` 中无 `GasGrid`/`FieldState.gas`/`gasPressure`/`gasGrid`/`gasPassage` 调用（仅有 `FieldManager.temperatureAt` 与液体自身的 `displaced` 液体队列/`displaceDetached`）。`LiquidPlacement`/`LiquidFieldManager.add/insert/restore`/`ContentField.put` 只改变液体 field/方块/液体 displaced 队列；**不会排挤/移动/删除同格气体节点，也不会按液体体积缩小气体自由体积或增加气体压力**。
- `SubstanceLiquidBlock.onRemove`/`SubstanceFlowing`/`LiquidFieldManager.distributeDisplaced` 只处理液体 displaced/重建，不触碰气体；`FormThermal.tryTransition` 液相分支（`FormThermal.java:121-125`）把方块置 AIR 并 `LiquidFieldManager.add(...)`，也不读取/移动原位气体（气体若同格仍保留 V=1.0）。
- `LiquidPhaseChange.deposit`（`LiquidPhaseChange.java:75-84`）：先 `FieldState.gasPassage(pos, pos.above())`（只查越界/两端 `hasChunkAt`/`conductance>0`，不查液体体积/气体体积），再 `tryDeposit(pos.x, pos.y+1, pos.z, batch, temperature, consume)`，即液体蒸发/反应释放的气体写入**上方格**，不写入原液格；`LiquidFieldTicker.evaporate`（`LiquidFieldTicker.java:155-215`）先对 `pos` 调 `gasPassage(pos,pos.above())`、用上方格 `gasPressureAt(pos+0.5, y+1.5)` 做相态判定，split 后 `vaporize` → `deposit`（再次 `gasPassage`）→ `tryDeposit(pos.above())`；`Consume` 只更新 `field.put(pos, remaining)`。`SubstanceLiquidBlockEntity.evolve/evaporate`（`:546-577`）走同一 `LiquidPhaseChange.vaporize/deposit`（上方格）；`LiquidReaction.release`（`:449`）也调用 `LiquidPhaseChange.deposit(level,pos,...)`（上方格），失败回退液体。
- `SubstanceLiquidBlockEntity.condense`（`:579-638`）：从半径 `condensation.radius` 内的气体节点按 `neutralPressuresBySpecies` 选择并 `absorbIdentity` 扣减气体，写入自身 `ContentCell`；只按气体分压/饱和压选择，不检查同格液体体积与气体自由体积的联合几何（且 `condense` 目前仅由 `/elesora condense` 命令 `Elesora.java:1700` 与测试调用，不在 `SubstanceLiquidBlock` 的 20 tick `diffuse` ticker 中自动执行；`SubstanceLiquidBlock.getTicker` 仅调 `holder.diffuse`，`:51-61`）。
- `FormThermal.tryTransition`/`overheatItem`（`:121-129,171-178`）：气化时 `tryDeposit(pos,..., consume=setBlock(pos, AIR)...)`（或物品缩栈），preview 阶段只查 `committedSource`/`paused`/`unavailable.blocked`（chunk 未加载）/温度/预算，**不检查目标格是否空气、是否含液体、是否 `solidForGas`**；`LiquidPhaseChange.deposit` 的 `gasPassage(pos,pos.above())` 也只保证液格到上方格的几何导通，若上方格是液体/非满碰撞方块/场液格，`gasPassage` 仍可 >0 并允许 `tryDeposit` 写入，气体与液体可能在同格/相互重叠而各自账本独立。
- `GasGrid.preview` 的 `unavailable.blocked` 实际是 `FieldState.unavailable`（`getChunkNow==null` 的 chunk 未加载），不是 `solidForGas`；`paused`/`budget`/温度/commit 校验之外不拒绝固体或液体占据；因此 `tryDeposit` 是否避免固体/液体格完全依赖调用方前置检查（如 `LiquidPhaseChange` 的 `gasPassage`、`FormThermal` 的方块/位置条件等）。当前生产 depositor 的显式检查不统一。

### 5.3 联合结算/几何缺口结论

- **现状实际数据**：气体节点与液体库存是两套独立账本；气体自由体积 `V` 只由方块 `BlockState` 碰撞/形状推导（空气/液体方块=1.0；部分方块按碰撞形状体积扣减；固体滞留=0.02；新/未缓存=默认 1.0）；液体体积（`ContentCell.volume`、`ReservoirHeat.State.volume`、水浸含量）不进入 `V`，液体放置/流动不移动/排挤气体，气体也不读取液体体积；压力与分压只用 `n/T/V` 的气体侧派生。
- **交强模型/H-G1/H-G3**：需要明确“同格气液占据”的几何/体积合同（液体体积是否从气体自由体积扣除、部分占据/多层液体/水浸/多孔方块的体积分配、气液同格是否允许或需排挤/位移）、相变路径的联合提交与守恒（气液同格时压力/分压/温度/能量是否共享；当前无联合结算），以及 `tryDeposit` 是否应在库层拒绝固体/液体目标或由调用方统一检查。本切片只记录，不改变几何/体积/相变语义，也不擅自添加补偿账或排挤行为。

## 6. 现有文档与测试（仅静态引用）

- `docs/systems/07-materialize.md:5` 描述扩散用分压差并把目标分压换算到源格温压/自由体积；`:9` 记录“输运结束时，为本 tick 新建的气体节点补充当前位置自由体积缓存，使本 tick 后的压力读取不默认把部分占据的空腔当作完整空格。物体形状、液体占据及缓存失效的完整几何合同仍需另行核对”。本审计确认：该“tick 结束补全”只覆盖 `GasGrid.tick` 内由输运创建的节点（`:844-848`）；由 `tryDeposit`/`tryDistribute` 在 `gas.tick` 之后（如 `LiquidFieldTicker.evaporate`、`FormThermal`、命令/事件）创建的节点到**下一次** `gas.tick` 开头才补全，之前仍按默认 1.0；且液体占据确未进入几何计算，符合文档“合同仍需另行核对”的未完成状态。文档此两行自身未改。
- `docs/GAS-EMERGENCE-HANDOFF.md:18`：“新建气格在本轮结束补全自由体积。代码仅编译，未证明…气液占据及跨存储能量守恒。” 本审计补充区分：本轮结束补全仅限 `gas.tick` 内输运节点；外部 depositor 创建的气格延后到下轮开头。
- 相关测试（未运行，仅静态参照）：`RefactorGasHandoffTest`（`sealed(table, freeVolume)` 用 `grid.tick(TEMPERATURE, sealed, (x,y,z)->freeVolume)` 验证 `freeVolumeAt` 被写入/钳制）、`GasDaltonTest`（`compressed.freeVolumeAt(0,0,0)==0.5`）、`H1WbGasPartialPressureTest`/`H1Task6GasFormulaGroupingTest`（自由体积与分压比值）、`H1WbThermoBoundaryTest`（半体积/下限钳制）。这些测试只覆盖 `tick` 后补录/钳制路径，不覆盖 tick 内新节点默认 1.0、`tryDeposit` 后本 tick 默认 1.0、气液同格自由体积或未加载暂停 `freeVolumeAt` 语义；全部未执行。

## 7. 静态风险清单（未改代码）

1. **传输中默认 1.0**：`diffuse/advect/entrain` 同 tick 新建目标 key 在 `volumes` 无缓存时按 V=1.0 读取（`diffuse` 的 `n_eq`、`advect` 压力梯度、`move` 后续步骤），tick 末才补实际值；与 `FieldState.freeVolume` 的实际部分方块体积可能不同。是否应在本 tick 内即时补录（而非 tick 末）涉及输运语义/性能，交强模型/H-G1，未改。
2. **gas.tick 之后外部 depositor 的默认 1.0 窗口**：`tryDeposit`/`tryDistribute` 不更新 `volumes`；`LiquidFieldTicker.evaporate`/`FormThermal`/反应等发生在 `FieldManager.tick` 之后，新节点直到下 tick 开头才获得实际体积；期间 `gasPressureAt`/`pressureOf`/仪表等按 V=1.0 计算（若目标格为非空气/部分占据，可能短暂偏小压力）。需运行验证时间窗口/仪表刷新是否可见，并在模型层决定是否即时重算/标记未知。
3. **`freeVolumeAt` 默认值不可区分未知/未加载/暂停/新建**：返回 1.0，无 source 标记或 WARN；`volumeAt` 不检查 chunk/paused；仅缓存数值，测试/诊断能看出但玩家侧无诊断。G-E14 允许局部显示诊断但本次未添加（需授权与设计）。
4. **`clear()`/节点删除不清 `volumes`**：`GasGrid.clear()`（`:497-501`）、`ventBoundary` 删除节点（`:1429-1430` 只删 `velocities`）、`scaleNode` 空节点移除、`subtract` 源耗尽均不删 `volumes`；通常下 tick `volumes.clear()` 清理，但同 tick 坐标级 `freeVolumeAt` 或同坐标重建可能复用旧缓存；`clear()` 后到下次 `gas.tick` 的窗口同样可能读到旧 `volumes`。只是缓存陈旧，不产生节点/库存。
5. **`relocate` 不删源 `volumes`/不更新目标缓存**：在 `FieldState.tick` 中 `displaceBlockedGas` 后紧接 `gas.tick` 会全量重填故无影响；若未来新增 tick 外 `relocate` 调用，需补 `volumes`/`velocities` 维护。当前生产调用仅 `displaceBlockedGas`（`FieldState.java:344`）。
6. **`FieldState.freeVolume` 无加载/高度守卫**：`volume.at` 在 `gas.tick` 中只对活跃（`getChunkNow` 非空）节点与新目标调用，但 `getChunkNow`/`hasChunkAt` 口径差异、区块加载过渡或方块变更竞态下可能走到 `Level.getBlockState` 的 chunk 访问路径（G-E06 已记）；`freeVolume` 直接查询也不检查越界（越界 `VOID_AIR.isAir()` → 1.0）。
7. **液体不排挤气体 / 不缩自由体积**：既有液体方块与 `ContentField` 液格中气体 V=1.0；`LiquidPlacement`/`LiquidFieldManager`/`ContentField` 无 gas 交互；`solidForGas` 对液体 false 使 `displaceBlockedGas` 不搬移同格气体；气体可能被液体/液体场同格共享一个 V=1.0 的节点；水浸方块按碰撞形状 V 与水量无关。完整几何/联合结算交强模型。
8. **相变/沉积目标检查不统一**：`tryDeposit` 库层只拒绝 chunk 未加载/paused/预算/温度/commit 失败，不拒绝固体或液体目标；`LiquidPhaseChange.deposit` 的 `gasPassage(pos,pos.above())` 只验导通（且 `tryDeposit` 目标上方格）；`FormThermal` 气化依赖 `consume` 把方块设 AIR，但 preview 阶段未检查 `solidForGas`/液体；`LiquidReaction.release` 与蒸发路径同用上方格。若未来液体/固体目标需要拒收或排挤，应先定合同，不在本切片改。
9. **`minFreeVolume`/`freeVolume` 双重钳制**：`FieldState.freeVolume` 下限 0.02，`GasGrid` 再以规则 `minFreeVolume`（可低至 0.002 或默认 0.02）取 max；`volumeAt` 对未缓存 1.0 不再受上限影响（恒为 1.0），规则改 `min_free_volume` 后已缓存值通过 max 生效但几何不立即重算。属模型/规则合同，未改。
10. **等待运行验证**：上述均仅静态阅读；没有执行代码、命令、测试或客户端。待用户授权后可按 G-E09/G-E17 与观测方案验证：同 tick 新节点输运前后压力读取、/elesora condense/蒸发/FormThermal/命令注入后仪表与 `/elesora world field` 的 P/V 时序、暂停/重载/`/reload` `min_free_volume` 后的 `freeVolumeAt`、液体放置/水浸/多层液体同格气体压力与粒子变化、`clear()` 后缓存、以及液体排挤/同格占据设计确定后的对照实验；不得把静态推导当运行通过。
