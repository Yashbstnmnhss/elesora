# G19 审计：elebook 现状（已实现 vs 提案）

状态：已完成（只读）。基线 `cbcf431`。未实现任何编辑功能，未做产品决策。

## 已实现（有代码证据）

`ElebookScreen`（`presentation/client/ElebookScreen.java`）是客户端只读展示：
- 4 个板位（compound / bag / element / book，`:31-37`）；实际渲染仅 compound 与 element 两页，其余走 `renderEmptyBoard`（`:178-181`）。
- 数据来源：当前 `ElementTableHolder` 与 `CompositionStore`（`browse()` `:435-443`、`compoundsFor`），只在客户端读取，无网络包、无写回。
- 输入仅用于导航：Tab 切板、左右键浏览、R 复位视角、鼠标点 tab（`:413-457`）；**无 EditBox、无字符输入、无保存**。
- 展示元素页含标准态相态、符号、计数、异常/标签/晶胞文本（`:121,254-355`）；子页含分子图、原子/键/晶胞计数（`:323-355`）。
- 语言 key 在 `en_us.json`/`zh_cn.json` 中成对齐全（见 `LanguageKeyParityTest`）。

## 相关但非 elebook

- Ponder 场景（`systems/08-text-ponder.md:137`）：`elesora:fluids` PonderTag 绑定两个入口，`item(elebook, true, false)` 只作图标、不进关联条目。这与 elebook Screen 是两个不同的展示入口。
- 化学式排版与文本（`09-notation.md`、SubstanceText/FormulaText）：已实现，与 elebook 分离。

## 提案 / 未实现

- **书与笔编辑**（Markdown/化学式编辑）：仓库中无 EditBox、无写入路径、无同步协议、无格式定义。`ORDINARY-MODEL-DETAILS.md G19` 明确这是讨论方向，依赖 1.21.1 输入与同步证据，格式需人确认。本审计未找 1.21.1 原版编辑事件证据，按 O03 记为**未知**。
- 两个空板位（bag/book）只是占位 UI，不代表已实现内容。

## 未覆盖 / 待人工

- 未运行客户端观察画面（G19 的“人”部分：产品格式与可读性需用户判断）。
- 未验证 Tab/方向键在真实客户端的可用性；以上为源码静态证据。

## 结论

elebook 当前是只读的元素/化合物浏览器，不是编辑器。任何书与笔 Markdown/化学式编辑都还是提案，缺 1.21.1 输入与同步证据及格式契约，普通模型不自行实现。
