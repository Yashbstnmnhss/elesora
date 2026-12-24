# 流体渲染接缝与侧面修复（2026-12-24）

针对第 1/2/4/6/7/8/9/14/15 号截图暴露的共性问题，修改 `LiquidFieldRenderer`：

- **自由水表面平坦化**：移除相邻格角点高度插值（不再生成倾斜顶面），每个单格水按自身水位绘制单一顶面，消除相邻格重叠斜面导致的 z-fighting、裂缝与错位；水柱/瀑布中的 `coveredAbove` 整格水也使用同一顶面逻辑。
- **按邻居水位决定侧面**：自由水侧面不再“邻居有 cell 就一律隐藏”，改为比较 `cellSurfaceHeight`：
  - 邻居水面 >= 自身水面 - 0.002 → 共享面隐藏（平地水面连续，无内侧面）；
  - 邻居水面更低 → 绘制从邻居水面到自身水面的侧壁（模式 4 + `sideBottoms`），补上台阶/落差/瀑布的缺失侧面，不再出现空气缝；
  - 固体整格遮挡、玻璃整格内缩、空气/非完整形状维持原有处理。
- **含水形状（contained）衔接**：
  - `cellSurfaceHeight` 对可含水方块按 `voidBoxes` 与容量计算真实顶面高度；自由水邻居据此判断侧壁高度，避免“看似要漏却无缝/有缝”的不一致。
  - 含水方块上方有水 cell 时，含水空腔填满到 `box.maxY` 并隐藏顶面，与上方自由水柱接续（消除竖直每格 0.11 格缝隙）。
  - 含水空腔顶面封顶与自由水统一为 `WATER_SURFACE + FILM`；侧面遇到邻居液体时按邻居液面裁剪下沿，邻居更高则隐藏。
  - 保留此前“邻居有液体则不画内部面/不画 `shell()` 湿膜”的修复。

## 验证
- 客户端探针完整运行（`build/s88-client1.log`，27 张 `fluid_playtest_*.png` 全部写出；日志尾部 Gradle daemon 在 `exit requested stage=402` 后关闭时崩溃，属构建守护进程退出问题，游戏侧全部截图完成）。
- 截图对照：`fluid_playtest_fence_pool_top.png`、`fluid_playtest_fence_pool_side.png`、`fluid_playtest_outflow_early.png`、`fluid_playtest_column_side_early.png`、`fluid_playtest_matrix_row1_low.png` 显示水柱/瀑布侧面闭合、含水水槽平齐。
- 完整 GameTest：`284 GAME TESTS COMPLETE IN 22.23 s`，`serial_fluidV1Compat:0 (21 tests)` 全部通过；仅剩主树并行 binding 基线失败 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`。
- 归档：截图复制到主树 `run/screenshots`，日志 `run/logs/fluid-v1-s88-playtest-scene.log`、`run/logs/fluid-v1-s88-gametest.log`。

## 尚未闭环（下一批）
- 图 3（1 格坑 1 桶水两格柱）/图 5（按钮等不可含水方块处十字水柱）：需新增对应客户端夹具定位放置与投影分支。
- 图 10（水+熔岩冷却强制替换方块是否符合/如何保留守恒与原版语义）、图 11/12（熔岩独特渲染与沿楼梯泄漏）、图 13（凹槽加满不溢出/点击凸起放置位置）、图 16（大高差平衡）仍待专门处理。
