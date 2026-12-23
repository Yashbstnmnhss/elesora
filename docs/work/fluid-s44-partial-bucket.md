# 流体系统 v1 · S44 水桶 partial cell 回收 GameTest（2026-12-23）

- 新增 `FluidV1BucketGameTests.bucketPickupFromPartialCellStoresPartialContent`（`serial_fluidV1Bucket:0` 现 6 tests）：向半量水格（`0.5`）用空桶取水，得到带 `CONTENT_CELL` 的水桶且体积精确 `0.5`，原位 cell 清空、液块投影移除。
- GameTest：`327 GAME TESTS COMPLETE IN 24.69 s`，`56 required tests failed`（无新增；`serial_fluidV1*` 全部通过）。日志 `run/logs/fluid-v1-s44-gametest.log`。
