# 流体系统 v1 · S30 水桶放置/创造模式回归验证（2026-12-23）

- 新增 `FluidV1BucketGameTests` 2 个用例（`serial_fluidV1Bucket:0` 现 5 tests）：
  - `creativeBucketPourKeepsBucketAndPlacedWater`：创造模式（`abilities.instabuild=true`）向空气格倒水，仍持水桶、10 tick 后水 cell 仍满格并投影为 `LiquidBlock`；
  - `creativeBucketOnOpenFloorSpreadsAndConservesVolume`：创造模式向开放石地倒水，20 tick 后总水量仍 `1.0`、至少 2 个投影水块、原点位有水，不消失。
- GameTest：`336 GAME TESTS COMPLETE IN 17.93 s`，`66 required tests failed`（无新增失败，`serial_fluidV1Bucket:0 (5)` 通过）。日志 `run/logs/fluid-v1-s30-gametest.log`。
- 客户端实机：`runClient exit=0`，`BUILD SUCCESSFUL in 46s`；POV 水桶放置/回收 `totalWithBucket=7.0`、含水楼梯真实放置 `waterlogged=true cellVol=0.25`、自然分层 `D1/Ng1 override=false phases=2` 正常；截图更新归档。日志 `run/logs/fluid-v1-s30-client.log`。
- S29 已回退 S28 导致水 quad 裂缝/侧面异常的侧剔与 UV 裁剪；本轮验证放置逻辑不丢失水，若实机仍见“水消失”属客户端渲染残留问题，需按具体截图继续查。
