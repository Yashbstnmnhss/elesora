# 流体系统 v1 · S64 最新 main 客户端回归验证（2026-12-23）

- 在 `HEAD 8e5f754`（S63）的隔离 worktree 中复制干净存档并运行客户端场景探针：
  - `runClient exit=0`，`BUILD SUCCESSFUL in 53s`；
  - POV 水桶回收：`storedVol=0.182056218865878`、`platformRemaining=6.8179437811341215`、`totalWithBucket=6.999999999999999`；
  - 含水楼梯真实交互放置：`oak_stairs[facing=north,half=bottom,shape=straight,waterlogged=true] cellVol=0.25`、`cellEmpty=false`、`waterlogged=true`；
  - 场景完整跑完含分层、自然河流、跌水/侧视与回收，无探针/服务端异常；
  - 截图归档：`run/screenshots/fluid_v1_side.png`、`fluid_v1_bucket.png`、`fluid_v1_river.png`、`fluid_v1_top.png`、`fluid_v1_layers.png` 等；日志 `run/logs/fluid-v1-s64-client.log`。
- 观察：动态截图里共享角高度斜面水面连续，未见 S33 那种三角裂缝；水桶倾倒后水体保留并顺地形下流；创造/生存模式桶逻辑与 S37 探针一致。仍需用户实机进行最终交互/性能确认。
