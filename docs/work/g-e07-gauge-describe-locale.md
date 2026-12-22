# 普通模型任务：G-E07 仪表右键描述本地化（2026-12-22）

状态：已修改只读显示层，并通过允许的 `compileJava`；按 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 与 `docs/GAS-EMERGENCE-HANDOFF.md` 当前暂停测试/游戏，未运行单测、GameTest、smoke 或客户端。基线 `HEAD 3b5d555`。

## 任务依据

`docs/GAS-EMERGENCE-HANDOFF.md` G-E07（依赖 G-E02）：针对已有只读仪表修一处错字、单位标签、溢出或多语言参数；仅改对应客户端/语言资源，不改变红石或库存，不显示不存在的精确度，窄屏及游戏效果待人工验证。

上一轮 `docs/work/g-e02-g-e16-gauge-audit.md` §4 已静态确认：`PressureGaugeBlockEntity.describe()` 与 `ThermometerBlockEntity.describe()` 使用 `Component.literal` 硬编码英文，中文客户端右键 `GaugeBlock.useWithoutItem` 的 `player.displayClientMessage(...)` 仍显示英文；其余仪表 label/value/details 已使用 `Component.translatable`。

## 修改

1. `src/main/java/com/agsl/elesora/materialize/device/PressureGaugeBlockEntity.java`
   - `describe()` 从 `Component.literal(String.format(Locale.ROOT, "pressure %.2f  (tier %s)", reading, tierText()))` 改为：
     `Component.translatable("elesora.gauge.describe.pressure", String.format(Locale.ROOT, "%.2f", reading), tierText())`
   - 数值格式仍为 `%.2f`、档位仍为 `tierText()`；未改读取、同步、范围或 NBT。
2. `src/main/java/com/agsl/elesora/materialize/device/ThermometerBlockEntity.java`
   - `describe()` 改为 `Component.translatable("elesora.gauge.describe.temperature", String.format(Locale.ROOT, "%.1f", reading), tierText())`
   - 数值格式仍为 `%.1f K`；未改读取、同步、范围或 NBT。
3. `src/main/resources/assets/elesora/lang/en_us.json` / `zh_cn.json`
   - 新增 `elesora.gauge.describe.pressure`：英文 `pressure %s  (tier %s)`、中文 `压力 %s（档位 %s）`；
   - 新增 `elesora.gauge.describe.temperature`：英文 `temperature %s K  (tier %s)`、中文 `温度 %s K（档位 %s）`。
   - 英文模板拼回后的字符串与修改前 `describe()` 完全一致（含两个空格和 `(tier n/5)`）。

## 验证证据（仅编译/静态）

```
.\gradlew.bat compileJava --console=plain
EXIT=0
BUILD SUCCESSFUL in 7s
```

语言静态核对（Python 读取 `en_us.json`/`zh_cn.json`）：

```
en 148 zh 148
only_en []
only_zh []
token_diffs []
elesora.gauge.describe.pressure    en= "pressure %s  (tier %s)"    zh= "压力 %s（档位 %s）"
elesora.gauge.describe.temperature en= "temperature %s K  (tier %s)" zh= "温度 %s K（档位 %s）"
```

- 本次只改显示字符串与语言资源，未触碰方块状态、tick、红石、库存、胶囊/气体账本或客户端 hover 布局。
- 旧 `H1WbGaugeObservationGameTests` 英文环境下的 `describe()` 期望因英文模板逐字符等价而保持相同输出；中文实际显示、右键聊天与日志环境仍待用户授权后人工验证。

## 未覆盖/风险

- 未运行任何测试或客户端，未截图；中文实际字体宽度、右键聊天换行及窄屏布局未验证。
- 压力单位、`%.2f` 与 hover `%.4g` 精度统一、无数据/未加载时 `describe()` 显示 0 而非未知等问题仍留在 `docs/work/g-e02-g-e16-gauge-audit.md` §5，依赖 H-G1/G-E16 合同后再处理；本次未擅自改变精度或语义。
