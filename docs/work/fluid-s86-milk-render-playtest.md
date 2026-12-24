# 流体 MVP 回归：牛奶、熔岩、气体、远距同步与含水形状（2026-12-24）

## 牛奶与奶桶
- `fluid.json` 的 `milk` anchor 改为 `elesora:milk_bucket`，`tint` 按要求设为白色 `0xFFFFFF`；`LiquidViewBuilder` 对非 neutral/hot anchor 统一使用 anchor tint（cell 与 layer 同步白色）。
- 新增自注册物品 `elesora:milk_bucket`（`MilkBucketItem`，craft remainder 为 `minecraft:bucket`）；牛挤奶事件改为产出该物品；`container_view/milk_bucket.json`、异常表与 anchor item 均指向 `elesora:milk_bucket`。
- 新增动态物品贴图：`models/item/milk_bucket.json` 使用原版桶底 + 程序生成 `milk_bucket_fluid.png` 遮罩层；`FluidItemTint` 按堆栈内容（anchor/组成）程序化上色内部流体，无内容时回退 milk anchor 白色。
- `milkBucketPoursAndRefillsV1Ledger` 验证倒出/取回守恒、anchorRole=milk 与白色 tint。

## 熔岩与侧面贴图
- 热流体改用原版 `minecraft:block/lava_still` / `lava_flow` 贴图并取消额外橙色乘色。
- 侧面 UV 与 vanilla 流动贴图一致：水平取 0..0.5 sprite span，垂直按 `(1-y)*0.5` 锚定，不再把 32px 流动帧压缩到整面。
- 新增 `FluidTextureRenderTest`：覆盖 hot/cool 贴图选择、白色热色、顶/侧面轴映射、侧面半 span UV 缩放、边界裁剪、打包贴图尺寸与动画元数据。
- 探针新增 `fluid_playtest_lava_side.png` 近景机位。

## 气体不再遮挡液体、远处液体可见
- 删除 `FieldState.renderGas()` 重复粒子发射（与 GasRenderPayload 体积渲染叠加成“蒙版”）；气体只保留体积 billboard 路径。
- 气体 billboard 移至 `AFTER_PARTICLES`、`entityTranslucentEmissive` 不写深度、尺寸与 alpha 上限下调（alpha 上限 0.28，haze 上限 0.12）。
- 移除 `GasFog.fog()` 对远处雾平面的强制收缩，仅保留轻微雾色混合。
- `FluidServerRuntime.syncViews` 同步半径改为按服务器视距 64..256 格（垂直 32..128），玩家跨区块立即重发；`LiquidFieldRenderer` 剔除距离提高到 256。
- 探针新增 `fluid_playtest_gas.png`（水槽上方气体与天空对比）与 `fluid_playtest_far.png`（70 格外独立水槽，payload `far=vol=1.0` 且可见）。

## 含水不完整方块（栅栏/含水槽）
- 修复 `LiquidFieldRenderer.hiddenByNeighbor`：先判断邻居是否存在液体 cell，再判断方块 solidRender，避免含水栅栏/水槽相邻面被渲染成内部 4 侧面与分界线。
- 含水形状（`contained`）不再绘制 `shell()` 湿膜，消除栅栏柱内部重合的 4 个半透明面。
- 含水形状顶面高度与自由水统一封顶 `WATER_SURFACE + FILM`；自由水 `waterTop`/`neighborTop` 按邻居容量归一化水位（如栅栏 0.9375 容量按满槽水位计算），消除栅栏水槽内部接缝/台阶线。
- 探针新增 `fence_pool` 夹具（3x3 水槽中心含水栅栏 + 玻璃围栏）：`fluid_playtest_fence_pool_top.png` / `fluid_playtest_fence_pool_side.png`；客户端 payload 为 `fencePool=vol=0.9375` 与相邻 `fencePoolEast=vol=1.0`，水面高度一致。
- 新增 GameTest `waterloggedFenceDrainsSidewaysToAirAndConserves` 验证含水栅栏向空气邻格流出且总量守恒。
- 语义修正：原版 `minecraft:oak_fence_gate` 没有 `WATERLOGGED` 属性（不是可含水方块），探针矩阵 `fence_gate=0.0/false` 属正确行为；新增 `vanillaFenceGateIsNotWaterloggableInLedger` 锁定该语义。`glass_pane` 邻水夹具的缝隙来自原版玻璃板中置模型，非液体账本泄漏。

## 验证
- 目标单测：`FluidTextureRenderTest`、`LiquidFlowSystemTest`、`H1WbRemainderPartsTest` 全部通过。
- 完整 GameTest：`284 GAME TESTS COMPLETE`，`serial_fluidV1Compat:0 (21 tests)` 全部通过；仅剩 2 个已知无关失败：`inorganicDropUsesTraceWithoutFabricatingAnOrgan`（主树并行 binding 范围基线）与随机失败的 `wheatPlantingGrowthAndHarvestMatchVanillaWithoutBreeding`（不在流体范围，前轮通过）。
- 干净 `playtestfix` 客户端探针：`runClient exit=0`，全部 `fluid_playtest_*.png` 写出；日志 `build/s86-client12.log`；截图与日志已归档到主树 `run/screenshots`、`run/logs`（`fluid-v1-s86-playtest-scene.log`、`fluid-v1-s86-gametest.log`）。
- 未覆盖：真实玩家实机手感/长时间运行仍需复测；含水形状非满槽时的精细流出表现与玻璃板模型观感仍可继续打磨。
