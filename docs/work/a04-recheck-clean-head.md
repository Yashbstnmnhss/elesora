# A04 复跑：干净 HEAD `9c3d9fc` 数据审计（2026-12-21）

状态：只读审计 + 窄单测，未改代码/数据。基线 `HEAD 9c3d9fc` 干净 worktree（主目录未提交液体改动不在内）。

## 命令与输出

1. `python D:\AGSLGame\workspace\mc\elesora\tools\audit-datapack.py`（cwd = 本 worktree；使用已修复 D7/D9 白名单的本地工具）：

```
files: 374
periodic law variation:
  no-variation: none
lookup-table violations:
  none
unknown keys:
  none
duplicate definitions:
  conversion entries= 1615 duplicates= 0
  projection entries= 8 duplicates= 0
  reaction entries= 64 duplicates= 0
  variant entries= 37 duplicates= 0
```

2. 窄单测（`a04-head-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.binding.BindingDataShapeTest" --tests "com.agsl.elesora.content.DataContractTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 9s
BindingDataShapeTest.xml: tests=2 failures=0 errors=0
DataContractTest.xml: tests=3 failures=0 errors=0
```

## 结论与差异说明

- 干净 HEAD 数据为 374 个 binding 文件（主目录工作树 377 个，多出的 3 个 `physical_raw_*.json` 未提交；`variant` 条目 37 vs 40 同源）。
- 使用修复后的工具，`unknown keys: none`（D7/D9 假阳性消失）；无最终组成为答案、无重复定义、解析全部成功。
- `BindingDataShapeTest`（非数组/单对象）与 `DataContractTest`（规则/谓词无组成字段、引用可解析、`entities` 契约字段）全部通过。
- 本次未改数据/生产；未运行 GameTest / 全量单测（基线见 `docs/work/unit-verify-02d01a5.md`：1318/17failed，D11×16、A7×1 待裁决）。

## 覆盖

scope `a04-recheck-clean-head`：`tools/audit-datapack.py`、`BindingDataShapeTest`、`DataContractTest`、`RulesReloadListener.java`、`ContributionSpec.java`、`GeneratedSpec.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
