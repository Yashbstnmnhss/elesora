# A08 · 复核 BUGS X31/X32（身份与可逆压缩）2026-12-21

状态：只读复核 + 窄单测，未改生产代码。基线为合并后干净 worktree `HEAD f42040b`（不含主目录未提交液体改动）。

## 条目原文

- `docs/BUGS.md:307`（X31）：种子 0 的铁/金/下界合金锭曾同为 `LO`；粗金属投影指空标签、矿石以材料分类代替矿物、合金求解未用组分计数；现按物理族统一，快照版本 30。证据行 `Elesora.java:1915`、`Primitive.java:124`、`BindingSolver.java:538`、`Conservation.java:592`、`MassLedger.java:135`，用 `metalsKeepTheirIdentityAcrossForms` 验证。
- `docs/BUGS.md:308`（X32）：骨粉/干海带/黏液球压缩前后可能丢元素；现检查正反配方精确互逆，排除多候选槽与歧义来源，模板不计入装备材料。证据行 `RecipeGraph.java:41,110`、`SubstanceGroups.java:54`、`Conservation.java:281`，用 `reversiblePackingPreservesComposition` 验证。

## 本次证据

窄单测（cwd = worktree）：
```
.\gradlew.bat test --tests "com.agsl.elesora.binding.compile.H1WbMaterialIdentityTest" --console=plain
BUILD SUCCESSFUL in 11s
TEST-com.agsl.elesora.binding.compile.H1WbMaterialIdentityTest.xml: tests=4 failures=0 errors=0
```
该测试覆盖 `raw_iron_family` 投影与金属身份（`:64`）。

GameTest 验证点在 `src/test/java/com/agsl/elesora/binding/FormBindingGameTests.java:52`（`reversiblePackingPreservesComposition`：要求 slime_block 被识别、每个 packed/unit 组成相等）和 `:70`（`metalsKeepTheirIdentityAcrossForms`：四金属 formula 唯一、矿含矿物元素与脉石、block/nugget/raw 形态质量比与组成一致）。两者已包含在 2026-12-21 两次 `329 GAME TESTS COMPLETE / All 329 required tests passed` 运行中（日志 `gametest-capacity-fix.log`、`-fix2.log`）。

## 结论：结论仍成立，但 file:line 已漂移

| 条目引用 | 当前实际内容 | 可用的当前锚点 |
|---|---|---|
| `Elesora.java:1915` | `if (player == null) {` | 版本常量实际在 `binding/query/BindingSavedData.java:36`（`SCHEMA = 30`） |
| `Primitive.java:124` | `public static boolean mineralSource(...)` 方法声明 | 仍是权威入口，但不再是"修复行" |
| `BindingSolver.java:538` | `matrixComposition = matrix.get();` | 合金组分计数入口仍可定位 |
| `Conservation.java:592` | `for (ElementCount count : compositionOf(part, resolved))` | 仍为逐元素遍历 |
| `MassLedger.java:135` | `}` | 已不是有效证据行，须换锚点 |
| `RecipeGraph.java:41` | `if (recipe instanceof SmithingRecipe smithing)` | 与"模板不计入装备材料"方向一致 |
| `RecipeGraph.java:110` | `public static Map<...> reversiblePacking()` | 仍有效 |
| `SubstanceGroups.java:54`、`Conservation.java:281` | `}`、`int adjusted;` | 已漂移，须换锚点 |

因此 X31/X32 的**修复结论仍由测试支撑**，但原 `file:line` 不再逐行对应。按 BUGS 规则不改动原行，新增 X33 记录"证据锚点漂移 + 当前可复核锚点"，不重编号。

## 覆盖

scope `a08-x31x32`：上述 2 个 BUGS 行、2 个 GameTest 验证点、1 个窄单测、5 个当前源码锚点，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
