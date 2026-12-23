# 流体系统 v1 · S38 S37 完整 GameTest 回归与探针空指针修复（2026-12-23）

- 在 S37 共享角高度斜面渲染基础上重跑完整 GameTest：`336 GAME TESTS COMPLETE IN 23.80 s`，`66 required tests failed`，失败集合与 S30 基线完全一致（无新增）；`serial_fluidV1Farmland/Bucket(5)/Waterlogged(4)/Layering/Worldgen/Cauldron/ServerRuntime/Sponge` 全部通过。日志 `run/logs/fluid-v1-s38-gametest.log`。
- 修复客户端探针 `syncOcean` 在 `oceanPos == null` 时 `getBlockState(null)` 抛空指针：输出 warn 并返回，避免探针日志 ERROR。日志 `run/logs/fluid-v1-s37-client.log` 中该异常已定位。
