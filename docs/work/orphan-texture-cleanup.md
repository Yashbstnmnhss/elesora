# H10 清理：两张无引用贴图

状态：已完成（删除 + 资源审计复验）。基线 `903c4de`。

## 发现

`mc-ai-coding.audit_resources`（`resourceRoot=src/main/resources/assets/elesora`，modId `elesora`）报告 11 张孤儿贴图。逐一手工核对动态引用后：

| 贴图 | 判定 | 证据 |
|---|---|---|
| `gui/book.png` | 使用中 | `ElebookScreen.java:41` |
| `gui/phase/{solid,liquid,gas,plasam}.png` | 使用中 | `ElebookScreen.java:43-49`（文件名 `plasam` 与代码一致） |
| `gui/property/{pressure,temperature}.png` | 使用中 | `GaugeHover.java:132` 用 `gauge.icon()` 拼路径；`PressureGaugeBlockEntity:57` 返回 `pressure`、`ThermometerBlockEntity:56` 返回 `temperature` |
| `block/fluid_still_hot.png`、`block/fluid_flow_hot.png` | 使用中 | `LiquidClientExtensions.java:30-32` 动态构造 |
| `block/fluid_top_hot.png`、`block/fluid_top_cool.png` | **无任何引用** | 全仓 grep 零命中；资源审计也列为孤儿 |

## 操作

```
git rm src/main/resources/assets/elesora/textures/block/fluid_top_hot.png
git rm src/main/resources/assets/elesora/textures/block/fluid_top_cool.png
```

## 验证

- 删除后重新运行 `audit_resources`：扫描 159 个文件，孤儿列表不再包含这两项（其余均为上表的动态引用假阳性）。
- `.\gradlew.bat processResources --offline --no-build-cache` → BUILD SUCCESSFUL。

## 边界

- 未运行 GameTest：这是纯资源删除，不改变任何运行期行为或身份。
- 外部资源包是否曾覆盖/依赖这两张贴图无法从仓库证明；但覆盖不需要原文件存在，旧存档也不引用贴图。
- 剩余孤儿项不是缺陷，是审计工具无法解析字符串拼接造成的假阳性；未据此删除。
