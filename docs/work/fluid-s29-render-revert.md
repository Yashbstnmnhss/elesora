# 流体系统 v1 · S29 回退 S28 渲染改动与创造模式水桶保留（2026-12-23）

- 回退 `LiquidFieldRenderer` 的 S28 侧面遮挡剔除与 UV 裁剪：用户实测出现“水 quad 巨大裂缝”和侧面贴图更奇怪；恢复 S27 的自由水侧面绘制与完整贴图 UV，仅保留单层水不画 rim ring。
- `FluidBucketCompat.pour`：创造模式不再把手里的水桶替换成空桶（保留水桶不消耗），同时仍完成放置/守恒提交。
- `WorldgenWaterInitializer` 跳过纯 source 水的性能优化保留（用户反馈退出不再卡死）。
- 验证：`compileJava/compileTestJava` 通过；`LiquidFlowSystemTest`、`LiquidFieldRendererSourceTest` 通过。
- 待复测：水桶放置后水立即消失若仍存在，需要抓客户端/服务端日志与具体点位继续定位；巨大裂缝与侧面贴图本轮已回退。
