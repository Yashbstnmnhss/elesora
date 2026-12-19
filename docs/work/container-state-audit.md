# E06 审计：容器状态持久化——代码事实与文档漂移

状态：已完成（只读）。基线 `1f6805e`。未改生产代码，也未改 AGENTS.md（最高权威文档，漂移交整合者裁决）。

## 代码事实

`ContainerStateSavedData` 是真实存在的 `SavedData`（`ContainerStateSavedData.java:20-30`），存于 SavedData 名 `elesora_container_state`（`:21`），随 vanilla world save 自动落盘（无显式 force）。
- 数据结构：`Map<String, ContentCell>`，按 id 排序的 TreeMap（`:24`）；NBT `spaces` 列表，每项 `ContentField.writeCell` + `id`（`:116-140`），无 version 字段。
- 所有权：`put/remove/clear` 调 `setDirty()` 并 `ContainerStateHolder.publish`（`:37-75`）；`load` 同样 publish（`:126`）。
- 错误路径：`rescan(Predicate)` 丢弃不再有效的空间并 WARN（`:93-109`）。

## 生产接线（非仅测试）

| 调用者 | 操作 | 证据 |
|---|---|---|
| `ContainerStateBlockEntity` | `onLoad` 从 SavedData 取回 cell；`setCell` 写入 | `ContainerStateBlockEntity.java:64,81,109` |
| `WorkstationContainer` | `state/put/remove` | `WorkstationContainer.java:32,45,53` |
| `ContainerCarrierTransfer` | 读 `state(container.spaceId())` | `ContainerCarrierTransfer.java:86,94` |
| `Elesora` 200 tick | `ContainerStateSavedData.get(level).rescan(level)` | `Elesora.java:144` |

## 测试覆盖（真实断言，非空壳）

`ContainerStateSavedDataTest`：5 个方法——save/load 往返保留 mol/体积/温度（`:35`）、Holder 只读视图（`:55`）、rescan 只丢缺失空间且 WARN（`:72`）、空间身份与位置互转（`:93`）、空 cell 不存（`:102`）。

## 支持范围与边界

1. **仅单格空间**：`ContainerSpace.of(BlockPos)` 生成 id，`posOf` 能从 id 还原位置（`ContainerStateSavedDataTest:93-99`）；`posOf("room:1,2,3")` 返回 null。因此 `rescan(ServerLevel)` 的验证谓词 `posOf(id) != null && isContainer(...)` 会丢弃所有 `room:*` id。多格房间空间在当前 rescan 实现下不能被持久保留。
2. **无 schema 版本**：格式变化没有迁移路径（与 F07 中两个 archive 相同）。
3. **归属**：`ContentField` 是同一格液体的另一持有者；容器状态写入时是否同步 `ContentField` 由 `WorkstationContainer`/`ContainerStateBlockEntity` 负责，`ContainerStateSavedData` 本身不管理跨账本一致性。

## 文档漂移

`AGENTS.md §9` 写“容器状态持久化尚未实现”，但代码已实现且有生产接线与测试。冲突文档：
- `DESIGN.md:2574`：`ContainerStateSavedData: Map<id, State>`，多格房间用指纹 + SavedData。
- `DECISIONS.md:313`：CT2/CT7 容器状态持久化已定。
- `docs/work/container-playable-mvp.md:10,15,17,30`、`workstation-mvp.md:18,30`：描述真实管道。

准确说法应是：单格容器状态持久化已实现；多格房间空间在 `rescan` 时会被丢弃，且无版本字段。是否更新 AGENTS.md 属最高权威文档的裁决，交整合者。

## 未覆盖

- 未运行 GameTest 验证真实世界重启后容器状态保留；上述为源码与单测静态证据。
- 未检查外部模组通过 `ContainerSpace` 写入的 id 是否都能通过 rescan。
