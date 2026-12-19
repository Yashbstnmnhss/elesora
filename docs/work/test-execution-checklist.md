# A02 测试执行清单（本机实测，2026-12-19）

状态：已完成（记录真实执行的命令、版本、退出码与产物）。基线 `5682031`。
环境：Java 21.0.10（Oracle，LTS），Gradle 9.1.0，NeoForge 21.1.211（`run/logs` 中 union jar 名可见）。工作目录 `D:\AGSLGame\workspace\mc\elesora`。
这些命令可复制；结果只代表本机、本工作区、本次运行。

## 命令清单

| 用途 | 命令 | 结果 | 产物 |
|---|---|---|---|
| 全量单测 | `.\gradlew.bat test --offline` | 首跑 1283 tests / 2 failed / 1 skipped（`ordinary-baseline.log`）；修复后重跑 **BUILD SUCCESSFUL in 8m29s**（`ordinary-baseline-2.log`）；加入本轮新测试后复跑 **BUILD SUCCESSFUL in 9m31s**（`ordinary-baseline-3.log`）；加入 C01 `OreSolverTraceTest` 后复跑 **BUILD SUCCESSFUL in 8m19s**（`ordinary-baseline-4.log`）；D29/G21/D30 测试及源码断言修正后最终复跑 **BUILD SUCCESSFUL in 9m41s**（`ordinary-baseline-6.log`），XML 汇总 **274 suites / 1306 tests / 0 failures / 0 errors / 1 skipped**。成功运行不在尾部打印通过数，精确数需读 `build/test-results/test/*.xml` | `build/ordinary-baseline.log`、`-2`、`-3`、`-4`、`-6.log`、`build/reports/tests/test/index.html` |
| 定向单测 | `.\gradlew.bat test --offline --no-build-cache --tests "com.agsl.elesora.binding.biology.HeredityPlanTest" ...` | 11/11 通过 | `build/test-results/test/TEST-*.xml` |
| 定向单测（隔离） | 加 `--no-build-cache` 并用 `cleanTest` 避免 FROM-CACHE 假通过 | 见各次 XML；例：`ReactionEnvironmentTest` 4/4、`BundleMergeTest` 6/6 | 同上 |
| 全量 GameTest | `.\gradlew.bat runGameTestServer --offline` | 首次 1 失败（`crosschunktwosourcesemptyreceiver` 旧 DEFECT 基线，已修）；复跑 **325/325 required passed**（隔离 worktree）；新增 G03 后 **326/326 required passed**（`gametest-g03.log`）；语言文件改动后复跑 **326/326 required passed in 30.31s**（`gametest-final.log`）；新增 G21/D29 后最终复跑 **329/329 required passed in 26.74s**（`gametest-d29f.log`） | `build/gametest-g03.log`、`build/gametest-final.log`、`build/gametest-d29f.log`（含 binding rebuild 指纹） |
| 性能基准 | `.\gradlew.bat test --offline --no-build-cache --tests "com.agsl.elesora.materialize.liquid.LiquidJournalPerfBenchmark"` | measure() 通过，5.843s | `build/h1-r6-perf-raw.json`（59 KB）、`build/journal-perf.log` |
| 数据审计（只读） | `python tools\audit-datapack.py` | files 371，unknown keys none，duplicate definitions 0（修正白名单后） | stdout |
| 工具作用范围审计（只读） | 逐行读 `tools/*.ps1` + grep 破坏性调用 | 见 `docs/work/tool-safety-audit.md` | 文档 |

## 未验证的命令及原因

| 命令 | 原因 |
|---|---|
| `tools/smoke-server.ps1` | 会删 `run/logs/latest.log` 并按 `forgeserverdev`/Root 路径全局杀 java 进程，当前共享工作区有其他会话，按 A06 结论未执行 |
| `tools/h1-r6-world-restore.ps1` | 要求带 `.h1-isolated-project` 且无 `.git` 的隔离副本；本轮未准备该环境 |
| 客户端 auto-demo / 截图 | 本轮任务均为静态审计与纯逻辑/GameTest，无渲染改动 |
| `gradlew build` | 全量 `test` 与 `runGameTestServer` 已分别覆盖编译与运行；未单独跑打包任务 |

## 注意事项

- 用 `--tests` 指定类时，Gradle 可能报告 `FROM-CACHE`；要真实执行须加 `--no-build-cache`（必要时先 `cleanTest`），并以 `build/test-results/test/TEST-*.xml` 的 `tests/failures` 为准，不以 BUILD SUCCESSFUL 单独下结论。
- `runGameTestServer` 的 required 数会随新增 `@GameTest` 变化（本轮 325 → 326）。
- 历史日志中的测试计数随并行改动过时，执行前重跑。
