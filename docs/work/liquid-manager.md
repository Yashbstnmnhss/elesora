# liquid-manager 修复报告

范围：W33、W34、W37。文件：`LiquidCarrier.java`、`SpongeContent.java`、`LiquidFieldManager.java`（含 `LiquidLayers.java` 的共享助手）及其测试。未改动 W29 行为，未触碰 `docs/BUGS.md`、`docs/systems/DECISIONS.md`、`docs/README.md`。

## 变更

- `LiquidLayers`：新增 `volumeShares(ElementTable, ContentCell)`，按 `volumeShare`（质量份额，`table == null` 回退摩尔份额）生成有序 `Map<CompositionData, Double>`；`volumeShare` 仍是唯一定义。
- `LiquidFieldManager`：
  - W37：私有 `add` 删除 `level.getBlockState(pos.above()).isAir() → return 0.0` 分支，始终返回真实 `remaining`。上层 `addBatch` 据此把未接收量记入 `ContentLedger.addEnvironment`，不再静默丢液。
  - W33/W34：新增 `insert(ServerLevel, BlockPos, ContentCell)`。逐物种体积 = `cell.volume() * volumeShares(...)`，逐个走私有 `add`（保留 6 向溢出，预算 `SPILL_BUDGET`），返回**未被任何格接收**的余量 `ContentCell`，末尾统一 `sync` 一次。它有意不经过 `addBatch`，因此余量不写环境账，由调用方（样品瓶）只记一次。
- `LiquidCarrier.pour`：删除「目标格体积增量 = 已接收量」的推导，改用 `LiquidFieldManager.insert` 的返回值决定 ItemStack 余量（空则清组件）。被拒液体不再同时进入环境账/邻居和样品瓶，也不再逐物种 sync。
- `SpongeContent.absorb`：逐物种体积由摩尔份额 `species.getValue()/total` 改为 `LiquidLayers.volumeShares`，与 spill/mix/spread/倾倒同一口径。

## 测试

- `.\gradlew.bat test --tests "*Liquid*"`：BUILD SUCCESSFUL。17 个 `*Liquid*` 测试类共 55 个测试，0 失败 / 0 错误 / 0 跳过（`build/test-results/test` 汇总）。
- `.\gradlew.bat runGameTestServer`：All 139 required tests passed（基线 135 + 新增 4）。
- 新增：
  - `LiquidLayersTest.volumeSharesUseTheMassShareForEverySpecies`：份额逐项等于 `volumeShare`、总和为 1，且该 fixture 下质量份额确实不等于摩尔份额。
  - `SampleCarrierGameTests.pourIntoSealedFullTargetKeepsTheRemainderOnce`：目标满且六向封闭 → 瓶中保留 0.5 体积 / 2.0 摩尔，环境账不变，目标不变。
  - `SampleCarrierGameTests.pourIntoFullTargetSpillsWithoutKeepingASecondCopy`：目标满、上方空气 → 上方收到 0.5 体积 / 2.0 摩尔，瓶中组件清空（修复前会同时留在瓶里）。
  - `LiquidGameTests.addAboveAirBooksTheRemainder`:目标与上方空气格均满、其余邻居为屏障 → 被拒的 0.5 体积 / 2.0 摩尔进入 `ContentLedger`。
  - `SpongeContentGameTests.multiSpeciesAbsorptionConservesMoles`：双物种部分吸收，摩尔守恒且在容量内。
- 红检：临时恢复 W37 旧分支后，`addaboveairbookstheremainder failed ... remainder above air was dropped: volume=0.0 moles=0.0`（1 required test failed）；恢复修复后 139/139。

## 提交

- `96484d7` fix(liquid): return the real remainder when the block above is air (W37)
- `de0ff39` fix(liquid): book carrier pour remainders from the manager's accepted volume (W33, W34)
- `7a510ed` fix(liquid): split sponge intake volume by mass share (W34)

## W29 建议（未改行为）

删掉 `add` 里的 WATERLOGGED 写入是可行的，但不能只删这三行。容量 `ContentCapacity.of` 只看属性是否存在，不看值，所以容量不受影响；真正依赖该值的是：`LiquidFieldManager.passable`（海绵可达性）、`Wetting.intrinsic`（仅容量为 0 时的回退）、`LiquidFieldRenderer` 的 `contained` 判定、以及 `WaterloggedFluidMixin`（取消原版流体 tick）。安全顺序是：先让可达性/浸润/渲染全部由「已存体积 ÷ 容量」派生，再停止写标记；`clearWaterlogged` 还要单独处理，它目前在 cell 清空时会把天然 waterlogged 方块的原版水一起抹掉。会坏的东西：海绵吸不到 waterloggable 格、含水液体的 contained 渲染变化、以及依赖该标记的原版逻辑（桶取水、水/岩浆反应——后者正是要断开的）。断言标记翻转的测试（`LiquidGameTests.waterloggedStairsDoNotSpill` 末尾、`WaterloggedWettingGameTests` 的楼梯检查）需要同步改写。

## W32 建议（未改行为）

不要把我们的流体打上原版 WATER/LAVA 标签（那会重造 W29）。正确方向是把接触面的原版水/岩浆当作**输入边界**：tick 时若邻格是原版 water/lava source，就把对应 `CompositionStore` 物种按有界量注入本格（并消耗/限制原版方块），再让现有 `LiquidReaction` 锚点在合并后的 cell 上运行；或者扩展 `Reservoir`，使 cell 非空时也能做接触抽取并返回物种而非整份 sample。两种做法都保持反应由组成/温度驱动，`SubstanceLiquidBlock` 继续使用 `ModFluids.SUBSTANCE`。

## 新发现（不分配 BUGS ID）

- `LiquidFieldManager.mix` 与 W33 同型双记账：`addBatch` 已把被拒量记入环境账，随后 `mix` 又按 `movedVolume - accepted` 把同一份体积 `restore` 回源格。被拒体积同时出现在账本和源格，可增殖。修法同 W33：走不记账的转移路径，或不对已记账部分退款。
- `SpongeContent.absorb` 实际永远不会向海绵内部拒绝液体（取走体积 ≤ 剩余容量，逐物种体积之和 = 取走体积），所以 W34 的海绵部分只影响内部逐物种体积，行为上除守恒外不可观测；已用共享助手单测 + 多物种守恒 GameTest 覆盖。
- `insert` 对 ≤ 1e-9 体积的余量按浮点噪声丢弃（否则满容量倾倒后瓶子会因 1e-16 级残量永不清空）；阈值写死在代码里，未进 datapack。
- `LiquidBucketInteraction.pour` 仍忽略 `add` 的返回值并总是把桶换成空壳：目标拒收时液体只进了环境账/邻居，桶内容静默消失（不是增殖，但同样是「谁记这笔账」不清楚）。
