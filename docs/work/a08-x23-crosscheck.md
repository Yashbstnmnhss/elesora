# A08 · 复核 BUGS X23（液体面频闪/z-fighting 源码约束）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD fb695ff` 干净 worktree（不含主目录未提交液体改动）。

## X23 原文要点（`docs/BUGS.md:177`）

已修复 2026-12-15：`LiquidFieldRenderer.quad` 只发射一次正向顶点（删除镜像反向 `emit`）；`box` 使用 `SURFACE_OFFSET = 0.006` 统一抬高顶面并将侧面顶/底同步；新增 `LiquidFieldRendererSourceTest.quadsAreEmittedOnceWithOffsetSurface`；客户端 auto-demo 截图作为视觉证据。

## 本次证据

- `LiquidFieldRenderer.java:45`：`private static final double SURFACE_OFFSET = 0.006;`。
- 偏移已用于顶面与侧面：`:308`（`high + Math.min(SURFACE_OFFSET, (high - low) * 0.25)`）、`:454`（`double offset = Math.min(SURFACE_OFFSET, height * 0.25);`）。
- 单测 `src/test/java/com/agsl/elesora/presentation/client/LiquidFieldRendererSourceTest.java` 存在；窄跑（`x23-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.presentation.client.LiquidFieldRendererSourceTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 8s
TEST-...LiquidFieldRendererSourceTest.xml: tests=2 failures=0 errors=0
```

- 渲染/客户端 auto-demo 本轮未运行（按 A06/D8 记录，客户端需要隔离世界与人工观察；X23 的截图证据为 2026-12-15 历史记录，仅能说明当时画面，不替代本轮画面验证）。

## 结论

X23 的源码约束仍成立且可复验（单次发射源码测试 2/2 通过、`SURFACE_OFFSET = 0.006` 及顶面/侧面应用仍在）；**未发现新缺陷**。渲染行为/画面本轮未验证，不宣称已通过。

## 覆盖

scope `a08-x23`：X23 行、`LiquidFieldRenderer.java`、`LiquidFieldRendererSourceTest.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
