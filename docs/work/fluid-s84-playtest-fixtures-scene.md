# 流体实测报告：干净固定夹具客户端场景与逐 tick 记录（2026-12-24）

对应 `docs/work/fluid-playtest-agent-report-2026-12-23.md` 剩余验收缺口：

- 新增客户端固定夹具探针 `FluidPlaytestSceneProbe`（`ELESORA_PLAYTEST_SCENE=1`）：
  - 使用复制自 `run/saves/新世界` 的干净存档 `playtestfix`，启动前清除所有 `elesora_*.dat`；玩家基座固定得到 `center=(-291,95,-25)`，在高空平台搭建五组报告 fixture，避免污染 usertest 存档。
  - 场景布局：玻璃围槽薄分层 `(-301,95,-25)`、含水楼梯 `(-297,95,-25)`、2 格外洞口与水源 `(-293/-291,95,-25)`、单栅栏与邻水 `(-287/-286,95,-25)`、下半砖 `(-283,95,-25)`。
  - 固定机位自动截图并写入服务端/客户端日志：`fluid_playtest_layers_front.png`、`fluid_playtest_layers_top.png`、`fluid_playtest_stairs.png`、`fluid_playtest_hole.png`、`fluid_playtest_fence.png`、`fluid_playtest_slab.png`。
- 发现并修复薄分层命令与实际视图不一致：
  - `/elesora liquid layers` 使用的 `LiquidDemoSamples.immisciblePair` 只按旧 polarity/颜色选 pair，未检查 v1 平衡模型 `InteractionModel.chi`；该 pair 在 `LiquidViewBuilder` 中只得到 `layerCount=1`、颜色接近石面灰，导致玻璃槽看似空槽。
  - 修复为选择同时满足 polarity gap、`chi > criticalChi * 1.05` 且密度差 `>=1e-4` 的 pair；`LiquidDemoSamplesTest` 通过。客户端探针现在 `layersSpecies=2`、`layerCount=2`、payload `layers=2`，固定机位可见品红薄分层。
- 逐 tick 记录（`build/s84-client7.log`）：
  - 楼梯：stage0 `stairs=0.125 spread=0.125 waterlogged=true`；stage5 `stairs=0.01923 spread=0.23077`；stage80 稳定在 centre `0.01923`、四邻合计 `0.23077`、waterlogged 保持 true，验证高水位楼梯立即向外排水而非滞留。
  - 洞口：stage0 `hole=0 holeBelow=0 source=0.5`；stage5 `hole=0.01590 holeBelow=0.08582 source=0.07572`；后续逐 tick 记录持续向 `holeBelow` 排水，验证浅水铺展至 2 格外洞口并落下。
- 水桶取放守恒（生存模式真实服务端兼容入口）：
  - 下半砖倒入水桶：`beforeTotal=2.0 afterTotal=2.0`，桶内余量 `carried=0.5`，下半砖 `waterlogged=true`；
  - 取水后：`beforeTotal=2.0 afterTotal=2.0`，桶内取得 `carried=0.05195`、原桶余量 `stored=0.5`，下半砖 `slabEmpty=true waterlogged=false`；邻格残留为守恒水量。
- 验证：
  - `LiquidDemoSamplesTest` 通过；`compileJava compileTestJava` 成功；
  - 客户端探针 `runClient exit=0`，六张固定机位截图全部 `written`，日志 `run/logs/fluid-v1-s84-playtest-scene.log`，截图归档 `run/screenshots/fluid_playtest_*.png`。
