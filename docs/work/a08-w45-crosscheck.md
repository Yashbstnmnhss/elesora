# A08 · 复核 BUGS W45（海绵/倾倒统一质量份额）2026-12-21

状态：只读复核 + 窄单测，未改代码。基线 `HEAD 7e86ca1` 干净 worktree（不含主目录未提交液体改动）。

## W45 原文（`docs/BUGS.md:245`）

旧 W34：海绵吸收/样品瓶倾倒按摩尔份额分体积，而 `spill`/`mix`/`spread` 用 `LiquidLayers.volumeShare`（质量份额）。修复：两条路径均改走质量份额 owner，不再写死 `entry.getValue()/total`。证据：`SpongeContent.java:absorb`、`LiquidFieldManager.java:insert`、`LiquidLayers.java:volumeShare/volumeShares`、`LiquidConservationTest.massShareSplitConservesVolumeAndMoles`、`LiquidConservationFixGameTests.spongeAbsorptionFollowsTheMassShareOwner`。

## 本次证据

- `LiquidLayers.volumeShares`/`volumeShare`（`LiquidLayers.java:173,189-190`）仍是质量份额 owner。
- `LiquidFieldManager.insert` 使用 `LiquidLayers.volumeShares(table, cell)`（`LiquidFieldManager.java:165`）；同文件 `:277`、`:426` 也走 `volumeShare(table, cell, species)`，未发现 `entry.getValue()/total` 的摩尔份额写法。
- `SpongeContent.absorb` 使用 `LiquidLayers.volumeShares(ElementTableHolder.get(), taken)`（`SpongeContent.java:59`）。
- 验证点仍存在：`LiquidConservationTest.java:17 massShareSplitConservesVolumeAndMoles`、`LiquidConservationFixGameTests.java:202 spongeAbsorptionFollowsTheMassShareOwner`。W45 提到的既有单测名 `LiquidLayersTest.transferVolumesFollowTheSameMassSharesAsLayers` 当前源码中找不到（名字漂移/已改名，属文档细节）。
- 窄单测（`w45-test.log`）：

```
.\gradlew.bat test --tests "com.agsl.elesora.materialize.liquid.LiquidConservationTest" --tests "com.agsl.elesora.materialize.liquid.LiquidLayersTest" --console=plain
EXIT=0  BUILD SUCCESSFUL in 9s
LiquidConservationTest.xml: tests=2 failures=0 errors=0
LiquidLayersTest.xml: tests=7 failures=0 errors=0
```

（`LiquidConservationFixGameTests` 为 GameTest，本轮未运行。）

## 结论

W45 修复结论仍成立且可复验：海绵/insert 均使用 `LiquidLayers.volumeShares` 质量份额 owner，未发现摩尔份额残留；单测 9/9 通过。**未发现新缺陷**；仅引用的一个旧单测名当前不存在（文档漂移）。

## 覆盖

scope `a08-w45`：W45 行、`LiquidLayers.java`、`LiquidFieldManager.java`、`SpongeContent.java`、`LiquidConservationTest.java`、`LiquidLayersTest.java`、`LiquidConservationFixGameTests.java`，由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记。
