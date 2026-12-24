# 熔岩围堵、冷却阈值与楼梯顶面放置（2026-12-24）

- **熔岩不进入可含水方块**：新增 `LiquidGeometry.capacityFor(table, content, state, level, pos)`，热液体对带有 `WATERLOGGED` 的非液体方块容量返回 0；`LiquidFlowSystem.Geometry.capacityFor`、`FluidServerRuntime` 流动几何、`place` 与 `LiquidLevelProjection` 全部改用该判定。
  - 石英楼梯可以围住熔岩，熔岩不再流入/穿过楼梯空腔形成泄漏。
  - 水桶/熔岩桶点击楼梯顶面且命中局部高度 >= 0.9 时，`LiquidBucketInteraction` 传入命中 Y，`FluidBucketCompat.pour` 将目标改为楼梯上方空气格，放入后再由流动系统平衡。
- **水+熔岩冷却阈值与薄液膜保护**：`LavaCompat.coolHot` 仅按热物种净体积判断（需 >= 容量 50%），并要求相邻水体积 >= 满格 25%；`coolVanillaLava` 对邻格账本中的薄熔岩膜同样拒绝锻造，避免少量熔岩膜生成整块圆石/黑曜石。
- **测试**：
  - 新增 `lavaStaysOutOfQuartzStairsAndKeepsVolume`、`lavaBucketOnQuartzStairTopPlacesAboveNotInside`、`tinyLavaFilmDoesNotForgeSolidBlocks`。
  - 删除旧的 `lavaBucketPartialPourOntoStairsAndRefillConservesContent`（其语义是把熔岩存入可含水楼梯，与“熔岩不 waterlog 楼梯”的需求冲突，由新测试取代）。
  - 完整 GameTest：`289 GAME TESTS COMPLETE`，`serial_fluidV1Compat:0 (27 tests)` 全部通过；仅剩主树并行 binding 基线失败 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`。
  - 日志归档：`run/logs/fluid-v1-s90-gametest.log`。

## 尚未闭环
- 图 10：满格水+熔岩仍按冷却 conversion 生成黑曜石/圆石/石头（与原版一致），但尚未把消耗/生成写入元素守恒账本；已用阈值阻止薄液膜伪造方块。
- 图 11：熔岩特殊渲染观感。
- 图 16：大高差下的流动平衡模型。
- 楼梯顶面放置/熔岩围堵的客户端探针截图尚未补拍（本轮由 GameTest 验证）。
