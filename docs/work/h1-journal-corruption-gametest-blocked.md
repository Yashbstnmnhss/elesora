# H1 普通模型任务：LiquidJournal 损坏前缀 + 截断尾帧对应 GameTest 尝试（2026-12-22）

状态：尝试补齐 `H1-IMPLEMENTATION.md:15` 要求的对应 GameTest，但干净 `HEAD` 无法启动 GameTestServer；未合入未验证的测试代码，仅记录启动阻断与缺陷 D14。基线 worktree `HEAD 3b0cf4a`，主目录未提交改动不在内。

## 尝试内容

在隔离 worktree 中新增临时 GameTest 类（使用 `GameTestHolder` / `GameTest`，在服务端运行环境用独立临时 WAL 文件执行三格三帧、第二帧校验损坏 + 第三帧截断，断言 `planRecovery` 为 `UNAVAILABLE`、`recover` 原样返回、`commit` 为 0、文件字节不变）。`compileTestJava` 通过（`BUILD SUCCESSFUL in 10s`），但随后 `runGameTestServer` 在启动阶段失败，GameTest 一项未执行；因此删除该测试文件，不将未验证代码合入 `main`。

## 启动阻断证据

```
.\gradlew.bat runGameTestServer --console=plain
EXIT=1
BUILD FAILED in 4s
Mixin [elesora.mixins.json:WaterloggedFluidMixin from mod elesora] from phase [DEFAULT]
in config [elesora.mixins.json] FAILED during PREPARE
Caused by: java.lang.ClassNotFoundException: The specified mixin
'com.agsl.elesora.materialize.liquid.mixin.WaterloggedFluidMixin' was not found
```

原因核对（`HEAD`）：

- `src/main/resources/elesora.mixins.json` 的 `package` 为 `com.agsl.elesora.materialize.liquid.mixin`，`mixins` 列出 `WaterloggedFluidMixin`、`BoatLiquidMixin`、`EntityLiquidMixin`、`LevelLiquidProjectionMixin`、`NativeLiquidPickupMixin`；
- `git ls-tree -r --name-only HEAD` 中不存在 `com/agsl/elesora/materialize/liquid/mixin/` 任何文件；仅存在 `src/main/java/com/agsl/elesora/presentation/client/mixin/WaterloggedFluidMixin.java`，其余 4 个通用 mixin 类名在 `HEAD` 中不存在；
- `docs/work/mixin-config-split.md` 记录 commit `b72fdb1` 修改了配置，但只验证了编译/资源生成，未重新启动服务端/客户端；
- 主目录未提交改动中包含 `src/main/java/com/agsl/elesora/materialize/liquid/mixin/`（未跟踪）与 `elesora.mixins.json` 修改，但不能作为干净 `HEAD` 验证依据；普通模型未使用/提交这些脏改动。

## 结论

- 在干净 `HEAD`（`3b0cf4a`）上，`runGameTestServer` 被 D14 阻塞，无法产生任何真实世界级 GameTest 结果；因此不能声称该 GameTest 或 H1:15 已通过。
- 需要用户/强模型提交完整 mixin 文件迁移（使 `elesora.mixins.json` 的 package 与类路径一致，并清理 common/client 交叉）后，重跑 `runGameTestServer` 与全量单测。
- 纯 JUnit 侧对应组合测试已在 `LiquidJournalTest.corruptPrefixWithTruncatedTailKeepsOriginalStatesAndBlocksAppend`（`3e15583`）覆盖，但它不等于世界级 GameTest。

## 运行证据

- 编译：`.\gradlew.bat compileTestJava --console=plain` → `EXIT=0 BUILD SUCCESSFUL in 10s`
- 启动失败日志：`C:\Users\yang\AppData\Local\Temp\opencode\journal-corruption-gametest.log`
- 未运行完整 `gradlew test`；未改生产代码；未提交未验证测试文件。
