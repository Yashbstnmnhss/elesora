# AGENTS.md

## 0. 项目

- Elesora，NeoForge 1.21.1，Java 21，main 包 `com.agsl.elesora`。
- 设计总纲：`docs/DESIGN.md`；系统与包边界：`docs/ARCHITECTURE.md`；分系统文档：`docs/systems/`。
- 代码里不写注释。

## 1. 先查资料，不猜

涉及 Minecraft / NeoForge 的 API、注册、datapack、日志，先用 `mc-ai-coding` MCP，不凭记忆：

| 场景 | 工具 |
|---|---|
| 版本/文档 | `list_neoforge_versions` `list_forge_versions` `search_neoforge_docs` `get_neoforge_doc_summary` `get_forge_doc_full` |
| 崩溃/日志 | `analyze_log` |
| 数据包/资源 | `validate_bp_json` `validate_addon_manifest` `list_knowledge_resources` `read_knowledge_resource` |

查到的结论才写进代码；版本不匹配时按实际版本，不拿邻版顶替。

## 2. 分层与依赖

```
L0 热力学/动力学（公理）      thermo, reaction/kinetics 的参数
L1 物质表达                  substance（element/compound/bundle/descriptor/name）
L2 转化                      reaction（通道、机理、催化）
L2.5 执行环境                container（ReactionEnvironment + 工作站适配 + enclosure）
L3 融合                      binding（compile/query/domain）
L4 物化                      materialize（form/phase/gas/device）
L5 发现与命名                discovery
平台                         platform（入口、config、network、command、presentation）
```

- 依赖只能向下；`reaction` 只依赖 `ReactionEnvironment` 接口，不认识具体方块。
- `presentation` 只读，服务端包不得 import client。
- NeoForge `DeferredRegister` 只出现在 `content`。
- datapack 解析只在 `rules` 与各系统的 `*Spec`/`*Rules` codec；运行期只读 Holder。

## 3. 不变量（始终成立）

- R1 压力是派生量：`P_i = n_i·R·T/V_free`，`P = ΣP_i`；不存 P。
- R2 分压可加；同组成同物质合并为一个 `n_i`。
- R3 质量守恒；开放边界逸散是唯一汇（衰减），其余每步可追溯。
- R4 密封容器受饱和蒸气压约束（相变接入后生效）；当前未启用相变。
- R5 通量由势差驱动（ΔP/Δμ），不写“某气体跑得快”的特判。
- R6 渲染只读；粒子/云/雾不得写回账本。

## 4. 原语 vs 视图

- 原语：`Element`、`ElementCount`（组成）、`MoleculeGraph/Compound`、`Bundle`、`Phase`、`T/P/V/n_i`。
- 视图：式子、family、质量/密度/熔沸点/颜色、溶液/合金/食物/药水（Formulation）、Assembly、缺陷、命名。
- 视图可以缓存，但不得成为第二真相；身份只由原语决定。

## 5. Bindings

- `compile`：世界初始化/reload 求解，产物是快照。
- `query`：运行期只读。
- `domain`：领域投影 + 视图 + 薄适配器；动植物、食物、药水、装备、合金、附魔、烟花都是 domain，不是并列引擎。
- 新增领域 = 新目录 + datapack JSON，不改引擎。

## 6. 物化

- `materialize` 负责“相态在世界中的体现”：气、液、固、Form（锭/粉/块/瓶）、相变后的新物质。
- gas 属 materialize；内部抽象为 `engine`（输运/守恒）与 `presentation`（云/粒子/方块形态），互不越界。
- 新物质进入世界只通过物化（material × form），不写特判配方。

## 7. 数据

- datapack：`data/elesora/<type>/<id>.json`，一对象一文件，路径即 id；加载器统一在 `rules`；Holder 每系统一个；`/reload` 必须全覆盖。
- 规则（物理常数、领域投影、anchors）进 datapack；config 只留运行时开关（预算、衰减、渲染 alpha）。
- 禁止同一数值同时存在于 config 与 datapack。

## 8. 工作方式

1. 小步：一次只做一个可验证切片；重构提交不改行为。
2. 证据：`gradlew build` + 测试 + `tools/smoke-server.ps1`；涉及渲染时跑客户端 auto-demo 并给截图/日志。
3. 迁移：包移动与逻辑改动分开；每阶段 `git grep` 检查依赖方向。
4. 清理：删除死代码、未用 import、全限定名；不写注释；不留“临时”命令。
5. 确定性：集合遍历有序，采样用上下文哈希，禁止顺序随机。
6. 性能：节点/物种有预算，缓存按 tick 失效，不逐帧分配大对象。
7. 不新增注册表/物种表：物质身份来自元素表与绑定；需要新数据时先问“是不是已有原语的视图”。

## 9. 已知边界

- 相变未启用（`phaseOf` 接口保留）。
- 气体体积份额 `v` 目前只归一记录，尚未参与压力/输运。
- 发现系统、materialize 的 Form、容器状态持久化尚未实现。
