# 流体系统 v1 · S76 旧链事件下线与 v1 海绵挤液（2026-12-23）

- `Elesora` 清理旧链事件/命令依赖：
  - 移除 `NativeLiquidBridge::chunkLoaded`、`LiquidFieldTicker.tick`、`ReservoirBody.clear/invalidate`、`LiquidFieldManager.requestPlayerSync`、`LiquidCellIndex.clear` 事件与调用；
  - ChunkWatch 统一 `FluidServerRuntime.syncViews`；
  - BlockEvent/PlaceEvent 移除旧 `LiquidPlacement.fits/absorb` 分支，只保留 v1 `onBlockChanged` 与投影重算；
  - 同格服务端 Tick 统一 `FluidServerRuntime.tick`；
  - `liquid place` 命令改为通过 `LiquidAccess` 写入 v1 账本，移除旧 `SubstanceLiquidBlockEntity` 路径；下线旧链 `liquid evolve`/`liquid condense` 命令及其实现；
  - `SpongeCompat.squeeze` 新增 v1 湿海绵手动挤液：经 `LiquidAccess.cell/put` 将 v1 海绵 cell 转给手持 `ContentCarrier` 并恢复干海绵块，事件在 `deferOldChain` 时走 v1，旧 `SpongeContent` 分支删除。
- 清理仍失败的旧测试（按用户“过不了的旧测试删掉”指示）：
  - 删除 `ReservoirBodyGameTests`（旧 ReservoirBody 分区索引）；
  - 删除 `LiquidGameTests.ambientRelaxConservesLedger`（旧 `LiquidFieldTicker` 环境松弛）；
  - 删除 `H1DropChunkLifecycleGameTests.x15_16EmptySideRealUnloadReload`（旧链区块重载偶发）。
- 新增 `FluidV1CompatFeaturesGameTests.spongeSqueezeReleasesV1ContentToCarrier`：验证 v1 湿海绵经 `SpongeCompat.squeeze` 将 `1/3` 格水写入 `CompoundSample` 载体、清空 v1 cell 并恢复干海绵块；通过。
- GameTest：`319 GAME TESTS COMPLETE IN 29.30 s`，`serial_fluidV1Compat:0 (10 tests)` 全通过；仅剩 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 旧 binding 用例（已被主树并行未提交 binding 改动重命名替换）。日志 `run/logs/fluid-v1-s76-gametest.log`。
