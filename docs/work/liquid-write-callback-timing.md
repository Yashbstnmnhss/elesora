# D34 时序表：液体写入、移除与回调入口

状态：已完成（只读源码审计；MCP 可用，仅核实了 `spreadTo` 的位置语义）。基线 `3e28f9c`。
本表只描述**当前代码事实**，不声称任何跨存储原子性。

## 1. 方块实体写入入口

| 入口 | 先验读取 | 写入/提交点 | 回调 | 拒绝反馈 | 可重入 | 未加载区块 | 替换行为 |
|---|---|---|---|---|---|---|---|
| `setCell`（`SubstanceLiquidBlockEntity.java:69-77`） | 无，直接接受 value/null | `cell` 字段 → `LiquidCellIndex.add` → `refresh` → `sync`（`setChanged`）→ `syncLevel`（按体积改 blockstate `LEVEL`，flag 2） | `syncLevel` 内 `setBlock`（同方块换 state，不触发 `onRemove`） | **无（void）** | 可在 `onPlace`/其它写入者中调用；`syncLevel` 只读状态 | 需要 `ServerLevel` 才登记索引；方块本身必已加载 | 若当前位置已不是 `SubstanceLiquidBlock`，`syncLevel` 直接返回，但 cell 仍被写入内存 |
| `setContent`（`:253-271`） | 读 `fluidAmount()`（blockstate level）与元素表 | 重建 `composition/properties/cell` → `setChanged` → `sync` | 无 | **无（void）** | 会**覆盖**现有 cell（不是转移） | 同 `setCell` | 不检查方块类型；覆盖后 cell 由 level 级数重建，原有 mol 细节丢失 |
| `drain`（`:222-236`） | 读当前 `cell` | `cell = remaining` → `refresh`；若空则 `setBlock(AIR, 3)`，否则 `sync + syncLevel` | 空时 `setBlock` 触发 `onRemove`（新 state 为空气） | 返回 `ContentCell.EMPTY` 表示未取到 | 返回后才把 portion 交给调用者 | 只有 `ServerLevel` 才改方块 | 空时整块替换为空气，`onRemove` 中 `newState.isAir()` 使 displaced 保持空，不重复发放 |
| `transferTo`（`:202-220`） | `LiquidTransfer.plan(table, cell, target.cell, requested, FULL)` | **先改源** `cell = plan.source()`，再 `target.setCell(plan.target())`，然后源 `refresh`，空则 `setBlock(AIR,3)` 否则 `sync + syncLevel` | 目标 `setCell` 的 `syncLevel` | 返回 boolean；plan 为 null 时不改任何一侧 | 目标写入失败无回滚（当前实现不会失败，但没有事务） | 不检查目标区块是否加载；跨区块无 WAL | 源空时替换为空气 |
| `addSpecies`（`:273-292`） | 读 `cell` 与元素表 | `cell.addAtTemperature(...)` → 若变化：写 `cell`、`refresh`、`react(server)`、`sync`、`syncLevel` | `react` → `LiquidReaction.react`（可改 cell、气体、储层） | 返回 `rejectedVolume`；未变化直接返回拒绝量 | `react` 可能再次改 cell，但只作用于本格 | 需要 `ServerLevel` 才 react | 不替换方块 |
| `diffuse` / `equalize`（`:294-361`） | 邻格必须 `hasChunkAt`、有 BE、非空；本格非空 | `equalize`：**先** `to.addSpecies(...)` 记入目标，**再** `from.cell = removeFraction(...)` 扣源，随后 `from.react/sync/syncLevel` | 目标 `addSpecies` 内的 `react` | `addSpecies` 返回拒绝量，用 `accepted = volume - rejected` 决定源扣减，正常路径不复制；若两步之间崩溃则目标已记、源未扣 | `addSpecies` 不会递归回 `equalize`（react 只处理本格） | 未加载邻格跳过；不加载 | 不替换方块；无 WAL |
| `evolve` → `evaporate`（`:395-419`） | `LiquidPhaseChange.split` 按蒸发速率拆分 | `LiquidPhaseChange.vaporize(..., remaining -> { if (cell != split.source() || isRemoved() || level.getBlockEntity(worldPosition) != this) return false; cell = remaining; return true; })` | 气体 `tryDeposit` 的回调内做版本校验 | 版本不符返回 false，气相不入账 | 回调可能被 `tryDeposit` 拒绝时不执行 | 依赖已加载方块 | 不替换方块 |
| `condense`（`:430-...`） | 气压、饱和压、cell 容量 | 选物种后向 cell 注入冷凝量 | 无 | 返回 boolean | 无 | 依赖已加载 | 不替换方块 |
| `setRemoved`（`:631-636`） | 无 | `LiquidCellIndex.remove(server, pos)` → `super.setRemoved()` | 原版移除 | 无 | 无 | 只在 `ServerLevel` 登记 | 方块已移除后的清理；不写 LiquidCellArchive（见 `setChanged :619-628`） |

## 2. 方块与流体回调

| 入口 | 事实 | 风险 |
|---|---|---|
| `SubstanceLiquidBlock.onRemove`（`SubstanceLiquidBlock.java:50-71`） | 原版先替换方块状态再调用 `onRemove`（既有记录，本轮未重新推导）。代码：若新 state 非空气且无流体且该位置仍有我们的 BE，读取 `holder.cell()` 作为 displaced；先 `LiquidCellArchive.remove`；`super.onRemove`；之后对 displaced 按当前容量 split，余量 `spill`，部分 `restore` 回原位置。 | 不能取消替换。若在 `onRemove` 时旧 BE 仍存在，`restore` 会把液体写回一个已被替换的位置（字段与方块互转），这是已知边界。 |
| `pickupBlock`（`:74-86`） | `LEVEL != 0` 或流体无桶则返回空；否则用 BE 的 composition + 完整 cell 构造桶栈，然后 `level.setBlock(pos, AIR, 11)`。 | **忽略 `setBlock` 的返回值**：若替换失败，桶栈已携带内容而方块仍在 → 可复制。没有容量检查（桶本身是唯一目标）。 |
| `SubstanceFlowing.spreadTo`（`SubstanceFlowing.java:106-130`） | 本轮 MCP 核实：原版 `FlowingFluid.spreadToSides:145-148` 传入的 `pos` 是**目标格**，`spreadTo:237-247` 对 `$$1` 执行 `setBlock`。因此 `!server.hasChunkAt(pos)` 检查的是目标区块。守卫：目标无 field cell、无 nosso BE；`super.spreadTo` 先创建目标；随后再检查源非空、目标 BE 存在且目标 cell 为空，才 `from.transferTo(to, wanted)`。 | `transferTo` 的 boolean 被忽略：目标已创建但转移被拒时留下空目标块（D29 反例）。无 WAL；跨区块的目标创建与转移不是一次提交。 |

## 3. 调用者

| 调用者 | 调用 | 说明 |
|---|---|---|
| `SubstanceLiquidBlock.java:44`（ticker） | `holder.diffuse(server)` | 每 tick，未加载邻格跳过 |
| `SubstanceFlowing.java:74` | `source.transferTo(lower, ...)` | 向下优先；成功后 wake 源/目标 |
| `SubstanceFlowing.java:88` | `source.levelNetwork(level)` | 水平联合结算（唯一 WAL 提交点） |
| `SubstanceFlowing.java:129` | `from.transferTo(to, wanted)` | 目标由原版 `spreadTo` 创建之后 |
| `LiquidFieldTicker.java:298` | `lower.setCell(plan.target())` | 向下转交；无 WAL |
| `LiquidFieldTicker.java:366` | `holder.setCell(cell)` | 方块液体循环写入；逐个 `setCell` |
| `LiquidFieldManager.java:69` | `holder.setCell(mixed)` | 混合写入 |
| `LiquidFieldManager.java:363` | `holder.drain(volume)` | 取液 |
| `LiquidFieldManager.java:380` | `holder.setCell(remaining)` | 取液后的剩余写回 |
| `SpongeContent.java:50` | `holder.drain(volume)` | 海绵吸收 |
| `Elesora.java:1732,1753` | `holder.condense/evolve` | **调试命令** `/elesora liquid condense|evolve`，不是 ticker 驱动 |

## 4. 结论与交强模型

- 唯一有持久化日志的路径是 `levelNetwork` 的跨区块水平批次（先写 WAL 再发布内存）。其余写入入口（`transferTo`、`diffuse/equalize`、`setCell` 调用者、`spreadTo`）都是单侧或先目标后源的内存写入，崩溃时可能重复或丢失。
- `onRemove` 无法阻止方块替换，且 `restore` 可能写给已替换的位置。
- `pickupBlock` 忽略 `setBlock` 结果。
- 这些都需要统一的跨存储提交协议（H），普通模型只记录，不自行接线。

## 未覆盖

- 未运行任何 GameTest；本表是源码与一次 MCP 原版片段的静态结果。
- `onRemove` 时旧 BE 是否仍可读取依赖原版 `Level.setBlock` 内部顺序，本轮未重新推导，只沿用既有记录。
