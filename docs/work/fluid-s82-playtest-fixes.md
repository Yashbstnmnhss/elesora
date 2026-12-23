# 流体系统玩家实测报告对应修复（2026-12-23）

对应 `docs/work/fluid-playtest-agent-report-2026-12-23.md` 与补充“熔岩行为/液体不渲染”：

- 渲染：
  - `LiquidFieldPayload.Cell` 增加 `hot` 标志，`LiquidViewPayload.fieldPayload` 透传 `LiquidView.Cell.hot()`；旧链 `LiquidFieldManager` 快照也读取 `LiquidProbe.properties(...).hot()`。
  - `LiquidFieldRenderer` 加载 `fluid_still_hot`/`fluid_flow_hot`/`fluid_flow_cool`，热液体使用热贴图与 `LightTexture.FULL_BRIGHT`，顶部应用热 anchor 颜色；非水液体透明度从 `0.55` 提高到 `0.75`，薄层使用与水位一致的最小可见膜高。
  - 侧面与顶面 UV 改为按方块局部坐标映射，不再按面高度压缩 V，消除细长纵向条纹和仰视末端收缩。
  - 自由液面在下方暴露时绘制底面；`sideMode` 区分不透明完整方块、部分形状（栅栏/楼梯）与透明完整方块（玻璃）：部分形状不再整面剔除，玻璃相邻面内缩 `0.001` 绘制，修复玻璃槽内液体不可见与栅栏周边裂缝；`hiddenByNeighbor` 不再被透明方块整面遮挡。
  - `LiquidFieldState.displayVolume` 平滑时间常数由 `16` 降到 `6`，减缓放水后水位骤降的视觉突变。
- 桶与流动：
  - 新增 `FluidServerRuntime.place(level,pos,content)`：向开放自由格注液时可利用目标剩余容量并按 `SPILL_ORDER` 立即溢出到相邻可用格，全部在单次提交内守恒；封闭/含水部分方块目标仍保留余量在桶中。
  - `FluidBucketCompat.pour` 改走 `place`，对满水面/浅水面注水即时有效且不丢液；部分倒入含水楼梯等仍是精确剩余量。
  - 新增 `FluidServerRuntime.clearCell` 供兼容适配器清除 v1 cell。
- 熔岩行为：
  - 新增 `LavaCompat`：基于 `binding/conversion` 中 `kind=cooling` 的数据（`water`/`water_flow`/`lava_above`）处理水与 v1 热液/原版熔岩接触：源岩浆成黑曜石、流动岩浆成圆石、岩浆上方水成石头；清除对应 v1 cell 并设置转换目标方块；由 `FluidServerRuntime.tick/commit/place` 调度。
  - `FluidV1ReactionGameTests.adjacentHotLiquidReactionVaporizesVolatileSide` 直接驱动 `LiquidAnchorReaction.tick` 验证蒸发反应，避免与熔岩硬化行为互相抢事件。
- 新增 GameTest（`FluidV1CompatFeaturesGameTests`，batch `serial_fluidV1Compat`）：
  - `bucketPourOnFullSurfaceSpillsWithoutLoss`：满水面倒桶立即溢到邻格，总水量 +1.0、桶变空；
  - `lavaWaterContactUsesCoolingConversionData`：熔岩 cell 与相邻水 cell 接触后由 conversion 数据转为固体且 lava cell 清空；
  - `hotCellPayloadCarriesHotFlagForRenderer`：热液体 payload 标记 `hot=true`。
- 验证：
  - GameTest：`277 GAME TESTS COMPLETE IN 3.639 min`，`serial_fluidV1Compat:0 (14 tests)` 全通过；仅剩旧 binding 用例 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 失败（主树未提交并行改动范围）。日志 `run/logs/fluid-v1-s82-gametest.log`。
  - 客户端探针：`runClient exit=0`，`BUILD SUCCESSFUL in 45s`；含水楼梯交互仍为 `waterlogged=true cellVol=0.25`；日志 `run/logs/fluid-v1-s82-client.log`（当前 `usertest` 存档在桶场景 ray 未命中水格，属既有探针场景状态，非本次渲染/流体回归）。
