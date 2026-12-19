# F07 审计：单次流体/热量操作的保存参与者

状态：已完成（只读盘点）。基线 `273b049`。未运行 Gradle，未改任何生产代码。

## 参与者表

| 参与者 | 存储位置（file:line） | 版本/模式 | 保存触发 | 时机分类 |
|---|---|---|---|---|
| **FluidCheckpoint**（维度主档） | SavedData 名 `elesora_fluids` → `data/elesora_fluids.dat`；`FluidCheckpoint.java:20,66-78` | `version=2` 写入（`:183`），加载要求 2（`:138`），v1 迁移 `:69,167-179`；旧键 `elesora_liquid`/`elesora_reservoir_heat`/`elesora_gas`/`elesora_heat_ledger`/`elesora_content_ledger`（`:104-107`） | `setDirty` 经 `FluidPart` 委托；`ServerStopping`/`ServerStopped` 时 `FieldManager.saveAll`（`Elesora.java:181-185`）；无 force | 正常关服 / vanilla 自动保存（非逐写） |
| **LiquidJournal**（WAL） | `DimensionType.getStorageFolder/.../data/elesora_liquid.wal`；`LiquidJournal.java:58-62` | 帧头 16 B：magic `0x454C4A31`、size、`~size`、CRC32C（`:37,73-88`）；NBT `{id:long,cells:≤64}`（`:117-127`）；行含 `pos/generation/previous/before/after` 完整 cell（`:373-384`）；序列号 `id=sequence+1`（`:387`）；上限 4 MiB/64 MiB（`:38-39`） | 仅在 `SubstanceLiquidBlockEntity.levelNetwork` 水平批次跨区块时 `commit`（`SubstanceLiquidBlockEntity.java:164-182`），先写盘再发布内存；`FileChannel.force(true)`（`:411`）；压缩用临时文件 + `ATOMIC_MOVE`（`:255-257`）；失败后暂停后续跨区块提交 | **逐写同步 force** |
| **PlayerFluidExchange**（玩家/区块） | 玩家 NBT `Player.PERSISTED_NBT_TAG` → key `elesora_fluid_<dim>` / `...@<chunkLong>`（`PlayerFluidExchange.java:26,30-36,122-128`）；区块附件 `inventory_exchanges`（`ElesoraComponents.java:53-55`）按玩家 UUID 分（`:62`） | `entries` 列表，窗口 32（`:25`），`id` 为 long（`:140-183`）；**无 version 字段** | `commit` → `chunk.setUnsaved(true)`（`:65`）；`execute` → `personal.put`（`:220`）；reconcile → `inventory.setChanged()`（`:287`）。登录 `PlayerLoggedInEvent`（`:239-249`，注册 `Elesora.java:119`）、区块发送 `ChunkWatchEvent.Sent`（`Elesora.java:120-126`）。**未发现登出保存钩子** | vanilla 玩家/区块保存 |
| **LiquidCellArchive**（卸载区块液体热） | SavedData `elesora_liquid_cells` → `data/elesora_liquid_cells.dat`；`LiquidCellArchive.java:20,25-28` | `posLong → heat=C·T`；NBT `cells[{pos,heat}]`（`:119-140`）；**无 version** | `SubstanceLiquidBlockEntity.setChanged/onLoad`（`:619-628,607-617`）、方块 `onRemove` 删除（`SubstanceLiquidBlock.java:58`） | vanilla 自动保存 |
| **FormBlockArchive**（卸载区块 Form 热） | SavedData `elesora_form_cells` → `data/elesora_form_cells.dat`；`FormBlockArchive.java:19,24-27` | 同上 `cells[{pos,heat}]`；**无 version** | `FormBlockEntity.setChanged/archiveHeat/onLoad`（`:211-235`）；每 200 tick `FormBlockArchive.reconcile`（`Elesora.java:142-145`） | vanilla 自动保存 + 200 tick reconcile |
| **ContentField / GasSavedData** | 无独立文件，为 FluidCheckpoint 子键 `cells`/`gas`（`ContentField.java:27,84-86`；`GasSavedData.java:20,37-39`） | 继承 checkpoint v2；`GasSavedData.needsSnapshot()`（`:30-32`） | `put/clear` → `setDirty` 委托；gas 存在时持续让 checkpoint 保持 dirty；`GasSavedData.capture()` 主代码无调用 | vanilla 自动保存（经主档） |
| **LiquidCellIndex** | 静态 `ConcurrentHashMap`，按维度字符串键（`LiquidCellIndex.java:16-19`） | 无 | BE `onLoad` 填充、`setRemoved` 清理、tick `resume`（`:27-63`） | **纯内存，不落盘** |
| **SubstanceLiquidBlockEntity**（区块 BE） | 区块 NBT，BE 类型 `ModBlockEntities.SUBSTANCE`（`:54`）；键 `composition/properties/pending_vapour/liquid_cell`（`:44-47`）+ `liquid_generation/liquid_revision`（`:656-657`） | `saveAdditional`/`loadAdditional`（`:650-702`）；WAL 世代/版本字段 | `sync()`→`setChanged()`（`:551-554`），同时写 `LiquidCellArchive`；`onLoad` 做 WAL ack/recover（`:573-596`） | vanilla 区块保存（无显式 flush） |
| **FormBlockEntity**（区块 BE） | 区块 NBT，BE 类型 `ModBlockEntities.FORM`（`:42`）；键 `composition/temperature/structure/reaction_*`/`phase_change_*`（`FormBlockEntity.java:245-310`） | 无 version | `setChanged()`→`super` + `FormBlockArchive.update`（`:229-235`） | vanilla 区块保存 |

## 文档证据（保存顺序）

- `H1-IMPLEMENTATION.md:91`：WAL 只在跨区块水平批次写入，是存档的一部分；先校验并强制写盘，再发布内存结果；失败阻止后续批次。
- `H1-IMPLEMENTATION.md:92`：完整帧是提交单位；尾部不完整帧不参与恢复；世代/版本识别重建；压缩要求磁盘版本全部成员确认。
- `H1-IMPLEMENTATION.md:94`：已知边界含“玩家数据和区块分离保存”。
- `CROSS-CHUNK-RECOVERY-EVIDENCE.md:18,26,32`：旧工具为静态源码审计，**不是断电测试**；无磁盘写序、玩家/区块顺序、断电缓存、完整 `onLoad` 时序证据；`save-all`/`stop` 属正常保存而非断电。
- `ARCHITECTURE.md:3`：跨实体/区块/玩家第三方容器的原子性**不是已实现保证**。

## 未知 / 未验证

1. `force(true)` 与 `ATOMIC_MOVE` 在真实文件系统上的断电持久性（`CROSS-CHUNK-RECOVERY-EVIDENCE.md:26,32`）。
2. WAL、主档、区块 BE、玩家 NBT、两个 archive 之间的跨文件原子性与真实磁盘写序（`H1-IMPLEMENTATION.md:94`、`ARCHITECTURE.md:3`）。
3. vanilla 自动保存时玩家 vs 区块 vs 主档的先后顺序；代码中**无登出保存钩子**（只有登录/区块发送时 reconcile）。
4. `LiquidCellArchive`/`FormBlockArchive`/两个 BE 均**无 schema/version 字段**，格式变更无已文档化迁移。
5. `DECISIONS.md:162` 声称 GasSavedData“每 200 tick/停服保存”，但当前 200 tick 块只做 `FormBlockArchive.reconcile` + `ContainerStateSavedData.rescan`（`Elesora.java:142-145`），该文档漂移未解。
6. `planRecovery`/`recover`/`wakeLoaded` 仍是内存规划，未接世界冻结与联合提交（`H1-IMPLEMENTATION.md:11,92`）。
7. 本轮未运行任何测试或 GameTest；以上均为源码与文档静态证据。
