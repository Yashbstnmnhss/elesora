# binding drops（biology 来源链）工作报告

- Worktree：`C:\Users\yang\.local\share\opencode\worktree\681765\binding-drops`
- 日期：2026-12-16
- 范围：`binding/compile/BindingSolver.java`、新增 `binding/compile/DropBiologySource.java`、新增
  `src/test/java/com/agsl/elesora/binding/compile/DropBiologyBindingTest.java`
- 不触碰：`binding/biology/*` 数据、`BiologyAuditTest.java`、共享 registers（`BUGS.md` /
  `DECISIONS.md` / `README*` / `visual_bugs.md` / `10-vanilla-integration.md`）

## 1. 目标与所有权

把 `entity` / `world` 两个编译阶段从通用的 `ProfileHolder.profileOf(target)` 路径，改为优先由
已落地的 biology 子系统派生掉落物组成：

- **唯一所有者**：`BindingSolver` 通过 biology 来源（`DropBiologySource` → `Biomass`）决定掉落物组成；
  不新增第二个存放组成的 registry，派生结果仍只写回 `CompositionStore` / `Binding`。
- **约束/先验 vs 结果**：`organ` / `environment` / `backbone` 只是约束与先验（鉴定品类、环境偏向、
  体量档位），最终元素计数由 `Biomass.of(...)` 确定性算出。数据只写 tag / role / count 先验，
  从不写最终 `formula` 或元素计数。
- **守恒**：派生计数进入既有 `compose` 管线（`Conservation.reduceCounts` → `shapeComposition` →
  `CompositionStore.put` → `MassAudit.resolveMass`），支持/计数/质量检查仍由既有链路负责。

## 2. 输入来源（无硬编码名字）

| 输入 | 来源 | 不可用时的确定性兜底 |
|---|---|---|
| `item` | 目标 id（`ResourceLocation`） | — |
| `itemTags` | 物品注册表 `builtInRegistryHolder().is(TagKey)`；待查 tag 名来自 `OrganHolder` 与 `rules/biology.json` 的 modifier tags | 空集合 |
| `category` | loot-source 元数据（实体掉落对应的实体 category） | `null`，由 `EnvironmentHolder.derive` 落到 `rules/biology.json` 的 `default_environment` |
| `dimension` | loot-source 元数据 | `null`，同上 |
| `bulk` | 既有体积数据 `VolumeModel.volumeOf(target)` | `VolumeHolder.fallback()`（由 volume 规则给出） |
| `rules` | `BiologyRulesHolder.get()`（`rules/biology.json`） | `BiologyRules.DEFAULT`（holder 自带） |

当前 `LootSourceHolder` 只暴露“是否实体掉落 / 是否世界可获得”两个集合，不携带 category / dimension，
因此这两项按上表走**文档化兜底**：`null` + `default_environment`（`elesora:arid`）。category 由
`OrganSpec.ids/tags` 决定器官命中，environment 由 `default_environment`（或未来元数据里的
category / dimension）决定；没有虚构的物种专属元素。

生产代码不含 `minecraft:beef` / `redstone` / `glowstone` 等具体物品名；这些名字只存在于 datapack
（`binding/organ/*.json` 等，由 biology agent 维护）。

## 3. 解析流程

`entityStage` / `worldStage` 共用 `lootBinding(target, source)`：

1. 先校验 `LootSourceHolder.isEntityDrop` / `isWorldObtainable`。
2. 调 `DropBiologySource.composition(target)`：
   - biology 数据未加载（`OrganHolder` 空 / 元素表空 / 规则空）→ `null`，走通用 profile 兜底；
   - 命中 **恰好一个** organ → `Biomass.of(...)`；`resolved()` 时用其 `counts`；
   - 命中 0 个 organ（无机物 / 未知掉落）→ `Biomass.trace(...)`，即中性痕迹，不伪造器官；
   - 命中 >1 个 organ（数据损坏）→ `Elesora.LOGGER.warn` 并返回 `null`，走通用 profile 兜底。
3. 有派生计数 → 用 `compose(..., derived)` 覆盖矩阵求解；否则保持原
   `compose(..., ProfileHolder.profileOf(target), ...)` 路径。
4. `matched` projections 保留 `elesora:entity_drop` / `elesora:world_loot`，审计来源语义不变。

解析阶段顺序不变（`direct → tag → bundle → root → feature → property → entity → world`），只替换
后两阶段的内部实现。

## 4. 决策合规（B3 / B11 / B12 / B15 / B16）

- B3：无机掉落（红石 / 萤石 / 药水）不进 biomass 器官链；无 organ 命中时最多是 `trace`，
  不是伪器官，也不是给每种物质编元素。
- B11：只为掉落物（物品）建立组成，实体本身没有组成，不做实体级质量账。
- B12：痕迹使用中性 `trace` role，不复用 `entity_trace` 命名。
- B15：每个 biomass 物品恰好命中一个器官；多命中视为数据错误并 WARN + 回退。
- B16：明显生物来源的掉落都进入 biology 来源链；能命中器官按器官，其余记 `trace`。

## 5. 范围外（不做）

- 实体 AI / 生命 / 伤害行为；
- mob conversion 行为与转换表（只关心掉落物组成，不改转换规则）；
- 原版 loot table 内容改动（不新增 / 不改掉落条目）；
- discovery / 观察识别流程；
- 客户端渲染与 tooltip 接线（`presentation` 只读，不在本次范围）。

## 6. 确定性与性能

- `OrganHolder.matches` 与 `OrganHolder.set` 已按 id 排序；tag 扫描用 `TreeSet` 排序；
  loot 集合遍历只做包含判断，不引入顺序随机。
- `Biomass` 的 backbone 以 `RoleHolder.select`（按元素索引取确定性选择）+ `Conservation.reduceCounts`
  归并，重复解析结果一致。
- 不逐帧分配大对象：只在编译期每目标调用一次；无新增缓存层。

## 7. 已知限制

- 当前 loot-source 元数据没有 entity category / dimension，所有掉落物的 environment 退到
  `default_environment`（arid）。 aquatic / nether / end 环境目前仅能通过 category/dimension 元数据
  命中；一旦元数据可用，把两个参数接入 `Biomass.of` 即可，无需改数据结构。
- `VolumeModel.volumeOf` 被 clamp 到 ≤1，`Biomass.sizeOf` 的 `medium_max = 1.2` 意味着生产环境下
  体量只落在 SMALL / MEDIUM 两档；LARGE 仅在显式大 bulk 的测试里出现。这是既有 volume 规则口径，
  不是 biology 新增特判。

## 8. 证据

- `gradlew.bat test --tests "*DropBiologyBindingTest*"`：5 个单测通过（器官/骨架/环境派生、痕迹兜底、
  数据缺失/歧义回退、确定性）。单测不依赖原版注册表启动，验证的是来源层。
- `gradlew.bat runGameTestServer`：164 GAME TESTS COMPLETE，全部通过；其中 4 个新 GameTest 在完整
  模组环境下验证 `lootBinding` 的 biology 路由（有机物 / 世界掉落 / 无机痕迹 / 守恒与确定性）。
- `gradlew.bat test`：全量单测通过，0 failures / 0 errors。
