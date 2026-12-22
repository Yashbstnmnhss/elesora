# 普通模型审计：NEXT/N03 液体客户端视图、原版水渲染对照与中文显示（2026-12-22）

状态：静态审计 + 3 处有明确证据的只读显示/本地化修正；按用户暂停要求未运行任何单测、GameTest、smoke、客户端或游戏画面验证。基线 `HEAD ccf0c81`。只运行了允许的 `.\gradlew.bat compileJava --offline --console=plain`（BUILD SUCCESSFUL，8s；只证明编译，不证明 mixin/渲染/客户端图集/中文排版）。本轮修改：`LiquidFieldRenderer.java`、`LiquidLayerTooltip.java`、`assets/elesora/lang/{en_us,zh_cn}.json`；未修改库存、网络协议、规则或数据。前置证据：`docs/work/n02-vanilla-compat-entry-audit.md`；原版依据为本地 1.21.1 NeoForge 源码 jar 的 `LiquidBlockRenderer.java`/`BiomeColors.java`。

## 1. 真实数据源与只读链路

| 环节 | 文件/方法 | 实际读取的数据与未知值表现 |
|---|---|---|
| 服务端 payload 生成 | `LiquidFieldManager.flushSync`/`sendPlayerSnapshot`（`LiquidFieldManager.java:732-786`）、`syncPositions`/`nearAny`（`:788-834`） | 只读 `ContentField.get(level).snapshot()`；跳过 `moles().isEmpty()`；按玩家坐标 64 格桶 + 球距 `<=64` 选择；跳过未加载 chunk；每格 `volume`、整格 `tint`（`table==null ? 0xB8C6D9`，否则 `LiquidProperties.of(table, cell.mixture(), cell.temperature()).tint()`）、`layers`（经 `LiquidLayers.of` + `LiquidLayerBudget` 预算，每层 `height=layer.volume()` 与 `layer.tint`；空时回退单层 `(cell.volume, tint)`）、`water`（`LiquidEntitySupport.anchoredWater(level,cell)`）；`water` 仅当 `cell.moles().size()==1` 且包含 neutral anchor `minecraft:water_bucket` 的 `ReservoirHeat.compositionOf` 组成时为 true，混合物/其他单质为 false；表为空时 `layers` 仍回退但 tint 默认 `0xB8C6D9`。无内容/未同步格不发送（未知即不可见，不伪造读数）。 |
| 网络与客户端状态 | `LiquidFieldPayload`（`:12-62`）、`ModNetworking`（`:27`）、`ClientPayloadBridge`/`ClientPayloads`、`LiquidFieldState`（`:14-72`） | `ModNetworking` 协议 `"4"` 只注册 `playToClient(LiquidFieldPayload)`；无客户端→服务端写回。`Cell` 序列化字段：`x,y,z,volume(float),tint(int),layers[{height(float),tint(int)}],water(boolean)`；没有物种身份/组成/温度/压力字段；`Layer` 只有高度与 tint；`water` 是唯一显式水身份提示。`LiquidFieldState.accept` 仅保存 `cells/positions/indexed` 并按新增/删除位置 `setSectionDirtyWithNeighbors`（不按内容变化重标脏）；`clear` 清空静态状态（`TooltipComponents.onLogout` 调用）。 |
| 客户端体积渲染 | `LiquidFieldRenderer`（`:43-635`） | 只读 `LiquidFieldState.cells()`、客户端 `blockstate`/`VoxelShape`、`ContentCapacity`、`Wetting`、`AbsorbentSpec`、`FluidRules`、`BiomeColors`、`LevelRenderer.getLightColor`；每帧向 `RenderType.translucent()` 顶点缓冲写入，绝不调用服务端/账本/方块写入。`voidFraction/ContentCapacity` 决定 contained/free/吸水路径；`Cell.volume`/`layers` 决定高度；`Cell.water()` 决定 biome tint（修正后）；未知/空 shape/不可见时跳过或按 `fill` 显示已知体积。 |
| 自然水浸空腔旁路 | `NaturalWaterlogged`（`:18-74`）、`LiquidBlockRendererMixin`（`:17-28`）、`LevelLiquidClientProjectionMixin`（`:17-39`）、`ClientLiquidEntitySupport`（`:9-36`） | `NaturalWaterlogged` 每 20 tick 在玩家半径 16、y 半径 16（最多 512 格）扫描客户端 `ContentCapacity.containedVoid`（`WATERLOGGED=true` 且 void fraction `(1e-6,0.999)`），跳过已有 `LiquidFieldState` 的格；`drawNatural` 只用 `FluidRules.anchor("neutral").tint()` + biome tint，不读库存。`LiquidBlockRendererMixin` 在 `LiquidBlockRenderer.tesselate` HEAD 取消：`(ledgerCell||naturalContained) && !ownLiquidBlock` 时跳过原版整块水渲染；`LevelLiquidClientProjectionMixin.getFluidState` 只在有 payload cell 且方块为原版 `LiquidBlock`（非 `SubstanceLiquidBlock`）时按 `cell.volume` 投影 `SUBSTANCE` source/flowing；`ClientLiquidEntitySupport.waterSurface` 仅 `cell.water()` 为 true 时给实体水表面（NeoForge `WATER_TYPE`），`surface` 给自定义液体表面。 |
| 客户端文字/图例 | `LiquidLayerTooltip`（`:13-60`）、`LiquidLayerChips`、`SubstanceView`、`BindingTooltip`（`:83-161,186-194,315-390`）、`SubstanceDetailsScreen`（`:42-108`）、`ClientSegmentBar`、`SegmentLegend`、`PartNames`、`TooltipComponents` | 物品栈/样本的 `ContentCell` 经 `LiquidLayerTooltip.of(ElementTable, ContentCell)` 计算层：单物种层标签为 `formula`，多物种层标签改为本地化 `elesora.tooltip.liquid.layer_species`（`%s species`/`%s 种`）；空/零体积返回空 chips。`of(LiquidFieldPayload.Cell)` 由高度归一化只给颜色片段，标签为空（payload 无物种身份，不伪造名称）。`LiquidLayerChips` 通过 `ClientSegmentBar`/`SegmentLegend` 绘制，最多 2 行、`MAX_WIDTH=132`、按字体宽度截断省略；`BindingTooltip` 公式/元素/相态/质量/体积/温度行使用语言键，Shift 才展开详情；`SubstanceDetailsScreen` 只读显示标题/组成/内容物/形式。未知值使用 `?`（`SubstanceText.unknown`）或省略/不发送，不显示为 0。 |

## 2. 原版 1.21.1 水渲染对照（静态）

原版 `net/minecraft/client/renderer/block/LiquidBlockRenderer.java`（local NeoForge 1.21.1 源码 jar）：

| 项目 | 原版 1.21.1 调用/事实 | 本项目当前实现/差异 |
|---|---|---|
| 精灵 | `setupSprites()` 用 `BlockModelShaper`/`ModelBakery` 的 water/lava still/flow + `waterOverlay`，经 NeoForge `FluidSpriteCache.getFluidSprites`；`tesselate` 根据 flow/slope 选 still/flow/overlay 并做 UV 收缩/旋转（`:35-41,87-89,160-196,279-304`） | `LiquidFieldRenderer` 只缓存单个 `elesora:block/fluid_still_cool` 精灵（`STILL`），所有液体/层共用同一方块图集 sprite，无 flow/overlay/slope UV 旋转，无流体自定义 sprite 缓存；`LiquidFieldRenderer` 不随资源重载重置 `sprite` 静态缓存（静态缺口）。 |
| 水 biome tint | 通过 `IClientFluidTypeExtensions.of(fluidState).getTintColor(fluidState,level,pos)`（原版/NeoForge 水类型返回 biome 水色，`BiomeColors.WATER_COLOR_RESOLVER` → `Biome.getWaterColor`）；alpha 从 tint 高字节取（水为 1.0） | **修正后** `waterTint(level,pos,fallback,water)` 仅当 `water=true` 时调用 `BiomeColors.getAverageWaterColor`，biome<0 回退 `FluidRules.anchor("neutral").tint()`；`drawNatural` 固定 `water=true`；field cell 使用 payload 的 `cell.water()` 显式布尔（不再以 tint 数值推断水身份）。非水液体始终用 payload/layer tint；颜色不反推组成/身份。此前数值相等判定会让非水液体在 tint 恰等于 neutral 时误用 biome 色，也可能让纯水 field cell（derived tint 不等于 neutral 时）拿不到 biome 色。 |
| 透明度 | 原版 `alpha` 来自流体 tint 高字节（水 1.0），由 `RenderType` 处理混合；`tesselate` 用同一 alpha 传所有顶点 | 本项目 `LiquidFieldRenderer` 对 contained/free/natural 分别写死 `alpha=0.55/0.75/0.78`，`shell` 上限 0.32，`ring` 额外 +0.2；与 vanilla water alpha 1.0 不同，可能更透明/更薄；未做客户端对照。 |
| 光照 | `getLightColor(level,pos)` 取 `pos` 与 `pos.above()` 的天空/方块光逐通道最大值（`:394-401`）；`level.getShade(Direction,true)` 做方向明暗（`:115-118`）；顶面/侧面/底面分别使用不同 shade | 本项目用 `LevelRenderer.getLightColor(level,pos)` 单点光（不含 `above` 最大值），无 `getShade`；侧面固定 `SIDE_SHADE=0.8`，`emit` 用静态 `light` 字段与 `OverlayTexture.NO_OVERLAY`；**修正后 `drawNatural` 每个位置先设置 `light = LevelRenderer.getLightColor(level,pos)`**，避免自然水浸 void 复用上格/默认 `FULL_BRIGHT` 光照。仍为单点光/固定侧阴影，未达原版方向 shade 合同。 |
| 面/高度/邻接 | 原版按相邻同流体高度加权平均 `calculateAverageHeight`/`getHeight`（`:120-139,310-339,366-373`），按 `shouldRenderFace`/邻居覆盖/面遮蔽判断（`:48-83,110-113,146-150,276-305`），顶面 `0.8888889`（`MAX_FLUID_HEIGHT`），有上下/侧面/overlay 及背面顶面条件 | 本项目自定义 `voidBoxes`（16³ 网格补集，`LiquidFieldRenderer.complement`）、`WATER_SURFACE=LiquidVolume.LEVELS/(LEVELS+1)`（静态推导 8/9，见 `drawNatural`/contained 的 `surfaceY`）、`freeLiquid` 直接按层高画 boxes；contained 用 `voidMinY..voidMaxY` 分摊并按 `fill` 缩放；无邻接高度平均、无 vanilla 面遮蔽/邻居同流体 culling、无 flow 纹理。`freeLiquid` 逐层 `top=min(1,bottom+layer.height)`；contained `surfaceY=min(voidMaxY,WATER_SURFACE)` 对水浸方块按固定 8/9 截顶；`waterBox` 以 `covered` 检查自身 shape/voids 覆盖侧面/顶面，`box` 总是画顶+4 侧（不画底）。 |
| 原版水渲染取消 | 原版自身渲染流体方块/水浸水 | 本项目 `LiquidBlockRendererMixin` 只在 `LiquidFieldState.has(pos)` 或 `NaturalWaterlogged.has(pos)` 且方块不是自有 `SubstanceLiquidBlock` 时取消原版 `tesselate`；自有方块保留原版渲染器；`LevelLiquidClientProjectionMixin` 只对 `LiquidBlock`（非 Substance）且存在 payload cell 投影流体状态。静态上两者互补，但 mixin 签名/运行效果未在本轮验证（N02 已记录 mixin 审查待运行）。 |

**结论边界**：对照仅说明原版调用和当前实现的静态差异；没有可用客户端画面/日志，不能声称“普通水、含水楼梯、光照/透明/颜色已与原版一致”。不从颜色推断物质身份，不把静态差异当作渲染验收通过。

## 3. 中文/本地化审计

- **JSON 与键一致性**：`en_us.json`/`zh_cn.json` 均合法 JSON；修正前 148 键、修正后各 149 键；无缺键/多键；`%s/%d/%f` 占位符逐键匹配（脚本核对，无 mismatch）；无控制字符/替换字符；相同译文的键（`ESC 关闭`、`化合物`、`物质`、`容器`）是不同语境共用同一词，非重复标签或漏键。
- **液体/仪表/相态相关键**：`elesora.tooltip.layers`（层数）、`elesora.tooltip.temperature`、`elesora.tooltip.volume`、`elesora.tooltip.content.*`、`elesora.phase.*`、`elesora.form.*`、`elesora.ponder.layered_liquids.*`、`elesora.ponder.sample_*`、仪表键与 G-E07 describe 键均存在且参数数量一致；`elesora.form.rod` 中英文存在。
- **硬编码英文与修正**：
  - `LiquidLayerTooltip.label` 原对多物种层返回 `layer.species().size() + " species"`（英文硬编码，进入 `LiquidLayerChips` 图例，经 `ClientSegmentBar`/`SegmentLegend` 显示）；本轮改为 `Component.translatable("elesora.tooltip.liquid.layer_species", n).getString()`，并新增中英文键：en_us `"%s species"`、zh_cn `"%s 种"`。单物种层仍显示化学式（语言中立）；空层/零体积返回空；payload 层标签仍为空（无物种身份数据，保持未知/省略）。
  - `PartNames.label` 对含 `:` 的注册名用物品/方块/流体显示名，对未知 role 仅替换下划线；`SegmentLabels.percent` 只有数字/`%`；`SubstanceText.unknown` 为 `?`；`BindingTooltip`/`SubstanceDetailsScreen` 使用语言键，未知值不显示 0。
- **紧凑排版/截断**：`ClientSegmentBar` 宽度 `Math.max(1, min(132, guiScaledWidth - 16))`，`SegmentLegend.arrange` 最多 `MAX_ROWS=2`、按 `Font.width` 用省略号截断并显示 `+N` 隐藏数；`BindingTooltip` 质量/体积可用宽度 `min(156, guiScaledWidth - 24)` 不足时拆行；`fitIngredientLine`/`contentLines` 截断长文本/公式；`SubstanceDetailsScreen` 显示最多 5 个 ingredient/content 条目。窄屏下实际中文字体宽度、行距、省略号与 tooltip 行高未运行验证。
- **未知值/真实数据**：`LiquidFieldPayload.water` 是唯一显式水身份提示，仅精确 neutral 单物种水 anchor 为 true；但实际 `waterTint` 在修正前通过颜色相等推断，属明确只读错误；修正后水 biome tint 依赖 `water` 布尔，未知/混合物不减为“水”。`LiquidFieldManager` 对空内容/无表/未加载/无 payload 的情况不伪造读数；`LiquidLayerTooltip.of(payload)` 不猜物种；`ClientLiquidEntitySupport.waterSurface` 也仅在 `cell.water()` 时把实体标记为原版水表面。

## 4. 本轮修改与验证证据

| 文件 | 修改 | 依据与边界 |
|---|---|---|
| `src/main/java/com/agsl/elesora/presentation/client/LiquidFieldRenderer.java` | `waterTint(level,pos,fallback)` → `waterTint(level,pos,fallback,water)`；contained/free 调用传 `cell.water()`，`drawNatural` 传 `true`；`waterTint` 仅在 `water==true` 时读 `BiomeColors.getAverageWaterColor`，否则返回 fallback；`drawNatural` 在 contained 检查后设置 `light=LevelRenderer.getLightColor(level,pos)` | 修正“用颜色值推断水身份”和自然水浸 void 未按位置刷新光照；全部为客户端只读显示路径，不写 payload/库存/方块状态，不改协议/网络。未做客户端画面验证。 |
| `src/main/java/com/agsl/elesora/presentation/client/LiquidLayerTooltip.java` | 多物种层标签改用 `Component.translatable("elesora.tooltip.liquid.layer_species", count).getString()`；导入 `Component` | 修正中文显示中的硬编码英文 `"N species"`；单物种 formula 与空标签行为保持。 |
| `src/main/resources/assets/elesora/lang/en_us.json`、`zh_cn.json` | 新增 `elesora.tooltip.liquid.layer_species`：`"%s species"` / `"%s 种"` | 键/占位符检查通过；不改变既有键。 |

- 验证命令：`.\gradlew.bat compileJava --offline --console=plain` → `BUILD SUCCESSFUL in 8s`（仅编译通过；未运行单测/GameTest/smoke/客户端；不证明 mixin 生效或外观正确）。
- 未改动：`LiquidFieldPayload` 协议字段、服务端同步、`LiquidFieldState` 数据模型、`LiquidBlockRendererMixin`、`LevelLiquidClientProjectionMixin`、`NaturalWaterlogged` 扫描、库存/蒸发/网络。静态测试引用（未运行）：`LiquidFieldStateTest`、`LiquidFieldComplementsTest`、`LiquidFieldRendererSourceTest`（所检查的源码字符串仍保留）、`LiquidLayerTooltipTest`、`LiquidFieldSyncTest`、`LiquidFieldTickerSyncTest`、`RefactorVisualTextTest`。

## 5. 待人工观察 / 待执行验收（本轮均未运行）

统一记录：`run_id | commit | 客户端版本/资源包/语言/GPU/窗口尺寸/GUI scale | 维度/坐标/方块状态/载荷 cell（volume/tint/layers/water） | 改前/改后截图或日志 | 原版对照位置 | 观察项 | 结论`。以下均在复制世界，由用户解除暂停后执行。

1. **普通水**：自然水域/河流/沼泽/暖水/冻洋/洞穴/夜雨等不同 biome 与光照；对照原版同位置水面颜色（biome tint）、透明度、顶面高度 8/9、侧面遮罩；确认水 field cell（`water=true`）使用 biome 色、非水液体即使 tint 恰为 neutral 色也不使用 biome 色；记录 `LiquidFieldRenderer` 自定义 `fluid_still_cool` 与原版水纹理差异、固定 alpha 0.55/0.75 与 vanilla 1.0 差异、单点光 vs 原版 pos/above 最大光与方向 shade 差异；不凭颜色反推身份。
2. **含水楼梯/台阶/自然水浸空腔**：放置自然水浸与项目液场水浸楼梯/台阶/墙等，观察 `NaturalWaterlogged` + `drawNatural` 与 contained void 的分面、顶面/侧面、内部空腔、边角、光照（夜间/遮蔽处/洞穴）与 alpha；验证修正后的 `drawNatural` 每格光照是否随位置变化；检查 `NaturalWaterlogged` 半径 16/512 限制、仅 20 tick 更新、`LiquidBlockRendererMixin` 是否准确取消原版整块水且不影响自有 `SubstanceLiquidBlock`；记录水浸方块 `WATERLOGGED` 与 payload/自然水双路径重叠或闪烁。
3. **不同液面高度/多层/未知**：空、低（约 10%）、半（50%）、高（90%）、满 100% 的 free field cell，以及部分填充的容器/水浸方块；多层不混溶液体（2/3/4+ 层，超过 `LIQUID_LAYER_BUDGET` 的截断）、界面 rim（最多 4 条）、meniscus、`LiquidLayerTooltip.of(payload)` 空标签、未知/空表 tint 0xB8C6D9、零体积/空 cell 的情况；检查高度、侧影、top offset/FILM、是否溢出格边界、是否与邻格液面断层/闪烁；对照原版邻接高度平滑。
4. **中文/窄屏/样式**：中文客户端下打开普通水/样本/多层样品 tooltip 与 `SubstanceDetailsScreen`，检查 `elesora.tooltip.liquid.layer_species` 显示 `N 种`、其他液体键无缺字/原始 key；GUI scale 与窗口宽度窄至 320/240/160 逻辑像素，检查 `ClientSegmentBar` 132 宽/2 行/`+N`、`BindingTooltip` 156/`guiWidth-24` 拆行、长公式/长物种名截断、中文行高/省略号、无重叠/溢出/重复标签；检查 Shift 展开/关闭与 logout 清理（`LiquidFieldState.clear`/`NaturalWaterlogged.clear`）。
5. **资源/生命周期/多人**：`/reload`/资源包更换后 `LiquidFieldRenderer.sprite` 静态缓存是否仍指向旧图集（静态风险，未改）；维度切换/重连后 `LiquidFieldState`/`NaturalWaterlogged` 是否残留（当前仅 logout 清理）；`LiquidFieldState.accept` 仅对新增/删除位置标脏、同位置 volume/tint/layer 内容变化不标脏是否导致原版水/方块渲染残留；多人时每玩家 64 格 payload 内同步/离开范围清除；`ClientLiquidEntitySupport` 水/自定义液体表面与游泳/船（N02/L11/L12 待运行）联动。记录截图/日志，不把编译/静态对照当作客户端通过。

## 6. 剩余静态风险（未改）

1. **渲染与原版差距**：自定义 `STILL` 精灵、无 flow/overlay/邻接高度/方向 shade、固定 alphas、单点光（`above` 最大光未取）、`OverlayTexture.NO_OVERLAY`、`RenderSystem.disableCull`/translucent 排序、无面/邻接遮蔽；属只读视觉/兼容性差距，是否修需客户端观察与设计决定，不能仅凭本审计宣称原版质感一致。
2. **`sprite` 缓存未随资源重载重置**：`LiquidFieldRenderer.sprite` 为静态字段，资源包/图集 reload 后可能保持旧 sprite；需要客户端资源重载验证，修复应接 reload 事件或每次用当前图集解析（本轮未改，避免引入未测试生命周期逻辑）。
3. **`LiquidFieldState.clear` 未标脏 section**：`accept` 仅对新增/删除位置 `setSectionDirtyWithNeighbors`，清除静态状态（登出）及内容更新时未全量标脏；`LiquidFieldRenderer` 每帧用新 payload 重画，但原版方块/流体网格可能滞后；需客户端验证，不擅自扩展协议。
4. **`NaturalWaterlogged` 性能/覆盖**：客户端每 20 tick 扫描 `33³=35937` 格（最多 512 个结果）且 `has` 线性查找；仅扫描玩家周围半径 16，超范围/未加载无语义；只处理 `WATERLOGGED=true` 的 `containedVoid`，不处理部分 `ContentField` 载荷的未知组成；属只读近似，未改。
5. **未知/无量纲要**：`LiquidFieldPayload` 的 `Layer` 不含物种身份/公式/温度，`LiquidLayerTooltip.of(payload)` 只能显示空标签片段（不伪造）；`water` 仅精确 neutral 单物种水 composition 为 true，混合水/其他 anchor 不标为水；`tint` 是元素色调视图，不等于物质身份，不能据此做任何库存/判断逻辑。`LiquidFieldState.accept`/payload 无版本校验/数量上限（服务端按玩家裁剪），协议兼容性待多人验证。
