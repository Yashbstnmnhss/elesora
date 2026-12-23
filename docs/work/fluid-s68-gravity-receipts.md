# 流体系统 v1 · S68 Reservoir 重力抽提、样本组成、桶恢复收据与命令菜单（2026-12-23）

- `Reservoir.planGravity`（`intoReservoir=false`）：抽提请求恢复为只取超出基准水位的体积 `state.volume() - state.baseVolume()` 并按格容剩余量限幅，不再把 reservoir 全部存量倒出；`LiquidGameTests.reservoirGravityConservesHeatAndMoles` 恢复通过（注入 0.25、回吐 0.25，体积/摩尔/热量守恒）。
- `reservoirSamplesNaturalWater`：容器感知的 `ReservoirHeat.compositionOf` 会减去桶外壳，样本组成为水内容物种；测试改为与 `WaterSpecies.fromRules()`（neutral anchor 经容器内容解析的水物种）比较，不再与含铁外壳的完整 `water_bucket` 物品组成比较。
- `FluidBucketCompat.use`：在 v1 模式下把 `pour` / `fill` 包裹进 `PlayerFluidExchange.execute`，把桶堆叠转移（主/副手与目标槽位）写入 `FluidCheckpoint` 交换历史；`reconcile` 可对冲突拒绝、对陈旧玩家恢复一次、对陈旧世界回滚一次，堆叠槽满时在事务前拒绝且不消耗液体。创造模式仍直接执行并保留单桶。
- 将 `FluidExchangeGameTests.bucketRecoveryChecksEverySlotBeforeChangingEither` 迁移为 v1 运行时语义（使用 `FluidServerRuntime` cell、`LiquidBucketInteraction.use` 与 `FluidServerRuntime.commit` 复位），覆盖同一收据场景并通过。
- `DebugSceneGateGameTests.previewDoesNotMutateAndConfirmDoes`：`elesora` / `elesora help` 菜单组数更新为 10（S6 加入 `fluidv1` 组后的实际顶层组数），并避免把 `helper.fail` 吞进 `catch`；预览不写世界、确认构建场景地板断言通过。
- GameTest：`314 GAME TESTS COMPLETE`，`2 required tests failed`（稳定基线 6 → 2；首跑含既有偶发 `ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload`，重跑仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`、`metalsKeepTheirIdentityAcrossForms` 两项 binding 旧用例，其已被主树并行未提交 binding 改动覆盖，不在本切片处理）。日志 `run/logs/fluid-v1-s68-gametest.log`。
