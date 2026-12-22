# H1 强模型交接单（R01–R06 产出）

> 下文保留改动前的原始反例。当前处理与返工顺序见 [H1 实施记录](H1-IMPLEMENTATION.md)。

> 状态：待强模型处理。来源：`docs/REFACTOR.md` R01–R06 证据任务。
> 权威顺序仍按 `AGENTS.md` → `ONTOLOGY.md` → `ANCHORS.md`；本文件只提交可复现反例与待决定问题，不自行改生产代码、不自行升级范围。
> 升级模板按 `REFACTOR.md` §3：编号与调用点 → 可独立运行的最小输入 → 预期不变量 → 实际差量 → 已排除的普通错误 → 需要决定的唯一问题。

---

## H1-1 存档往返丢失同位素变体身份

**编号与调用点**
- 任务：R05。
- `src/main/java/com/agsl/elesora/binding/query/BindingSavedData.java:241-245`（`save()` 只写 `element`/`count`，不写 `variant`）。
- `BindingSavedData.java:91`（`load()` 调用两参 `ElementCount` 构造器）。
- `src/main/java/com/agsl/elesora/substance/compound/ElementCount.java:23-25`（两参构造器强制 `MAIN_VARIANT=0`）。
- 身份依据：`ElementCount.java:8`、`MaterialIdentity.java:37,42`（variantId 是身份原语的一部分）。

**可独立运行的最小输入**
```java
ResourceLocation target = ResourceLocation.parse("elesora:probe");
List<ElementCount> original = List.of(new ElementCount(3, 0, 2), new ElementCount(3, 1, 2));
CompositionStore.put(target, original);
BindingSavedData data = new BindingSavedData();
data.capture(4242L, 9999L);
CompoundTag first = data.save(new CompoundTag(), null);
BindingSavedData restored = BindingSavedData.load(first, null);
CompoundTag second = restored.save(new CompoundTag(), null);
// original.get(0) != original.get(1)，但 restored 两条都是 ElementCount(3,0,2)，first.equals(second)
```
可复现测试：`src/test/java/com/agsl/elesora/refactor/RefactorBindingSavedDataTest.java` → `compositionsSameElementDifferentVariantIsLost`。

**预期不变量**
`ONTOLOGY.md` §3② / `AGENTS.md` §11：变体是身份原语；两份除 variantId 外相同的样品必须保持不同身份；save→load→再 save 不得合并身份，也不得把未知值当成已知值。

**实际差量**
- `save` 得到 `counts = [{element:3,count:2},{element:3,count:2}]`，无 `variant` 键。
- `load` 两条都变成 `ElementCount(3,0,2)`；`before.get(0) == before.get(1)`，而 `original.get(0) != original.get(1)`。
- 再次 save 与第一次 tag 完全相同 → 丢失后不可恢复。
- 身份误差：丢失 1 个 `variantId` 分量。

**已排除的普通错误**
- 不是入口限制：`CompositionStore.java:20-25` 的 `put` 不过滤 variantId；`BindingSavedData.java:174` 的 `capture()` 直接取 `CompositionStore.all()`，测试断言 `restored.ids().contains(target)` 确认条目进入路径。
- 不是默认变体问题：`variantId=0` 往返与数值/顺序/seed/fingerprint/recipes 全部通过。
- 不是旧档兼容问题：schema=29、counts 无 `variant` 键的旧档往返原样保留，缺键按 0 解释且不捏造值。
- 不是测试夹具错误：使用唯一 id 前缀、快照还原全局 Store，未调用 `apply()`。

**需要强模型决定的唯一问题**
`BindingSavedData.save/load` 是否写入并恢复 `variantId`；若写，旧档缺 `"variant"` 键时按 `MAIN_VARIANT=0` 读取的迁移/回退契约是什么。交付需给旧读、新写、迁移失败与回退的最小核心补丁。

---

## H1-2 转移/查询物种键缺结构身份

**编号与调用点**
- 任务：R06 场景 1。
- `src/main/java/com/agsl/elesora/binding/query/CompositionData.java` 的 `canonicalKey()`（只含 formula + element/variant/count）。
- `src/main/java/com/agsl/elesora/binding/MaterialIdentity.java:37,42`（身份比较与字符串化）。
- `ContentCell.moles`、`CompositionData.STREAM_CODEC` 均以该盲键为物种键。

**可独立运行的最小输入**
```
atoms = [Atom(0,elem0), Atom(1,elem1), Atom(2,elem1)]
graph1 = bonds{0-1:1.0, 0-2:1.0}
graph2 = bonds{0-1:2.0, 0-2:1.0}
两者 formula="XY2", counts=[(0,0,1),(1,0,2)]
```
可复现测试：`RefactorIdentityConservationTest.java` → `sameFormulaDifferentStructureStaysDistinctInCompoundButCollapsesInTransferKey`。

**预期不变量**
`AGENTS.md` §11.7 / §12：身份只由原语决定；同组成不同结构 = 不同物质，转移与查询不得合并。

**实际差量**
- 正确部分：`StructureHash.hash` 不同、`Compound` 不等。
- 错误部分：两者 `canonicalKey` 同为 `XY2|0:0:1,1:0:2,` → `ContentCell.moles` 与 `MaterialIdentity` 视为同一物种；转移/查询/存档路径合并。
- 缺的原语：`CompositionData` / `MaterialIdentity` 的物种键缺 `structureHash`（或等价图指纹）。

**已排除的普通错误**
- 不是化合物生成问题：`Compound`/`StructureHash` 已正确区分异构体。
- 不是颜色/视图问题：同色异源场景已通过，`MaterialIdentity.of` 因组成不同而不等。
- 不是测试夹具错误：反例用真实 `Atom`/`Bond`/`StructureHash` 构造。

**需要强模型决定的唯一问题**
是否给 `CompositionData`/`MaterialIdentity` 的物种键加入 `structureHash`（或等价图指纹），以及该字段如何与既有序列化/版本哈希兼容。

---

## H1-3 反应/守恒路径丢变体

**编号与调用点**
- 任务：R06 场景 4。
- `src/main/java/com/agsl/elesora/materialize/liquid/ContentCell.java` 的 `mixture()`（按 elementIndex 归并）。
- `src/main/java/com/agsl/elesora/binding/compile/Conservation.java` 的 `normalise(Map<Integer,Integer>)`（入参类型本身无 variant 槽）。

**可独立运行的最小输入**
```java
// cell.moles
{ X(element0, variant0, count2): 1.0, X-1(element0, variant1, count2): 2.0 }
cell.mixture(); // 期望保留两个变体
```
可复现测试：`RefactorIdentityConservationTest.java` → `oreInclusionsTransferBySpeciesAndReactionCollapsesVariants`。

**预期不变量**
`AGENTS.md` R3 / §11.7：反应按元素**含变体**核算；每种元素计数不增且变体身份不丢。

**实际差量**
- `mixture()` 得到单个 `ElementCount(0, 0, 6)`，`variant1` 消失。
- `Conservation.normalise(Map.of(0,2))` 输出全为 mainVariant。
- 变体质量确实不同：`CompositionSolver.molarMass(base.withVariant(40,...)) > molarMass(base)`，归并不是无害的。

**已排除的普通错误**
- 不是转移路径问题：矿石按物种转移已通过（`Bundle` 表达 `(1−g)·脉石 + g·矿物`，`ContentCell.remove` 只扣匹配物种）。
- 不是 `CompositionData` 本身的问题：物种键在 `ContentCell.moles` 中保留 variantId（H1-2 另案处理结构键）。
- 不是测试夹具错误：反例直接调用公开纯函数。

**需要强模型决定的唯一问题**
反应/守恒是否改用「元素+变体」复合计数键（如 `Map<ElementVariantKey,Integer>`），或让 `normalise` 接受 `List<ElementCount>` 并保留 `variantId`；给出误差界、失败降级与手算样例。

---

## 未升级项（仅记录，不交强模型）

| 来源 | 观察 | 判定 |
|---|---|---|
| R04-B | `binding/observable/*.json`（7 个）由 `loadObservables` 手写解析；结构错误但仍是 JSON object 的文件被静默按 `weight=0` 接受，`decodeAll` 路径会 WARN | 解码口径不一致，未达 H1–H3 门槛；留给 R13 `RuleValidation` |
| R04-A | 既有 `BindingDataShapeTest.java:39` 硬编码 `count > 100` | 既有测试问题；R04 companion 测试未把文件数当运行限制 |
| R06-C | 缺量旧栈无显式 `unknown` 哨兵；codec 拒绝缺 `moles`、丢弃 0/负量，不会误发库存 | 次要未覆盖缺口，现有类型已能拒绝 |
| R05/R06 | H2（唯一提交）与 H3（耦合数值） | R01–R06 范围内未触发 |

---

## R07–R30 新增候选（待复核，不代表已判定触发）

> 下列来自 R25/R30 证据任务，按同一份交接单归集。它们尚未经过强模型定义下的正式判定，提交目的仅是避免散落在各 worktree 报告里。普通模型不因这些候选停下独立任务。

### C1 建世异常后 `active` 可能泄漏（R25，H2 候选）
- 调用点：`Elesora.java` 建世路径 `ServerStartedEvent` 中 `BindingCompile.begin()` 与 `end()` 线性排布，无 `try/finally`；重载路径有 `finally` 复位。
- 最小输入：在 `begin()` 之后、第一处 `end()` 之前任意位置抛异常。
- 预期：异常路径也复位 `active=false`。
- 实际：已 `begin`、`end` 未执行，`BindingCompile.active()` 持续 `true`；后续查询可能走求解分支。
- 已排除：重载路径 `finally` 复位正常；双 `end` 冗余但安全（`depth` 守卫）。
- 待决定：建世路径是否补 `try/finally`，以及是否属于 H2「跨失败重放」范围。

### C2 分份后体积与摩尔不按比例（R30，H1/R3 候选）
- 调用点：`ContentCell.removeFraction(...)`。
- 最小输入：`cell.moles = {a:?, b:2.0}`，请求 `removeFraction(Map.of(a,1.0), 0.5)`。
- 预期：按同一份额缩放所有物种，体积与摩尔同比例变化。
- 实际：体积减半而 `b` 仍为 2.0；`removeFraction` 的摩尔 map 与体积独立相减。
- 待决定：这是否构成身份/数量第二真相，还是当前设计的允许口径。

### C3 NaN / 负请求下的数量异常（R30，R3 候选）
- 调用点：`ContentCell.add(...)` 与 `remove(...)`。
- 最小输入：`add(b, NaN, 0.5, 1.0)`；`add(b, -1.0, 0.5, 1.0)`；`remove(Map.of(a,5.0))` 对 3.0 mol 物种；`remove(Double.NaN)`。
- 预期：非法输入拒绝且零写入；超请求被拒或明确记余量。
- 实际：NaN 产生 NaN 体积并丢物种（摩尔为 0）；负请求静默忽略；超请求被 `min` 夹掉且无账本记录。
- 待决定：是否给这些入口加统一非有限值校验与拒绝语义。

### C4 `apply` 幂等重复写入（R30，观察项）
- 调用点：`ContainerCarrierTransfer.apply` 与 `container.setCell`。
- 实际：`setCell` 已写 Field+SavedData+sync，`apply` 再写一次；无 `ContentLedger` 记账。当前未观察到双扣或复制，仅列为观察项交由 R33/R35 的提交点检查处理。

### H2-R35 提交点核对与写入之间的间隙

- 调用点：`ContainerCarrierTransfer` 在权威写入 `container.setCell` 之前做只读 `commitSafe` 核对（T1），随后写入（T2），之间无锁。
- 最小输入：A 外层存款，B 由 `sendBlockUpdated` 同步回调重入；两次触发。最后成功点是 A 的权威写入，B 因目标非空被拒零变更。
- 预期：争同一份物料仅一方得到；失败零变更；重入/跨区块/崩溃下可恢复。
- 实际：单元只能证明顺序路径；T1→T2 间隙无法证明。跨区块：手动取款与邻区漏斗同读一份 cell，最后写入者胜，另一方丢失。崩溃：权威 SavedData / 镜像 ContentField / 玩家栈 NBT 三处写入，中断后 `onLoad` 只重镜像权威，已扣栈丢料。
- 普通模型处理：只开只读路径的核对与拒绝语义，未加全局事务表、未改存档归属、未扩大改动。交 H2 决定是否引入最小持久恢复记录或明确禁用范围。

### H3-R39 多通道争用顺序依赖

- 调用点：`LiquidReaction.advanceMoles` 每次以当前库存重算 `limit`，一次只提交一个通道。
- 最小输入：`A=3, B=2`；`R1: 2A→P1`、`R2: A+B→P2`。
  - 先 R1 后 R2 → 终态 `{B:2.0, P1:1.5}`（R2 因 `n_A=0` 不推进）。
  - 先 R2 后 R1 → 终态 `{P1:0.5, P2:2.0}`。
- 预期：同一组反应与初始库存的产物分配与遍历顺序无关，或明确按优先级确定并写入证据。
- 实际：产物分配由提交顺序决定；两者均非负，无负量，但分配不同。
- 普通模型处理：只分离计量/适配/投影三段并给手算证据，未引入产物容量限制、未改算法；交 H3 决定共享数值核心（容量与计量共同约束、误差界、失败降级）。

### T3 坏档被外层吞掉并静默覆盖（任务 3 / R05 外层验证）

- 调用点：`BindingSavedData.load` 对坏字段 `variant=-1` 正确抛 `IllegalArgumentException`，但 NeoForge `DimensionDataStorage.readSavedData`（`neoforge-21.1.211.jar`）的 `catch (Exception)` 吞掉异常，返回 null；`computeIfAbsent(BindingSavedData::new)` 造出空对象。
- 最小输入：`.dat` 中 `counts` 含 `variant=-1`。
- 预期：坏档保留、告警、停止写入。
- 实际：初始化判定 `hasSnapshot()=false` → `capture()+save()` 把坏档整份覆盖为合法 schema-30；调用方拿不到异常。首个丢失点不在本工程代码内。
- 已被 H1-1 交接中「加载异常在更外层是否被捕获并触发重建」待验证疑问覆盖；本项给出真实 `DimensionDataStorage` 的反例证据（测试 `R05OuterValidationTest`）。
- 待决定：是否加外层失败栅栏（保留坏档 + 告警 + 停止写入）。普通模型未提高 schema、未自修。

### T5-1 ReactionDelta.apply 丢变体（任务 5）

- 调用点：`ReactionDelta.java:22` 按元素索引合并 + `:46` `mainVariants`。
- 最小输入：`base=[(元素0,变体7,计数2)]`、add 为空。
- 预期：保留非主变体身份。
- 实际：输出 `[(0,0,1)]`，变体 7 丢失；产物进入 `CompositionStore`，属真实库存路径。
- 普通模型处理：测试以「刻画当前行为」断言保持绿灯，未改生产代码。交 H1 决定是否保留变体键。

### T5-2 GasFormula.parse 往返丢变体（任务 5）

- 调用点：`GasFormula.java:51` 固定主变体；影响 `FormReaction.reactAt:418-423`、`FormThermal.depositGas:311-315`、`tickWorldNow`。
- 最小输入：`[(0,7,2)]` → `GasSubstance.of(...).formula()="X2"` → parse → `[(0,0,2)]`。
- 预期：式子往返保留变体身份。
- 实际：变体 7 丢失。
- 普通模型处理：只给反例，交 H1。

### T6 分压聚合与身份选择顺序不一致（任务 6）

- 调用点：`GasGrid.absorb` 按 `identity().toString()` 排序、`condense` 按式子汇总判饱和。
- 最小输入：同式 X2，A(hash=11,n=0.5,P_A=1.8)、B(hash=22,n=5,P_B=18)，V=1/T=300/R=0.012。
  - `absorb(formula,0.5)` 先扣 A（identity 字符串序），尽管 B 分压是其 10 倍。
  - `condense` 用聚合分压(19.8)判饱和。
- 预期：指定分压/饱和判据明确——按逐物种分压与结构匹配选择，或明确按优先级并写入证据。
- 实际：若 P_sat∈(1.8,18)，只有 B 过饱和却先凝出 A。
- 普通模型处理：测试记录当前行为，未改分压模型。交 H1 决定是否改逐物种分压判饱和 + 结构匹配选择。

### D0 单件/整栈质量单位重复计入（掉落物顺序 0，6 个反例）

来源：`docs/systems/17-dropped-material-analysis.md` §10 顺序 0；测试 `H1DropUnitAuditTest`（提交 `31860f4`），权威仍按 `AGENTS.md`。普通模型只实测记录、未发明质量、未改生产。

| 反例 | 输入 | 预期 | 实际 |
|---|---|---|---|
| 容器视图重复 | 满 cell：volume=1、mol=2、molarMass=12 | `sample + cell = 24` | `48`（`COMPOSITION` 是 `CONTENT_CELL` 的视图，不能相加） |
| 上蜡部件重复 | 上蜡件：parts.base/finish 各 1 | `total + parts = 9,216,000` | `18,432,000`（`FINISH_ASSEMBLY.parts == total`，相加双倍） |
| 质量三路同源 | MassLedger / Binding / MassAudit.volumeMassOf | 单一真相 | 三路同源必重复计入 |
| 单件/整栈混用 | tooltip 每件质量 vs Form/热账整栈 | 单位一致 | 混用，需唯一持有者 |
| 空 cell 无身份 | `sampleOf(EMPTY)` | 显式未知 | 抛 `NoSuchElementException` |
| 壳体/内容所有权 | `containerStage` 的 `shell.mass()+contentMass` | 所有权确定 | 未定 |

七类单位表、六类夹具实测、未覆盖项见 `build/h1-drop-audit-report.md`。交强模型决定统一质量查询、单位标定与重复计入边界；普通模型不自修。

### D7 测重板红石兼容（掉落物顺序 7）

- 16 组场景（轻质/重质板、实体数 0/1/2/10/11/15/16/150、单实体栈 64）全部 `期望 == vanilla == displayOff == displayOn`，**无反例**。
- 1 实体 + 64 件栈 → 信号 1（板按实体数计，质量写回信号会立即暴露）。
- 本工作树无 Elesora 测重显示生产代码，on/off 用只读实体观察替身；真实开关待强模型实现后复测。
- 交强模型观察：vanilla `BasePressurePlateBlock.entityInside` 在板已按下时不向下重算，离开后靠 10 tick 计划 tick 下调；观察代码不得假定向下更新。
- 测试/性能：`e86caa5`（H1DropLifecycleGameTests + H1DropPerfBenchmark），瓶颈为每观察者一次 AABB 查询（比纯聚合贵 950–2280 倍），详见 `build/h1-drop-perf-report.md`。

> 三项 H1 都只提交最小反例与待决定问题，未修改生产代码、未改写存档 schema、未自行把整个模块交给强模型。普通模型继续按 `REFACTOR.md` 推进不依赖这些决定的任务。

### D8 PlayerFluidExchange.plan 边界末条记录 id 类型未校验（掉落物交接）

- 调用点：`PlayerFluidExchange.java:230-231` 用 `last(world).getLong("id")` / `last(local).getLong("id")` 取边界记录编号；`id` 缺失或为 String/Double 时 `getLong` 返回 `0`，且后文 `row.contains("id", Tag.TAG_LONG)` 只检查被重放的日志行，不检查世界/玩家历史最后一笔。
- 最小输入：世界历史有 3 笔有效事务（id 1/2/3），玩家历史为 id1 前缀，预置非空 staged 计划；删除世界最后一笔的 `"id"`（或改为 `"3"` 字符串）。`plan(world, local, staged, read)` 把 target 当成 0，`Math.min(0,1)==0` 跳过锚点校验，随后按 id1 倒退返回 `true`，并把 staged 填成 `SLOT_A/B = state(...,0)`。
- 对称情况：删除/改字符串化玩家历史最后一笔的 `"id"`，`plan` 以 current=0 前向重放 3 笔世界事务并返回 `true`，staged 最终为 `state(...,3)`。
- `putInt("id", 3)` 子项当前返回 `false`（回放行类型检查），但缺失与 String 已证实漏检。
- 预期：边界记录缺失 id 或非 `TAG_LONG` 时返回 `false`，staged 保持原样。
- 现有证据：`H1DropExchangePlanTest.boundaryRecordIdCurrentlyAcceptedWhenMissingOrString`（提交 `91fc800`，按当前行为断言并标 DEFECT for H1）；`H1DropExchangePlanGameTests` 3 个真实登录 GameTest 全过（`runGameTestServer` 242/242）。普通模型未改生产、未自行升级；请 H1 决定边界 id 校验。

### 普通模型工作手册轮次新增反例（2026-12-18，待 H 判定）

均为普通模型测试/证据轮次发现，未改生产、未升 schema、未提交强模型工作区；详见对应 `build/h1-wb-*-report.md` 与提交。

- **身份/确定性**：`StructureHash.refine` 按节点下标赋秩，同图原子列表顺序不同得到不同 hash（`H1WbIdentityDeterminismTest`，提交 `0edd4e2`）；`CompoundGenerator.create` 元素组成逆序改变 hash/key/SpeciesIdentity；`Compound.key` 使用按输入顺序拼接的 `CompoundMetrics.formula()`。`ElementTable` 跨种子同 `SpeciesIdentity.key()` 可碰撞（key 不含 table seed，`H1WbMaterialIdentityTest`，`7a4bf24`）。`WorldTableFactory.generateHealthy` 重掷受无 seed 的 `CompoundLibrary` 缓存污染；bias 重载丢失主变体 `coreCount/abundance`（`H1WbSeedReplayTest`，`b0b51fd`）。
- **液体/批次**：同分量内 `LiquidTransfer.plan` 因次正规下溢拒收的请求仍计入 `LiquidBatch.settle` demand，导致有效供体只移动部分容量（`LiquidJointSettlementGameTests.localPlanRejectionSkipsRequestButKeepsItsDemandShare`，`5ea7d78`）。跨区块空接收格 `levelNetwork` 返回 true 但 `LiquidJournal.commit` 因 `cell().empty()` 拒绝全部成员，实际不更新库存（`H1WbDualSourceGameTests`，`a104b32`，测试标 `DEFECT=true`）。
- **气体/浮点**：`GasGrid.absorbIdentity` 库存 `1e-6`、请求 `1e16` 时节点扣空且 `collected=1e-6`，返回值因浮点舍入为 `0.0`（`H1WbFloatBoundaryTest`，`e5bd343`）。`GasGrid.absorb` 公式级仍按 `identity().toString()` 排序选物种，同式异构体分压 1.8 可先于 18.0 被选（`H1WbGasPartialPressureTest`，`cddd1f4`）；T6 复核：`condense` 已按逐身份取压，旧描述过时。
- **绑定/快照/守恒**：schema 30 缺 split 字段时 `matches/decide` 不一致（`seedMatches=true/matches=true` 但 `UNRECOVERABLE`）；仅 `identity_fingerprint` 无 `presentation_hash` 时重存丢 identity；缺 `compositions` 时 `hasSnapshot=false/USE_NEW` 但保留 parts/roots 并补空 compositions；缺 `recipes/parts/roots` 静默默认；schema 29 往返无损但不可接受（`H1WbSnapshotStabilityTest`，`c6471e8`）。`MassAudit.massPathsAgree` 在 ledger 缺失时对任意 `Binding.mass` 恒 true；`FormPhysical.mass(ItemStack)` 无 `CONTENT_CELL`/`FINISH_ASSEMBLY` guard 而 `quantity` 返回未知；多个未知路径以 `0.0` 作哨兵（`H1WbAccountancyOwnershipTest` `6f2536e`、`H1WbMassApiBaselineTest` `a09e7e6`、`H1WbVariantMassChainTest` `400b141`）。`MassAudit.classify` 只校验支持集与总质量，单元素增加而总质量不变不标 `nonSynthesis`；opaque 零质量静默跳过；DESIGN 1.05 阈值与默认 tolerance 0.25 不一致（`H1WbConservationDiagnosticsTest`，`859fd64`）。
- **谓词/文本/其它**：`Predicates.flatten` 未映射 `inverted` 别名；循环仅按深度 16 截断无引用链；加载期不检查缺引用/循环；`PropertyPredicate.validate` 不验 reference 存在/成环（`H1WbPredicateCodecTest`，`68221a3`）。Notation 6 条语法往返/规范化缺口（`H1WbNotationBoundaryTest`，`da379c1`）。`Miscibility` 仅用 `polarity_gap`，`PonderScenes`/`en_us.json` 声称的 `density_gap` 分组未生效（`H1WbMiscibilityLayeringTest`，`8661037`）。`GaugeBlockEntity.saveAdditional` 把派生 `reading`（压力）写入 NBT，违反 R1；无数据默认 `0.0` 无未知状态（`H1WbGaugeObservationGameTests`，`10e65b7`）。2 件含 `CONTENT_CELL(1.0)` 栈 `split(1)` 后两份各保留完整 cell，内容视图 1.0→2.0 mol（`H1WbDroppedLifecycleGameTests`，`ad5b7d3`）。`FormReaction.reactAt` 仅在 `pos` 单点取样气体压力（`H1DropGasRejectGameTests`，`92a9470`）。`honey_bottle` craftRemainder 与 `GeneratedSources.foods` 只认 `usingConvertsTo` 存在潜在不一致（`H1WbRemainderPartsTest`，`3583939`，未证实）。

### 普通模型交接：A7 新反向边与 D11 质量期望（2026-12-21，待 H 判定）

全量单测在干净 `HEAD 02d01a5` 上为 `1318 tests / 17 failed / 1 skipped`（`docs/work/unit-verify-02d01a5.md`）。剩余失败只有两类，普通模型不改生产/不改常量，交强模型裁决：

- **A7 依赖方向基线**：`PackageDependencyBaselineTest.productionReverseEdgesAreARecordedSubset` 失败，新增 8 条 `materialize/* -> content` 反向边：`CraftingAllocation`、`CraftingInventoryOutput`、`FoodReturnInventory`、`FormIngredientSource`、`FormUnitCalibration`、`IngredientInventoryBalance`、`InstanceMass`、`PlayerIngestion`，均 import `com.agsl.elesora.content.ElesoraComponents`（`DeferredRegister` 持有者）。`src/test/resources/refactor/package-dependency-baseline.txt` 已登记 21 条同类既有边，测试规则要求新边不得出现。候选方向：① 设计从 `materialize` 可用的底层组件键访问接口（`DeferredRegister` 仍留 `content`）；② 明确批准并登记这 8 条为例外（放宽"只减不增"规则）。未决定前测试保持红色，不动 baseline 文本。
- **D11 质量模型期望漂移**：16 条单测常量按旧质量公式写死（`H1WbConservationDiagnosticsTest`×4、`H1WbVariantMassChainTest`×4、`H1WbAccountancyOwnershipTest`×5、`VariantMassTest`、`H1DropVariantMassTest`、`RefactorIdentityConservationTest`）。当前代码 `ElementMassModel.DEFAULT=(base=10, cohesionFactor=2, coreFactor=0.01)`，`ElementMass.mass` 取 `IsotopeGenerator.generate` 的 `variant.coreCount()`，`Element.withVariant(core,...)` 不再改变 `molarMass`，故期望 10.0/28.0/56.0 实际为 10.4/28.28/63.28 等。需要裁决质量标定契约：更新测试常量还是恢复 `withVariant`/旧模型路径；`374fe43 add: plasma` 引入该变化时未同步测试。

### 普通模型交接：主目录未提交改动的合并基线快照（2026-12-22，待用户完成工作）

`HEAD 7a61918` + 主目录未提交改动（`M60 D2 ??27`）在隔离 worktree 复制后运行（详见 `docs/work/merged-baseline-verify-2.md`）：

- 全量单测 `1322 tests / 28 failed / 3 skipped`（干净 HEAD 基线 `1318/17/1`）；17 条为 D11/A7 既有，新增 11 条失败：`DropBiologyBindingTest.inorganicDropUsesTraceWithoutFabricatingAnOrgan`、`H1WbMaterialIdentityTest.shippedMaterialDataRelationsDecode`、`FieldRulesTest.containersAreNotHeatContributions`、`GasExperimentTest.throttlingThroughOrificeFlowsAndCools`、`ElesoraLiquidHandlersTest.bothPlaceHandlersAgreeOnWaterloggableTargets`、`ElesoraLiquidHandlersTest.breakReleaseClearsTheFocusAndSyncsOnce`、`LiquidBatchTest.fourWayFlowDoesNotEmptyOrOverfillTheCenter`、`RefactorPortionMathTest.splitMatchesGoldenPortionAndResidual`、`ReservoirHeatTest.rechargeExchangesOnlyBoundMediumEvenWhenItIsNotDominant`、`RefactorBiologyWaterTest.spongeLedgerIsWiredThroughPlaceAndRightClick`、`RefactorVisualTextTest.sampleEmptyAndLayerChangeLeaveNoStaleCells`。
- `runGameTestServer` 崩溃：`NullPointerException` at `PacketDistributor.sendToPlayer` ← `LiquidFieldManager.sendPlayerSnapshot(LiquidFieldManager.java:785)` ← `flushSync:740` ← `LiquidFieldTicker.tick:89`（`player.connection == null`）；崩溃前 14 个 GameTest 失败（列表见工作记录）。
- 普通模型未改主目录源码/未提交用户工作；该崩溃与 11 条失败需用户完成其进行中改动后重跑验证。

### 普通模型交接：干净 HEAD mixin 包路径缺失阻断 GameTestServer（2026-12-22，待用户提交完整迁移）

在干净 `HEAD 3b0cf4a` 上尝试新增 H1:15 的 LiquidJournal 损坏/截断 GameTest；`compileTestJava` 通过，但 `runGameTestServer` 启动即失败（详见 `docs/work/h1-journal-corruption-gametest-blocked.md`）：
- `elesora.mixins.json` 的 `package` 为 `com.agsl.elesora.materialize.liquid.mixin`，但 `HEAD` 中该目录无源文件；所列 5 个通用 mixin 中仅 `WaterloggedFluidMixin.java` 位于 `presentation/client/mixin`，其余 4 个在 `HEAD` 中缺失；
- 报错 `ClassNotFoundException: com.agsl.elesora.materialize.liquid.mixin.WaterloggedFluidMixin`（`MixinApplyError ... FAILED during PREPARE`），GameTest 0 项执行；
- 已登记 `docs/BUGS.md` D14；主目录未提交改动含完整迁移文件，需用户提交后重跑 `runGameTestServer` 与全量单测。未将未验证 GameTest 合入 `main`。

### 主树 ef8994d 提交后的静态核对（2026-12-22）

- 主树 `ef8994d` 已提交完整液体实现、通用/客户端 mixin 及匹配配置，D14 缺失类阻断已解除；旧分支 `fix-mixin-layout-2026-12-22`（`e85b39f`）为替代最小修复，不再合并。
- 静态发现 `RefactorBiologyWaterTest` 仍指向已删除的 `presentation/client/mixin/WaterloggedFluidMixin.java`，已同步到 `materialize/liquid/mixin/WaterloggedFluidMixin.java`（`docs/BUGS.md` D15）；按新交接暂停测试要求，本次未运行任何单测/GameTest。
- 主树新增交接文档 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md`、`docs/GAS-EMERGENCE-HANDOFF.md`、`docs/ORDINARY-MODEL-WORKBOOK.md`、`docs/ORDINARY-MODEL-DETAILS.md`、`docs/UNIFIED-MATTER-PLAN.md` 为后续任务清单，详见 `docs/work/main-tree-ef8994d-review.md`。

