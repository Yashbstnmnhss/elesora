# 流体系统 v1 · S33 水面与邻格斜面衔接（2026-12-23）

- `LiquidFieldRenderer`：
  - `neighborTop` 对实体/非水邻居返回自身顶部高度 `ownTop`（不再返回 0），避免贴实体面错误画侧墙/斜面；
  - 新增 `slopedSurface`：顶层水面四个角按相邻北/南/西/东液面高度（`clampHeight` 限幅到 `[bottom, top]`）取边中点平均生成倾斜四边形，邻格更低时形成原版式斜面衔接而不是垂直落差方条；平坦时退回原 `surface` + rim ring。
- 验证：`LiquidFieldRendererSourceTest`、`LiquidFlowSystemTest` 通过；GameTest `336 GAME TESTS COMPLETE IN 21.98 s`，`66 required tests failed`（无新增）；客户端 `runClient exit=0`，`BUILD SUCCESSFUL in 50s`，POV 水桶 `totalWithBucket=7.0`、含水楼梯 `oak_stairs[waterlogged=true] cellVol=0.25` 正常，截图已更新归档。日志 `run/logs/fluid-v1-s33-client.log`、`run/logs/fluid-v1-s33-gametest.log`。
