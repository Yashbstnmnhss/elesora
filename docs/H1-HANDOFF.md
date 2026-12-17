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

> 三项 H1 都只提交最小反例与待决定问题，未修改生产代码、未改写存档 schema、未自行把整个模块交给强模型。普通模型继续按 `REFACTOR.md` 推进不依赖这些决定的任务。
