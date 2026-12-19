# A08 核对：BUGS.md W38（liquidlayers 挑样）现状

状态：已完成（只读核对）。基线 `370f644`。未改 BUGS.md（共享寄存器，交整合者合并），未改生产代码。
对照项：`docs/BUGS.md:176` W38 —— “`fillLiquidLayersAt` 按‘纯元素且不互溶’挑样；X1 改为极性判据后纯单质极性恒 0，命令总是输出 `no immiscible element pair`”。

## 核对结论：**缺陷仍存在，但条目描述与行号均已过时**

| 项 | BUGS.md 记录 | 当前代码事实 |
|---|---|---|
| 位置 | `Elesora.java:1368` | `Elesora.java:1607-1651`（`fillLiquidLayersAt`），`layerPolarity` 在 `:1665-1672` —— 行号漂移 |
| 判据 | “纯元素且不互溶” | 已改为 `gap = |layerPolarity(left) - layerPolarity(right)| > mixing.polarityGap()`（`:1622-1629`），即 X1 后的极性判据确实已接线 —— 描述过时 |
| 挑样组成 | 纯元素 | 仍是 `List.of(new ElementCount(element, 2))`（`:1666-1667`），单一元素、count=2 —— **实质未变** |
| 失败输出 | `no immiscible element pair` | 仍在 `:1639-1641` |

## 为什么缺陷仍成立（逐层证据）

1. `CompoundMetrics.of`（`CompoundMetrics.java:16-55`）：`polarity` 初始 0（`:22`）；仅当 `composition.size() == 2`（`:37-41`）或 `> 2`（`:42-51`）时按元素 affinity 差计算。纯单质（size==1）**恒为 0**。
2. `Solubility.polarityOf`（`Solubility.java:58-72`）：`tanh(metrics.polarity() / polarityScale)`，纯单质 ⇒ `tanh(0) = 0`。
3. `layerPolarity`（`Elesora.java:1665-1672`）对每种元素构造的正是纯单质 ⇒ 任意两个元素 `gap = |0 - 0| = 0`。
4. `fillLiquidLayersAt`（`:1624-1638`）对每对执行 `if (gap <= gapLimit) continue`，默认 `polarity_gap=0.5` ⇒ 所有组合被跳过 ⇒ `best < 0` ⇒ 输出 `no immiscible element pair`（`:1639-1641`）。

因此 `/elesora debugscene`/`/elesora liquidlayers` 在常规元素表上仍无法造出分层液体夹具；探针继续用 `ELESORA_LIQUID_DEMO` 写受控 cell 绕过（`docs/work/client-visuals.md`）。

## 交整合者/强模型

- BUGS.md W38 应更新行号为 `Elesora.java:1607`，并把描述改为“判据已改为极性差，但挑样仍用纯单质、极性恒 0，故仍失败”。
- 修复方向（未实施）：挑样应构造含 ≥2 元素的组成（可经 `CompositionSolver.solve` 为两个不同 family 求得，见 `OreSolverTraceTest`/C01），使 `polarity` 非零；这属于命令调试入口的明确 bug，但会改变 `liquidlayers` 输出，可能影响依赖该命令的 auto-demo，需确认后再改。
- 未运行命令验证；本核对为源码逐层静态推导，依据 `CompoundMetrics`/`Solubility`/`Elesora` 三处代码。

## 未覆盖

- 未检查外部 datapack 的 `mixing.polarity_gap` 是否可能被设为 0（若 gapLimit=0，`gap=0 <= 0` 仍 continue，缺陷依旧）。
- 未验证客户端 auto-demo 是否依赖当前失败输出。
