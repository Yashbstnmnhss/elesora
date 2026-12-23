# 流体系统 v1 · S67 Reservoir 注入按物种物理体积守恒（2026-12-23）

- `Reservoir.planInjection` 移除“所有物种浓度换算体积必须等于输入 ContentCell 容器声明体积”的硬拒绝条件，改为只校验各物种 `moles / concentration` 汇总得到 `inputVolume` 与 `State.inject` 后体积增量严格一致；保留每个物种/变体通过浓度换算进入 `ReservoirHeat.State.species`，保证未知/异构体/零结构哈希物种的摩尔数与原子变体不丢失。
- 修复 `R06IdentityCarrierGameTests.reservoirStorageKeepsEverySpeciesAndVariant`：含 `ISOMER_A`、`RENAMED`、`ISOMER_B`、`UNKNOWN`、`KNOWN_ZERO` 的 fixture 注入成功，物种摩尔与元素变体原子全部保留。
- GameTest：`314 GAME TESTS COMPLETE IN 3.778 min`，`6 required tests failed`（S66 稳定基线 7 → 6，无新增失败；首跑另含既有偶发 `ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload`）。日志 `run/logs/fluid-v1-s67-gametest.log`。
