# 流体系统 v1 · S37 共享四角高度的闭合斜面水面（2026-12-23）

- `LiquidFieldRenderer.freeBox` 改为使用共享四角高度 `[nw,ne,sw,se]`：
  - `corners()` 对每个角取周围 4 格中有水格（v1 cell/原版水）的平均顶面高度（无水格忽略，孤立水格保持平顶），相邻两格共享同一组周围水格因此边界角高度一致；
  - 顶面用同一组四角高度生成倾斜四边形；
  - 侧面顶部使用同组角高度：朝空/非水格（`sideMode==0`）画从底到对应两角的闭合四边形；相邻水格（1）跳过内部面由共享角高度连续衔接；实体方块（2）跳过避免 z-fight；
  - 水面与侧面不再出现未闭合三角缝。
- 验证：`compileJava`、`LiquidFieldRendererSourceTest` 通过；客户端 `runClient exit=0`、`BUILD SUCCESSFUL in 48s`，POV 水桶 `totalWithBucket=7.0`、含水楼梯 `oak_stairs[waterlogged=true] cellVol=0.25` 正常，`fluid_v1_side.png`/`fluid_v1_bucket.png` 等截图更新归档。日志 `run/logs/fluid-v1-s37-client.log`（其中 `syncOcean` 空指针为探针海洋未找到时的既有探针日志）。
