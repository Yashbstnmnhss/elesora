# 流体实测报告：几何矩阵与多机位客户端夹具（2026-12-24）

- 扩展 `FluidPlaytestSceneProbe`：
  - 新增 `matrix row1`：top slab、double slab、四朝向楼梯（east/south/west/north）、fence、wall、chain，全部填充对应容量水并隔离观察；
  - 新增 `matrix row2`：trapdoor closed/open、fence gate、glass pane 旁邻水格；
  - 新增固定机位截图：`fluid_playtest_stairs_early.png`、`fluid_playtest_fence_early.png`、`fluid_playtest_matrix_row1_top.png`、`fluid_playtest_matrix_row1_low.png`、`fluid_playtest_matrix_row2_top.png`、`fluid_playtest_matrix_row2_low.png`；
  - 保留逐 tick 日志、客户端 payload 日志、水桶倒水/取水守恒日志与六张基础 fixture 截图。
- 干净 `playtestfix` 存档客户端探针结果：
  - `runClient exit=0`；13 张 `fluid_playtest_*.png` 全部 `written`；
  - `layersVol=0.116323`、`layersSpecies=2`、`layerCount=2`、客户端 payload `layers=2`、`water=false`、`tint=9529502`；
  - 水桶守恒：倒水 `beforeTotal=4.65234375 afterTotal=4.65234375 carried=0.5`；取水 `beforeTotal=4.65234375 afterTotal=4.65234375 stored=0.5 slabEmpty=true`；
  - 几何矩阵 top/low 截图确认 top/double slab、四向楼梯、fence、wall、chain、trapdoor、fence gate 与 glass pane 邻水均渲染可见；低角度截图未发现明显缺面/穿透。
- 回归：
  - 完整 GameTest：`280 GAME TESTS COMPLETE IN 18.58 s`，`serial_fluidV1Compat:0 (17 tests)` 通过；仅剩旧 binding 用例 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`（主树未提交并行改动范围）。日志 `run/logs/fluid-v1-s85-gametest.log`。
  - 客户端日志归档 `run/logs/fluid-v1-s85-playtest-scene.log`，截图归档 `run/screenshots/fluid_playtest_*.png`。
- 未覆盖：真正录屏与更多非完整方块形状（墙内外角、门上下开合）以及透明排序极限角度；后续可继续扩展矩阵。
