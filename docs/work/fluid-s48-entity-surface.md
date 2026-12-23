# 流体系统 v1 · S48 实体/船液体表面适配（2026-12-23）

- `LiquidEntitySupport.surface/waterSurface`：当 `FluidServerRuntime.deferOldChain(level) && active(level)` 时改读 v1 cell：
  - `v1Surface` 校验位置状态为空气或原版液块（非 `SubstanceLiquidBlock`）、取 `FluidServerRuntime.cell`，`waterSurface` 额外用 `AqueousView` 判断水相；
  - 表面高度 `pos.y + LiquidVolume.renderSurfaceHeight(volume)`；非 v1/未激活时保持旧 `ContentField` 路径，兼容旧链测试。
  - 使旧链 `EntityLiquidMixin`/`BoatLiquidMixin` 的推动、眼高、游泳、船浮力/水下判定在 finite v1 世界读取真实 v1 cell 深度。
- 新增 `FluidV1EntitySupportGameTests.entitySurfaceReadsV1CellDepth`（batch `serial_fluidV1Entity`）：满格水 cell 的 `surface/waterSurface` 均等于 `y + 8/9`，清空后返回 `-inf`；通过。
- GameTest：`329 GAME TESTS COMPLETE`，`54 required tests failed`（与 S47 基线一致，无新增）。日志 `run/logs/fluid-v1-s48-gametest.log`。
