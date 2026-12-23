# 流体系统 v1 · S31 侧面流动贴图保守 V 裁剪（2026-12-23）

- `LiquidFieldRenderer.quad/emit`：侧面（`|ny| < 0.5`）仅按垂直高度裁剪 V 纹理范围 `[V0, V0 + (V1-V0)*height]`，U 保持完整 0..1；不再整张纹理压进薄侧面，也不裁剪/删除侧面几何（保留 S29 的无裂缝绘制）。
- 单层 rim ring 关闭、时间平滑水位、S29 回退的侧面剔除保持不回退。
- 验证：`LiquidFieldRendererSourceTest`、`LiquidFlowSystemTest` 通过；GameTest `336 GAME TESTS COMPLETE IN 19.46 s`，66 个既有基线失败不变；客户端 `runClient exit=0`，`BUILD SUCCESSFUL in 46s`，POV 水桶 `totalWithBucket=7.0` 与含水楼梯 `oak_stairs[waterlogged=true] cellVol=0.25` 正常，截图更新归档。日志 `run/logs/fluid-v1-s31-client.log`、`run/logs/fluid-v1-s31-gametest.log`。
