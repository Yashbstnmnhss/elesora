# 普通模型静态审计：G-E06 原版容器/孔隙/方块开口/密封与加载边界调用链（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端。基线 `HEAD 012121e`。原版依据为本地 1.21.1 NeoForge 源码 jar（`sourcesAndCompiledWithNeoForge_e2822c63fdbd15673220cb8e815e2d607a359326_output.jar`）；项目结论为代码阅读。未修改生产代码/数据；几何、库存与崩溃语义不靠猜测，未核实项标待运行。

## 1. 原版方法核对（1.21.1）

| 方法/语义 | 1.21.1 源码位置 | 实际实现要点 |
|---|---|---|
| `LevelReader.hasChunkAt(int,int)` / `hasChunkAt(BlockPos)` | `LevelReader.java:187-193` | 调 `ChunkSource.hasChunk(sectionX,sectionZ)`（`ChunkSource.java:30-32`：`getChunk(x,z,ChunkStatus.FULL,false) != null`，不加载区块）。 |
| `ChunkSource.getChunkNow(int,int)` | `ChunkSource.java:17-19` | 调 `getChunk(x,z,false)`（`ChunkSource.java:12-14` 转 `FULL,false`）；与 `hasChunkAt` 是不同入口，加载过渡期/服务端实现差异需运行核实。 |
| `LevelHeightAccessor.isOutsideBuildHeight` | `LevelHeightAccessor.java:27-33` | `y < minBuildHeight || y >= maxBuildHeight`。 |
| `Level.getBlockState(BlockPos)` | `Level.java:406-412` | 越界返回 `VOID_AIR`；否则 `getChunk(...)` 取区块 blockstate（调用前是否需要 `hasChunkAt` 由调用方负责）。 |
| `Level.getFluidState(BlockPos)` | `Level.java:416-423` | 越界返回 `Fluids.EMPTY`；否则 `getChunkAt(pos)`。 |
| `BlockStateBase.getCollisionShape(level,pos)` / `getCollisionShape(level,pos,ctx)` | `BlockBehaviour.java:729-735` | 有 cache 时返回 cache collisionShape，否则委托 `getBlock().getCollisionShape(..., ctx)`。 |
| `BlockStateBase.getShape` / `getVisualShape` | `BlockBehaviour.java:721-727,741-747`；`361-378` | 默认 shapes 委托 Block，`getVisualShape` 默认取 collision shape；`BlockBehaviour.getCollisionShape` 在 `hasCollision=false` 时返回空。 |
| `BlockStateBase.isCollisionShapeFullBlock` | `BlockBehaviour.java:952-954,969-1022` | cache 存在时用预计算 bool；`Cache` 以 `EmptyBlockGetter.INSTANCE` + `CollisionContext.empty()` 计算 `collisionShape` 与 `Block.isShapeFullBlock`（`:999-1021`）；否则 `Block.isShapeFullBlock(getCollisionShape)`（`BlockBehaviour.java:369-371`）。 |
| `BlockStateBase.isFaceSturdy` | `BlockBehaviour.java:944-950` | cache 存在时用预计算 faceSturdy（`Cache` 以 `SupportType.isSupporting`+EmptyGetter 计算 `:1011-1019`），否则实时 `SupportType.isSupporting`。 |
| `LiquidBlock.getCollisionShape` / `getShape` | `LiquidBlock.java:81-87,137-139` | collision 仅在 `context.isAbove(STABLE_SHAPE,...)` 且 `LEVEL==0` 且可站在流体上时返回 `STABLE_SHAPE`；`CollisionContext.empty()` 下为 empty；`getShape` 恒 `Shapes.empty()`。 |
| `BlockStateBase.canBeReplaced` | `BlockBehaviour.java:293-299,861-869` | `BlockPlaceContext` / `Fluid` 重载；`canBeReplaced()` 默认 false，可替换属性由 block 决定。 |
| `LiquidBlockContainer` / `SimpleWaterloggedBlock` | `LiquidBlockContainer.java:13-15`；`SimpleWaterloggedBlock.java:20-39` | `canPlaceLiquid`/`placeLiquid`/`pickupBlock` 是原版容器（含水方块）的流体接口；BlockState `canBeHydrated` 为 NeoForge 扩展（`IBlockExtension.java:945` 等），不等同于碰撞形状。 |
| `VoxelShape.toAabbs` / `Block.isShapeFullBlock` | `Block.java:262-278` 等 | 几何/面检查的基础；项目自行按 AABB 计算体积/截面面积，未调用 `isFaceSturdy`/`Shapes.mergedFaceOccludes`。 |

## 2. 项目侧几何、导通与体积调用链

### 2.1 `FieldState.solidForGas`（气体“实体”判定）

代码：`FieldState.java:320-331`；调用者：`displaceBlockedGas`（`:333-349`）、`conductance`（`:370-383`）、`gasPassage`（`:385-390`）、`gasRelaxation`/隔热探测（`:241-269`）、`sealOf`（`:294`）、`GasCompartmentGraph`（通过 `FieldState.cells()`，`:727-746`）。

判定顺序：
1. `!level.hasChunkAt(pos)` → **true（当作固体）**；不尝试加载；`hasChunkAt` 走 §1 的 `LevelReader`→`ChunkSource.hasChunk`。
2. `state.getBlock() instanceof DoorBlock || TrapDoorBlock || FenceGateBlock` → `!state.getValue(OPEN)`（关闭=固体、打开=非固体；不读碰撞形状/朝向/power，也不区分门上下半块）。
3. 其他方块 → `state.isCollisionShapeFullBlock(level, pos)`。

因此：
- 只有碰撞形状“满方块”的方块（含完整石块、玻璃等碰撞满格方块；不含台阶/楼梯/栅栏/墙/活板门/门等非满碰撞形状）在普通分支被视为气体实体。`solidForGas` 不使用 `canBeReplaced`、`isFaceSturdy`、遮挡形状或流体状态。
- 门/活板门/栅栏门用 OPEN 布尔特判，关闭时即使碰撞形状不是满方块也视作完全封闭（覆盖其实际几何）；打开时即使仍有部分碰撞/边框也视为完全可穿过。
- `LiquidBlock`（原版水/熔岩与 `SubstanceLiquidBlock`）碰撞形状在 empty context 下为空、shape 为空 → `solidForGas=false`（气体可与液体方块同格；自由体积见 §2.2，液气联合占据/排挤属 G-E14/强模型边界）。
- 不检查 `isAir`/`canBeReplaced`/自定义流体/容器；树叶/藤蔓等碰撞形状取决于 `hasCollision`/方块实现；`isCollisionShapeFullBlock` 的 cache 以 `EmptyBlockGetter` + `CollisionContext.empty()` 构建（对动态/依赖世界上下文的方块需核实是否 cache 有效，未运行）。
- 起始格若 `solid.test(start)` 为真，`EnclosureScanner.probe` 直接返回 `Enclosure.empty(start)`（`sealed=false`，`sawSolid=false`），不扫描；`displaceBlockedGas` 在 tick 前尝试把固体格节点按 `GAS_DIRECTIONS=(+x,-x,+y,-y,+z,-z)` 平移到第一个非固体邻格；若无相邻空格，节点留在固体格，后续 `conductance` 全 0（源/目标 solid），可能不流动且 `gasRelaxation`/`sealOf` 将其视作非封闭/未隔热；静态边界。

### 2.2 `FieldState.freeVolume` 与 `GasGrid.volumeAt`

代码：`FieldState.java:351-368`；`GasGrid.tick` `volumes` 填充/钳制（`GasGrid.java:798-805,844-848`）；`GasGrid.volumeAt`（`:1298-1300`）。

```
if state.isAir() -> 1.0
vol = shapeVolume(state.getCollisionShape(level,pos))
if vol <= 0: vol = shapeVolume(state.getShape(level,pos))
if vol <= 0: vol = shapeVolume(state.getVisualShape(level,pos,CollisionContext.empty()))
if vol <= 0: return 1.0
return clamp(1 - vol, 0.02, 1.0)
shapeVolume = Σ (box.maxX-minX)*(box.maxY-minY)*(box.maxZ-minZ)
```
- 调用的是无 `CollisionContext` 的 `getCollisionShape(level,pos)`（默认 `CollisionContext.empty()`；`BlockStateBase` `:729-731`）与 `getShape(level,pos)`/`getVisualShape(..., empty)`；不检查 `hasChunkAt`/`isOutsideBuildHeight`：`Level.getBlockState` 对越界返回 VOID_AIR（`isAir` 为真→1.0），但对未加载区块可能触发 `Level.getChunk` 路径（`Level.java:410`），这一点与 `solidForGas` 的 `hasChunkAt` 守卫不同，需运行/源码实现确认是否会强加载；静态列为加载边界风险。
- 碰撞形状为空时退回 `getShape`/`getVisualShape`；`LiquidBlock.getShape` 为空→返回 1.0（气体与液体同格不扣气体体积）；通常方块无碰撞（如植物）形状可能为 cross 等返回 `1 - 形状AABB体积`，而非“方块体积占比”；多个 AABB 体积直接相加（可能重叠/超出 1，最终 clamp）。
- 结果再被 `GasGrid.tick` 钳制到 `[minFreeVolume,1.0]`（`minFreeVolume` 由 `GasRules.configure` 限制 `[0.002,0.5]`，`GasGrid.java:312-321`），`volumeAt` 对不在 `volumes` 的新 key 默认 1.0（G-E04 已记录同 tick 新节点默认体积问题）。

### 2.3 `FieldState.coverage` / `conductance` / `gasPassage`

代码：`FieldState.java:370-409`；`GasCompartmentGraph` 通过 `Cells.conductance` 复用（`GasCompartmentGraph.java:230`、`FieldState.java:735-737`）。

```
conductance(from,to):
  if solidForGas(from) || solidForGas(to) -> 0
  dir = direction(from,to)     // 仅六邻接 ±1 单轴，否则 null
  gapFrom = 1 - coverage(blockState(from), from, dir)
  gapTo   = 1 - coverage(blockState(to), to, dir.opposite)
  return max(0, gapFrom * gapTo)

coverage(state,pos,dir):
  if solidForGas(pos) -> 1
  shape = state.getCollisionShape(level,pos)     // empty context
  if shape.isEmpty() -> 0
  area = Σ over shape.toAabbs():
           dir.axis X -> box.ysize * box.zsize
           Y -> box.xsize * box.zsize
           Z -> box.xsize * box.ysize
  return min(1, area)
```
- 对非满碰撞形状（楼梯/台阶/栅栏/墙/活板门等）：用碰撞体 AABB 的投影截面积之和作为封堵面积，`conductance = 两侧缺口乘积`；不读取遮挡形状、`isFaceSturdy`、实际开口多边形、方块朝向/连接状态或 `Shapes.mergedFaceOccludes`；重叠 AABB 面积会重复相加后截断 1；没有实际面的法向/位置采样（只用整格轴对齐截面）。
- 对门/活板门/栅栏门：`solidForGas` 已按 OPEN 返回 true/false；关闭时 coverage=1 直接 0 导通（不区分门开度/形状），打开时走碰撞形状（若碰撞为空则 0 封堵）。
- 对 `SubstanceLiquidBlock`/原版 `LiquidBlock`：`solidForGas=false`、碰撞形状为空→coverage=0→完全导通（气液同格/相邻可彼此穿过，未按液体占据扣面积）。
- `gasPassage(from,to)`：检查两者非越界且 `level.hasChunkAt(from)&&hasChunkAt(to)` 且 `conductance>0`；不检查 `getChunkNow`（暂停状态）、不检查目标格是否有暂停气体或容器库存；`LiquidPhaseChange.deposit`（`LiquidPhaseChange.java:77`）与 `LiquidFieldTicker.evaporate`（`LiquidFieldTicker.java:171`）用它判断液面与上方一格的气体通路，随后 `tryDeposit` 再检查 `paused`/`unavailable`/预算。

### 2.4 `EnclosureScanner` / `Enclosure`（密封与容器扫描）

代码：`EnclosureScanner.java:8-88`；`Enclosure.java`；调用者：`FieldState.sealOf`（`:284-310`）、`FieldState.gasRelaxation`（`:228-282`）、`FormThermal.saturationLimited`（`FormThermal.java:189-202`）、`Elesora` `/elesora world enclosure`（`Elesora.java:973-991`）、`ContainerResolver`/`EnclosureThermal`（`ContainerResolver.java:42-51`）。

BFS 规则：
- `solid.test(start)` 为真 → `Enclosure.empty(start)`（`sealed=false, volume=0, min=max=start, interior=[]`，Probe 返回 `truncated=false,leak=false,sawSolid=false`）。
- 否则从 `start` 起，固定六邻接 `north,south,east,west,above,below`；`solid.test(neighbor)` 为真记 `sawSolid=true` 不加入；非固体加入 `visited` 入队；`visited` 为 `HashSet`。
- 当前节点 `distManhattan(start) > maxDistance` → `leak=true`，记录至多 8 个 `escapes`，不展开邻居；`visited.size() > maxVolume` → `truncated=true`，同样记录并继续；否则更新 `min/max` 坐标。
- 结束：`escapes.isEmpty()` ⇒ `Enclosure.of(visited.size(), visited.size(), min, max, visited)`（`sealed=true`）；否则 `new Enclosure(false,...escapes...)`。`interior = List.copyOf(visited)` 来自 `HashSet`，**顺序不确定**（仅作为集合/缓存用；若后续按序消费需注意）。
- `suitableAsReactor = sealed && volume ∈ [2,512]`（`Enclosure.MIN_REACTOR_VOLUME/MAX_REACTOR_VOLUME`）；`geometryKey` 用 min+width/height/depth+cellSize（`Enclosure.java:42-49`）。

各调用者语义差异：
1. **`FieldState.sealOf`**（`:284-310`）：对每个 `Body` 的首个节点 `center`，`EnclosureScanner.probe(this::solidForGas, center, 8192, 48)`；`sealed → SEALED`；`!sawSolid || leak → OPEN`；否则 `LARGE`（`truncated` 且非 leak 时落 LARGE，但 `gasRelaxation` 会拒绝 insulated）。结果缓存 `sealedCache` 20 tick，键为原 body 首节点坐标；`NeighborNotifyEvent` 调 `invalidateSeals`；缓存达到 `gas.budget()` 时整表清空。**注意**：`sealOf` 没有像 `gasRelaxation` 那样把 `!hasChunkAt`/越界标为 unknown；`solidForGas` 对未加载格返回 true，因此未加载区块边界可能被当成实体墙参与“封闭”，可能把靠未加载边界的空间判为 SEALED 并跳过 `ventBoundary`，直到缓存过期/邻居通知/区块加载后重算；静态风险，不能仅凭代码断言实际表现。
2. **`FieldState.gasRelaxation`**（`:228-282`）：`EnclosureScanner.probe(predicate, start, 512, 16)`；predicate 对 `isOutsideBuildHeight || !hasChunkAt` 设 `unknown[0]=true` 并返回 true（当作边界）；`insulated = sealed && !truncated && !leak && !unknown[0] && !interior.isEmpty()`；若仍成立，遍历 `interior` 的每个格及六邻接非 interior 墙：越界/未加载或 `!EnclosureThermal.isInsulating(blockState)` 则 `insulated=false`（**全墙**都必须属于 `#elesora:insulating` 方块标签）；缓存 `thermalProbes` 20 tick（每个 interior 格写入；非隔热只写起点；上限 4096）。`EnclosureThermal.classify`（`EnclosureThermal.java:32-62`）使用 **过半（`insulating*2 >= total`）** 的阈值，和 `gasRelaxation` 的“全墙”要求不同；`FieldState.gasRelaxation` 只调用 `isInsulating`，不调用 `classify`/`loadWall`/`wallHeatCapacity`，气体隔热不是墙体热容模型。
3. **`FormThermal.saturationLimited`**（`:189-202`）：predicate 为 `!cell.equals(pos) && level.getBlockState(cell).isSolidRender(level, cell)`，扫描 4096/16；只检查 `probe.enclosure().sealed()`，不检查 truncated/leak/sawSolid，也未对越界/未加载格做 unknown 处理（`getBlockState` 可能触发 `getChunk` 路径）；与气体 `solidForGas`/`FieldState` 的密封口径不同（`isSolidRender` 不等同 `isCollisionShapeFullBlock`/门开闭）。
4. **`Elesora /elesora world enclosure`**（`Elesora.java:973-991`）：用 `!isAir && isSolidRender` 作为 solid，512/12；只做调试显示，不写库存。
5. **`GasCompartmentGraph`**（`materialize/gas/engine/GasCompartmentGraph.java`）：`FieldState.compartments(center,radius)` 构造 `[center-radius, center+radius]` 盒；`cells.blocked = solidForGas`、`conductance = FieldState.conductance`；BFS 六邻接跳过 blocked/conductance<=0；若成员触及扫描盒边界则 `touchesBorder=true`（边界外未扫描，不能证明封闭）；`thermos` 压力用 `amount*average*R/max(1, compartment.volume())`（volume 是格数，不是自由体积，也不是 `GasGrid.volumeAt`）；`contacts` 对每邻格 `conductance<1`（含 blocked 格 area=1 或部分 gap `1-conductance`）记录 `Contact`，不修改库存；`wallAreas` 每个被 solid 隔开的邻接计 1（未乘真实截面积/缺口），材料取 `cells.material`（`FieldState.material` `:740-746` 未加 `hasChunkAt` 守卫，直接 `level.getBlockState`）；`/elesora gas rooms` 调试输出（`Elesora.java:1857+`）。

### 2.5 `Porosity` 与 `InsulationModel`（“孔隙”在气体/液体/热中的实际位置）

- 数据 `data/elesora/rules/porosity.json`：`base`（AMORPHOUS 0.18/POLYCRYSTAL 0.10/SINGLE_CRYSTAL 0.04/GRANULAR 0.35/FIBROUS 0.45）、`ring/branch/packing/min/max/opaque=0.0`、`gas_conductivity=0.03`、`conductivity_exponent=1.5`；`PorosityRules`/`Porosity` 用绑定的元素组成+结构种类计算化学孔隙率（`Porosity.java:26-110`），按 binding/元素表/结构/规则 revision 缓存；`FormProperties.porosity` 复算同一公式（`FormProperties.java:179-190`）。
- **气体**：`FieldState.conductance`/`freeVolume`/`solidForGas` **不读取 `Porosity` 或 `PorosityRules`**；气体孔隙/开口完全由碰撞形状和几何覆盖率决定。`gas_conductivity`/`conductivity_exponent` 仅被 `InsulationModel.porosityConductivity`（`InsulationModel.java:9-17`）用于**热传导/隔热**（`solid*(1-porosity)^exponent + gas_conductivity*porosity`）；`ContentCapacity.of` 在非可替换、非含水、非部分碰撞空腔、非吸收体时最后回退 `Porosity.of(state)` 估算**液体容量**（`ContentCapacity.java:21-44`）。
- 因此同一方块可同时：碰撞满格→气体视为不可穿透；化学孔隙>0→液体 `ContentCapacity` 可能非零；热模型按孔隙率降低固体导热。三者职责/数据不同，不能把 `porosity.json` 的 `gas_conductivity` 当作气体输运已在用；若设计意图是让孔隙影响气体，属 H-G3/模型裁决，交强模型处理，本切片未改。

### 2.6 加载边界链（区块/高度/暂停）

| 项目入口 | 判定/调用 | 与 vanilla 关系/风险 |
|---|---|---|
| `FieldState.unavailable`（`:316-318`） | `level.getChunkSource().getChunkNow(x>>4,z>>4)==null` | `ChunkSource.getChunkNow`（`ChunkSource.java:17-19`）与 `hasChunkAt`（`ChunkSource.hasChunk`:30-32）是不同调用路径；`refreshAvailability` 在每 tick 开始将节点 active↔paused，暂停节点不参与输运/热/等离子/vent。 |
| `FieldState.solidForGas`（`:321-323`） | `!level.hasChunkAt(pos) → true`，随后才 `getBlockState` | `LevelReader.hasChunkAt` 默认委托 `ChunkSource.hasChunk`（不加载）；未加载格被当作实体，影响 `EnclosureScanner`/`conductance`/`solidForGas` 结果，与 `getChunkNow` 可能不一致。 |
| `FieldState.freeVolume`（`:351-368`） | 无 `hasChunkAt`/`isOutsideBuildHeight` 检查，直接 `level.getBlockState(pos)`；越界返回 VOID_AIR(air→1.0)，未加载可能走 `Level.getChunk` 加载路径 | `Level.getBlockState`（`Level.java:406-412`）用 `getChunk` 而非 `getChunkNow`；`FieldState.freeVolume` 被 `GasGrid.tick` 的 volume 回调用于活跃/新节点；加载过渡期或越界节点存在强加载/默认体积风险，需运行/源码实现确认。 |
| `FieldState.coverage`/`conductance` | `conductance` 先 `solidForGas`（有 hasChunkAt 守卫）；`coverage` 内再取 `getCollisionShape(level,pos)`，无单独 hasChunkAt 守卫 | 因 `conductance` 对两侧 `solidForGas` 已拦截未加载格，coverage 通常只在已加载/非固体两侧调用；但 `GasCompartmentGraph.contacts` 的 `cells.material` 会无守卫调用 `getBlockState` 读取邻格材料（可能越界/未加载）。 |
| `FieldState.gasPassage`（`:385-390`） | `!isOutsideBuildHeight`、两端 `hasChunkAt`、`conductance>0` | 不使用 `getChunkNow`/paused/库存检查；液气蒸发放置在调用后由 `tryDeposit` 做 paused/unavailable/budget 检查；口径差异需运行确认。 |
| `FieldState.scan`（`:604-623`） | 只在玩家周围 `SCAN_RADIUS=8` 且 `level.hasChunkAt(pos)` 取 `BindingSolver.heatOf(getBlockState)`；`scanTimer=40` | 热源只存在于已加载且玩家附近的方块；扫描外/未加载不参与，`heat.clear()` 每 40 tick 清空重建（G-E05 已记录）。 |
| `FieldState.gasRelaxation`（`:241-269`） | predicate 先 `isOutsideBuildHeight || !hasChunkAt → unknown=true, true`，否则 `solidForGas`；墙检查也检查越界/未加载 | 对未知边界保守判不隔热，与 `sealOf` 不同。 |
| `FormThermal.saturationLimited`（`:192-202`） | predicate 直接 `level.getBlockState(cell).isSolidRender`（未检查 hasChunkAt/越界），4096/16；只判 sealed | 与气体 `solidForGas`/未知处理不一致；`getBlockState` 路径可能触及加载逻辑，静态风险。 |
| `GasCompartmentGraph.build`（`:22-137`） | 仅扫描调用者给定盒范围；`cells.blocked/conductance` 走 `FieldState`；边界成员标记 `touchesBorder`，不扫描盒外 | `touchesBorder` 只是可能开放；`build` 不强制区块加载，但 `material` 调 `getBlockState` 无守卫（见上）。 |
| `LevelLiquidProjectionMixin`（服务端） | `getFluidState`/`setBlock` 在 `nativeOwned` 时先 `field.nativeOwned`、`hasChunkAt` 才投影/保护 | 与气体无关的液体投影，但同样用 `hasChunkAt` 而非 `getChunkNow`；`getFluidState` 未加载不投影。 |

## 3. 静态缺口/待裁决（未改生产）

1. **几何口径简化**：`solidForGas` 把门/活板门/栅栏门按 OPEN 二值全开/全闭，其他方块只看碰撞满格；`coverage` 用碰撞 AABB 截面面积和而非实际面形状/`isFaceSturdy`/`mergedFaceOccludes`；台阶/楼梯/栅栏/墙/薄板/重叠 AABB 的开口面积与方向性可能与原版/视觉不符；`freeVolume` 用碰撞形状体积回退 shape/visual shape 后 `1-volume` 并钳制 `[0.02,1]`，空形状返回 1.0；液体方块同格 1.0（气液占据见 G-E14）。需运行对照与强模型确认几何是否满足玩法合同；不在本切片改公式。
2. **密封扫描差异**：`EnclosureScanner` 六邻接 BFS、`maxVolume`/`maxDistance` 截断、`escapes` 判 sealed；`interior` 来自 `HashSet` 无序；`sealOf` 对未加载/越界经 `solidForGas` 视作实体墙且未检查 unknown，可能误判 SEALED；`gasRelaxation` 全墙隔热 + unknown 检查；`EnclosureThermal.classify` 过半隔热；`FormThermal.saturationLimited` 用 `isSolidRender` 且不查 truncated/leak；命令行 `/elesora world enclosure` 又用 `!isAir && isSolidRender`。多套密封谓词并存，需 H-G3/维护者统一语义；当前不改。
3. **孔隙模型未接入气体**：`Porosity`/`PorosityRules.gas_conductivity` 只进热 `InsulationModel` 与液体 `ContentCapacity`，气体 `conductance/freeVolume/solidForGas` 全部几何化；若设计期望多孔/可渗透方块影响气体输运，需要强模型定义，当前记录为缺口。
4. **加载边界**：`getChunkNow` 与 `hasChunkAt` 是不同入口，`refreshAvailability`/`solidForGas`/`gasPassage`/`freeVolume`/`FormThermal` 对未加载/越界处理不一致（有的保守当实体，有的直接 `getBlockState`/`getSolidRender`），`freeVolume`/`material` 缺少 `hasChunkAt` 守卫存在强加载或无效默认 1.0 风险；需运行验证区块边界/加载过渡与强加载；本切片不改。
5. **`GasCompartmentGraph` 调试/图谱口径**：`thermos` 压力用格数 volume 而非自由体积；`walls` 面积按邻接对数 1 计而非面截面积；`contacts` 对 blocked 邻格 area=1 与 partial gap `1-conductance` 混用；仅 `/elesora gas rooms` 等调试输出，不写库存，但若被玩法使用需 H-G3/H-G1 校准。
6. **验证待执行**：无运行记录能证明密封扫描与视觉/实际流动一致、门开闭/楼梯/台阶/栅栏的导通、自由体积与测压、未加载边界保守性、孔隙数据是否应影响气体；需获准后按 G-E04/G-E05 与 `GAS-EMERGENCE-HANDOFF.md` §5 补场景。本次仅静态阅读，未运行任何验证。

## 4. 结论

项目气体几何边界链为：`FieldState.solidForGas`（hasChunkAt + 门/活板门/栅栏门 OPEN 特判 + `isCollisionShapeFullBlock`）→ `freeVolume`（collision/shape/visual shape AABB 体积，clamp 1-vol 0.02..1）→ `coverage/conductance`（碰撞 AABB 截面面积乘积）→ `EnclosureScanner`（六邻接 BFS，供 `sealOf`/`gasRelaxation`/`FormThermal`/调试）→ 加载状态由 `getChunkNow`(refreshAvailability) 与 `hasChunkAt`(solidForGas/conductance/gasPassage) 两条路径控制。所有原版方法位置与项目调用点已列出；未改代码/数据，未把静态核对当作运行兼容性通过。
