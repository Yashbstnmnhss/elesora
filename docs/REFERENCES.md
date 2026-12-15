# REFERENCES：灵感、参照实现与世界规则参考库

> 状态：资料整理，面向设计与审查。**参考不是事实源，也不是设计权威。**
> 项目事实源顺序：`AGENTS.md` → `docs/ANCHORS.md`（原版 1.21.1 事实）→ `DESIGN.md` / `BINDINGS.md` / `DATAPACK.md` → `docs/BUGS.md`。
> 本文回答的是：“这个想法有没有先例？别人怎么解决类似问题？哪些坑不要踩？”

---

## 0. 使用纪律

### 0.1 三类参考

1. **原版锚点（ANCHORS.md）**：世界必须为真的事实，约束 binding 求解。
2. **参照实现（本文 §2–§5）**：其他 mod / 游戏如何组织系统；借鉴结构，不复制答案。
3. **法则/世界观（本文 §6–§7）**：公式结构和叙事规律；只取不变量与映射方法，不取神秘字段或固定表。

### 0.2 来源质量

- 优先：官方文档、开发者博客/访谈、真实源码、权威教材（LibreTexts / NIST / IUPAC）。
- 次选：维护中的社区 wiki（明确标注版本）。
- 警告：`minecraft.wiki` 当前页含 26.x 内容；**只有 1.21.1 源码/jar 复核过的数值才进 `ANCHORS.md`**。
- 失败来源：本轮部分 `raw.githubusercontent.com`、Fandom、CurseForge 页面 403/传输失败；相关条目用 websearch 摘要或第三方镜像，已标“需复核”。

### 0.3 与 Elesora 系统的对应缩写

`substance`（原语）、`binding`（编译/查询/领域）、`reaction`（通道/机理/守恒）、`thermo`（G/S/Ea/T）、`container`（环境/边界/工作站）、`materialize`（相态/气体/Form）、`discovery`（发现/手册）、`presentation`（只读 UI）、`rules`（datapack 规则）。

---

## 1. 总索引

| 参考 | 类型 | 版本/可靠性 | 主要借鉴 | 主要不要抄 | 对应系统 |
|---|---|---|---|---|---|
| GregTech CEu / GTNH | MC mod | 1.20.1/1.21 docs；GTNH 1.7.10 | 属性键、材料族、开放副产物、温度约束、矿处理链 | 材料注册表、固定配方/JEI、EU tier | binding / materialize / reaction |
| Mekanism | MC mod | 1.21–1.21.1 | 溶解→洗涤→结晶 unit-op、气体一阶流、试剂链 | 固定 2×/3×/4× 产率、mb 常量、独立气体注册表 | reaction / gas / container |
| Immersive Engineering | MC mod | 1.21.1 有版本 | 多方块=ReactionEnvironment、催化剂不消耗、副产物停滞、手册只读 | 固定结构/8+8→16、锤子配方门、全剧透手册 | container / reaction / presentation |
| Thermal Expansion | MC mod | ≤1.20.1，历史参考 | 多形态一身份、side adapter、油分馏 | RF/产率常量、固定合金表、config/datapack 重复 | materialize / binding/domain |
| Create | MC mod | 1.21.1 | Ponder 只读 3D 讲解、budget/应力约束、装配 | SU/RPM 能量模型、实体机械模拟、JEI 配方书 | presentation / container / domain |
| AE2 | MC mod | 1.21.1 | 晶体成长=状态转移+速率修饰、世界锚点、query 模式 | 固定成长时间、陨石 loot、channel 数 | binding / discovery |
| Botania | MC mod | 1.21.1 版本未核实 | mana 距离衰减、原料多样性奖励、Lexicon block→entry | 固定花色/花瓣配方、mana 数字、全剧透 Lexicon | reaction / discovery / presentation |
| Thaumcraft | MC mod | TC4 1.7.10 / TC6 1.12.2 | 扫描=谓词门控知识、组件先行才感知、知识按原语查询 | 固定 48 aspect、研究小游戏、aspect 注册表 | discovery（首要参考） |
| Alchemistry / ChemLib | MC mod | 1.21.1 ChemLib；Alchemistry 子版未核实 | 可逆分解/重组、概率溶解、流体↔分子 | 118 元素注册表、固定化合物、Z 算术、JEI | substance / materialize / reaction |
| Modern Elements | MC mod | 1.21.x/26.1.x | 一身份全形态：nugget/ingot/block/fluid/gas | 118+100 硬编码身份、创造-only | substance / materialize |
| ChemicalCraft | MC mod | 1.20.1，反例 | 无 | 几乎所有：硬编码配方/30 级计数/无守恒/JEI 答案树 | anti-pattern |
| Vintage Story | 游戏 | wiki 当前版，机制稳定 | 温度场、50% 熔点可锻、淬火/回火、炉体约束、进度靠材料 | 6.67 天时间墙、固定燃料°C表、可锻白名单 | thermo / form / container / discovery |
| Factorio | 游戏 | 2.x wiki；结构通用 | level=derived pressure、裂解图、温度可读、Everything/Anything/Each | 混合删流体、固定产率、全可见科技树 | thermo / reaction / query |
| Noita | 游戏 | wiki.gg | tag 反应表、密度分层、算子式反应、种子隐藏配方 | 具体名字特判、无种子随机、像素越界创质量 | reaction / substance / discovery |
| Dwarf Fortress | 游戏 | DF2014 wiki | 材料阈值派生 safety、比热传热、整数温标 | 熔=冻简化、可关闭温度导致规则失效 | thermo / properties |
| Satisfactory | 游戏 | wiki.gg | 内部单位 vs 显示单位、气体/液体不同运输、包装=form | AWESOME Sink 静默销毁、固定 tier | materialize / form / container |
| Opus Magnum / SpaceChem | 游戏 | 官方页 + 访谈 | 少原语+大解空间、“if it runs it's correct”、三指标直方图 | 固定目标分子、作者知道答案 | reaction / discovery / solver |
| KSP | 游戏 | wiki | 条件多样性采样、重复递减、实验地点差异 | 科技节点全解锁、货币主导 | discovery stage③ |
| Outer Wilds | 游戏 | GDC/访谈 | 知识即奖励、Curiosity/Clue 图、Ship Log 问号、问题驱动 | 手工线索图不可程序生成、20 分钟循环 | discovery / presentation |
| Fullmetal Alchemist | 作品 | fan wiki + 概述 | 理解→拆解→重构、越界 Rebound、知识门槛 | 灵魂无限价值、神秘字段 | discovery / conservation |
| Sanderson 法则 | 写作方法论 | 官方 FAQ/博客 | 限制>能力、先深挖已有原语、可预测规则 | 把“写清楚”当“算出来” | 全局设计 |
| Hermetic tradition | 世界观 | Wikipedia/Princeton | solve et coagula、阶段式炼成 | prima materia 当实体、神秘增益 | reaction / Formulation |
| Noita 世界观 | 游戏 | wiki.gg | 规律恒定、显现随机的最佳先例 | 隐藏配方靠 wiki 剧透 | 全局设计 |
| 弱涌现 / Kuhn | 哲学 | SEP / Wikipedia | 视图可推导；异常纳入规则或 WARN | 强涌现当特判借口 | 全局设计 |

---

## 2. Minecraft 科技类 Mod：参照实现

### 2.1 GregTech CEu Modern / GTNH

**来源**：
- https://gregtechceu.github.io/GregTech-Modern/1.21/Modpacks/Materials-and-Elements/Material-Properties/
- https://deepwiki.com/GregTechCEu/GregTech-Modern/3-material-system
- https://gtwiki.miraheze.org/wiki/GTCE_unofficial
- https://wiki.gtnewhorizons.com/wiki/Quest_Book , `Beginner_Tips`, `Tier`, `Ore_Processing_Concepts`
- https://ftbwiki.org/Ore_Processing

**版本**：GTCEu Modern 文档覆盖 1.20.1/1.21；GTNH 2.x 基于 1.7.10。后者是历史参考，不是 1.21.1 API 参考。

**具体机制**：
- `Material` + `Builder`，注册后不可变；属性通过 `PropertyKey` 存储：`DUST(harvestLevel,burnTime)`、`INGOT`、`GEM`、`FLUID(fluidTemp K)`、`BLAST`、`TOOL`、`ORE`、`WIRE`、`FLUID_PIPE(maxTempK, throughput, gasProof, acidProof, cryoProof, plasmaProof)`、`ROTOR`。
- `MaterialFlags` 是生成/行为 flag，如 `GENERATE_PLATE`、`NO_SMELTING`、`DECOMPOSITION_BY_CENTRIFUGING`。
- `MaterialStack = material + amount`；`components(Tin,1,Copper,3) → Bronze`；`calculateChemicalFormula()` 从组件推导式子；`setFormula()` 可覆盖（这正是 Elesora 禁止的第二真相）。
- `blastTemp(temperature, gasTier, EU/t, duration)`：gasTier 低 N₂ / 中 He / 高 Ar / 更高 Ne / 最高 Kr；<1000K 生成 PBF 配方，>1750K 生成热锭需真空冷冻。
- 矿处理：ore → crushed → purified → thermal-centrifuged → impure/pure dust → dust；机器包括 macerator、thermal centrifuge、electromagnetic separator、chemical bath、centrifuge、electrolyzer、sifter；副产物列表开放可配置。
- GT5 化学冶炼典型比例：1 化合物粉尘 → 2.17 金属 / 0.67 非金属 / 1.33 气体（历史数值，只作设计参照）。
- 管道温度超限会清空流体并点燃周围方块；小管道 throughput ×20，每规格 ×2。

**借鉴**：属性键而不是注册表枚举；组成→式子派生；flag 是 codec view；温度/管道耐受是约束谓词；开放副产物列表做守恒闭合；recipe 由属性生成。

**不要抄**：材料注册表、固定元素/化合物表、生成配方表与 JEI 分类、EU tier 门槛、固定副产物数值、`setFormula()` 覆盖。

**对应系统**：`binding`（property decoder）、`materialize`（形态/管道热约束）、`reaction`（副产物闭合）、`thermo`（温度阈值）。

### 2.2 Mekanism

**来源**：
- https://modrinth.com/mod/mekanism
- https://wiki.aidancbrady.com/wiki/Ore_Processing
- https://ftb.fandom.com/wiki/Ore_processing_(Mekanism)（社区镜像）

**版本**：Modrinth 列 1.21–1.21.1，Forge/NeoForge。

**具体机制**：
- 分级矿处理：Enrichment Chamber 2× → Crusher + Purification Chamber（**200 mb O₂/物品**）3× → Chemical Injection Chamber（**200 mb HCl**）4× → Chemical Dissolution Chamber（**100 mb H₂SO₄/矿石 → 1000 mb dirty slurry**）→ Chemical Washer（5 mb 水 / 1 mb dirty slurry → clean slurry）→ Chemical Crystallizer（5 crystals）。
- 试剂链：水电解 H₂/O₂；H₂+Cl₂→HCl；火药+HCl→硫；SO₂+O₂→SO₃；SO₃+水蒸气→H₂SO₄。
- 气体、流体、热量是不同传输介质；机器升级并行处理 3/5/7/9 物品。

**借鉴**：unit-op 序列可作为通用 `reaction` 通道；多阶段试剂流与物料账本；气体作为一等 `n_i` 流；并行预算只放 config。

**不要抄**：固定 2×/3×/4×/5× 产率（违反 R3）、固定 mb/物品常量、固定硫酸链、tier 门槛、独立气体注册表（Elesora 是一套 substance ledger + phase view）。

**对应系统**：`reaction`、`materialize/gas`、`container`、`thermo`。

### 2.3 Immersive Engineering

**来源**：
- https://mcmodwiki.com/immersiveengineering/1.20.1（第三方）
- https://mc-wiki.net/immersiveengineering/ , `/blast-furnace-steel-guide/`, `/process-refinery/`（第三方）
- 官方 GitHub `BluSunrize/ImmersiveEngineering`

**版本**：12.4.2-194（1.21.1 NeoForge）有第三方记录；1.21.1 增加 Resonanz Observer 等。

**具体机制**：
- Coke Oven 3×3×3：16 煤 → 16 焦炭 + 500 mB 杂酚油/煤，约 5 分钟；槽满停机。
- Crude Blast Furnace 3×3×3：铁+焦炭→钢+渣，1 锭/分钟，渣堆积停机；Improved 3×4×3 可加预热器（32 IF/t）加速。
- Refinery 5×3×3：8 mB 植物油 + 8 mB 乙醇 → 16 mB 生物柴油；硝酸盐催化剂**永不消耗**；也产乙醛/酚醛树脂。
- 流体管平均分配输出；储罐 512 桶；按液面高度比较器读数。
- Engineer's Manual：层叠多方块图。

**借鉴**：多方块=`ReactionEnvironment`+enclosure；预热器=热通道修正；催化剂不消耗=机理；副产物/渣是守恒汇与停机条件；手册仅作只读表现。

**不要抄**：精确结构尺寸与方块清单、锤子成门、8+8→16 常量、硬编码 coke/steel/植物油身份、全剧透手册。

**对应系统**：`container`、`reaction`、`presentation`、`materialize`。

### 2.4 Thermal Expansion / Thermal Foundation

**来源**：
- https://modrinth.com/mod/thermal-expansion
- https://teamcofh.com/docs/1.12/thermal-expansion/
- https://ftbwiki.org/Thermal_Foundation

**版本**：主要 ≤1.20.1；历史参考，不能当 1.21.1 API。

**具体机制**：Pulverizer 约 1.25 dust/ore；Induction Smelter 约 1.5 ingot/ore；Invar = 2 Fe dust + 1 Ni dust；Cinnabar 增产；油→轻/重油→燃料；dynamo 燃料值；side augment。

**借鉴**：side adapter 与“同一身份多形态”视图；油分馏→Formulation；读数-only 信号。

**不要抄**：产率常量、RF 数字、固定合金表、config/datapack 数值重复、tier-by-material。

**对应系统**：`materialize`、`binding/domain`、`container`。

### 2.5 Create

**来源**：
- https://modrinth.com/mod/create
- https://wiki.createmod.net/users/changelogs/0.3
- https://create.fandom.com/wiki/Pondering

**版本**：1.21.1 支持。

**具体机制**：RPM + Stress Units；应力过载停机；contraption 为移动装配；Ponder 是逐块 3D 只读演示；流体罐 8 桶/块，comparator 输出。

**借鉴**：Ponder 式“展示机制而非答案”的 presentation；应力/影响是显式预算；contraption≈Assembly（带角色）；比较器是 view。

**不要抄**：SU/RPM 能量模型（Elesora 用 T/P/V/nᵢ）、实体机械模拟、JEI 配方书、固定流体容量。

**对应系统**：`presentation`、`binding/domain`、`container`。

### 2.6 Applied Energistics 2

**来源**：
- https://modrinth.com/mod/ae2
- https://guide.appliedenergistics.org/1.16.5/getting-started/

**具体机制**：ME 网络存储与 pattern 自动合成；Budding Certus 阶段 Flawless→Flawed→Chipped→Damaged→普通，采集降级，成长有概率；Growth Accelerator 包裹所有面反而减慢成长；Inscriber Presses 在陨石神秘方块里找到。

**借鉴**：晶体成长=确定性状态转移+速率修饰→结构态判定；陨石 press=world-fact anchor；pattern/query 是只读视图。

**不要抄**：固定成长时间、陨石 loot 表、channel 数、存储层级、“物质→能量”账本。

**对应系统**：`binding`、`discovery`、`presentation`。

### 2.7 Botania

**来源**：
- https://botaniamod.net/lexicon.html（网页版明确含剧透且可能超前）
- https://ftb.fandom.com/wiki/Lexica_Botania , `Flowers_(Botania)`

**具体机制**：Mana spreader 有内置缓冲，距离越远 mana loss 越大；mana pool 普通=100× diluted；Endoflame 约 1.5 mana/tick、buffer 300；Gourmaryllis 重复食物收益递减；Hydroangeas 0.5/tick、约 3 天衰减；Lexica 按章节，斜体=基础条目，隐藏 advancement 解锁。

**借鉴**：mana loss 是势差衰减；“多样性奖励”应表达为输入分布的熵/组成测度，不是物品计数；block→entry 只读 UI；现实行为门槛。

**不要抄**：16 花色与花瓣配方、mana 数字、硬编码花身份、全剧透 Lexicon、按“见过物品”计数。

**对应系统**：`reaction`、`discovery`、`presentation`。

### 2.8 Thaumcraft（主要 TC4，TC6 补充）

**来源**：
- https://thaumcraft-4.fandom.com/wiki/Aspects , `Research` , `Thaumometer`
- https://ftb.fandom.com/wiki/Research_(Thaumcraft_6)
- https://wiki.gtnewhorizons.com/wiki/Thaumcraft_Research_Cheatsheet

**版本**：TC4=1.7.10，TC6=1.12.2；无 1.21.1 官方版，只作发现系统参考。

**具体机制**：6 primal + 48 aspect；Thaumometer 长按扫描，第一次发现给 3× 点；**不知道组成 aspect 就无法扫描含该 aspect 的目标**；research table 用已知 aspect 连成 hex 图；Thaumonomicon 按 aspect 查询“哪些已知物品含它”。

**借鉴**：扫描是谓词门控知识产生；组件先行才感知；知识 UI 是对原语的查询；首次发现奖励；per-player 研究可分享 Discovery。

**不要抄**：固定 aspect 表和组合式、买知识点、RNG 小游戏、aspect 作为新注册表。

**对应系统**：`discovery`（首要参考）、`binding/query`、`presentation`。

### 2.9 Alchemistry / ChemLib

**来源**：
- https://www.curseforge.com/minecraft/mc-mods/alchemistry
- https://github.com/SmashingMods/Alchemistry
- https://github.com/F0x06/ChemLibNeoForged/blob/1.21.1/MIGRATION.md

**版本**：ChemLib 1.21.1-2.1.4 确认；Alchemistry 1.21.1 子版未核实（主文件 1.21.5-2.4.9）。

**具体机制**：Dissolver 概率分解（橡树苗→纤维素 25%）；Combiner 确定性重组（3 蛋白→腐肉）；Atomizer 流体→分子；Liquifier 分子→流体；Evaporator 只靠时间；Fusion/Fission 按 Z 算术；周期表用 Storage Drawers；JEI 必需。

**借鉴**：分解/重组是可逆算子；概率溶解=kinetics；流体↔分子=form；时间分离=相/沸点代理；核反应只取“约束”概念。

**不要抄**：118 元素注册表、固定化合物、JEI 答案、Z 算术当化学（违反元素计数守恒）、静态周期表答案栏。

**对应系统**：`substance`、`materialize`、`reaction`、`discovery`。

### 2.10 Modern Elements

**来源**：https://modrinth.com/mod/modern-elements

**具体机制**：118 元素 + 约 100 化合物；每个化学物质有 nugget/ingot/block + Fluid + Gas Fluid 全形态；动态 tint；3D 实验器皿；真实公式如 C₆H₁₂O₆。

**借鉴**：一身份全形态 = `material × form`；gas 与 fluid 属于同一 substance 的不同相；颜色是缓存 view。

**不要抄**：硬编码元素/化合物注册表、真实现实公式写死、创造-only 内容。

**对应系统**：`substance`、`materialize`、`presentation`。

### 2.11 ChemicalCraft（反例）

**来源**：https://mcreator.net/modification/114073/chemicalcraft , https://modrinth.com/mod/chemicalcraft/version/plDdnr1R

**版本**：1.20.1 Forge，MCreator，约 700 物品 / 230 方块。

**具体机制**：玻璃烧瓶链；铝电解；聚合物；铀→5 小时废料→30 级回收；TSAR 炸弹；约 400 条配方图。

**借鉴**：无。作为 **AGENTS §11.3/§11.12 的反面教材**：硬编码物品名、固定配方、无守恒、JEI 答案树。

**对应系统**：anti-pattern。

---

## 3. 非 Mod 的 Minecraft 相邻游戏

### 3.1 Vintage Story

**来源**：
- https://wiki.vintagestory.at/Temperature
- https://wiki.vintagestory.at/Clay_forming
- https://wiki.vintagestory.at/Smithing
- https://wiki.vintagestory.at/Steel_making
- https://wiki.vintagestory.at/Bloomery
- https://wiki.vintagestory.at/Quenching_and_tempering（v1.22 prerelease，需标注）

**具体机制**：
- 气候场：海平面年均 30°C 赤道 / −20°C 极地 / 10°C 温带；季节振幅 0 / ±16.25 / ±32.5；日振幅干燥 ±9°C、降雨 ±2.5°C；海拔每 10 格 −1.5°C；群系由 T×降雨×地形涌现。
- 体感阈值 33.4°C；潮湿 −13.5°C；衣物按 °C 累加；“房间”=高于冰点 1°C；火把**不供热**（光与热刻意解耦）。
- 可锻规则：金属在**熔点 50% 以上**可加工；铁 bloom >700°C；木炭 750°C，焦炭 800°C。
- Bloomery：燃料 ≥1200°C；只接受熔点 1000–1500°C 材料；20 nugget + fuel → bloom；输出 900°C 后约 1 小时冷却；不能合金化。
- 渗碳炉：16 铁锭 + 40 高碳材料（≥1300°C）+ 160 煤，160 小时（6.67 天）；炉砖热疲劳；blister steel 可锻 ≥801°C，steel ≥751°C。
- 淬火/回火预备版：815–1050°C 淬火到 <100°C；550–700°C 回火后空冷到 200°C；每次淬火 +5% 碎裂，收益递减 20%→16.7%→14.3%；涂层切换耐久 vs 力量。

**借鉴**：温度场+夹紧+噪声；可锻性是派生谓词 `T ≥ α·T_melt`；渣是 Bundle 可分离组分；淬火=结构态+概率；多方块=边界+热容；进度靠“做过转变”。

**不要抄**：6.67 天时间墙、固定燃料°C 表、可锻白名单、火把不供热可以借鉴解耦但不必极端。

**对应系统**：`thermo`、`reaction/kinetics`、`materialize/form+phase`、`container`、`discovery`。

### 3.2 Factorio

**来源**：https://wiki.factorio.com/Fluid_system , `Oil_processing` , `Circuit_network`

**具体机制**：
- 流体箱 0…max（管道 100）；连通容器按**容量百分比**均衡，而非绝对量；流动速率随差缩小；压力≈液位差。强制混流会删除除一种外所有流体（反面）。
- 理论吞吐 6000 fluid/s，实际约 4200；管段约 320×320 格需泵。
- 所有流体有温度，默认 15°C；蒸汽 0.2 kJ/°C/unit，15–1000°C → 197 kJ/unit；锅炉 165°C，热交换器 500°C；蒸汽随时间不冷却（简化）。
- 原油：基础 100→45 petroleum；高级 100+50 水→25 heavy+45 light+55 petro；heavy cracking 40+30 水→30 light；light cracking 30+30 水→20 petro；煤液化 10 coal+25 heavy+50 steam→90 heavy+20 light+10 petro。最优高级:重裂:轻裂=20:5:17。
- Circuit：每 item/fluid 一通道 + 48 虚拟信号；有符号 32 位溢出回绕；`Everything` 全称量词、`Anything` 存在量词、`Each` 遍历；输出→输入反馈构建时钟/计数器。

**借鉴**：level/pressure 是派生且可玩家读；裂解图=多输出反应链；温度是可查询信号；`Everything/Anything/Each` 是对命名通道查询的成熟语义，避免新选择器语言。

**不要抄**：混流删组分（违反 R2/R3）、固定产率、蒸汽不冷却、固定科技树、全可见树。

**对应系统**：`thermo`、`reaction`、`substance/Bundle`、`materialize/gas`、`binding/query`、`platform`。

### 3.3 Noita

**来源**：https://noita.wiki.gg/wiki/Materials , `Alchemy` , `Table_of_Alchemical_Reactions` , `Chaotic_Transmutation`

**具体机制**：
- 材料类型：固体、液体、魔法液体、气体（逆重力）、粉末、有机/火；密度决定液层上下。
- 反应来自 `materials.xml`：2–3 输入→输出，按像素接触概率/速率；约 325 反应中约 161 用 tag（`[acid]`、`[corrodible]`、`[impure]`、`[slime]`、`[alchemy]`）而非具体材料名。
- Lively Concoction / Alchemic Precursor 每 seed 随机，由三种粉末/液体生成；玩家靠偶然发现，社区用计算器剧透。
- Chaotic Transmutation 发射时从 tagged list 选结果，98% 普通 / 2% 稀有，结果在弹道生命周期内固定。
- 耐久阈值：沙 4、煤/混凝土 8、钢 12、致密钢 13；硬度是逐像素 HP，射线能量决定挖掘量。

**借鉴**：tag 反应表 + 概率结构 + seed 隐藏配方 = “规律恒定、显现随机”的最强先例；状态按物理行为分类；反应是作用在场上的算子；结果在生成时固定（compile snapshot）。

**不要抄**：具体材料名特判、无种子随机、`blob_radius` 产出大于输入（违反 R3）、靠 wiki 剧透的发现。

**对应系统**：`reaction`、`substance`、`materialize/phase`、`discovery`。

### 3.4 Dwarf Fortress

**来源**：https://dwarffortresswiki.org/index.php/DF2014:Temperature

**具体机制**：16 位温标 `°U = °C×9/5 + 10000`；熔点=凝固点；材料 token `MELTING_POINT / BOILING_POINT / IGNITE_POINT / HEATDAM_POINT / COLDDAM_POINT / SPEC_HEAT`；fire-safe/magma-safe 由阈值派生；`Δ°U/SPEC_HEAT` 逐 tick； lignite 在岩浆中 517 tick 达燃点。

**借鉴**：单一整数温标+夹紧；材料安全是派生谓词；比热传热；固定温度物质可作 anchor。

**不要抄**：熔=冻简化、可关温度导致规则失效、低于绝对零度的温标。

**对应系统**：`thermo`、`properties`、`materialize/phase`、`rules/heat`。

### 3.5 Satisfactory

**来源**：https://satisfactory.wiki.gg/wiki/Fluids

**具体机制**：15 种流体，内部升、显示 m³；流体需包装才能进背包；液体受扬程限制，气体无扬程；包装压缩 2×/4×；炼油有必须消耗或 sink 的副产物。

**借鉴**：内部单位 vs 显示单位；气体/液体不同运输法则；包装=`material × form`；副产物形成分支压力。

**不要抄**：AWESOME Sink 静默销毁、固定 tier、气液两套真相。

**对应系统**：`materialize/form+gas`、`container`、`binding/domain`。

### 3.6 Opus Magnum / SpaceChem

**来源**：
- https://www.zachtronics.com/opus-magnum/
- https://www.zachtronics.com/spacechem/
- https://www.gamedeveloper.com/design/the-secret-to-i-spacechem-i-s-success-open-ended-puzzles
- https://www.rockpapershotgun.com/opus-magnum-interview-zach-barth

**具体机制**：小动词集（grab/rotate/bond/unbond/transmute/purge）在时间轴上构成程序；“If it runs, it's correct”；三指标 cycles/cost/area 用直方图反馈，不上全球榜；作者不预设唯一解。

**借鉴**：反应引擎=分子图上的算子程序；“守恒且满足谓词即有效反应”；发现=玩家的解法；掌握后给局部统计而不是答案。

**不要抄**：固定目标分子、作者知道答案、单机关卡、无守恒需求。

**对应系统**：`reaction/mechanism`、`substance/graph`、`binding/compile`、`discovery`、`solver`。

### 3.7 Dyson Sphere Program〔低置信度〕

未取得可 fetch 的官方页；仅irectional：物品带+流体管道+化工厂，研究矩阵以科学包组合解锁，物流站+无人机。借鉴“相邻可能”超图与容器决定通道；不要抄固定科技梯与配方表。

**对应系统**：`discovery`、`container`、`reaction`。

---

## 4. 真实物理化学法则：结构与近似

> 重要：Elesora 是世界单位，不是 SI。`R=0.012`、`T0≈293`、`G=H−(T/T0)·S·entropy_scale` 是刻意重标度。公式结构可借鉴，数值必须一致使用世界单位。

| 法则 | 精确形式 | 来源 | Elesora 状态 | 近似建议 |
|---|---|---|---|---|
| Gibbs 自由能 | `G=U+pV−TS=H−TS`；`ΔG=ΔH−TΔS` | https://en.wikipedia.org/wiki/Gibbs_free_energy ; https://chem.libretexts.org/.../Gibbs_(Free)_Energy | 已实现变体 `FreeEnergy.gibbs()` | 保留世界单位约定；不要偷偷改回 SI |
| 焓 | `H=U+pV` | https://en.wikipedia.org/wiki/Table_of_thermodynamic_equations | 已实现模型：图描述符加权和 | 是 view，不是真实 U/pV |
| 熵/混合熵 | `S_mix=−RΣxᵢlnxᵢ` | https://en.wikipedia.org/wiki/Entropy | 已接线：`FreeEnergy.mixingEntropy/mixingGibbs`，权重来自 `thermodynamics.json` 的 `mix` 项 | 复杂度代理 `K=...`；ΔG_mix 由 `mixingGibbs` 提供 |
| Arrhenius | `k=A·exp(−Ea/(RT))` | https://en.wikipedia.org/wiki/Arrhenius_equation | 已实现 `FreeEnergy.rate()` | 结构一致；R=0.012 |
| 活化能/催化 | `Ea=max(step Ea)`；催化剂净系数 0 | https://en.wikipedia.org/wiki/Activation_energy | 已实现 | 与 DESIGN §15.10 一致 |
| 平衡常数 | `K=exp(−ΔG°/(RT))`；`ΔG=ΔG°+RTlnQ` | https://chem.libretexts.org/.../16.04:_Gibbs_Energy | 已接线：`FreeEnergy.equilibriumConstant(…, Q)`、`reactionGibbs`、`reactionQuotient`；`ReactionEngine` 按物种数与总压算 Q（单位摩尔分数参考） | Q 仍是理想态近似（未接 activity model） |
| van 't Hoff | `dlnK/dT=ΔH/(RT²)` | https://chem.libretexts.org/.../19.07:_Free_Energy_and_the_Equilibrium_Constant | 隐含在 G(T) | 可接受；不要另加冲突公式 |
| 化学势/活度 | `μᵢ=μᵢ°+RTlnaᵢ`；`aᵢ=γᵢxᵢ` | https://en.wikipedia.org/wiki/Thermodynamic_activity | 部分实现：`γ` 有 `Solubility.activityCoefficient`（Margules/χ）；`μ_i` 未单列 | 继续用 `aᵢ=γᵢxᵢ`，不新增注册表 |
| Clausius–Clapeyron | `ln(P₂/P₁)=−(ΔHvap/R)(1/T₂−1/T₁)` | https://en.wikipedia.org/wiki/Clausius%E2%80%93Clapeyron_relation | 已用于液体蒸发/冷凝（`LiquidVapour`、`LiquidPhaseChange`、`FormThermal`） | 蒸气压曲线仍是近似，不是精确 C–C 积分 |
| Raoult / Henry | `pᵢ=xᵢPᵢ°`；`p_B=x_BK_H,B` | https://chem.libretexts.org/.../10.20:_Ideal_Solutions-_Raoults_Law | 设计用 activity 替代 | K_H 从亲和度/内聚度派生 |
| 溶度积 | `Ksp=[A^m+]ˣ[B^n+]ʸ` | https://chem.libretexts.org/.../14.11:_The_Solubility_Product | 未实现 | 沉淀用 `x>x_sat(T)`+成核，不做离子表 |
| binodal / spinodal | spinodal `d²G/dx²=0`；binodal 为 `μ_i(x)` 公切线共存区 | https://en.wikipedia.org/wiki/Spinodal ; https://en.wikipedia.org/wiki/Phase_separation | 口径已统一：`ONTOLOGY.md §9` 为准，`DESIGN.md` 相图/判据两处已同步 | `ΔG_mix>0` 只表示不稳定倾向，不得称为 binodal |
| Nernst | `E=E°−(RT/nF)lnQ`；`ΔG°=−nFE°` | https://en.wikipedia.org/wiki/Nernst_equation | 未实现；electrical channel 有 | E° 从 ΔG° 派生，不抄电位表 |
| pH | `pH=−log₁₀a_H+` | https://en.wikipedia.org/wiki/PH | 刻意移除标准 pH | 从组成/μe 涌现；依赖 activity |
| Fick / 对流扩散 | `J=−D∇φ`；`∂c/∂t+∇·(−D∇c+vc)=R` | https://en.wikipedia.org/wiki/Fick%27s_laws_of_diffusion | 部分：气体按 `ΔP` 梯度与摩尔目标扩散（`GasGrid.advect/diffuse`）；按 `μ` 差转移未实现 | 相邻系统按 μ 差转移；`D=D₀exp(−Ea/RT)` |
| Fourier 导热 | `q=−k∇T` | https://en.wikipedia.org/wiki/Heat_transfer | HeatField 解析核近似 | O(热源数)，不逐格 |
| Newton 冷却 | `T(t+1)=T_amb+(T−T_amb)e^(−kΔt)` | DESIGN §11.2 | 已实现 relaxation | 与解析核一致 |
| Stefan–Boltzmann | `Q̇=εσAT⁴` | NIST CODATA 2022 | 未实现 | 折进 `HeatSource.power` |
| 潜热/显热 | `Q=mL`；`Q=mCΔT` | https://en.wikipedia.org/wiki/Latent_heat | 已实现（`LatentHeat`、`HeatLedger.latent`、`FormThermal`） | L 由 ΔHvap/ΔHfus 派生 |
| 多孔有效导热 | `k_poro=k_solid(1−φ)^1.5+k_gas·φ` | 项目自创（§16.26） | 已实现（`InsulationModel.porosityConductivity`） | 经验近似，不是 Maxwell / Maxwell–Eucken |
| 依数性 | `ΔTf=−iK_fm`；`ΔTb=iK_bm`；`Π=cRT` | https://en.wikipedia.org/wiki/Colligative_properties | 未实现 | activity 落地后自然得到，不建 K_f 表 |
| 共晶/相图 | 液相线最低点；杠杆规则 | https://en.wikipedia.org/wiki/Eutectic_system | 设计有响应曲线 | 从两个 `x_sat(T)` 交点涌现 |
| 成核 | `ΔG(r)=−(4/3)πr³|ΔGv|+4πr²γ` | https://en.wikipedia.org/wiki/Nucleation | 代理：铜氧化邻域比例 | 离散 analogue，不称 CNT |
| 分馏 | 相对挥发度 `α=K_LK/K_HK` | https://en.wikipedia.org/wiki/Relative_volatility | 设计有 | 从 `P_sat,i(T)` 比值派生 |
| 萃取 | `D=[solute]_org/[solute]_aq`；`SF=D₁/D₂` | https://en.wikipedia.org/wiki/Liquid%E2%80%93liquid_extraction | 设计有 | 与 binodal/activity 同机制 |
| 色谱 | `K=C_stationary/C_mobile`；`k′=(t_R−t_M)/t_M` | https://en.wikipedia.org/wiki/Chromatography | 设计有 | 离散“每 tick 迁移速度”即可 |
| 守恒 | `Σm_reactants=Σm_products`；元素计数不变 | https://en.wikipedia.org/wiki/Conservation_of_mass | 已实现 R3 | 最硬的支柱 |

**常量参考**：`R=8.314462618 J/mol/K`（NIST CODATA 2022）；`F=96485.33212 C/mol`；`σ=5.670374419×10⁻⁸`。Elesora 的 `0.012` 是刻意世界单位，不是 bug。

**实现依赖链**（每步解锁下一步）：

```
activity model μ=μ°+RTln a
  → x_sat(T)+Clausius–Clapeyron
  → binodal/spinodal（先修文档定义）
  → Raoult/Henry + 依数性 + 蒸馏 + 萃取 + 结晶 + 共晶
  → Nernst/pH（离子活度后）
  → 成核/生长（结构态）
```

**本轮发现的文档/代码偏差（仅记录）**：
1. ~~`DESIGN.md` 把 `ΔGmix>0` 称 binodal 不准确~~ → 已修正：`ONTOLOGY.md §9` 为口径（binodal = 公切线，spinodal = `d²G/dx²=0`），`DESIGN.md` 相图/判据两处已同步。
2. R5“通量由 ΔP/Δμ 驱动”仍是目标；气体场已有 ΔP 梯度与摩尔目标扩散，但尚未用 μ 差。
3. ~~`FreeEnergy.gibbs()` 世界单位重标度需在总纲写清~~ → 已在 `DESIGN.md` §15.9/§15.10 记录。
4. ~~`K` 用通道 ΔG 且无 Q~~ → 已接 Q 入口（`FreeEnergy.equilibriumConstant(…, Q)`、`ReactionEngine`）；活性模型仍待接。
5. ~~`ThermoSystem` 仍有可写 pressure~~ → 已修复：`pressure()` 为派生，无字段/setter。
6. ~~`S_mix` 声称已有，需核对代码接线~~ → 已接线（`FreeEnergy.mixingEntropy`，`mix` 权重）。
7. `k_poro`（代码 `InsulationModel.porosityConductivity`）是自创的孔隙率经验混合，不要冒称 Maxwell / Maxwell–Eucken。

> 上述偏差已回查当前代码并登记到 `docs/BUGS.md`；多数已修复，未修项（如 R5 μ 梯度）仍以 BUGS 为准。

---

## 5. 发现与知识系统

> **状态：提案，未进 `DESIGN.md`。** 本节是参考拼装，不是已批准设计。落地前必须先写进 `DESIGN.md §4.5/§11.6`，再动 `BINDINGS.md` 与代码；`deferred.md:11` 仍将发现系统列为未实现。

### 5.1 四阶段最佳拼装

| 阶段 | 最佳借鉴 | Elesora 提案 |
|---|---|---|
| ① 察觉 | Factorio trigger techs（碰到原油才懂炼油）、Thaumcraft 扫描门、Outer Wilds `?` | 事件驱动“未知现象 #N”，只读读数（T/色/气/振动），给名字提示+等级+lore 钩子，不给内容 |
| ② 辨认 | Thaumcraft 已知组件连接、Botania basic entries、MC 隐藏 criteria、假设先行 | 已知 motif/法则滚动选择器 + “未知”；提交标签后与实际通道比对；错标给置信度/冷却（DESIGN #10/#36） |
| ③ 测定 | KSP 条件多样性+重复递减、Thaumcraft 扫一次、仪器阶梯 | 计**不同条件**（T/催化剂/浓度/容器）而非 N 次相同采样；只显示测过的字段 |
| ④ 掌握 | Outer Wilds Clue→Curiosity、Opus Magnum 直方图、Factorio 无限科技、预测面板 | ≥N 个不同容器/群系实例后给定律卡；先提交预测再实验；未验证环节显示 `?` |

### 5.2 关键参考

- **Thaumcraft**：组件先行才感知；per-player 研究；按 aspect 查询已知物品。
- **Botania Lexica**：隐藏 advancement 解锁，但进度条不告诉怎么解锁（反面：Elesora 必须给“查什么”的提示）；侧右击方块直接开条目；章节/基础条目。
- **Minecraft advancements**：58 trigger 类型；criteria 内 AND、列表间 OR；隐藏 recipe advancement；每玩家只订阅未满足 criteria（性能模式）。Elesora 不注册 JEI 配方，但可借事件判定与 per-player SavedData。
- **Factorio 2.x trigger techs**：FFF #376 明确“科学包导致研究未见资源”的鸡生蛋问题；改为首次 craft/mine/build 触发。1.21.1 Elesora 可借模式，不借 trigger 列表。
- **KSP**：实验×情境×生物群系；重复同条件收益 77%→95%→99%→100%；回收数据>远程传输。解决 DESIGN #11。
- **Outer Wilds**：GDC 2021 资料；知识是唯一奖励；Curiosity/Clue 网络；Ship Log 的 `?`；每条文本都含可行动知识；问题驱动而非清单驱动。
- **Opus Magnum**：直方图只显示相对位置，不显示答案；本地最佳而非全球榜。
- **科学教育游戏文献**：gather data→guess→experiment→clear feedback；先写假设再实验；无预设解；快速反馈。直接支持预测面板设计。

**不要抄**：固定 aspect/tome/科技树、自由文本标注、相同条件重复采样、随机顺序、核心依赖 Patchouli、全可见科技树、全球排行榜、买知识点、无提示的隐藏锁。

---

## 6. 架空世界观与创作方法论

### 6.1 Fullmetal Alchemist

**来源**：https://fma.fandom.com/wiki/Alchemy , https://en.wikipedia.org/wiki/Fullmetal_Alchemist

**核心**：理解→拆解→重构；只能转化你理解的东西；等价交换=质量守恒+自然本源守恒；越界产生 Rebound（不可预测反馈，而非简单失败）；人体炼成不可因“灵魂无限价值”。

**映射**：R3 守恒；知识门槛；异常/特例是系统反馈而非 `if`。**危险**：灵魂/无限价值是不可计算字段，不能进账本。

### 6.2 Sanderson 法则

**来源**：https://faq.brandonsanderson.com/knowledge-base/what-are-sandersons-laws-of-magic/ , 官方博客三篇。

- 第一定律：用魔法解决冲突的能力与读者理解程度成正比。→ 规则必须可发现、可预测。
- 第二定律：限制 > 能力（含 cannot / weakness / cost）。→ 不变量与预算才是玩法来源。
- 第三定律：先扩展已有，再新增。→ 与 `AGENTS §10 新前缀+decoder、不新增顶层目录` 完全一致。
- Zeroth：宁可酷。→ presentation 下游，受 R6 约束。

**危险**：hard magic 是可预测性而非物理真；“写清楚”不等于“算出来”。

### 6.3 Hermetic /炼金传统

**来源**：https://en.wikipedia.org/wiki/Prima_materia , Princeton alchemy collection, https://en.wikipedia.org/wiki/Magnum_opus_(alchemy)

- *solve et coagula*：溶解与凝固循环，固定↔挥发、身体↔精神。→ Bundle split/merge、分解→重构、shell⊕content、相变。
- *prima materia*：无定形基质，名字隐藏。→ 元素表+Relation/Constraint/Preference 是基质；不要把某种物质当 prime。
- nigredo→albedo→citrinitas→rubedo：阶段式揭示，可作发现阶段隐喻；每阶段逻辑恒定，显现随种子。

**危险**：prima materia 当实体=硬编码答案/第二注册表；“每循环更纯更强”是隐喻，不是质量单调律。

### 6.4 Homunculus / cortical homunculus

**来源**：https://en.wikipedia.org/wiki/Homunculus

- 容器+过程造物；golem 边界是言语，homunculus 边界是灵魂。
- cortical homunculus 是按皮层面积扭曲的身体图：视图系统性扭曲但有用。→ 完美隐喻：视图≠身份。

### 6.5 虚构周期表

**来源**：https://www.fastcompany.com/3032511/a-periodic-table-of-fictional-elements , https://worldbuilding.stackexchange.com/questions/104297/...

虚构元素“遵循同样周期律，只把名字贴到格上”；StackExchange 答案：换名字不是换元素，真正改变需要新力/新亚原子粒子。→ 周期律恒定、命名随机；新行为来自新关系/约束，不是新标签。

### 6.6 D&D炼金

**来源**：https://www.dandwiki.com/wiki/The_Alchemist_(5e_Subclass) 等

官方只有小固定清单（烟、火、酸、抗毒、油、香水、皂）；配方书需获得/研究；多数有趣内容是 homebrew。→ 反例：无系统时炼金退化为固定物品表+判定。**Elesora 的答案**：datapack 规则+solver+views。

### 6.7 涌现与 Kuhn

**来源**：https://en.wikipedia.org/wiki/Emergence , https://plato.stanford.edu/entries/properties-emergent , https://en.wikipedia.org/wiki/Paradigm_shift

- 弱涌现：可由部件和互动推导；强涌现：新因果力。Elesora 明确是弱涌现+还原论；若出现强涌现就是特判伪装。
- Kuhn：正常科学在范式内解谜；异常先被吸收，积累成危机才范式转移。→ 特例是对抗系统的一部分；规则版本哈希+快照=“范式不改变守恒公理，只改变规则”。

---

## 7. 针对“尚未详细讨论部分”的参考池

| Elesora 缺口 | 优先参考 | 直接可用的想法 |
|---|---|---|
| 发现系统四阶段 | Thaumcraft + Factorio trigger + KSP + Outer Wilds | 组件门控、事件触发、条件多样性、知识图 |
| 分液/萃取/蒸馏 | Factorio 裂解图 + real activity/Clausius–Clapeyron + Noita 密度层 | 多输出通道、x_sat(T)、密度分层 |
| 结构态（淬火/退火） | Vintage Story + AE2 晶体成长 + real nucleation | 冷却速率比、概率、阶段回退 |
| 合金/溶液响应曲线 | GT material properties + real eutectic/percolation | 硬度峰、导电渗流、共晶凹陷都由曲线参数涌现 |
| 容器/工作站 | IE multiblock + VS furnace + DF thresholds | Boundary/heat capacity/workability predicate |
| 气体/压力 | Factorio fluid + Elesora R1 + gas ANCHORS | level/derived pressure、分压、势差转移 |
| 查询/调试 UI | Factorio combinators + Create Ponder + comparators | `Everything/Anything/Each`、只读 3D、仪器读数 |
| 世界生成锚点 | AE2 meteorite + MC loot/advancement + ANCHORS | 世界事实作为 JSON anchor，不按维度名写分支 |
| 性能优化 | MC advancement 订阅未满足 criteria + gas node budget | 只处理活动集合，tick 缓存，预算裁剪 |
| 反剧透 | Noita wiki 剧透问题 + Botania hidden unlock 抱怨 + DESIGN §13.4 | 给“查什么”提示、只显示已测字段、预测先提交 |

---

## 8. 不要抄的总表

| 反模式 | 出现处 | Elesora 处理 |
|---|---|---|
| 固定配方表/JEI 答案 | GTNH、Mekanism、Thermal、Alchemistry、ChemicalCraft | 数据只给约束/先验；不注册 JEI 配方 |
| 具体物品/元素名写进代码 | 几乎所有 mod | `preds` + target ids in JSON |
| 元素/材料注册表 | GTCEu、ChemLib、Modern Elements | 不新增注册表；身份来自元素表+绑定 |
| 固定产率倍率 | Mekanism 5×、Thermal 1.25/1.5 | 由守恒与化学势派生；不守恒打 `nonSynthesis` |
| 通用能量池替代 T/P/V/nᵢ | EU/RF/IF/mana | 用世界公理账本；能量只是 thermal/electrical channel |
| 全剧透手册 | Lexica、Engineer's Manual、GTNH quest | observation-gated discovery，未知显示 `?` |
| 随机顺序流 | Noita shuffle、Thaumcraft minigame | context hash + ordered traversal |
| 温度当固定 flag | Factorio steam 不冷却、DF 可关温度 | cell temperature + heat ledger + derived phase |
| 静默销毁物质 | Factorio 混流、Satisfactory sink | 任何逸散必须有 sink 审计 |
| 神秘字段替代计算 | soul / vital force / named element | 一切进入 composition / graph / ΔG / priority |

---

## 9. 研究债 / 后续核对

- Botania 1.21.1 精确版本与其 Lexicon 版本漂移。
- Alchemistry 1.21.1 子版本；ChemLib NeoForge 21.1.228 API-breaking 迁移细节。
- IE 1.21.1 多方块参数来自第三方 wiki，需官方手册/源码核对。
- Thermal Series 1.21.1 是否存在官方构建（本轮只见 ≤1.20.1）。
- Dyson Sphere Program 无官方可 fetch 页面，仅 directional。
- `minecraft.wiki` 当前页的 58 advancement trigger 数是滚动版；1.21.1 精确数需回查 1.21.1 源码。
- Outer Wilds 手工线索图如何转成 seed 程序化分布，是开放设计问题。
- `S_mix` 是否真正接入 `FreeEnergy.entropy()` 需代码复核。

---

## 10. 来源索引（本轮实际使用）

```
https://gregtechceu.github.io/GregTech-Modern/1.21/Modpacks/Materials-and-Elements/Material-Properties/
https://deepwiki.com/GregTechCEu/GregTech-Modern/3-material-system
https://gtwiki.miraheze.org/wiki/GTCE_unofficial
https://wiki.gtnewhorizons.com/wiki/Quest_Book
https://wiki.gtnewhorizons.com/wiki/Ore_Processing_Concepts
https://modrinth.com/mod/mekanism
https://wiki.aidancbrady.com/wiki/Ore_Processing
https://mcmodwiki.com/immersiveengineering/1.20.1
https://mc-wiki.net/immersiveengineering/
https://modrinth.com/mod/thermal-expansion
https://modrinth.com/mod/create
https://wiki.createmod.net/users/changelogs/0.3
https://modrinth.com/mod/ae2
https://guide.appliedenergistics.org/1.16.5/getting-started/
https://botaniamod.net/lexicon.html
https://thaumcraft-4.fandom.com/wiki/Aspects
https://thaumcraft-4.fandom.com/wiki/Research
https://thaumcraft-4.fandom.com/wiki/Thaumometer
https://www.curseforge.com/minecraft/mc-mods/alchemistry
https://github.com/SmashingMods/Alchemistry
https://github.com/F0x06/ChemLibNeoForged/blob/1.21.1/MIGRATION.md
https://modrinth.com/mod/modern-elements
https://mcreator.net/modification/114073/chemicalcraft

https://wiki.vintagestory.at/Temperature
https://wiki.vintagestory.at/Clay_forming
https://wiki.vintagestory.at/Smithing
https://wiki.vintagestory.at/Steel_making
https://wiki.vintagestory.at/Bloomery
https://wiki.vintagestory.at/Quenching_and_tempering
https://wiki.factorio.com/Fluid_system
https://wiki.factorio.com/Oil_processing
https://wiki.factorio.com/Circuit_network
https://wiki.factorio.com/Technologies
https://direct.factorio.com/blog/post/fff-376
https://noita.wiki.gg/wiki/Materials
https://noita.wiki.gg/wiki/Alchemy
https://noita.wiki.gg/wiki/Table_of_Alchemical_Reactions
https://dwarffortresswiki.org/index.php/DF2014:Temperature
https://satisfactory.wiki.gg/wiki/Fluids
https://www.zachtronics.com/opus-magnum/
https://www.zachtronics.com/spacechem/
https://www.gamedeveloper.com/design/the-secret-to-i-spacechem-i-s-success-open-ended-puzzles
https://www.rockpapershotgun.com/opus-magnum-interview-zach-barth

https://en.wikipedia.org/wiki/Gibbs_free_energy
https://en.wikipedia.org/wiki/Arrhenius_equation
https://chem.libretexts.org/.../16.04:_Gibbs_Energy
https://en.wikipedia.org/wiki/Thermodynamic_activity
https://en.wikipedia.org/wiki/Clausius%E2%80%93Clapeyron_relation
https://chem.libretexts.org/.../10.20:_Ideal_Solutions-_Raoults_Law
https://en.wikipedia.org/wiki/Spinodal
https://en.wikipedia.org/wiki/Phase_separation
https://en.wikipedia.org/wiki/Nernst_equation
https://en.wikipedia.org/wiki/Fick%27s_laws_of_diffusion
https://en.wikipedia.org/wiki/Heat_transfer
https://en.wikipedia.org/wiki/Colligative_properties
https://en.wikipedia.org/wiki/Eutectic_system
https://en.wikipedia.org/wiki/Nucleation
https://en.wikipedia.org/wiki/Relative_volatility
https://en.wikipedia.org/wiki/Liquid%E2%80%93liquid_extraction
https://en.wikipedia.org/wiki/Chromatography
https://physics.nist.gov/cuu/pdf/JPCRD2022CODATA.pdf

https://wiki.kerbalspaceprogram.com/wiki/Tutorial:Science
https://www.gamedeveloper.com/design/live-die-repeat-how-i-outer-wilds-i-piques-curiosity-in-an-ambivalent-solar-system
https://ubm-twvideo01.s3.amazonaws.com/o1/vault/GDC+2021/beachum_gdc_2021(1).pdf
https://www.molecularjig.com/2022/06/18/science-game-development-is-for-everyone
https://files.eric.ed.gov/fulltext/EJ1035647.pdf

https://fma.fandom.com/wiki/Alchemy
https://en.wikipedia.org/wiki/Fullmetal_Alchemist
https://faq.brandonsanderson.com/knowledge-base/what-are-sandersons-laws-of-magic/
https://www.brandonsanderson.com/blogs/blog/sandersons-first-law
https://www.brandonsanderson.com/blogs/blog/sandersons-second-law
https://www.brandonsanderson.com/blogs/blog/sandersons-third-law-of-magic
https://en.wikipedia.org/wiki/Prima_materia
https://en.wikipedia.org/wiki/Magnum_opus_(alchemy)
https://en.wikipedia.org/wiki/Homunculus
https://www.fastcompany.com/3032511/a-periodic-table-of-fictional-elements
https://worldbuilding.stackexchange.com/questions/104297/how-to-replace-a-fictional-element-to-the-periodic-table
https://en.wikipedia.org/wiki/Emergence
https://plato.stanford.edu/entries/properties-emergent
https://en.wikipedia.org/wiki/Paradigm_shift
```

> 维护规则：新增参考必须写“来源 URL / 版本或可靠性 / 借鉴点 / 不要抄 / 对应 Elesora 系统”；只写“这个 mod 不错”不算条目。
