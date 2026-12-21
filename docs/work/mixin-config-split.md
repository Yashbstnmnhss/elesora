# mixin 配置拆分修复启动崩溃

状态：已修改并编译/资源生成通过；未重新启动客户端（待用户运行验证）。

## 崩溃

`com.agsl.elesora.Elesora is in a defined mixin package com.agsl.elesora.* owned by elesora.mixins.json and cannot be referenced directly`

原因：`elesora.mixins.json` 的 `package` 被设为 `com.agsl.elesora`，而服务端 mixin 类位于 `com.agsl.elesora.materialize.liquid.mixin`、客户端 mixin 类位于 `com.agsl.elesora.presentation.client.mixin`，无法在同一个 mixin 包下同时声明两者；整个 `com.agsl.elesora` 包因此被 Sponge Mixin 视作 mixin 包。

## 修复

- `src/main/resources/elesora.mixins.json`：`package` 改为 `com.agsl.elesora.materialize.liquid.mixin`，`mixins` 保留 5 个通用 mixin（`WaterloggedFluidMixin`、`BoatLiquidMixin`、`EntityLiquidMixin`、`LevelLiquidProjectionMixin`、`NativeLiquidPickupMixin`）。
- 新增 `src/main/resources/elesora.client.mixins.json`：`package` 为 `com.agsl.elesora.presentation.client.mixin`，`client` 列 4 个客户端 mixin（`LiquidBlockRendererMixin`、`BoatLiquidClientMixin`、`EntityLiquidClientMixin`、`LevelLiquidClientProjectionMixin`）。
- `src/main/templates/META-INF/neoforge.mods.toml`：增加 `[[mixins]] config="${mod_id}.client.mixins.json"`（与原 `elesora.mixins.json`、`elesora.inventory_guard.mixins.json` 并列）。

## 验证

- `.\gradlew.bat processResources --offline --console=plain` → `BUILD SUCCESSFUL`；生成的 `build/resources/main/META-INF/neoforge.mods.toml` 含三条 mixin 配置。
- `.\gradlew.bat compileJava --offline --console=plain` → `BUILD SUCCESSFUL`。
- 未运行客户端/GameTest；实际启动是否仍有其他 mixin 注入错误需用户重跑确认。
