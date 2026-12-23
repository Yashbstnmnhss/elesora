# 流体系统 v1 · S53 熔岩桶独立内容组成与部分倒取守恒（2026-12-23）

- `WaterSpecies.fromItem` 在桶总组成无法减去 shell 时（`lava_bucket` 等）改为读取 `ContainerView` 的内容类型并调用 `ContainerContentSpec.composition(table, content)`，得到数据驱动的真实内容物种组成（`content/lava`），仍通过 `GasSubstance.formula` 生成公式；不再退化为 neutral 物种。
- `FluidBucketCompat.bucketContent` 因而直接得到熔岩内容物种 + 1300K（hot anchor），保留 neutral 兜底仅作异常后备。
- 新增 `FluidV1BucketGameTests.lavaBucketPartialPourOntoStairsAndRefillConservesContent`：
  - 生存模式熔岩桶倒向未含水的橡木楼梯，仅填满楼梯 void 容量 `0.25`，剩余 `0.75` 留在熔岩桶 `CONTENT_CELL`；
  - 余量倒向实心屏障上方空气格（face UP），填满 `0.75` 并投影为 `minecraft:lava`、1300K，手持变空桶；
  - 空桶从楼梯格回收 `0.25` 熔岩，cell 清空；
  - 并在 `lavaBucketPourAndPickupConservesHotContent` 断言熔岩物种组成等于 `ContainerContentSpec.composition(table, "lava")` 且不同于水物种。
- 退场旧链 `LiquidPlaceBreakGameTests.bucketInteractionHandlesAnyFluidContainer`，清理未用 `Items` import；由上述熔岩桶部分倒取/回收与 `FluidV1BucketGameTests` 覆盖。
- GameTest：`328 GAME TESTS COMPLETE`，`50 required tests failed`（S51 稳定 51 → 50，无新增；`serial_fluidV1Bucket:0` 现 9 tests 全过）。日志 `run/logs/fluid-v1-s53-gametest.log`。
