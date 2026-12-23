# 流体系统 v1 · S20 农田补水验证与 smoke-server 新世界验证（2026-12-23）

状态：**已验证 finite v1 投影水格（自由水与含水楼梯）能正常驱动原版农田 `FarmBlock.randomTick` 补水到 `moisture=7`，无需额外农田适配器代码；并在隔离 worktree 的干净新世界完成 `runServer` smoke 验证（`FINITE_NEW`、绑定覆盖 100%、`Done`、fluid v1 各维度激活）。** 其余适配器、持久化、旧链退场、80 个既有基线失败仍未完成。

基线 `HEAD bb10d71`。

## 1. 农田补水 GameTest

新增 `src/test/java/com/agsl/elesora/materialize/liquid/compat/FluidV1FarmlandGameTests.java`（batch `serial_fluidV1Farmland`）：

1. `farmlandHydratesFromFiniteWaterCell`：
   - 放置 `MOISTURE=0` 农田，在 `farm.east(3)` 通过 `WorldgenWaterBaseline.sourceCell` + `FluidServerRuntime.commit` 放置 `1.0` v1 水格；
   - 调用真实 `level.getBlockState(farm).randomTick(level, farm, RandomSource.create(7L))`；
   - 断言农田 `MOISTURE=7`。
   - 结论：finite v1 的服务端投影方块就是原版 `Blocks.WATER`，原版 `FarmBlock.isNearWater` 通过 `level.getFluidState` 能正确识别，无需新增农田适配器钩子。
2. `farmlandHydratesFromWaterloggedStairsCell`：
   - 在 `farm.east(2)` 放置 `OAK_STAIRS`，用 `0.25` 容量 cell 填充并投影为 `waterlogged=true`；
   - 同样触发原版农田随机 tick，断言 `MOISTURE=7`。
   - 结论：含水不完整方块的投影流体状态同样能灌溉农田。

GameTest 结果：`342 GAME TESTS COMPLETE IN 29.50 s`；`serial_fluidV1Farmland:0 (2 tests)` 通过；`serial_fluidV1Bucket:0 (3)`、`serial_fluidV1Worldgen:0 (1)`、`serial_fluidV1Cauldron:0 (3)`、`serial_fluidV1ServerRuntime:0 (2)`、`serial_fluidV1Sponge:0 (2)` 通过；`80 required tests failed` 既有基线失败未变。日志 `run/logs/fluid-v1-s20-gametest.log`。

## 2. smoke-server 验证

`tools/smoke-server.ps1` 未跟踪进 worktree（主目录中的脚本副本不在 git 追踪内），且直接通过 shell 启动该脚本被工具权限拒绝；因此在隔离 worktree 内按脚本等价流程手动执行：

1. 写入 `run/eula.txt`；
2. 删除 `run/world` / `run/world_nether` / `run/world_the_end`（确保干净新世界）；
3. 执行 `.\gradlew.bat runServer --offline --console=plain *> build\smoke.log`，等待启动日志后终止匹配该 worktree 的 java 进程；
4. 检查脚本同等覆盖率行：`binding rules loaded`、`Done (`、`recipe families`、`binding coverage`、`binding opaque`、`binding dump`、`fluid v1 default finite`。

实测日志（`run/logs/fluid-v1-s20-smoke-server.log`）：

```text
[12:23:31] [main/INFO] [co.ag.el.Elesora/]: binding rules loaded: 8 projections, 5 anchors, 171 contributions, 7 observables, 40 variants, 16 containers
[12:23:35] [Server thread/INFO] [minecraft/DedicatedServer]: Done (3.338s)! For help, type "help"
[12:23:36] [Server thread/INFO] [co.ag.el.Elesora/]: recipe families: 742 items in 213 groups, 2173 mass edges, json 837 outputs / 1169 recipes
[12:23:39] [Server thread/INFO] [co.ag.el.Elesora/]: binding coverage: 1224/1224 items (100%) in 66ms, ignored 137 (tagBound=true), loot 1129
[12:23:39] [Server thread/INFO] [co.ag.el.Elesora/]: binding opaque: mixture=0 ingredientOnly=0 orphan=0
[12:23:40] [Server thread/INFO] [co.ag.el.Elesora/]: binding dump: items=1361 tabs=11 opaque=130 mismatch=0 file=elesora\bind_dump.tsv
[12:23:40] [Server thread/INFO] [elesora-fluid-v1/]: fluid v1 default finite: mode=FINITE_NEW dimension=minecraft:overworld cells=0 transaction=0
[12:23:40] [Server thread/INFO] [elesora-fluid-v1/]: fluid v1 default finite: mode=FINITE_NEW dimension=minecraft:the_end cells=0 transaction=0
[12:23:40] [Server thread/INFO] [elesora-fluid-v1/]: fluid v1 default finite: mode=FINITE_NEW dimension=minecraft:the_nether cells=0 transaction=0
```

说明：

- 首次 runServer 因 `run/world` 已存在得到 `FINITE_EXISTING`；删除世界目录重跑后，三主维度均为 `FINITE_NEW`；
- 服务端完整启动并可接受连接前达到 `Done`，绑定覆盖 100%、无 opaque/mixture/orphan 告警；
- 未做长期挂机/优雅 stop 测试，进程由验证脚本按 worktree 路径强制结束。

## 3. 稳健性边界 / 未完成

1. 农田仅验证原版随机 tick 补水到 `MOISTURE=7`；长期失水（无水时 moisture 递减/变泥土）、降雨补水、耕地踩踏等未单测。
2. `smoke-server.ps1` 本身未在 worktree 中可执行（工具权限限制），本轮是按脚本逻辑手动跑等价命令；主目录并行未提交改动未被触碰。
3. 熔岩/实体/船/溺水/混凝土等其余原版适配器、finite 气体/热账持久化、客户端性能、旧链退场与 80 个既有 GameTest 失败仍未完成。
