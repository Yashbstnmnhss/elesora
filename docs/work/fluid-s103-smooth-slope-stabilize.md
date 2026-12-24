# 渲染回退稳定与斜坡液面恢复（2026-12-24）

针对实机反馈“比之前烂了很多”和“斜坡过渡没了”，先做止损回退：

- **回退含水/受限形状渲染到 S100 之前**：`LiquidFieldRenderer` 恢复 `d31be85` 的 `waterBox`/contained 分层和 `cellSurfaceHeight` 逻辑，去掉 S100 统一空腔高度后引入的玻璃格/含水方块整格透明立方体、错层与穿插回归；`CLIFF_EPSILON` 从 `0.001` 恢复到 `0.02`，消除栅栏水面等大量微高差侧壁亮线/透明叠层。
- **恢复水面斜坡过渡**：`freeLiquid` 对自由水最上层重新启用邻格高度角点插值 `corners`，同液体相邻格隐藏共享侧面，由共享角点斜坡自然衔接高低液面；不再用每格硬顶面+侧壁拼接。角点高度与顶面 `SURFACE_OFFSET` 保持一致，避免平面/斜面在阈值附近来回切换造成渲染频闪。
- **保留**：`coveredAbove` 对所有流体统一满格处理；对角流开放路径和形状面 `openFraction` 修复（S101 的楼梯槽回归仍通过）；S102 的楼梯槽 GameTest 和侧视探针。
- **验证**：
  - 客户端探针 `runClient exit=0`，`BUILD SUCCESSFUL in 1m 1s`，59 张 `fluid_playtest_*.png` 写入；接缝、楼梯槽、栅栏水池、下落水柱截图归档到 `run/screenshots/`，日志 `run/logs/fluid-v1-s103-playtest-scene.log`。
  - 单测：`LiquidFieldRendererSourceTest`、`LiquidFlowSystemTest`、`LiquidGeometryTest` 通过。
  - 完整 GameTest：`292 GAME TESTS COMPLETE IN 26.08 s`，`serial_fluidV1Compat:0 (30 tests)` 全部通过，仅剩并行 binding 基线 `inorganicDropUsesTraceWithoutFabricatingAnOrgan` 失败；日志 `run/logs/fluid-v1-s103-gametest.log`。
- **未完成/下一步**：向地面倒水初始整格跳变、逻辑频闪、溶液分层薄层显示、高空下落水柱连续性仍需专门逐项修；本切片先消除最近引入的渲染回归并恢复斜坡过渡，请实机复测确认。
