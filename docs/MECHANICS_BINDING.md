# 游戏机制 → Binding 数据纲领（构思稿）

> 状态：构思稿；Light / Acoustic / Electrical 的生成式 contribution 已实现（见 `bindings/01`–`04` 与 `DATAPACK.md` §13），其余机制仍为提案。
> 目标：把 `Mechanics` 索引里的机制逐条转成**对组成的约束/证据**，而不是把 wiki 表抄进 JSON。
> 关联：`docs/BINDINGS.md`（原语/维度/硬律）、`docs/DATAPACK.md`（目录/格式）。

---

## 0. 判据：每个机制只回答三个问题

1. **观测到什么行为？**（硬度、亮度、摩擦、爆炸抗性…）
2. **约束组成的哪个轴？**（`cohesion`/`energy`/`reactivity`/`affinity`/`valence` + `density`/`opacity`/`lubricity`/`resilience`/`adhesion`/`acoustic`/`porosity`）
3. **落在哪个 registry、以什么形式参与 binding？**
   - `seed`：无配方物品由行为分配元素；
   - `verify`：有配方物品，断言“预测属性 ≈ 实测”；
   - `state`：改变组成（化学/状态）；
   - `identity`：只影响身份/分组，不直接改组成。

---

## 1. 工作流（已具备）

- `tools/wiki.ps1 -Page <Title>`：用 `curl` 取 `?action=raw` wikitext，缓存到 `tools/.wiki/<Title>.txt`。
- 之后只读本地缓存，不再用 webfetch。
- 机制页 → 提取表 → 映射到轴 → 生成 JSON → `build` + `smoke` → 审计。

---

## 2. 机制 → Binding 映射总表

| Mechanics 条目 | 观测 | 轴 | 原语 | JSON | 参与方式 |
|---|---|---|---|---|---|
| Light | emission 0–15、opacity、skylight | `energy`、`opacity` | SUBSTANCE/ANCHOR | `contribution/light/<id>.json` | seed + verify |
| Breaking | hardness、tool tier、instant mining | `cohesion`、`valence` | EXTRACT/FORM | `properties/blocks/<id>.json` | verify |
| Materials / Tiers | 方块类别、材质等级 | identity | 关系（tag/recipe） | `variants/`、tag | identity |
| Explosions | blast resistance、爆炸破坏 | `cohesion`、`density` | COMPOSITE | `properties/blocks/<id>.json` | verify |
| Redstone | 信号强度、导电、激活 | `energy`、`reactivity` | COMPOSITE | `contribution/electrical/<id>.json` | seed + verify |
| Sound / Amethyst | 隔音、音效体积/音高 | `acoustic`、`porosity` | FORM | `contribution/acoustic/<id>.json` | verify |
| Oxidation / Weather | 风化态、湿度、温度 | 化学增量 | STATE | `variants/chemical_*` + `atmospheres/<id>.json` | state |
| Friction / Gravity | 摩擦、下落、弹跳 | `lubricity`、`density`、`resilience` | FORM | `properties/blocks/<id>.json` | verify |
| Waterlogging | 可注水、孔隙 | `porosity` | CONTENT | `properties/blocks/<id>.json` | verify |
| Daylight / Biome / Altitude | 天光、天气、群系、海拔 | 环境 | — | `atmospheres/<id>.json` | state（环境输入） |
| Anvil mechanics | 三态、修复 | 物理变化 | VARIANT | `variants/physical_anvil` | identity（已完成） |
| Smelting / Crafting / Brewing | 配方关系 | 守恒 | EXTRACT/COMPOSITE | recipe 图 | 已有 |
| Movement / Player status / Attributes / Rarity / Tint | 玩家/表现层 | 不约束组成 | — | 不进 binding | 仅展示 |

---

## 3. 逐机制计划（优先级从高到低）

### P1 Light（先做）

- **观测**：方块光照等级 0–15；透明/遮挡；天光衰减。
- **binding 含义**：
  - 发光 ⇒ 组成 `energy` 高；
  - 透明 ⇒ `opacity` 低；
  - 同一“光级”是**行为证据**，不是身份。
- **JSON**（`contribution/light/<id>.json`）：
  ```json
  { "id": "elesora:light_glowstone", "type": "elesora:light",
    "blocks": ["minecraft:glowstone"],
    "outputs": { "level": 15, "falloff": 1.0 } }
  ```
  `level`/`falloff` 支持 number provider。
- **binding 用途**：
  - seed：无配方发光方块 → 提高 `energy` 轴；
  - verify：`predictedEnergy(组成) ≈ level/15`（容差走 `values/light_tolerance.json`）。
- **验收**：`contribution/light` 加载数上升；`property consistency` 里 light 维度有统计。

### P2 Breaking / Materials / Tiers

- **观测**：`defaultDestroyTime`、工具等级、瞬间破坏。
- **binding 含义**：硬度 ↔ `cohesion`；工具等级 ↔ `valence`；材质类别是 identity。
- **JSON**：`properties/blocks/<id>.json`（hardness/tool/tier）。
- **用途**：verify（预测 hardness ≈ 实测）；对无配方方块作 seed。
- **注意**：不与现有 `properties/default.json`（全局换算）混淆；后者是“规则参数”，前者是“每方块观测”。

### P3 Explosions

- **观测**：爆炸抗性、破坏半径。
- **binding 含义**：高抗爆 ⇒ `cohesion` + `density`。
- **JSON**：并入 `properties/blocks/<id>.json`（`blast` 字段）。

### P4 Redstone

- **观测**：信号强度、是否导电、是否可激活。
- **binding 含义**：导电/激活 ⇒ `energy`/`reactivity` 特定区间。
- **JSON**：`contribution/electrical/<id>.json`（`signal`、`conductive`）。
- **用途**：seed + verify；已有 `elesora:electrical` 类型。

### P5 Sound / Amethyst

- **观测**：音效体积/音高、隔音（紫水晶、羊毛、sculk）。
- **binding 含义**：隔音 ⇒ `acoustic` 高、`porosity` 高。
- **JSON**：`contribution/acoustic/<id>.json`（`insulation`）。
- **用途**：verify；`elesora:acoustic` 类型已存在。

### P6 Oxidation / Weather（化学变化）

- **观测**：铜的风化/氧化/涂蜡、湿度、温度。
- **binding 含义**：化学变化 = 基体 + 大气增量；开放系统守恒。
- **JSON**：
  - `variants/chemical_copper.json`（已有）；
  - `atmospheres/<id>.json`（O₂/CO₂/H₂O/温度/湿度）；
  - 反应增量（`values/` 或独立 `reactions/`，待定）。
- **用途**：state；让 `exposed/weathered/oxidized` 不再与 stone 同式。
- **注意**：涂蜡是“基体 + 蜜脾”的涂层（COMPOSITE），不是 STATE。

### P7 Friction / Gravity / Waterlogging

- **观测**：`getFriction`、`getSpeedFactor`、下落、注水。
- **binding 含义**：低摩擦 ⇒ `lubricity`；重力 ⇒ `density` 高 + `cohesion` 低；注水 ⇒ `porosity`。
- **JSON**：并入 `properties/blocks/<id>.json`。
- **用途**：verify + seed。

### P8 Daylight / Biome / Altitude

- **观测**：天光、天气、群系、海拔。
- **binding 含义**：环境输入，喂给 `atmospheres/` 和化学/相态。
- **JSON**：`atmospheres/<id>.json` + 运行时 `FieldManager`。
- **用途**：state 的环境项；不直接改组成。

### P9 非 binding 机制

Movement、Player status、Attributes、Rarity、Tint 不影响组成，只影响表现/身份：
- Tint → 颜色/展示，不改组成；
- Rarity → anchor/身份标签，不改组成；
- Attributes → 实体属性，不进 binding。

---

## 4. JSON schema 草案

### 4.1 `contribution/<type>/<id>.json`

```json
{
  "id": "elesora:light_glowstone",
  "type": "elesora:light",
  "blocks": ["minecraft:glowstone"],
  "state": {},
  "mode": "reservoir",
  "always_active": true,
  "outputs": {
    "level": 15,
    "falloff": 1.0
  }
}
```

`outputs` 支持 number provider（`uniform`/`weighted_list`/`ref`…），确定性 seed。

### 4.2 `properties/blocks/<id>.json`

```json
{
  "id": "minecraft:ice",
  "hardness": 0.5,
  "blast": 0.5,
  "friction": 0.98,
  "gravity": false,
  "waterloggable": false,
  "opacity": 0.2,
  "tool": "pickaxe",
  "tier": "wood"
}
```

用途：verify（预测 vs 实测）+ seed。

### 4.3 `atmospheres/<id>.json`

```json
{ "gases": { "oxygen": 0.21, "nitrogen": 0.78, "carbon_dioxide": 0.0004, "water_vapor": 0.01 },
  "temperature": 0.8, "humidity": 0.5 }
```

### 4.4 反应增量（待定）

```json
{ "id": "elesora:oxidize_exposed_copper",
  "base": "minecraft:copper_block",
  "product": "minecraft:exposed_copper",
  "add": { "oxygen": 1 },
  "atmosphere": "minecraft:overworld" }
```

---

## 5. 与硬律的关系

两组正交硬约束：

```
守恒：support(product) ⊆ support(inputs) ∪ atmosphere；计数不超；质量受限
行为：predicted(组成) ≈ observed(机制)（容差内）
```

- 先 `flag`（审计/`DefectView`），稳定后再 `reject`（重新分配元素）。
- 所有阈值走 `values/`，可被 datapack 覆盖。
- 随机项用 `hash(itemId+salt+providerId)` 确定化。

---

## 6. 验收（每机制一条）

1. 数据加载数（`binding rules loaded` 的 contributions 等）。
2. `property consistency`：该机制维度的通过率/样本。
3. `binding audit` 不回退：`long=0 noParts=0 ledgerError=0`，`tests` 全绿。
4. 同一物品多次运行结果一致。

---

## 7. 下一步

1. **Light**：从 `tools/.wiki/Light.txt` 抽 level 表，先做 level 15 一批 `contribution/light/*.json`，并加一条 `verify`（energy ↔ level）。
2. **Breaking/Explosions**：抽 hardness/blast，落 `properties/blocks/`，加 verify。
3. **Redstone/Sound**：补 `electrical`/`acoustic` contribution。
4. **Oxidation**：设计 `atmospheres/` + 反应增量，先只做铜族。

> 本文只确定“机制如何约束 binding”和数据结构；具体实现另开一轮，按 P1→P8 顺序、每步 build+smoke。
