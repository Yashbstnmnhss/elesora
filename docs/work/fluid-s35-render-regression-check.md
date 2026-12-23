# 流体系统 v1 · S35 回退斜面后客户端回归（2026-12-23）

- 在 S34 回退 `slopedSurface`（ca4003d）后的 `main` 上重跑客户端探针：
  - `runClient exit=0`，`BUILD SUCCESSFUL in 56s`；
  - POV 水桶回收 `storedVol=0.182056`、`platformRemaining=6.817943`、`totalWithBucket=7.0`；
  - 含水楼梯真实放置 `oak_stairs[...waterlogged=true] cellVol=0.25`；
  - 自然分层 `override=false phases=2`、自然河流场景同轮运行通过；
  - 截图 `fluid_v1_side.png`、`fluid_v1_bucket.png`、`fluid_v1_river.png`、`fluid_v1_natural_river.png` 更新归档。日志 `run/logs/fluid-v1-s35-client.log`。
- 斜面衔接暂不重新启用：上一版因顶面四角下降但侧面仍到 `top` 留出三角缝；后续需让顶面与侧面共用同一角高度后再做。
