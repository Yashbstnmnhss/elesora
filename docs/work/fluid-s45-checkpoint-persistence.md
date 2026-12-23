# 流体系统 v1 · S45 有限世界检查点持久化与气体/热账保存（2026-12-23）

- `FluidCheckpoint.get(ServerLevel)` 不再在 finite 模式返回 `WeakHashMap` 内存实例；有限世界与非有限世界统一使用 `level.getDataStorage().computeIfAbsent(..., "elesora_fluids")` 的 `SavedData`。`GasSavedData`、`HeatLedger`、`ContentLedger`、`ContentField`、`ReservoirHeat` 通过 `FluidCheckpoint.save/load` 写入存档 `elesora_fluids.dat`，退出重启后可恢复气体/热账状态。
- 新增 `FluidV1CheckpointGameTests.finiteCheckpointUsesPersistentSavedDataAndRoundTrips`（batch `serial_fluidV1Ledger`）：验证同 level 反复获取为同一 checkpoint 实例，`save/load` 后 gas/heat/environment 账本不丢失。
- 验证：GameTest `328 GAME TESTS COMPLETE`，`55 required tests failed`（56 → 55；新 ledger 测试通过，且有一个旧热账持久化基线顺带转绿，无新增）。日志 `run/logs/fluid-v1-s45-gametest.log`。
