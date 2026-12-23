# 流体系统 v1 · S42 退场旧链水桶取液用例（2026-12-23）

- 退场 `LiquidGameTests.bucketFillDebitsOnlyTheMatchingSpecies` 与 `bucketFillFromPartialCellRecordsPartialVolume`（旧链 bucket 槽位/物种扣减语义）；v1 等价覆盖：`FluidV1BucketGameTests`（pour/pickup 精确水量与创造模式保留）、客户端 POV 探针从 partial 水格回收 `storedVol=0.182056 + platformRemaining=6.817944 = totalWithBucket 7.0`。
- GameTest：`328 GAME TESTS COMPLETE IN 26.31 s`，`59 required tests failed`（61 → 59，无新增）。日志 `run/logs/fluid-v1-s42-gametest.log`。
