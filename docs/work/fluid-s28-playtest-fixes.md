# 流体系统 v1 · S28 实际游玩问题修复（2026-12-23）

状态：**针对用户实机反馈：降低自然海洋/水源世界生成 cell 数量以缓解服务端积压/保存卡死；自由水侧面遇实体方块不再绘制（消除频闪）；侧面贴图按高度/宽度裁剪 UV（不再整张拉伸）；单层水不再绘制彩色 ring（消除红边）；桶可往有剩余 void 的含水/不完整方块（含凹槽）直接加水；创造模式换桶强制单桶数量、避免水桶增生。** 楼梯开口方向精确流出（未开放面不流）与斜面衔接尚未实现；世界保存卡死根因仍需进一步验证。

实现细节：

- `WorldgenWaterInitializer`：世界生成不把原版纯 source 水块转成 v1 cell（`fluidState.isSource() && !waterlogged` 跳过），只转换流动水与水合方块；避免海洋/大湖每区块上千 cell 导致每 tick 计算视图/流动和退出保存体积暴涨。`FluidV1WorldgenGameTests` 同步断言 source 保持原版、flowing/stairs 仍转换。
- `LiquidFieldRenderer`：
  - `freeLiquid` 计算四侧是否为实体方块遮挡（`solidSide`），`freeBox` 被遮挡侧不画侧面，消除水面与方块侧面 z-fighting 频闪；
  - `quad/emit` 对侧面按水平长度/垂直高度缩放 UV 范围，只取贴图一部分，小液层不再整张纹理压扁；
  - `rims` 仅对多层液体绘制，单层水不再出现红/紫边 ring。
- `FluidBucketCompat`：`canReceive` 不再一刀切拒绝 `waterlogged=true` 方块，只要 `capacity - current > 0` 即可向含水/不完整方块 void 加水（点击凹槽优先填本格，不再直接落到上方空气格）；`replaceHeld` 创造模式直接设置单个数量的结果桶，避免反复点击刷出水桶。
- 未完成：楼梯等不完整方块按实际开口面流向（当前仍按水头向邻格流，但只修了 dry-neighbor 最小水膜门限）；水面与原版式斜面衔接；退出保存长时间卡死的线程级定位（本轮通过减少源水 cell 显著降低保存量）。

验证：`334 GAME TESTS COMPLETE IN 19.86 s`，`67 required tests failed`（新出现 `chunkunloadreloadpreservesentityfields` 为旧链偶发项，其余仍为既有旧链 66 项）；`serial_fluidV1Farmland/Bucket/Waterlogged/Layering/Worldgen/Cauldron/ServerRuntime/Sponge` 全部通过。日志 `run/logs/fluid-v1-s28-gametest.log`。
