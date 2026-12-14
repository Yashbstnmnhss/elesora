# MAPPING：原版游戏部分 → Elesora 映射契约

> 状态：工程规范，2026-12-14。**标记 `mapping` 只用于本文档的条目编号，不是 `data/elesora/` 下的新目录或新前缀**（`AGENTS.md` §10 数据层三件套不变）。
> 用途：版本升级时，只对照本表改"版本变量"的数据和"升级检查点"的适配器；业务系统 L0–L5 零改动。
> 权威：低于 `AGENTS.md`；映射的真相来源见 `ANCHORS.md`（1.21.1 exact 事实）；概念的等级判定见 `ONTOLOGY.md`。
> 来源：`ANCHORS.md` §1–§6；`DESIGN.md` §16.87；`AGENTS.md` §2/§7/§10/§11。

---

## 0. mapping 标记约定

每条规则写作 `mapping/<id>`，含义固定为：

```
原版游戏部分 → 跨版本不变量 → 版本变量（数据） → Elesora 接收层 → 升级检查点（适配器） → 禁止事项
```

- `mapping/<id>` 是**文档 ID**，便于升级时逐条勾选，不进入代码注册表；
- 每条的"不变量"列是定律/公式结构/原语/守恒——**跨版本不改代码**；
- 每条的"版本变量"列是数值/ID/表——**全部进 `data/elesora/**`**，带版本哈希；
- 每条的"升级检查点"列是唯一允许因版本变化而改的代码位置，限于 `platform` / `content` 的适配器。

---

## 1. 总则 U0–U4

- **U0 三层隔离**：不变量只有算子；事实全进 datapack + 版本哈希；适配层是唯一可随版本改的代码。
- **U1 升级只改两处**：datapack 数据 + 适配器。若必须改 L0–L5，说明事实被错误硬编码进业务层——先修映射，再升级。
- **U2 单一 owner**：一个原版事实只有一个来源（generated 数据或 rules JSON），不许 Java 默认值重复（T3 的病）。
- **U3 版本哈希**：generated 数据带 `version` 字段；加载时校验，不匹配 WARN；规则变更不回溯旧世界。
- **U4 归类判据**：事实变化后公式结构/守恒/身份仍成立 → 版本变量（数据）；变化会破坏定律 → 不变量（代码，需评审）。

---

## 2. 映射规则表

| mapping ID | 游戏部分 | 不变量（跨版本保留） | 版本变量（进 datapack） | 接收层 | 升级检查点（原版类/JSON） | 禁止 |
|---|---|---|---|---|---|---|
| `mapping/fluid` | 水 / 岩浆 / 流体 | 淬冷产物 = 流体状态 + 邻接介质 + 方向；流动由势差驱动；source 是边界条件 | tick delay、slope/dropOff、`level/9`、产物 ID | L0 相变 + L2.5 边界 + L4 reservoir | `WaterFluid/LavaFluid/FlowingFluid/LiquidBlock` | 代码写 `if(block==WATER)`；把无限 source 当守恒系统 |
| `mapping/waterlogging` | 水浸 / 孔隙 | waterlogged = 孔隙 φ 的派生；固相容量 = φ | 属性名、可浸方块集合 | L4 `ContentCapacity`/`PorosityRules` | `BlockStateProperties.WATERLOGGED`、tag、`rules/porosity.json` | 按方块名硬编码 φ |
| `mapping/phase` | 冰 / 雪 / 相变 | 可逆相变由光 / 温阈值驱动 | 亮度阈值、摩擦、age 上限 | L0 相变算子 + `rules/fluid.json` / `rules/thermodynamics.json` | `IceBlock/FrostedIceBlock/SnowLayerBlock` | 写死物品名分支 |
| `mapping/fire` | 火 / 燃烧 | 可燃性 = 低 Ea + 高焓；odds 是动力学参数；age 衰减是势差衰减 | ignite/burn odds 表、系数、雨灭火概率 | L0 kinetics + `binding/contribution__` | `FireBlock` 可燃表、`rules/kinetics.json` | 把 odds 写成 `if` |
| `mapping/weathering` | 铜氧化 / 风化 | 四阶段可逆、邻域比例平方、外部能量脉冲重置 | `64/1125`、半径 4、`0.75`、14 家族映射 | L0 kinetics 校准物 + `binding/variant__` | `ChangeOverTimeBlock/WeatheringCopper/LightningBolt` | 新增"铜"字段 |
| `mapping/block_process` | 堆肥 / 耕地 / 重力 / 摩擦 | 湿度 / 等级是外部水势与分解动力学的派生 view；重力 = 密度↑∧cohesion↓ | 概率桶、moisture 7、半径 4、摩擦表 | `rules/kinetics/ambient/properties` | `ComposterBlock/FarmBlock/FallingBlock/Blocks` | 存 `isWet/isMixture` 布尔 |
| `mapping/vibration` | 振动 / 声音 / 音符盒 | 能量释放事件 → 整数轴；音高 = 对数频率比；羊毛遮声 = 隔热 | 1–15 频率表、红纸公式、16 乐器、`2^((n−12)/12)` | L0 energy channel + `binding/contribution__acoustic` | `VibrationSystem/GameEventTags/NoteBlock` | 把 sound 注册表当原语 |
| `mapping/climate` | 光照 / 维度 / 天气 / 群系 | 存储光场 / 派生内部天光 / 客户端亮度三者分离；维度 = 一组物理常数；降水 = `(T,downfall,Y,dimension)` 谓词 | 0–15、天光衰减、天气 timer、温湿表、维度字段 | L2.5 `Ambient` + `rules/ambient.json` + `binding/atmosphere__` | `Biome/DimensionType/Level`、客户端光 | 用客户端颜色反推 gameplay |
| `mapping/recipe_format` | 配方 / 数据格式 | 7 个 `RecipeType`；数据驱动 serializer 与 `crafting_special_*` 分开；谓词只扩展叶子 | serializer 集合、ingredient 格式、special 列表、谓词根键、number provider 集合 | `preds/rules/binding` 三件套 + decoders | `RecipeType/RecipeSerializer/LootItemConditions/NumberProviders/TagLoader` | 抄邻版 `type`/context provider/gaussian |
| `mapping/hardcoded_tables` | 燃料 / 酿造硬编码表 | burn time = 化学能排序约束；药水 = `Formulation(medium+actives+state+responses)` | burn time 表、20s、mix 链、时长 / 颜色 | `binding/contribution__fuel`、`binding/conversion__` + 版本哈希 | `AbstractFurnaceBlockEntity.getFuel()`、`PotionBrewing` | 把表复制进 Java（T3） |
| `mapping/loot` | 实体掉落 / 装备 | 掉落 = 世界事实 anchor；概率 = number provider；装备 8.5% 通道 | loot 表 JSON、概率、looting 修正、随机序列名 | `binding/anchor__<mob>` + `preds/` | `data/minecraft/loot_table/entities/*.json`、`LootContext` | 代码写 mob 名 |
| `mapping/components` | 食物 / 药水组件 | 是组成 view；`using_converts_to` = shell⊕content；颜色由组成派生 | `food` codec 键、`potion_contents`、时长、云半径 / 5tick | L1 Bundle/Formulation + L4 form | `FoodProperties/PotionContents/AreaEffectCloud/ThrownPotion` | 抄 1.21.2+ 的 `minecraft:consumable` |
| `mapping/enchant_anvil` | 附魔 / 铁砧 | 附魔 = 结构缺陷 view；成本是 solver 标量；确定性种子采样 | 书架 15、cost 公式、39/40、`c*2+1`、trigger 数 | L3 binding domain + `rules/solver.json` | `EnchantmentHelper/EnchantmentMenu/AnvilMenu` | 注册新附魔表当原语 |
| `mapping/redstone_world` | 红石 / 信标 / 爆炸 / 坠落 | 比较器是只读 fullness 投影；红石 = 整数势每格 −1；爆炸 = 径向冲量；动能是速度派生 | 2 tick、fullness 公式、`10L+10`、衰减公式、坠落乘子 | `rules/solver.json` + L2.5 环境 | `ComparatorBlock/BeaconBlockEntity/Explosion/LivingEntity` | 按方块名分支 |
| `mapping/heat_catalyst` | 热源 / 催化剂 | 热是派生标量；亮度 ≠ 热；催化剂只改概率 / 速率不改组成 | 伤害 / 亮度分层、骨粉效果表 | L0 thermo + `rules/heat.json` | `FireBlock/CampfireBlock/BoneMealItem` | 温度当固定 flag |

---

## 3. 升级操作流程

1. 定目标版本，按 `ANCHORS.md §0` 标出哪些 `1.21.1 exact` 常数在新版**变了或不存在**；
2. 逐条勾选 `mapping/<id>`，只 diff"版本变量"列——用 `get_minecraft_source(version=新版本)` + wiki raw；**不查不变量列**；
3. 改数据：重生成 / 更新 `data/elesora/**`，更新版本哈希；L0–L5 业务代码零改；
4. 改适配器：只动"升级检查点"列的平台类；
5. 验收：跑 audit + 测试 + GameTest，并对"不变量"列逐条确认未被破坏。

---

## 4. 维护规则

- 新增游戏部分 = 新增一条 `mapping/<id>`，**不新增 datapack 目录或前缀**；
- 每条必须写全六列；只写"这个机制很像"不算条目；
- 升级后若某条的不变量被迫改动，必须先在 `DECISIONS.md` 记录理由，并复核是否违反 `ONTOLOGY.md` 的等级判定；
- 已确认的映射错误记入 `BUGS.md`，附 `file:line` 或日志证据。
