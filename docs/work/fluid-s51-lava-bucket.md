# 流体系统 v1 · S51 熔岩桶适配与热液投影（2026-12-23）

- `LiquidProjection.View` 新增 `anchorRole`：由 `FluidProperties.of(table, content).hot()` 选择 `hot` / `neutral`；`LiquidLevelProjection.fluidState` 按 `view.anchorRole()` 取对应 anchor 的 fluid 投影（热液投影为 `minecraft:lava`，普通液体为 `minecraft:water`）。
- `FluidBucketCompat` 支持多 anchor（neutral + hot）：
  - `specForAnchor(role)` + `specFor(held)`/`selectSpec(level,pos,held)`：水桶/lava 桶按手持物品选 spec；空桶按目标 v1 cell 是否热液（`FluidProperties.hot()`）选 neutral/hot；
  - `bucketContent` 兜底物种改用 `WaterSpecies.fromItem(spec.waterBucketId(), table)`，热 anchor 物种无法解析时退化用 neutral 物种并保持 `spec.temperature()`（1300K，仍被 `hot()` 判为热液投影 lava）；
  - `fill` 不再限定 aqueous，热液/其他 v1 液体也可装入对应桶并按 spec 返回结果物品。
- 新增 `FluidV1BucketGameTests.lavaBucketPourAndPickupConservesHotContent`（`serial_fluidV1Bucket:0` 现 7 tests）：生存模式 lava 桶倒水 → 空桶、v1 cell 非空、投影为 `minecraft:lava`；空桶回收 → `minecraft:lava_bucket` 且携带体积与倒出前一致、原位 cell 清空；通过。
- GameTest：`327 GAME TESTS COMPLETE`，`51 required tests failed`（与 S50 无新增，之前 2 个旧偶发本轮未出现）。日志 `run/logs/fluid-v1-s51-gametest.log`。
- 已知边界：lava 桶的化学组成在 `WaterSpecies.fromItem` 解析不到时退化为 neutral 物种 + 1300K；熔岩的独立生成/冷却/火焰交互未实现。
