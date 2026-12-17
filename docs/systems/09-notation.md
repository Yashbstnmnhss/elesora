# 09 · 符记记法（notation）：输入语言与渲染语言


<a id="play-09"></a>

## 原版玩法实验 · 交换实验笔记（设计提案）

标记沿用[接入与验收说明](../MC_INTEGRATION.md#play-guide)。下列均为待验证目标，原版动作与新增效果分别说明。

### 扩展 · 书与笔传递结构串

**玩家操作**。抄录规范文本，交给同伴主动选段预览，与手中样品对照。

**接入与结算**。只读所选纯文本，限制长度与嵌套，不执行事件。A 的 token 列表用于判定，B 只排版。

**画面与反馈**。标出原文最小错误片段，虚线画候选，实线画允许核实的结构。

**对照验收**。漏闭合符、超长文本或异世界别名均不得生成物品或解锁发现。

### 组合 · 告示牌记录批次

**玩家操作**。槽前写编号，书里记录同一编号和时间。换料后留旧牌复核。

**接入与结算**。牌面保留玩家文字和编辑权限，邻接与同名不证明身份。

**画面与反馈**。手记与现场分栏，缺证据标无法核实。

**对照验收**。移动牌、重复编号或改背面均不修改槽。

**稳定与变化**。同版文法规范化可重复，跨世界只复用步骤和可核实结构。

---

## 记法、操作记录与复现 · L27（实施提案）

化学结构输入和操作记录保持不同职责。结构串只表达可解析的物质身份；操作记录引用输入条件和步骤，不凭字符串生成库存。

**验收场景**。解析错误定位到最小片段；等价结构可以规范化。重新执行料理或锻造步骤时，先检查当前真实材料、设备和可用量。

**视觉**。预览明确标记候选、实际、未知。不可用材料保持可读并给出缺失原因；预览不触发合成、反应或发现奖励。

[原版接入与回退](../MC_INTEGRATION.md) · [任务分工](../SYSTEM_REVIEW.md)

---

> 状态：设计草案 v1（2026-12-14）。决策见 `DECISIONS.md` NT1–NT10；`DV2` 已收口。
> 一句话：**A 是真相（token 列表，可判决、可存档），B 是视图（Component 渲染，永不序列化）。**
> 参照：真实化学记法的调研见 `REFERENCES.md`；谓词语义见 `AGENTS.md` §10。
> 落地状态（2026-12-16）：v1 已实现词法/规范文本/谓词编译/行内与二维渲染；`notation.*` palette 键已在 `rules/palette.json`，标签与缩写由 `rules/notation.json` 提供；跨 term 变量绑定（v2，`$n` → Motif + MotifMatcher）已实现；编辑器 hint 状态机已实现（无 GUI）。

---

## 0. 两种语言

| | A 输入语言 | B 渲染语言 |
|---|---|---|
| 形态 | token 列表 / 规范 ASCII 文本 | `Component` + `TooltipComponent` |
| 消费者 | 引擎、SavedData、网络 | 客户端渲染管线 |
| 是否持久化 | 是 | 否 |
| 是否可判决 | 是（编译成谓词） | 否（只读 token 列表） |
| 可变性 | 玩家编辑 | 完全派生 |

两者共享同一个 token 列表，因此不存在“两种写法”。

---

## 1. A：词法（v1 全集，无别名）

| 类别 | token | 形式 | 含义 |
|---|---|---|---|
| 原子类·价 | `v1`–`v4` | `v` + 1–4 | 价键数 |
| 原子类·极性 | `P` `N` `Z` | 单字母 | 吸电子 / 给电子 / 中性 |
| 原子类·tag | `[name]` | `[a-z0-9_]+` | 元素 tag |
| 原子类·未知 | `?` | | 任意，但记录不确定 |
| 原子类·任意 | `*` | | 任意，不记录 |
| 连接点 | `>` | | 开价键 |
| 键 | `-` `=` `#` `:` | | 单 / 双 / 三 / 离域 |
| 环 | `R` + 数字 | `R3`–`R12` | 环大小 |
| 组合 | `.` | | 合取 |
| 方向 | `->` `<->` | | 生成 / 平衡 |
| 条件 | `(key)` `(key:value)` | | 环境 |
| 缩写 | `@name` | `@[a-z0-9_]+` | 宏展开 |
| 不确定 | `~` | 前缀于 term | 构型未知 |

说明：`^`/`v` 不作箭头（与 `v1` 冲突），气/固相用 `(g)`/`(s)`；离域键用 `:`（SMILES 惯例）；`~` 只表示不确定。

空白：token 之间允许任意空白并被忽略；`[tag]`、`@name`、`(T:400)` 内部不允许空白。

**词法消歧（必须实现为最长匹配）**：`->` 与 `<->` 优先于 `-`、`<`、`>`；因此 `v1->v3` 解析为箭头，而"键后接连接点"必须写作 `v1-v3.>`（`.` 分隔两个 term）或 `v1-v3 >`（有空格）。`(T:400)` 的 `:` 只在括号内、且紧跟 key 时成立；表达式中 `:` 一律是离域键。

---

## 2. A：语法（EBNF）

```
label      := side ( arrow side )? condition*
side       := expr
expr       := term ( '.' term )*
term       := ring | shortcut | attach | atom ( bond atom )?
ring       := 'R' size ( '{' expr '}' )?
shortcut   := '@' name
attach     := '>'
atom       := '?' | '*' | class+
class      := valence | regime | tag
valence    := 'v' [1-4]
regime     := 'P' | 'N' | 'Z'
tag        := '[' tagname ']'
bond       := '-' | '=' | '#' | ':'
arrow      := '->' | '<->'
condition  := '(' key ( ':' value )? ')'
key        := 'T' | 'cat' | 'hv' | 'e-' | 'g' | 'l' | 's' | 'aq'
value      := '-'? digit+
size       := digit+          （3..12）
```

---

## 3. A：良构规则

1. 箭头最多一个，两侧都非空。
2. 键必须夹在两个原子之间；不得以键开头或结尾。
3. 环括号成对；环可嵌套，深度 ≤ 4。
4. tag 必须存在于 tag 注册表，否则报错（不静默忽略）。
5. 缩写必须存在，展开深度 ≤ 8，禁止递归。
6. token 总数 ≤ 64。
7. 条件值必须在 codec 范围内（温度 0–2000）。
8. `~` 只能前缀一个 term。

---

## 4. A：规范文本

同一个 token 列表只有一种文本：

- 原子内顺序固定：`价 → 极性 → tag（字典序）`，如 `v2P[hard][toxic]`；
- 无多余空格；箭头两侧各一个空格：`v1=v3 -> v1-v3.> (T:400) (cat)`；
- 条件统一放末尾，顺序按注册表：`T cat hv e- g l s aq`；
- 规范文本由 token 列表**确定性生成**，是视图，不是第二真相（NT5）。

---

## 5. A：匹配语义（v1）

每个 term 是独立的存在量词：

| 模式 | 含义 |
|---|---|
| `v2` | 存在一个二价原子 |
| `v2=v3` | 存在一条双键，两端分别是二价、三价原子 |
| `R6{:}` | 存在一个 6 元简单环，环上键满足 `:`（离域）模式 |
| `>` | 存在一个有开价键的原子 |
| `A . B` | A 与 B 各自存在（**不保证同一组原子**） |
| `left -> right` | left 在反应物集合中存在，right 在产物集合中存在 |
| `(T:400)` | 环境温度 ≥ 400 |

已知限制：v1 没有跨 term 的变量绑定（不能表达“同一个原子既…又…”）；该能力需要子图同构，留到结构层里程碑。

---

## 6. A：编译到谓词

| 语法 | 谓词 |
|---|---|
| `vN` | `elesora:valence equals N` |
| `P/N/Z` | 复用 affinity 轴（NT6） |
| `[tag]` | `elesora:has_tag` |
| `bond` | `elesora:bond_order` |
| `Rn` | `elesora:ring_size` |
| `>` | `elesora:open_valence` |
| `(T:…)` 等 | 环境谓词 |
| `?` | 真，并记 `unknown` |
| `*` | 真 |
| `@name` | 展开后的表达式 |

---

## 7. A：错误码

```
E_EMPTY              E_EXPECTED_ATOM       E_EXPECTED_BOND
E_EXPECTED_DOT       E_UNCLOSED_RING       E_UNKNOWN_TAG
E_UNKNOWN_SHORTCUT   E_RECURSIVE_SHORTCUT  E_TOO_MANY_TOKENS
E_CONDITION_RANGE    E_ARROW_SIDE_EMPTY    E_RING_TOO_DEEP
```

---

## 8. A：示例

合法：

```
v1=v3
v2P-v1.>
R6{:}
[hard]=?
@carbonyl
v1=v3 -> v1-v3.> (T:400) (cat)
```

非法：

```
v1=                     → E_EXPECTED_ATOM
= v3                    → E_EXPECTED_ATOM
v1 v3                   → E_EXPECTED_DOT
R6{                     → E_UNCLOSED_RING
v1=v3 ->                → E_ARROW_SIDE_EMPTY
@loop                   → E_RECURSIVE_SHORTCUT（若 @loop 引用自身）
```

---

## 9. B：渲染语言

### 9.1 接口

```
NotationView.render(List<Token>)   -> Component          // 行内
NotationView.board(List<Token>)    -> TooltipComponent   // 二维（v1 就做，NT2）
ClientNotationBoard               -> ClientTooltipComponent
```

输入只有 token 列表；可读客户端状态：元素表（hover 显示本存档符号）与 `palette` 规则。**不读世界。**

### 9.2 数据流

```
token 列表
   ├─ render ─▶ MutableComponent ─▶ tooltip / 聊天栏 / 书
   └─ board  ─▶ TooltipComponent ─▶ ClientTooltipComponent ─▶ GuiGraphics
```

服务端只发 token 列表（`PS5`）；两套渲染都在客户端（`R6`）。

### 9.3 行内样式

| 状态 | 颜色 | 装饰 | hover | click |
|---|---|---|---|---|
| 原子类 | `palette.notation.atom` | 无 | `v3 · 三价` | 复制 ASCII |
| 键 | `palette.notation.bond` | 加粗 | `双键` | 复制 |
| 环 | `palette.notation.ring` | 无 | `六元环` | 复制 |
| 条件 | `palette.notation.condition` | 斜体 | `温度 ≥ 400` | 复制 |
| 箭头 | `palette.notation.arrow` | 加粗 | `生成` / `平衡` | 复制 |
| 缩写 | 正常 | 虚线下划线 | 展开后的约束 | 复制 |
| `?` | 灰 | 无 | `未知` | 无 |
| `~` | 灰 | **斜体**（NT3；MC 无波浪线） | `构型未知` | 无 |
| 未解锁 | 深灰 | 无 | `未发现` | 无 |
| 错误 | 红 | 下划线 | 错误码 | 无 |

颜色从 `palette` 规则取，不写死在 Java。hover 原子类时才出现本存档的具体元素符号。

### 9.4 二维预览

`ClientNotationBoard` 直接画 `GuiGraphics`：

| 结构 | 画法 |
|---|---|
| 键 | 线段；双键两条平行线；三键三条；离域虚线 |
| 环 | 正 n 边形，半径由 n 决定 |
| 原子 | 小圆 + 类别字母（`v3`、`⊕`、`?`） |
| 连接点 | 短箭头指向外 |
| 支化 | 从主链节点分叉 |
| 条件 | 底部一行小字 |

尺寸上限：宽 ≤ 96 px、高 ≤ 48 px，超出截断并显示省略。

### 9.5 字体

v1 用原版 Unicode 字形；需要时再换自定义 bitmap font（NT1），通过 `Style.withFont(...)` 局部指定，不改全局。

### 9.6 本地化

- 每个 token 有 `lang` key（`elesora.notation.*`）；
- 条件用 `translatable` + 参数：`(T:400)` → `温度 ≥ %s`；
- 元素符号是每存档生成的名字，只在 hover 出现。

### 9.7 确定性

span 顺序 = token 顺序；颜色只依赖 token 类别与 palette；不依赖 tick、不随机、不按 `Map` 迭代顺序。

### 9.8 边界（硬规则）

1. 不注册 `ComponentContents`，不发网络包，不写 NBT（`PD1`）。
2. 渲染器只读 token 列表（`R6`）。
3. 服务端不 import client 渲染类。
4. 未测定字段一律 `?`（`DV4`）。

### 9.9 示例

输入：

```
v1=v3 -> v1-v3.> (T:400) (cat)
```

行内：

```
① ═ ③  ⟶  ① ─ ③ ▷  🔥400  ⚗
```

二维：

```
┌──────────────────────┐
│        ③             │
│        ║             │
│   ① ──▶ ?            │
│                      │
│  T ≥ 400 · 催化       │
└──────────────────────┘
```

---

## 10. 编辑器与 hint

- 形态：文本行 + 调色板（NT8）。
- hint 由语法自动算出（解析光标前缀到状态机），不手写提示表：

| 当前文本 | 候选 |
|---|---|
| 空 | `v1 v2 v3 v4 ? * > @` |
| `v1` | `- = # : . -> <-> ( @` |
| `v1=` | `v1 v2 v3 v4 ? * [tag]` |
| `(` | `T cat hv e- g l s aq` |
| `(T:` | 数字 + 合法范围 |
| `@` | 已定义缩写 |

- `Tab` 循环、`Enter` 接受、`Esc` 关闭。
- 未解锁 token 的显示可配置：锁定剪影或完全隐藏（NT7）。
- 错误：位置下划线 + 消息 key，样式同命令红字。
- 客户端只发 token 列表（输入意图），不发状态（`PS5`）。

---

## 11. 验收

```
notation: N tokens, N shortcuts
parse: every valid example round-trips canonical text
reject: every invalid example returns its error code
match: v1=v3 matches only structures with a double bond between v1 and v3 atoms
render: span order equals token order; no serialization of B
```

---

## 12. 未决

- 跨 term 变量绑定（v2，需要子图同构）。
- 缩写是否带参数（`@name(arg)`）。
- 自定义 bitmap font 的具体字形集。
