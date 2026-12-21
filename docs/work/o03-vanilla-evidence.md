# O03 · 原版 1.21.1 证据索引（2026-12-21）

状态：只读取证，**未接代码**。所有值来自 `mc-ai-coding.get_minecraft_source`（MC 1.21.1，mojmap，缓存命中），行号为该工具返回的真实反编译源码行号。只有下列 `1.21.1 exact` 值可作为绑定依据；`docs/ANCHORS.md` 已被核对：其中只有 `ItemEntity 39-41,174-188`（6000 tick 消失），压力板与合堆/拾取无既有锚点。

取证方式说明：本次在隔离 worktree 中领取任务，但 `opencode.json` 被 `.gitignore:12` 忽略，worktree 内 `mc-ai-coding` MCP 不可用；临时把会话移回主目录取证，再移回 worktree 写本文。这是流程摩擦，不是产品缺陷。

## 1. 测重压力板（`WeightedPressurePlateBlock` + `BasePressurePlateBlock`）

| 事实（1.21.1 exact） | 源码位置 | 用途 / 边界 |
|---|---|---|
| `max_weight` codec 为 `Codec.intRange(1, 1024)` | `WeightedPressurePlateBlock.java:20` | 权重上限是数据字段，范围 1–1024 |
| `POWER` 是 `BlockStateProperties.POWER`（0–15 整数） | `WeightedPressurePlateBlock.java:26,66-69` | 红电强度完全来自 block state，不由显示读数决定 |
| `getSignalStrength`：`count = min(getEntityCount(level, TOUCH_AABB.move(pos), Entity.class), maxWeight)`；`count > 0` 时返回 `ceil(min(maxWeight, count) / maxWeight * 15)`，否则 0 | `WeightedPressurePlateBlock.java:41-49` | 信号按**实体个数**、再按 `max_weight` 归一到 0–15；不是质量、不是堆大小 |
| 触碰盒 `TOUCH_AABB = (0.0625,0,0.0625)–(0.9375,0.25,0.9375)` | `BasePressurePlateBlock.java:27` | 判定区域 |
| `getEntityCount` 过滤 `EntitySelector.NO_SPECTATORS` 且排除 `isIgnoringBlockTriggers()` 的实体 | `BasePressurePlateBlock.java:136-138` | 旁观/忽略方块触发的实体不计入 |
| 保持按下时间：普通压力板 20 tick，`WeightedPressurePlateBlock` 覆写为 10 tick | `BasePressurePlateBlock.java:43-45`；`WeightedPressurePlateBlock.java:62-63` | 松开后延迟调度 tick 再重算 |
| `checkPressed` 变化时 `setBlock(state, 2)`、更新自身与下方邻居、播放 click 音效/游戏事件、按 `getPressedTime()` 调度 | `BasePressurePlateBlock.java:81-103` | 红石更新只由 POWER 变化触发 |
| `getSignal` 返回 POWER；`getDirectSignal` 只有 `Direction.UP` 返回 POWER；`isSignalSource` 恒真 | `BasePressurePlateBlock.java:122-134` | 侧向/下方取强规则 |

D06（测重压力板）必须遵守：**原版红石信号保持不变**，悬浮质量读数只能是旁路的只读展示；不得用质量写 `POWER`，也不得让显示改变 `getEntityCount` 的实体集合。

## 2. 掉落物 `ItemEntity`

| 事实（1.21.1 exact） | 源码位置 | 用途 / 边界 |
|---|---|---|
| `LIFETIME = 6000`，`INFINITE_PICKUP_DELAY = 32767`，`INFINITE_LIFETIME = -32768`，初始 `health = 5` | `ItemEntity.java:39-44` | 生命周期与特殊哨兵值 |
| `tick`：空 stack 直接 `discard`；`pickupDelay > 0 && != 32767` 时递减；`age != -32768` 时递增；`age >= 6000` 时 `discard` | `ItemEntity.java:120-127,174-188` | 拾取延迟与消失时序 |
| 合堆频率：跨格时每 2 tick，否则每 40 tick；仅服务端且 `isMergable()` | `ItemEntity.java:166-172` | 合堆不是每帧发生 |
| `isMergable`：存活、`pickupDelay != 32767`、`age != -32768`、`age < 6000`、`count < maxStackSize` | `ItemEntity.java:221-224` | 满堆不再接收 |
| `mergeWithNeighbours`：扫描 `boundingBox.inflate(0.5, 0.0, 0.5)` 内其他可合并 `ItemEntity` | `ItemEntity.java:207-219` | 合堆空间范围 |
| `tryToMerge`：双方 `target` UUID 相同且 `areMergable`；大堆吸收小堆 | `ItemEntity.java:226-236` | 不同 target 不合堆 |
| `areMergable`：`a.count + b.count <= b.maxStackSize` 且 `ItemStack.isSameItemSameComponents(a, b)` | `ItemEntity.java:238-240` | **组件不同不合堆**——Elesora 用 `CONTENT_CELL` 组件记录内容，不同化学内容天然不会互相合并 |
| `merge`：转移量 `min(min(maxStackSize, limit) - dst.count, src.count)`；私有实体合并 `limit = 64`；合并后 `pickupDelay = max`、`age = min`，源空则 `discard` | `ItemEntity.java:242-260` | 数量转移与元数据归并规则 |
| `playerTouch`：仅服务端；要求 `pickupDelay == 0`、target 为 null 或等于玩家 UUID、`inventory.add(stack)` 成功；随后 `player.take(this, count)`，空栈则 `discard` 并恢复计数用于统计；发 `ITEM_PICKED_UP` 统计与 `onItemPickup` | `ItemEntity.java:339-355` | 拾取是**全栈**语义，且被背包容量门控 |
| 默认拾取延迟 10，立即拾取 0，永不拾取 32767 | `ItemEntity.java:408-418` | 与 `INFINITE_PICKUP_DELAY` 一致 |
| `hurt`：初始 5 点，归零时先 `item.onDestroyed(this)` 再 `discard` | `ItemEntity.java:44,268-289` | 销毁路径有回调 |
| 持久化字段：`Health`、`Age`、`PickupDelay`、`Thrower`、`Owner`、`Item` | `ItemEntity.java:292-336` | 与 D02/D05 的存档对照点 |
| 跨维度：`changeDimension` 后对结果实体调用 `mergeWithNeighbours()` | `ItemEntity.java:370-377` | 跨维度也要跑一次合堆 |

## 3. 对普通模型后续切片的影响

- D02（掉落物生命周期夹具）：创建/合并/拆分/拾取/漏斗/消失/卸载的期望值可直接引用上表；**不得**把“右键拾取”“近距离自动拾取”写成原版事实——上表只有 `playerTouch` 的接触拾取。
- D03（连续部分反应反例）：`ItemEntity` 持有整数 `count` 与 `ItemStack` 组件，没有“部分件”表示；部分溶解的余量不得伪装成缩小模型。
- D06（测重读数）：红石输出由实体数决定，质量读数只能旁路展示；当前未在本切片实现任何代码。
- 待补（未取证，不写结论）：漏斗移动、桶取放与水浸、区块/实体保存时机。这些需要新一轮 MCP 取证，不能用邻版资料补。

## 4. 覆盖与证据

- 读取类：`WeightedPressurePlateBlock`（1–71，全文）、`BasePressurePlateBlock`（1–146，全文）、`ItemEntity`（1–220、220–340、338–420，共 420/464 行；剩余 421–464 为 setter/工具方法，未纳入本切片）。
- 覆盖清单 scope `o03-vanilla-source`：上述 3 个缓存源文件由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
- 复现命令：`get_minecraft_source(version="1.21.1", className=<上表类>, mapping="mojmap", lines=<区间>)`；缓存目录 `D:\AGSLGame\tools\mc-ai-coding-assistant\cache\decompiled\1.21.1\mojmap\...`。
- 未运行测试 / GameTest / 客户端（本切片不改代码）。
