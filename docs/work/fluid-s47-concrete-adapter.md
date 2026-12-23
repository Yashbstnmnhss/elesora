# 流体系统 v1 · S47 混凝土粉末遇水硬化适配器（2026-12-23）

- 新增 `ConcreteCompat.hardenAround(ServerLevel, BlockPos)`：读取 `ConversionHolder` 中 `kind=hydration`、`method=water` 的 datapack 转换规则；对水格周围 26 邻格匹配 `from`（方块 id 或 tag，不写死 concrete 名单），替换为规则 `to` 指向的实体方块；非水格/液块跳过。
- `FluidServerRuntime`：`commit` 新提交的非空 cell 与流动 `tick` 变化位置之后调用 `ConcreteCompat.hardenAround`；世界生成/倒水/流动使水接触混凝土粉末都会硬化。
- 新增 `FluidV1ConcreteGameTests.waterCellHardensAdjacentConcretePowder`（batch `serial_fluidV1Concrete`）：提交满格水 cell，紧邻 `white_concrete_powder` 变 `white_concrete`、隔 2 格的仍是粉末、水量保持 `1.0`；通过。
- GameTest：`328 GAME TESTS COMPLETE`（首跑 56 failures 含 2 个旧偶发 `ambientRelaxConservesLedger`/`x15_16EmptySideRealUnloadReload`，重跑恢复 `54 required tests failed`，无新增）。日志 `run/logs/fluid-v1-s47-gametest.log`。
