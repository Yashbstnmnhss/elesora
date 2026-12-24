# 橡木楼梯凹槽逐帧探针与对角/含水壁渗漏修复（2026-12-24）

- **复现**：新增 `stairTrench` 夹具（三面单层橡木楼梯围成 U 形凹槽、前方缺口，倒入 1 桶水），逐帧截图与逐 tick 日志。修复前：`tick=2 center=0.5 gap=0.0625 wall=0.4375 waterlogged=7`，随后水从三面楼梯壁渗出到外侧，`wall` 逐渐归零而 `front=0`，与用户原始橡木楼梯槽“漏洞”现象一致。
- **根因 1：对角流未检查共享面开放路径**。`LiquidFlowSystem` 允许对角扩散只要两个正交中间格容量 >0；含水楼梯的容量 >0 即使其面向槽内的整面被楼梯实体挡住，也能沿对角进入楼梯角/壁格。
- **根因 2：未含水的水可含水方块被当作全开放面**。`LiquidGeometry.openFraction` 原先仅在 `WATERLOGGED=true` 时按形状采样，`false` 时返回 1.0；因此水可先穿过实体背板进入未含水的楼梯，再被投影为 waterlogged，随后从另一侧开放面排到槽外。
- **修复**：
  - `LiquidFlowSystem`：对角扩散要求 `pos→xMid→next` 或 `pos→zMid→next` 至少一条两段共享面 `openFraction > 1e-6` 的路径。
  - `LiquidGeometry.openFraction`：只要方块带 `WATERLOGGED` 属性（且不是 `LiquidBlock`）就按形状面开放度计算，与当前属性值无关；新增公开 `faceOpen(VoxelShape, Direction)` 供单测。
  - 新增单测：`stairSolidBackFaceBlocksFlowBeforeWaterlogged` 与 `diagonalSpreadRequiresOpenCardinalFaces`。
- **修复后证据**（`build/s101-client3.log` / 归档 `run/logs/fluid-v1-s101-playtest-scene.log`）：
  - `stairTrench tick=0 center=1.0 wall=0.0 waterlogged=0`；`tick=2 center=1.0 gap=0.0 wall=0.0 waterlogged=0`；
  - `tick=4 center=0.5 gap=0.25 front=0.25 wall=0.0 waterlogged=0 total=1.0 cells=5`；
  - `tick=44 center=0.2001 gap=0.2000 front=0.2000 wall=0.0 waterlogged=0 total=1.0 cells=5`。
  - 截图：`fluid_playtest_stair_trench_01/03/05/09/13/19/29/44.png`（共 8 帧，前缺口连续出水，三面木楼梯壁保持干燥，无外侧渗漏）。
- **回归**：
  - 客户端探针 `runClient`：`exit=0`，`BUILD SUCCESSFUL in 1m 2s`，58 张 `fluid_playtest_*.png` 全部写入；既有接缝/熔岩/木板槽/点击凸起日志保持通过（接缝两排 head 均 0.700/0.350）。
  - 单测：`LiquidFlowSystemTest`、`LiquidGeometryTest`、`LiquidFieldRendererSourceTest`、`FluidTextureRenderTest` 全部通过。
  - 完整 GameTest：`291 GAME TESTS COMPLETE IN 26.58 s`，`serial_fluidV1Compat:0 (29 tests)` 通过；唯一失败仍是主树并行 binding 未提交改动对应的旧测试 `inorganicDropUsesTraceWithoutFabricatingAnOrgan`（主树 diff 已将其改为 `inorganicDropFallsBackWithoutFabricatingBiomass` 并断言 `derived == null`，本任务未触碰）。
  - 归档：`run/logs/fluid-v1-s101-gametest.log`、`run/screenshots/fluid_playtest_stair_trench_*.png`。
- **仍未闭环**：真实交互实机观感（动态视角接缝、熔岩慢流、图 11 整体观感）仍建议用户复测确认。
