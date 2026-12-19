# D10 覆盖矩阵：液体批量、联合结算与守恒测试

状态：已完成（只读盘点）。基线 `7ae66d1`。未运行测试；结论来自逐文件阅读测试代码与方法名。
维度：类型（纯函数/GameTest）、参与者（格）、组分数、格/区块、持久化。

## 矩阵

| 测试类 | 类型 | 参与者 | 组分 | 格/区块 | 持久化 | 代表方法 |
|---|---|---|---|---|---|---|
| `LiquidBatchTest` | 纯函数 | 1–5 | 1–2（主/变体） | 同区块坐标；一个用例经 `ContentField` NBT 往返 | 仅内存序列化（`chunkEdgeRoundTrip...`） | `fourWayFlow...`、`competingDonors...`、`asymmetricSlope...`、`fourWayConfluence...`、`oneEighthFree...`、`sameTickArrival...`、`rejectedComponent...`、`localPlanRejection...` |
| `H1WbBatchBoundaryTest` | 纯函数 | 2–4 | 1–2 | 同区块 | 无 | 容量不足、请求顺序、非有限/非正过滤、自转移、畸形请求 |
| `LiquidConservationTest` | 纯函数 | 1 | 2 | 无 | 无 | 质量份额分配、满格返回全部余量 |
| `LiquidJournalTest` | 文件级 | 1–3 | 3 | 真实跨区块坐标（含负坐标） | **真实 WAL 文件**（临时目录、重开、截断、损坏、压缩） | 三帧恢复、乱序确认、预算、压缩后未确认成员 |
| `H1WbDualSourceGameTests` | GameTest | 3（两源 + 接收） | 2 | 同区块两例 + **x=15/16 跨区块** | 无（仅已加载区块） | `sameChunkTwoSourcesEmptyReceiverSameTick`、`sameChunkTwoSourcesInsufficientCapacity`、`crossChunkTwoSourcesEmptyReceiver` |
| `CrossChunkDiffusionGameTests` | GameTest | 2（相邻液格） | 2 | **x=15/16 跨区块** | 无（区块强制加载，不涉及落盘） | `diffusionAcrossChunkBoundaryConservesEachSpecies`（逐物种与体积守恒；记录目标先写、源后写，无崩溃恢复） |
| `SpreadToCrossChunkGameTests` | GameTest | 2（源 + 目标） | 1 | **x=15/16 跨区块** | 无 | `spreadToCreatesTargetBeforeCrossChunkTransfer`（原版 spread 创建目标后转移成功：目标 0.5 体积/源 0.5 体积，逐物种与体积守恒；记录无崩溃恢复） |
| `LiquidJointSettlementGameTests` | GameTest | 3–4 | 2 | 同区块 | 无 | 左右/中间启动、十字汇流、非对称斜坡、满载格、突然开底、同 tick 到货不二次转出、拒收分量隔离 |
| `LiquidConservationFixGameTests` | GameTest | 1–3 格 + 方块 BE | 1–2 | 同区块 | 无 | 满/1/8/空目标 × 字段↔字段/字段↔方块/方块↔方块矩阵，非主变体，重复倾倒/混合退款，海绵质量份额 |
| `LiquidBehaviorConservationTests` | GameTest | 1 格 + 账本 | 1 | 同区块 | 无 | `placeThenBreakWaterloggedBlockConservesFieldBlockAndLedger` |
| `H1DropChunkLifecycleGameTests` | GameTest | 2–4 | 1–2 | **x=15/16 与 x=-1/0** | **真实区块 `save(true)` + 卸载 + 反序重载** | `x15_16EmptySideRealUnloadReload`、`minus1_0BothSidesRealUnloadReload`、`x15_16FieldAndGasCoexistRealUnloadReload` |

## 结论与缺口

- 纯函数层覆盖广：参与者 1–5、单/多组分、请求顺序无关、容量不足、畸形输入、浮点边界都有断言；但 `LiquidBatchTest` 的“跨区块”只是坐标边界与 NBT 往返，不是真实区块生命周期。
- 世界层已覆盖同区块与真实 x=15/16 跨区块的双源结算、空接收格、容量不足，以及真实区块卸载/重载。
- **明确缺口**：空接收格 + WAL + 真实卸载/重载的组合仍未覆盖（跨区块 WAL 提交与区块落盘的交互）；多维度参与者的联合结算也未覆盖。这些依赖跨存储事务契约，属 H。
- 不把 `LiquidBatchTest`/`H1WbBatchBoundaryTest` 的纯函数结果计为世界级守恒验证。

## 未覆盖

- 未运行上述测试；计数与行为以方法名和源码为准，可能随并行改动变化。
