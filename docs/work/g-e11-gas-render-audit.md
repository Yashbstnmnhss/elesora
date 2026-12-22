# 普通模型静态审计：G-E11 气体粒子、云、雾与颜色相对真实组分/温度/压力的只读关系（2026-12-22）

状态：只读静态审计；按 `docs/GAS-EMERGENCE-HANDOFF.md` 与 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏要求，未运行单测、GameTest、smoke、命令或客户端，未截图、未验证真实客户端渲染/网络/多人/性能。基线 `HEAD 6102355`。本轮未修改生产代码、资源、规则或文档，仅记录证据与待裁决/待运行项。前置证据：`docs/work/g-e03-gas-species-identity-audit.md`、`docs/work/g-e08-gas-liquid-exchange-identity-audit.md`、`docs/work/s01-gas-source-map-audit.md`。原版资源存在性以本地 `C:\Users\yang\.gradle\caches\neoformruntime\artifacts\minecraft_1.21.1_client.jar` 为据（仅静态列目录/读取 JSON）。

## 1. 结论摘要

- 气体粒子（`GasParticle`）、体积云（`GasVolumeRenderer` / `GasRenderPayload`）、雾（`GasFog` / `GasHazePayload`）与颜色均为**只读视图下游**（R6）：服务端从 `GasGrid` 视图字段生成 payload/粒子参数，客户端只更新静态视觉状态并绘制，不写回 `GasGrid`、`GasSavedData`、`ContentField` 或任何账本；未发现任何客户端到服务端的写回 payload。
- **压力/分压/温度均不是显示输入**：渲染与网络路径中没有 `pressureOf`/`partialPressure`/`sampleTemperature`/`node.temperature()` 读取；`GasRenderPayload.Cell`、`GasHazePayload`、`GasParticleOptions` 的字段不含压力、分压、温度或物种身份。温度只通过等离子电离状态（`ionizedFraction`）与输运/数量变化间接影响外观；压力只通过输运改变 `amount` 间接影响透明/尺寸/阈值。
- 颜色是**视图**：由元素色调 `ElementTint.of(element)` 按元素原子数平均（`GasSubstance.of`），节点再按各物种 `moles` 线性混合（`blendedColor`），body 再按节点 `amount` 混合（`body`）。同式/同组成不同结构（`structureHash`/`variantId`）共享同一颜色；不同组成可混合出相同 RGB；颜色/粒子/雾均不能反推身份、组成、温度或压力。
- **粒子/云/雾不可见 ≠ 库存为空**：存在数量阈值（body `amount<0.01`、气体云 `amount<0.004`）、距离裁剪（气体云 32 格、雾最近 body 平方距离 <36 即 6 格）、`limit=192` 最近节点截断、等离子锚点跳过、低 alpha/上限、客户端 1.6 tick 缓动与渐隐、登出才显式 `clear`。反过来，视觉可见也不代表压力/温度达到某值。
- 静态资核对：`assets/elesora/particles/gas.json` 引用的 `minecraft:generic_0..7` 纹理在本地 1.21.1 客户端 jar 中全部存在；`GasVolumeRenderer` 硬编码的 `minecraft:big_smoke_0..11`、`flame`、`soul_fire_flame` 纹理及对应粒子定义也在该 jar 中存在。运行时粒子图集查找与实际渲染效果未验证。

## 2. 组分 → 颜色/密度视图（引擎侧只读来源）

### 2.1 单物种视图（`GasSubstance.of`，`GasSubstance.java:52-92`）

- `formula`：对 canonical `counts` 按 `elementIndex/variantId` 排序后拼接元素 `symbol` 与 count（`:57-71`）；**忽略 `variantId` 与 `structureHash`**（同式异结构/异变体公式相同）。
- `color`：对每个 `ElementCount` 取 `ElementTint.of(element)`（`:75`），按 `entry.count()` 对 R/G/B 加权平均（`:75-78,89-91`）；`ElementTint.of` 仅消费元素 `affinity/cohesion/reactivity/energy` 与 `ElementTintRules.DEFAULT`（`ElementTint.java:13-29`；默认系数见 `ElementTintRules.java:11-25`），**不读结构哈希、变体、温度、压力或密度**。
- `density`：以 `atomMass = 10 + 2*cohesion`、全表平均参考质量计算 `AIR_DENSITY * mass / max(1, reference)` 并钳制 `[0.02,2.5]`（`:72-73,83-88`）；同样是组成近似视图。
- `synthetic(color, density)`：`counts` 为空、`formula=""`，用调用者给的 `color/density`（`:48-50`）；`equals/hashCode` 对非合成只比较 `SpeciesIdentity`，对 synthetic 才比较 formula/color/density（`:119-131`，G-E03 已记录）。

### 2.2 节点/body 混合（`GasGrid.java`）

- `node(...)` 每次写入 `Node` 都重算视图：`blendedColor(parts)`、`blendedDensity(parts)`（`GasGrid.java:139-142`）。
- `blendedColor`（`:272-291`）：遍历 `parts`（`Map<GasSubstance,GasParcel>`，`Map.copyOf` 顺序不保证），以 `parcel.moles()` 为权重对 `substance.color()` 的 R/G/B 求平均；`total<=0` 回退 `0xB8C6D9`。权重是总 moles（含电离部分在同一 `moles` 内），不是中性/电离分开，也不是质量/压力加权。
- `blendedDensity`（`:293-302`）：以 `moles` 加权平均 `substance.density()`；`total<=0` 回退 0.5。
- `Body`（`:204-247,1460-1464`）：`amount=Σnode.amount`，`volume=members.size()`（**格数，不是自由体积**），`temperature=Σ T*amount/amount`（加权平均），`color/density` 同理按 `amount` 加权；`min/max` 为成员格包围盒。`bodies()` = 连通分量（六邻接）+ bbox 间隙 ≤2.5 合并（`:172-202,1321-1323`）。`Body.temperature` 在渲染路径中**未被读取**。
- `ionizedFraction(Node)`（`:386-395`）：`Σ parcel.ionizedMoles() / node.amount()`，钳制 `[0,1]`；`amount<=0` 或 null 返回 0。直接来自存储的电离量；温度只通过此前 `PlasmaEvolution` 对电离/复合的更新间接影响该字段。

## 3. 服务端 → 客户端只读链路逐项

### 3.1 粒子：`FieldState.renderGas`（每 tick，`FieldState.java:447-494`）

输入与公式：
- 仅当 `gas.size()>0`；`alphaScale = Config.GAS_RENDER_ALPHA`（`Config.java:17-19`，默认 0.7，范围 0.1..1.0，渲染 alpha 运行时 config）。
- 对 `gas.bodies()`：跳过 `body.amount()<0.01 || body.nodes().isEmpty()`（`:453`）；`concentration = body.amount() / max(1, body.volume())`（`:456`，`volume` 为成员格数）；`alpha = min(0.50, alphaScale*(0.16 + concentration*0.6))`（`:457`）；`ARGB = (int)(alpha*255)<<24 | (body.color() & 0xFFFFFF)`（`:458`）；`scale = min(0.72, 0.28 + concentration*0.35)`（`:459`）；`samples = min(12, max(3, round(body.amount()*2)))`（`:460`）。
- 每次采样用 `level.random.nextInt(body.nodes().size())` 选节点（`:462`，视觉随机）；若 `ionizedFraction(node)>0.02 || isPlasmaAnchor(node)` 跳过（`:463-465`）；位置在节点中心 ±0.12 抖动（`:466-468`），`pointBlocked` 时用 `freePoint(node)` 回退或跳过（`:469-477`）。
- `driftY = (GasRulesHolder.get().atmosphereDensity() - node.density())*0.03`；若存在 `velocityAt` 则覆盖为 `velocity[1]*0.35`（`:478-483`）；`driftX/Z` 为 ±0.003 随机（`:484-485`）。
- 发送 `GasParticleOptions(r,g,b,alpha,scale,driftX,driftY,driftZ)` 到 `level.sendParticles`（`:486-491`）。

只读边界：本函数读取 `body.amount/volume/color/nodes`、`node.density/ionizedFraction/isPlasmaAnchor/velocity` 与规则 `atmosphereDensity`、配置 alpha；**不读 `pressureOf`、`partialPressure`、`sampleTemperature`、`node.temperature()`**。颜色取整个 body 的加权色，而非被选节点的 `node.color`。

### 3.2 体积云：`FieldState.sendGasRender` + `GasRenderPayload`（每 2 tick，`FieldState.java:532-568`；`GasRenderPayload.java:12-43`）

- 仅当 `level.getGameTime() % 2 == 0`；对每个在线玩家（`:533-536`）。
- 遍历活跃 `gas.nodes()`（不含 `paused`）：跳过 `amount<0.004`（`:541-544`）；只取距玩家中心欧氏距离平方 `<=32.0*32.0` 的节点（`:545-550`）。
- 按 `distanceSq` 升序排序（`:552`），`limit = 192`（`:553`）；按序遍历，`isPlasmaAnchor(node)` 跳过（`:557-559`）。
- 每节点生成 `GasRenderPayload.Cell(node.x,node.y,node.z,node.color, alpha, size, ionized)`：
  - `alpha = min(0.30, 0.05 + node.amount()*0.12)`（`:560`）；
  - `size = min(1.6, 0.9 + node.amount()*0.3)`（`:562`）；
  - `ionized = (float) GasGrid.ionizedFraction(node)`（`:563`）；
  - `color = node.color`（`:561`）。
- 每玩家无论 `cells` 是否为空都发送 `GasRenderPayload(List.copyOf(cells))`（`:565-566`），空列表用于让客户端渐隐旧 cell。
- 字段核对：`GasRenderPayload` 仅 `x,y,z,color,alpha,size,ionized` 七个字段，编码为 VarInt/VarInt/VarInt/Int/Float/Float/Float（`GasRenderPayload.java:15-35,42`）；**无压力、分压、温度、分子式、结构哈希或物种列表**。`color` 是节点混合视图，`alpha/size` 由节点 `amount` 派生，`ionized` 由电离占比派生。

### 3.3 雾/霾：`FieldState.sendHaze` + `GasHazePayload`（每 5 tick，`FieldState.java:496-530`；`GasHazePayload.java:9-26`）

- 仅当 `gameTime % 5 == 0`；对每个在线玩家（`:497-500`）。
- 在 `gas.bodies()` 中找 `amount>=0.01` 且与玩家坐标到 body bbox 的 clamp 点平方距离 `< bestDistance（初值 36.0）` 的最近 body（`:501-515`）。因为比较的是平方距离，阈值为距离 <6 格；无 body 时发送 `GasHazePayload(1,1,1,0)`（`:516-519`）清除雾。
- 取 `local = gas.sampleAmount(player.x, player.y+1, player.z, 3.0)`（半径 3 内全部活跃节点 `amount` 之和，`:521-522`）；`alpha = min(0.45, 0.5*local/(2+local))`（`:523`）；颜色取 `best.color()`（`:524`）；发送 RGBA（`:525-528`）。
- 字段核对：`GasHazePayload` 仅 4 个 float `red,green,blue,alpha`（`GasHazePayload.java:9-21`）；**无压力/温度/分压/身份**。颜色是最近 body 的整体加权色（不是玩家所在局部节点颜色），alpha 由玩家上方半径 3 的 `amount` 决定。

### 3.4 网络注册与客户端绑定

- `ModNetworking.register`（`ModNetworking.java:13-33`）：`PayloadRegistrar registrar = event.registrar("4")`；`playToClient(GasHazePayload)` → `ClientPayloadBridge.acceptHaze`，`playToClient(GasRenderPayload)` → `ClientPayloadBridge.acceptGasVolume`，均在 `context.enqueueWork` 执行（`:15-20`）。没有从客户端发往服务端的 gas 视觉 payload。
- `ClientPayloads.setup`（`ClientPayloads.java:15-19`）把 `GasFog::accept`、`GasVolumeState::accept` 绑定到 `ClientPayloadBridge`。
- 客户端清理：`TooltipComponents.onLogout`（`ClientPlayerNetworkEvent.LoggingOut`，`TooltipComponents.java:33-42`）调用 `GasVolumeState.clear()`（`:39`）与 `GasFog.clear()`（`:41`）；未发现维度切换、重生或资源重载时的显式清理。

### 3.5 客户端绘制

| 类 | 读取字段/状态 | 视角行为 | 是否涉及压力/温度 |
|---|---|---|---|
| `GasParticle`（`presentation/client/GasParticle.java:11-45`） | `GasParticleOptions` 的 RGB/alpha/scale/drift | `setColor/setAlpha`；`quadSize = max(0.1, scale)*(0.7+rand*0.6)`；`lifetime=40+rand(40)`；`gravity=0`、`friction=0.96`；`pickSprite(sprites)`；`PARTICLE_SHEET_TRANSLUCENT` | 否；参数仅 rgba/scale/drift |
| `GasParticleOptions`（`content/GasParticleOptions.java:12-44`） | 8 个 float：r,g,b,a,s,vx,vy,vz | `CODEC`（`r/g/b/a/s` 必填，`vx/vy/vz` 可选默认 0）与 `STREAM_CODEC` 全部 float 顺序写读；`getType()` 返回 `GasParticles.GAS` | 否 |
| `GasParticleClient`（`presentation/client/GasParticleClient.java:11-20`） | `GasParticles.GAS.get()` | `RegisterParticleProvidersEvent` 注册 `GasParticle.Provider::new`（sprite set） | 否 |
| `GasVolumeState`（`presentation/client/GasVolumeState.java:15-142`） | `GasRenderPayload.Cell` 的 x,y,z,color,alpha,size,ionized | 静态 `HashMap<Long,Cell> CELLS`；`accept` 更新已有 cell 的 `color`（立即）、`targetAlpha/targetSize/targetIonized`；新 cell `alpha=0`、`size=source.size`、`targetIonized=source.ionized`、`ionized=0`；未出现在 payload 的旧 cell `targetAlpha=0`；`update(deltaTicks)` 用 `FADE_TAU_TICKS=1.6` 指数缓动 `alpha/size/ionized`；淡出到 `alpha<0.004` 后移除；`clear()` 清空 | 否 |
| `GasVolumeRenderer`（`presentation/client/GasVolumeRenderer.java:22-140`） | `GasVolumeState.cells()` 的 x,y,z,color,alpha,size,ionized | `RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS`；`update(getRealtimeDeltaTicks())`；首次/延迟用粒子图集 `minecraft:big_smoke_0..11`、`flame`、`soul_fire_flame`；每 cell 跳过 `alpha<=0.004`；坐标 jitter 由 `(x,y,z,salt)` 确定性 hash ±0.35；朝向相机旋转；`size = cell.size()*1.35`；`ionized>0.02` 时按 `blue>red*1.15` 选 `soul_fire_flame` 否则 `flame` 画 glow（`glowSize = size*(0.28+ionized*0.22)`、`glowAlpha=min(0.7, alpha*1.4+ionized*0.35)`），否则画 `big_smoke` 精灵；`quad` 使用 `RenderType.entityTranslucent(TextureAtlas.LOCATION_PARTICLES)`、`OverlayTexture.NO_OVERLAY`、`LightTexture.FULL_BRIGHT`、quad 顶点范围 `[-size, +size]` | 否 |
| `GasFog`（`presentation/client/GasFog.java:12-64`） | `volatile rgb/alpha`（由 `GasHazePayload.accept` 设置） | `ViewportEvent.ComputeFogColor`：`alpha>0.01` 时按 `strength=alpha` lerp 红绿蓝；`ViewportEvent.RenderFog`：仅 `alpha>0.01 && FogType.NONE && FogMode.FOG_TERRAIN` 时设 `near=min(nearPlane,1.5)`、`far=min(farPlane, max(8, 42*(1-strength*0.75)))`；`clear()` 置 (1,1,1,0) | 否；无 shader uniform |

服务端粒子通过 `GasParticles.GAS`（`DeferredRegister<PARTICLE_TYPE>`，`Elesora.java:158` 注册）的 `GasParticleOptions` 发送；客户端体积云/雾通过 `ModNetworking` 自定义 payload。两条路径互不依赖，也不读取/修改彼此状态。

## 4. 与真实组分、温度、压力、电离的只读关系

| 物理量/身份 | 是否直接进入粒子/云/雾/颜色 | 代码依据 | 间接影响 |
|---|---|---|---|
| 真实组成 `counts`/变体/结构哈希 | 仅通过 `GasSubstance.color/density/formula` 视图间接进入颜色/漂移 | `GasSubstance.of` 只用 `elementIndex/count/cohesion` 计算 color/density/formula；`ElementTint` 只用元素物性；`blendedColor` 只用 `moles` 权重 | 同式/同组成不同结构颜色相同；无法凭颜色恢复 `structureHash`/`variantId`；不同组成可能同色 |
| 节点/物种 moles/amount | 直接驱动透明度、尺寸、采样数、阈值、雾 alpha | `renderGas` `concentration/alpha/scale/samples`；`sendGasRender` `alpha/size`；`sendHaze` `sampleAmount` | 输运/反应/冷凝改变 amount 后会改变视觉；视觉不可反推 amount 精确值 |
| 温度 `node.temperature` | **否**；`FieldState.renderGas/sendHaze/sendGasRender` 不读 `node.temperature()`；`Body.temperature` 不用于绘制；两个 gas payload 无温度字段；`GasParticleOptions` 无温度 | grep：`gas/presentation`、`GasVolumeRenderer/State/Fog/Particle`、`GasParticleOptions/Particles` 中无 temperature | 只通过 `PlasmaEvolution` 对 `ionizedMoles` 的作用改变 `ionizedFraction`（进而跳过粒子或触发 glow），以及通过输运/相变改变 amount。温热气体本身不会更亮/更热色 |
| 压力/分压 | **否**；渲染路径不读 `pressureOf`/`partialPressure`/`gasPressureAt`/`partialPressureAt`/`sampleTemperature`；payload 无压力字段 | grep 上述类无 pressure/partial 命中；`FieldState` 的 `pressureOf` 仅在 `pushAtNodes`（`:176,192`）与公开查询（`:638,657`）使用 | 只通过压力驱动的扩散/平流等改变节点 amount，进而影响 alpha/size/阈值；高压本身不使粒子更亮/更浓 |
| 电离 `ionizedMoles`/`ionizationEnergy` | `ionizedFraction` 直接参与：`renderGas` 跳过 `>0.02`；`sendGasRender` 发送 `ionized` 字段；`GasVolumeRenderer` `>0.02` 画 glow | `GasGrid.ionizedFraction`（`:386-395`）；`FieldState.java:463,563`；`GasVolumeRenderer.java:83-90` | 电离由 `PlasmaEvolution` 根据温度阈值/速率更新；glow 是电离率的视图，不是温度直接读数 |
| 密度/速度 | 粒子 `driftY`：`(atmosphereDensity-node.density)*0.03` 或 `velocity[1]*0.35`；`GasGrid.Body.density` 不直接用于 fog/云 | `FieldState.java:478-483` | 密度视图来自元素 cohesion 代理；速度来自输运场；仅视觉漂移 |
| 等离子锚点 | `renderGas`/`sendGasRender` 跳过 `isPlasmaAnchor(node)`（按方块状态查 `BindingSolver.plasmaAnchorOf`，按 `BindingRules` 身份缓存） | `FieldState.java:463,557,570-582` | 锚点方块上的气体不显示粒子/云，但 GPU 库存仍在；`plasmaAt` 另提供 `PlasmaView(anchored, ionizedMoles, ionizationEnergy)`，无压力/温度、无独立网络接线 |
| 配置/规则 | `Config.GAS_RENDER_ALPHA`（渲染 alpha 基值）；`GasRules.atmosphereDensity`（driftY 参考） | `Config.java:17-19`；`FieldState.java:451,478` | 运行时外观参数；不改库存/压力/温度 |

`GasGrid` 中与压力/温度相关的公开查询（`sampleTemperature`、`pressureOf`、`partialPressureAt`、`sampleAmount`）被 `FieldState` 的查询/仪表/其他系统使用，但 gas 渲染三函数只使用 `sampleAmount`（雾局部浓度）与上述视图/电离/速度/密度；未发现渲染路径把压力/分压/温度作为显示输入。

## 5. 视觉缺失与反推限制

1. **粒子缺失**：body `amount<0.01` 无粒子；`ionizedFraction>0.02` 或 `isPlasmaAnchor` 跳过；`pointBlocked` 且 `freePoint` 为 null 跳过；随机采样数量/位置可能某帧落在被遮挡/边界外节点；粒子有 `lifetime=40..80` 淡出；alpha 上限 0.5、`GAS_RENDER_ALPHA` 很低时接近不可见。
2. **体积云缺失**：节点 `amount<0.004` 不发送；仅 32 格内且最近 192 个；`isPlasmaAnchor` 不发送；客户端 alpha 从 0 缓动到目标、断包后渐隐（tau 1.6 tick）；`alpha<=0.004` 跳过绘制；默认 `entityTranslucent` 下与地形深度/其他 translucent 混合，可能被遮挡或混合后难辨。
3. **雾缺失/偏差**：仅当最近 `body.amount>=0.01` 且 bbox 距离平方 <36（<6 格）才发非零 haze；否则每 5 tick 发 alpha=0；alpha 由玩家上方半径 3 `sampleAmount` 决定，相机位置不等于玩家坐标（`player.getX/Y+1/Z`）；颜色是最近 body 整体色而非局部节点色；`GasFog.fog` 仅对 `FogType.NONE + FOG_TERRAIN` 生效，水下/其他雾类型仅颜色可能被 lerp（`color` 不检查 FogType）。
4. **反向不成立**：任何粒子/云/雾的可见性、颜色、透明度、尺寸、漂移都不能证明某物种身份、结构、组成比例、温度或压力；例如不同组成可能同色、多组分混合颜色可线性抵消、电离 glow 只反映电离率、amount 既受输运也受注入/反应/逸散影响。渲染不是物质或仪表判据。
5. **客户端状态残留风险（静态）**：`GasVolumeState`/`GasFog` 为客户端静态状态，只有登录退出清理；切换维度/世界/重连时若服务端尚未发送新 payload，可能短暂显示旧 cell/雾；但 `sendGasRender` 每 2 tick、`sendHaze` 每 5 tick 对每个玩家发送（空列表/零 alpha 也在发），应能快速覆盖/渐隐；具体时序与切换维度表现待运行验证。`GasVolumeState.accept` 新 cell 的 `ionized` 初始 0（颜色立即更新、alpha/size/ionized 缓动），可能有一帧内亮斑/尺寸跳变；`HashMap` 迭代顺序决定 `snapshot` 绘制顺序（半透明叠加顺序不保证稳定），均为视觉细节、不写账本。
6. **几何/亮度静态观察**：`GasVolumeRenderer` 的 billboard 半尺寸 `size = cell.size()*1.35`，`cell.size` 目标可达 1.6（≤约 2.16），quad 顶点范围 `[-size,+size]` 且中心还有 ±0.35 块确定性 jitter，几何上可超出所在方块并覆盖相邻格/实体/墙体；`LightTexture.FULL_BRIGHT` 使云不受世界光照影响，`entityTranslucent` 叠加顺序由 `CELLS` 遍历顺序决定。`renderGas` 的粒子 jitter 为 ±0.12 块、scale 上限 0.72（乘随机 0.7..1.3），与文档“避免越过墙体”的描述需结合客户端实际画面核实。以上为只读视觉/兼容性观察，未改代码。
7. **随机/排序**：`renderGas` 用 `level.random` 选 body 内节点与位置漂移，`sendHaze`/`sendGasRender` 无随机；`GasVolumeRenderer` 的 jitter/精灵选择用坐标 hash（确定性）；`GasVolumeState` 用 `HashMap`（遍历顺序不保证）。视觉采样不影响库存，但若要求视觉可重现/录屏对照，需记录随机性影响。

## 6. 资源引用静态核对

| 资源/引用 | 位置 | 本地 1.21.1 客户端 jar 核对结果 | 备注 |
|---|---|---|---|
| `elesora:gas` 粒子类型 | `GasParticles.java:14-16`（`TYPES.register("gas", ...)`）；`GasParticleClient` 注册 sprite set | 项目内无自定义 `gas.png`，JSON `assets/elesora/particles/gas.json` 列出 `minecraft:generic_7..0` | 8 个 `assets/minecraft/textures/particle/generic_0..7.png` 在客户端 jar 中存在（`generic_0..7` 各 1 个；“generic_”搜索还命中 `generic_54.png` 与伤害/世界配置，非粒子）；实际粒子图集解析待客户端验证 |
| `GasVolumeRenderer` 云精灵 | `GasVolumeRenderer.java:45-55`：`minecraft:big_smoke_0..11`、`flame`、`soul_fire_flame` | 客户端 jar 中存在 `assets/minecraft/textures/particle/big_smoke_0..11.png`（12 个）、`flame.png`、`soul_fire_flame.png`；`assets/minecraft/particles/{flame,soul_fire_flame,campfire_signal_smoke}.json` 也存在 | 仅静态文件存在性；`TextureAtlas.getSprite` 在客户端粒子图集中的实际解析与 Mipmap/过滤效果未验证 |
| `GasRenderPayload` / `GasHazePayload` 网络类型 | `ModNetworking.java:14-20`（协议 `"4"`） | 项目内无客户端/server 资源依赖；`GasRenderPayload.TYPE=elesora:gas_render`、`GasHazePayload.TYPE=elesora:gas_haze` | 自定义 payload 注册与 `ClientPayloadBridge`/`ClientPayloads` 绑定已静态核对；多人/专服兼容性待验证 |
| 无自定义气体粒子纹理/着色器 | `git ls-files assets/elesora` 检索仅 `particles/gas.json` 与液体/方块等纹理；未发现 gas 专用 shader 文件 | — | 文档“程序生成径向柔光纹理”与“fog shader uniforms”与实际不符（见 §7） |

## 7. 文档漂移（只记录，未修改文档）

1. `docs/systems/07-materialize.md:436`：“服务端每 5 tick 同步附近 gas 节点（颜色/alpha/尺寸），客户端用程序生成的径向柔光纹理画相机朝向的 translucent billboard。”
   - 实际：`FieldState.sendGasRender` 每 **2 tick** 发送（`FieldState.java:532-535`）；客户端 `GasVolumeRenderer` 使用原版粒子图集 `big_smoke_0..11`/`flame`/`soul_fire_flame` 精灵（`:45-55`），没有程序生成径向纹理。
2. 同文档 `:437`：“gas haze：雾色/雾距随局部浓度变化（fog shader uniforms）。”
   - 实际：`GasFog` 用 `ViewportEvent.ComputeFogColor/RenderFog`（`:36-59`）直接改雾色/近远平面，无 shader uniform；雾色取最近 body 整体色，alpha/雾距由局部 `sampleAmount` 派生；且 `RenderFog` 仅对 `FogType.NONE + FOG_TERRAIN` 生效。
3. `docs/systems/DECISIONS.md:171` G38：“`GasVolumeRenderer`：服务端同步 96 个附近节点，客户端径向柔光 billboard 体积渲染。”
   - 实际：`sendGasRender` `limit=192`（`FieldState.java:553`），客户端使用原版 `big_smoke`/flame 精灵（`GasVolumeRenderer.java:45-55,81-92`），非径向柔光程序纹理；同步为每 2 tick。
4. `docs/systems/07-materialize.md:438`：“粒子位置抖动限制在格内…尺度上限 0.72，避免越过 debug 框/墙体。”
   - 对粒子（`renderGas`）抖动 ±0.12 与 scale 上限 0.72 大致符合；但 `GasVolumeRenderer` 的 billboard 半尺寸可达约 2.16 且 jitter ±0.35 块，可能超出所在格；需客户端画面验证。
5. `docs/systems/07-materialize.md:333`：“每个节点保存 `parts: color → 质量`；显示色按质量加权，扩散按组分分别进行。”
   - 实际：`Node.parts` 为 `Map<GasSubstance,GasParcel>`（身份 key，value 含 moles/volume/ionizedMoles/ionizationEnergy），`color` 是 `GasSubstance` 字段与 `Node` 混合视图；`blendedColor` 按 `moles`（总摩尔，不是质量）加权，`blendedDensity` 也按 moles 加权。此条与 G-E03/G-E11 的“视图 vs 原语”口径不一致。
6. `docs/systems/DECISIONS.md:150` G17（“粒子改为自定义 `GasParticle`（generic sprite + ARGB alpha）”）、`docs/systems/10-vanilla-integration.md:210-211`（`GasVolumeRenderer`/`GasFog` 事件类）与代码基本相符；但 `10-vanilla-integration.md:211` 的 `GasFog.java:29-30,40-41` 行号已漂移（当前 `color` 在 `:37-45`、`fog` 在 `:48-59`，`clear` 在 `:29-34`），属文档维护项。

## 8. 静态风险/待运行验证（未改生产）

- 资源/渲染运行验证：粒子纹理图集与 `big_smoke_0..11`/flame/soul 在真实客户端中是否正常加载、实体半透明渲染与地形遮挡/光照（`FULL_BRIGHT`）、相机旋转/视角、云雾在窄/宽视角与高 GUI scale 下的视觉自然度——需用户授权后运行客户端观察并截图。
- 性能与网络预算：每 2 tick 对每个在线玩家发送最多 192 个 `GasRenderPayload.Cell`（每个约 4+3*VarInt+3*Float 字节）、每 5 tick 发送 1 个 haze、每 tick 粒子采样最多 12/body 且每个 body 经 `level.random` 选点；多人/多 body/大半径下的带宽、分配（每 tick 新建 ArrayList/排序/List.copyOf）与客户端每帧 billboard/粒子数量需运行与性能剖析；本轮未运行。
- 视觉状态生命周期：维度切换/重连/资源重载/断线期间 `GasVolumeState`、`GasFog` 的残留或闪烁；`HashMap` 绘制顺序/半透明叠加；新 cell `ionized` 渐入与颜色瞬时切换；这些仅在登出 `TooltipComponents.onLogout` 清理，需客户端验证。
- 文档漂移更新：按 `docs/DESIGN.md`/分系统文档流程由维护者决定是否修正 `07-materialize.md`、`DECISIONS.md`、`10-vanilla-integration.md` 的过时渲染/行号描述；本轮只记录不动文档，避免文档与代码双真相。
- 与其它切片衔接：`G-E03/G-E08/G-E11` 均确认颜色/公式/名称是视图，不是身份或扣量判据；`G-E06` 确认 `solidForGas`/`freeVolume`/`conductance` 是气体几何边界，不读取 `Porosity`；`G-E14`（自由体积/节点创建/气液占据）与 `G-E18`（蒸发/相变）待后续；任何把视觉/渲染接入判断或补偿的改动都属强模型/设计变更，不在本切片范围。

## 9. 证据与结论边界

- 本审计只读：检索并阅读 `FieldState`、`GasGrid`、`GasSubstance`、`GasParcel`、`PlasmaView`、`PlasmaEvolution`、`GasRenderPayload/GasHazePayload`、`ModNetworking/ClientPayloadBridge/ClientPayloads`、`GasParticles/GasParticleOptions`、`GasParticle/GasParticleClient`、`GasVolumeState/GasVolumeRenderer/GasFog`、`TooltipComponents`、`ElementTint/ElementTintRules`、`Config`、`gas.json` 及 1.21.1 客户端 jar 资源清单/`07-materialize.md`/`DECISIONS.md`/`10-vanilla-integration.md`；未编译、未运行任何测试/GameTest/smoke/客户端/命令。
- 静态结论：粒子、云、雾与颜色完全由只读视图字段驱动，不直接消费压力/温度，不含物种身份/分压字段，不写回任何账本；资源引用在本地 1.21.1 客户端 jar 中存在；粒子/云/雾的可见性不能被当作库存存在、组成、温度或压力的证据；文档存在需要后续修正的过时描述。所有运行时、客户端、多人、性能与视觉验收仍待用户明确解除测试/游戏暂停后按 `G-E17`/`G-E09` 等验收案执行。
