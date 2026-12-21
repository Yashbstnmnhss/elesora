# 合并基线快照验证（主目录未提交改动，2026-12-21）

状态：只读复制验证，未修改主目录任何文件、未替用户提交。基线：`HEAD 0fdb710` + 主目录未提交改动（`git status --short`：57 修改、2 删除、18 未跟踪，共 77 行）。

## 快照构造

1. 在隔离 worktree `merged-baseline`（`HEAD 0fdb710`）中，把主目录 `D:\AGSLGame\workspace\mc\elesora\src\*` 完整复制进来，并删除主目录中已删除的 `LiquidImmersion.java` 与 `WaterloggedFluidMixin.java`。
2. 抽样哈希核对 4 个文件与主目录一致（`Elesora.java`、`LiquidDiffusion.java`、`rules/fluid.json`、`container_view/milk_bucket.json`）。
3. `git diff --ignore-cr-at-eol --stat` 显示 48 files changed, 2876 insertions(+), 634 deletions(-)，与主目录未提交内容规模一致（复制引入 CVLF 行尾噪声不计入内容差异）。

## 运行证据

命令（cwd = 隔离快照 worktree）：

```
.\gradlew.bat test --console=plain
TEST_EXIT=1 suites=0 tests=0 failures=0 skipped=0
```

`merged-test.log` 显示失败在 `:compileTestJava`，4 个编译错误：

```
src/test/java/com/agsl/elesora/materialize/liquid/LiquidGameTests.java:517: 找不到符号 LiquidImmersion.tick(player);
src/test/java/com/agsl/elesora/materialize/liquid/LiquidGameTests.java:525: 找不到符号 LiquidImmersion.tick(player);
src/test/java/com/agsl/elesora/materialize/liquid/LiquidPlaceBreakGameTests.java:192: 找不到符号 LiquidImmersion.tick(player);
src/test/java/com/agsl/elesora/materialize/liquid/LiquidPlaceBreakGameTests.java:200: 找不到符号 LiquidImmersion.tick(player);
```

`.\gradlew.bat runGameTestServer --console=plain` 同样在 `:compileTestJava` 失败（`GAMETEST_EXIT=1`、`BUILD FAILED in 4s`）。

主目录核对（只读）：
- `src/main/java/com/agsl/elesora/materialize/liquid/LiquidImmersion.java` 不存在（`git status` 为 `D`，属于用户进行中删除）；
- 两个测试文件均不在主目录 `git status` 中（未被用户修改），仍保留 `LiquidImmersion.tick(player)` 引用。

## 结论

**主目录当前未提交改动无法编译测试**：删除 `LiquidImmersion` 后，`LiquidGameTests.java:517,525` 与 `LiquidPlaceBreakGameTests.java:192,200` 仍调用它。因此"合并后基线"的全量单测与 GameTestServer **暂时无法验证**，需用户完成其进行中的改动（迁移/删除这两处调用或恢复接口）后再重跑。普通模型未修改主目录，也未提交用户工作；此记录作为阻塞证据。
