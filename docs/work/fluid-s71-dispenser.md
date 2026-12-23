# 流体系统 v1 · S71 发射器/原版桶取放适配（2026-12-23）

- 新增 `BucketDispenseCompat`：统一 v1 内容与桶物品的取放守恒。
  - `pickup(level, pos)`：仅当 v1 cell 已满一格时允许装桶；按物种热度从 `fluid.json` anchors（neutral/hot）解析目标桶物品，清空该 cell 并把精确组成/温度写入 `elesora:content_cell` 组件返回桶。
  - `place(level, pos, container)`：按桶物品匹配 anchor；优先读取桶的 `content_cell` 组件（无组件则按 anchor 物种/温度构造整桶水），要求目标格剩余容量足以完整容纳整桶，经 `LiquidTransfer.credit` 提交 v1 cell 并播放对应空桶音效；放不下返回 false 不修改任何账本，避免发射器吞桶/丢液。
  - `handles(stack)`：只接管 `fluid.json` anchors 声明的原版水桶/熔岩桶。
- `NativeLiquidPickupMixin`（既有 `LiquidBlock.pickupBlock` 注入）改为在 v1 运行时委托 `BucketDispenseCompat.pickup`，修复此前与新增注入冲突导致投影水块永远无法被发射器空桶取水的问题；空桶/半格不取出、不产生未记账方块。
- 新增 `BucketItemMixin`：v1 运行时 `BucketItem.emptyContents` 改为 `BucketDispenseCompat.place`，防止发射器水桶/熔岩桶原版直接 `setBlock` 产生未记账水块，确保放置后 v1 cell 与投影一致。
- `FluidV1CompatFeaturesGameTests` 新增 `bucketPickupAndPlaceKeepV1ContentConserved`（`serial_fluidV1Compat`）：
  - v1 满格水 cell 经 `BucketPickup.pickupBlock` 装入水桶，cell 清空、桶带 `content_cell`；
  - `BucketItem.emptyContents` 在空位放入后恢复等体积、等温度、等摩尔数的 v1 cell 且投影为水块；
  - 半格 cell 调用 `pickupBlock` 返回空桶且原 cell 不变。
- 验证：`compileJava compileTestJava` BUILD SUCCESSFUL；修复后 GameTest 中 `serial_fluidV1Compat:0 (3 tests)` 运行无失败日志（整套因无关旧用例运行过慢超时，未等待全量结束）；日志 `run/logs/fluid-v1-s71-gametest.log`。
