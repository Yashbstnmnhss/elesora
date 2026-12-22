# H1 普通模型任务：GasSavedData 电离字段往返与非法状态测试（2026-12-22）

状态：只补纯 NBT 单测，未改生产代码。基线 `HEAD e9ef654` 隔离 worktree（主目录未提交改动不在内）。

## 任务来源

`docs/H1-IMPLEMENTATION.md:76,79` 及气体持久化边界：`GasSavedData.load` 对 part 的 `ionized` 与 `ionization_energy` 字段做存在性、类型、有限性、非负、`ionized <= moles` 与零值配对校验，但现有 `GasSavedDataTest` 只测合成气体节点/part 往返，未覆盖有效电离状态保留及这些拒绝分支。

## 新增测试

`src/test/java/com/agsl/elesora/materialize/gas/GasSavedDataTest.java`：
`ionizationFieldsRoundTripAndRejectInvalidStates`

- 有效路径：节点 part 设置 `moles=4.0`、`ionized=1.25`、`ionization_energy=250.0`，`GasSavedData.load` 并 `applyTo` 后断言 `GasParcel.ionizedMoles()==1.25`、`ionizationEnergy()==250.0`。
- 10 类非法输入逐项断言 `IllegalArgumentException`：
  - 缺 `ionized`；缺 `ionization_energy`；
  - `ionized` 为字符串；`ionization_energy` 为字符串；
  - `ionized=NaN`；`ionized=-0.5`；`ionized=5.0`（超过 moles=4）；
  - `ionization_energy=-1.0`；`ionized=0.0` 而能量非零；`ionization_energy=0.0` 而 `ionized` 非零。
- 未修改生产代码，不声称真实气场保存/世界重启。

## 运行证据

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.gas.GasSavedDataTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 12s
TEST-com.agsl.elesora.materialize.gas.GasSavedDataTest.xml: tests=2 failures=0 errors=0
```

## 边界

- 仅验证内存 NBT `GasSavedData.load` 与 `GasGrid.applyTo` 的电离字段，不证明真实气体扩散/等离子演化、气场预算或服务端落盘。
- 未运行完整 `gradlew test` / `runGameTestServer`（只改纯单测）。
- D11/A7 待裁决项及主目录未提交改动的合并基线失败/NPE 证据见 `docs/H1-HANDOFF.md` 与 `docs/work/merged-baseline-verify-2.md`。
