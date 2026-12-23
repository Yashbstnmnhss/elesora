# 流体系统 v1 · S52 热液半桶取放守恒 GameTest（2026-12-23）

- 新增 `FluidV1BucketGameTests.partialHotCellFillsAndPoursLavaBucketConservatively`（`serial_fluidV1Bucket:0` 现 8 tests）：
  - 提交 `0.5`、`1300K` 热 v1 cell；
  - 空桶回收 → `minecraft:lava_bucket` 携带 `CONTENT_CELL` 体积 `0.5`，原位清空；
  - 该桶向空气格倒出 → 返回空桶，目标热 cell 体积 `0.5`、温度 `1300K`，投影为 `minecraft:lava`。
- GameTest：`328 GAME TESTS COMPLETE IN 26.52 s`，`53 required tests failed`（与 S51 51 基线相比本轮出现 2 个既有旧偶发项，无新增）。日志 `run/logs/fluid-v1-s52-gametest.log`。
