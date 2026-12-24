# 分层颜色、高空水柱封顶与流动高程一致性（2026-12-24）

- **恢复流动高程与渲染一致**：`LiquidGeometry.surfaceElevation` 回退到与当前回退后的旧含水渲染一致的 `containedBaseHeight` 计算（去掉 S100 新空腔上下界在流动/渲染之间的错配），减少含水方块附近水位/态来回变化造成的逻辑抖动。
- **分层颜色修复**：`LiquidFieldRenderer` 新增 `layerColor`，多层液体仅在层颜色等于 cell 主色或单层时使用生物群系水 tint，非水相层使用自身 `layer.tint()`，避免多层溶液全部被水体颜色覆盖。
- **高空水柱封顶**：`freeBox` 对 `drawTop=false` 的 coveredAbove 满格分支把侧壁封顶到 `ceiling`（1.0），不再探到 1.003 与上方格侧面重叠，减少竖向水柱接缝 z-fighting/频闪。
- **验证**：
  - 客户端探针 `runClient exit=0`，`BUILD SUCCESSFUL in 1m 3s`，59 张 `fluid_playtest_*.png` 写入；分层槽、水柱底面、接缝截图归档 `run/screenshots/`，日志 `run/logs/fluid-v1-s104-playtest-scene.log`。
  - 单测：`LiquidFlowSystemTest`、`LiquidGeometryTest`、`LiquidFieldRendererSourceTest` 通过。
  - 完整 GameTest：`292 GAME TESTS COMPLETE IN 24.04 s`，`serial_fluidV1Compat:0 (30 tests)` 通过；仅并行 binding 旧测试 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 失败；日志 `run/logs/fluid-v1-s104-gametest.log`。
- **仍未解决**：向地面倒水的初始整格→浅水跳变与扩散逻辑、逻辑频闪、高空落水柱在复杂地形中的连续性仍需继续逐项处理。
