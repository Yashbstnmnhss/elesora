# 流体系统 v1 · S77 v1 检查点去旧字段与客户端探针回归（2026-12-23）

- `FluidCheckpoint` 升级到版本 3，只保留 v1/共享运行时需要的字段：`heat`、`environment`、`exchanges`、`gas`；移除旧 `field` 与 `reservoirs` 段：
  - `FluidCheckpoint` 构造/读写/校验不再依赖 `ContentField`/`ReservoirHeat`；
  - 旧版本（v2）存档仍可读入 v1 字段（忽略已退场的旧 liquid/reservoir 段），新写入均为 v3 且不含 `field`/`reservoirs`。
- 旧链 `ContentField` 与 `ReservoirHeat` 的持久化拆到独立 `LegacyLiquidStorage`（`elesora_legacy_liquid`）：
  - `ContentField.get(level)` / `ReservoirHeat.get(level)` 改读 `LegacyLiquidStorage`；
  - `FluidPart` 增加通用 `attach(SavedData)`，支持旧链独立脏标记传播；
  - 仅旧链兼容路径使用，v1 运行时完全不读写该存储。
- 删除旧 `FluidCheckpointTest`（旧 schema/旧字段迁移测试）；更新 `PlayerFluidExchangePerfTest` 使用新构造；`FluidV1CheckpointGameTests` 新增断言：保存的检查点为 `version=3` 且不包含 `field`/`reservoirs` 段。
- 客户端探针回归（最新代码）：
  - 在隔离 worktree 复制存档并清理旧流体存档数据后运行 `runClient` 场景探针：`exit=0`，`BUILD SUCCESSFUL in 46s`；
  - POV 水桶回收：`storedVol=0.182056218865878`、`platformRemaining=6.8179437811341215`、`totalWithBucket=6.999999999999999`；
  - 含水楼梯真实交互：`oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=true] cellVol=0.25 cellEmpty=false waterlogged=true`；
  - 截图归档：`run/screenshots/fluid_v1_side.png`、`fluid_v1_bucket.png`、`fluid_v1_river.png`、`fluid_v1_top.png`、`fluid_v1_layers.png`；日志 `run/logs/fluid-v1-s77-client.log`。
- GameTest：`319 GAME TESTS COMPLETE IN 21.72 s`，`serial_fluidV1Compat:0 (10 tests)` 与 `serial_fluidV1Ledger` 通过；仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例（已被主树并行未提交 binding 改动重命名替换）。日志 `run/logs/fluid-v1-s77-gametest.log`。
