# 流体系统实测问题固化夹具与浅水向低处出口流动修复（2026-12-24）

对应 `docs/work/fluid-playtest-agent-report-2026-12-23.md` 的楼梯、洞口/凹槽、下半砖取水与浅水停滞线索：

- 定位根因：`LiquidFlowSystem.step` 的粗水洼保护会在源水变浅后直接把 `sides` 收缩为 `wet`，单桶水形成 3x3 每格 `1/9` 的浅水后便不再向任何空邻格铺展；因此 2 格外的洞口永远接不到水，楼梯/凹槽外围浅水长期停留，洞口水面上方看似空。
- 修复：浅水膜保护仍阻止在平坦地面无限铺开，但当空邻格正下方存在可用容量与开放面（有向下出口）时保留该侧边；浅水可继续沿出口方向铺展，抵达洞口后由向下边排空。
  - `LiquidFlowSystem` 保留原 `minimumFilm` 粗水洼上限，额外收集带向下出口的 `sides`；
  - 新增 `LiquidFlowSystemTest.coarsePuddleExtendsTowardAdjacentDrop`（200 tick 后洞口下方收到水且总量守恒），更新旧平铺用例保持 3x3 粗水洼与稳定态断言。
- 新增报告场景 GameTest（`FluidV1CompatFeaturesGameTests`）：
  - `waterloggedStairsDrainsToAirNeighboursConservatively`：满容含水楼梯 30 tick 后中心 cell 下降、全快照总量不低于容量，验证楼梯向外排水；
  - `basinDrainsSidewaysIntoLateralHole`：平地石底仅留 2 格外一洞口，单桶水 40 tick 内沿浅水铺展路线流入洞口下方 cell，源 cell 同步减少；
  - `bottomSlabPourAndPickupConservesWaterAndBucket`：下半砖倒入一桶水后世界+桶=1.0；20 tick 流动后用空桶取水，下半砖 cell 清空且取水前后世界+桶总量守恒，证明取水后邻格残留属于真实守恒水量而非幽灵/复制；
  - 调整 `FluidV1WaterloggedGameTests.openWaterloggedStairsFlowsOutAllOpenSides` 的总量统计为全快照，并以 `LiquidGeometry.openFraction` 直接断言楼梯实体北面闭合，避免把绕过楼梯流到北侧邻格误判为穿墙泄漏。
- 验证：
  - `LiquidFlowSystemTest` 定向单测通过；
  - 完整 GameTest：`280 GAME TESTS COMPLETE IN 6.565 min`，`serial_fluidV1Compat:0 (17 tests)` 全通过；仅剩旧 binding 用例 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 失败（主树未提交并行改动范围）。日志 `run/logs/fluid-v1-s83-gametest.log`；
  - 客户端探针：`runClient exit=0`，`BUILD SUCCESSFUL in 45s`；含水楼梯交互 `oak_stairs[...waterlogged=true] cellVol=0.25`；日志 `run/logs/fluid-v1-s83-client.log`。
- 仍待人工/专门探针：固定干净存档下的玻璃薄分层正视/俯视截图、楼梯高水面到低位过渡录屏，以及实机复核 B 场景取水后的客户端图标/详情观感。
