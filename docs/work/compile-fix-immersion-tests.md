# 编译修复：浸没测试迁移到 FluidType/mixin 路径

状态：只修到编译通过；按用户要求未运行测试/GameTest。

## 问题

`LiquidImmersion.java` 已在工作树中被并行改动删除，并用 `SubstanceFluidType`、`EntityLiquidMixin` 与 `LiquidEntitySupport` 取代；两个测试仍直接调用 `LiquidImmersion.tick(player)`，导致 `compileTestJava` 4 个错误：

- `LiquidGameTests.java:517,525`（`ledgerLiquidDrainsAir`）
- `LiquidPlaceBreakGameTests.java:192,200`（`immersionRespectsCanDrownRule`）

## 修改（仅测试，不动生产代码）

- `LiquidGameTests.ledgerLiquidDrainsAir`：用 `player.baseTick()` 驱动真实的流体高度/眼液/呼吸路径（`EntityLiquidMixin` 注入 + `CommonHooks.onLivingBreathe`），断言空气值下降、`getEyeInFluidType()==SUBSTANCE_TYPE`；再用 `setSprinting(true)` + `updateFluidHeightAndDoFluidPushing()` + `updateSwimming()` 断言 `isSwimming()`。
- `LiquidPlaceBreakGameTests.immersionRespectsCanDrownRule`：同样改为 `baseTick()` 驱动；在 `can_drown=false` 下断言空气不降、`canDrownInFluidType(SUBSTANCE_TYPE)==false`，并且游泳规则仍生效。

## 验证

- `.\\gradlew.bat compileTestJava --offline --console=plain` → `BUILD SUCCESSFUL`。
- 未执行单测、GameTest、smoke 或客户端（遵守用户暂不运行测试的要求）。因此上述断言在真实 GameTestServer 中的表现仍待运行验证，尤其是 `player.baseTick()` 在 mock player 上触发 NeoForge 呼吸路径的结果。
