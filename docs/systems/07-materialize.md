# 07 · Materialize · 气体（第一版）

> 状态：**已实现 v1**（基础气体 + 独特物理）。
> 代码：`com.agsl.elesora.materialize.gas`（`GasGrid` / `GasGrid.Body`）。

---

## 1. 模型

```
GasGrid
  nodes: 稀疏 1 格节点（amount / temperature / color / density）
  bodies(): 6 邻接连通分量 → GasBody（整体）
```

- **节点是采样，body 是整体**：逻辑与渲染都通过 body 看气团；
- 无全局风；只有扩散、浮力、压力；
- 气体可持久化（质量不因时间删除）。

---

## 2. 物理

| 现象 | 实现 |
|---|---|
| 扩散 | **按组分**各向同性梯度扩散：`gasDiffusionRate`（默认 0.05）× 迁移率 × 温度因子；6 个方向同等对待 |
| 湍流/搅拌 | `gasTurbulence`（默认 0.004）：无浓度差也会把质量搅进邻格，负责"边界横向蠕变" |
| 卷吸 | `gasEntrainment`（默认 0.8）× `|v_y|`：上升/下沉越快，横向卷吸越强，羽流越升越宽 |
| 压力 | `P = amount·T / 300 / volume`；只有 `P > 1` 才产生压力膨胀/平流，低压不再无限稀释 |
| 浮力 | 相对 `gasAtmosphereDensity`（默认 0.5）：低于大气上浮、高于下沉 |
| 浮力稀释 | 有效密度随浓度趋近大气：`(density-0.5)×min(1, amount/0.2)`，稀薄气团自然停止上升 |
| 平流 | 节点速度场：压力梯度 + 浮力驱动，阻尼/限速后按 x/y/z 三个分量搬运质量（不是只沿主轴） |
| 气团 | 连通分量 + **近邻合并**（bbox 间隙 ≤2.5），避免碎成大量 `gas 0.0` body |
| 碰撞 | 满方块/关闭的门是墙；台阶/楼梯/活板门/栅栏/玻璃板等**不完整方块可部分通过**（面覆盖乘积） |
| 密封 | `EnclosureScanner` 三态 + `gasBoundaryVent`（默认 true）；密封区不 vent |
| 逸散/稀疏化 | 未密封气团按暴露面比例流失：`gasBoundaryVentRate`（默认 0.01/面/6）；低于 `gasCriticalAmount`（默认 0.02）加速消散并删除 |
| 混合 | 每个节点保存 `parts: color → 质量`；显示色按质量加权，扩散按组分分别进行 |
| 实体力 | 只在节点压力 >1.6 且存在开放边时施力，限幅 0.015；开通大气不产生整体推力 |
| 温度 | 每 tick 向环境温度松弛 15%；节流时按 `gasThrottleCooling` 降温 |
| 透明度 | `gasRenderAlpha`（0.1–1.0）为基值，实际 alpha 随浓度/密度变化 |

**扩散行为由谁决定**（互不替代，可分别调）：

| 想要的观感 | 调什么 | 机制 |
|---|---|---|
| 气团慢慢摊平、边缘模糊 | `gasDiffusionRate` | 浓度梯度扩散，填满即停 |
| 静止时也在向四周渗 | `gasTurbulence` | 无梯度搅拌 |
| 上升时像蘑菇云一样变宽 | `gasEntrainment` | 与竖直速度成正比 |
| 升得更快/更高 | `gasBuoyancyStrength` | 浮力加速度 |
| 更大范围但更淡 | `gasCriticalAmount` 调低 | 可见体积 ≈ 总质量 / 临界浓度 |
| 消失得更快/更慢 | `gasBoundaryVentRate` | 开放边界流失速率 |
| 爆开更猛（注入口/高压） | `pressureFlow/pressureAccel`（内部常量） | P>1 时各向同性压力流 |
| 上升/下沉的**位移** | `gasBuoyancyStrength` + `gasCriticalAmount` | 浮力给速度，临界浓度决定气团能撑多久继续移动 |

实测（`GasDynamicsTest`，12 秒）：

| 气体 | 密度 | 竖直结果 |
|---|---|---|
| H₂ | 0.035（空气 0.5） | 质心 **+8.7 格**，水平摊开到 ~12 格 |
| CO₂ | 0.759 | 质心 **−6.7 格**，水平摊开到 ~11 格 |

### 调试用气体参考（不是游戏注册表）

`/elesora gas species` 打印下表；`/elesora gas compare` 在玩家前方并排生成
H₂ / N₂ / CO₂ 三列，用于肉眼对比“升 / 悬停 / 沉”。

| id | 分子 | 摩尔质量 | 密度（空气=0.5） | 相对扩散 | 预期行为 |
|---|---|---|---|---|---|
| `hydrogen` | H₂ | 2.02 | 0.035 | 2.0 | 强上升，扩散快，容易从顶部散掉 |
| `methane` | CH₄ | 16.04 | 0.277 | 1.6 | 上升，扩散较快 |
| `ammonia` | NH₃ | 17.03 | 0.294 | 1.4 | 上升，扩散中等 |
| `steam` | H₂O | 18.02 | 0.311 | 1.8 | 上升，扩散很快，冷却后可下沉 |
| `nitrogen` | N₂ | 28.01 | 0.483 | 1.0 | 接近中性：悬停后向四面摊开 |
| `oxygen` | O₂ | 32.00 | 0.552 | 0.9 | 略重，缓慢下沉并摊开 |
| `carbon_dioxide` | CO₂ | 44.01 | 0.759 | 0.7 | 下沉，扩散慢，可在地面成层 |
| `chlorine` | Cl₂ | 70.90 | 1.223 | 0.5 | 明显下沉，贴地堆积 |
| `sulfur_hexafluoride` | SF₆ | 146.06 | 2.521 | 0.3 | 最难扩散，迅速沉底 |

这**只是调试参考**：`GasReference` 不被物理读取，世界里的气体仍由注入时的
`color / density / temperature` 决定，没有新增任何注册表。

没有时间衰减：`particleDecay` 默认 **0**；`gasAtmosphereVent` 默认 **true**（仅未密封气团在开放边界缓慢逸散）。
旧配置键不会再生效：质量衰减现在是 `gasMassDecay`，默认 0。
低于显示阈值只是变淡/隐藏；密封区域不做开放边界流失。

### 已验证的气体实验

| 实验 | 设置 | 断言 |
|---|---|---|
| 真空自由膨胀 | 隔板封住一侧真空，随后移除 | 隔板期气体不穿越；移除后进入真空；质量守恒；温度保持 |
| 节流膨胀 | 隔板只留一个 1 格小孔 | 气体经小孔流到低压侧；质量守恒；`gasThrottleCooling>0` 时下游最低温度更低 |
| 双气平衡 | 红/蓝两种气体隔板分开，随后移除 | 隔板期互不穿越；移除后两侧都出现双方组分；两种质量分别守恒 |

对应测试：`GasExperimentTest`（3 个），`GasFieldTest`（扩散/浮力/碰撞/混合/逸散/电导）。


### 系统规模与“开放系统”近似

```
SEALED  : 扫描内封闭、无逃逸点        → 不 vent，质量守恒
OPEN    : 找到真实逃逸点（门/缺口）   → 开放边界 vent
LARGE   : 超过扫描预算（体积 2048 / 距离 32） → 视为“大型储层”，不 vent
```

`LARGE` 不是“当开放系统删质量”，而是承认超出可精确表示的范围，
用保守策略保留质量；否则截断误差会直接变成质量损失。

---

## 3. 命令

```
/elesora gas <color> [count] [density]
/elesora gas burst <color> [density]
/elesora gas clear
/elesora field debug [radius]     # 开/关持久调试模式
```

- `burst`：32 个高压节点（P 明显高于环境），会快速膨胀并推开附近实体；
- `color`：`red/blue/green/white/purple/cyan/yellow/orange/gray` 或 `#RRGGBB`；
- 默认密度：red 0.2（升）、purple 0.15、cyan 0.30、green 0.35、white 0.5、yellow 0.45、orange 0.6、gray 0.7、blue 0.9（沉）；
- `gas demo` 不再自动开 debug；debug 用 `/elesora field debug` 单独开；
- `density`：0.05–2.0，`0.2` 上升、`0.9` 下沉；
- debug 模式每 0.5 秒刷新：彩色格子 + body 文本
  `gas 12.4 vol 9 P1.32 301K`。

推荐：

```
/elesora gas red 48 0.2
/elesora field debug 8
/elesora gas blue 48 0.9
```

---

## 4. 渲染

- 按 **body** 采样自定义 `GasParticle`（`generic_*` 柔和 sprite、ARGB alpha、浓度定尺度），不再使用药水圈圈粒子；
- 新增 **GasVolumeRenderer**：服务端每 5 tick 同步附近 gas 节点（颜色/alpha/尺寸），客户端用程序生成的径向柔光纹理画相机朝向的 translucent billboard；
- gas haze：雾色/雾距随局部浓度变化（fog shader uniforms）；
- 粒子位置抖动限制在格内，若落入碰撞格则回落到节点中心；尺度上限 0.72，避免越过 debug 框/墙体；
- debug 只保留 **HUD 文本**（屏幕左上角：`gas bodies` + 每个 body 的 `gas/vol/P/K/dens`），不再画世界线框/包围盒；
- 粒子带与 `(大气密度−气体密度)` 对应的垂直漂移，轻气向上、重气向下；
- 大气不渲染；
- 低于渲染阈值只隐藏，不删除质量。

---

## 4.5 舱室图（嵌套 / 共用壁）

`GasCompartmentGraph` 把空间分成舱室：

```java
build(Cells cells, minX,minY,minZ, maxX,maxY,maxZ)
Cells: blocked(x,y,z) / conductance(from,to) / material(x,y,z)
```

- 按 `conductance > 0` 做 BFS → `Compartment`（体积、bbox、是否触边界、cell 集合）；
- 隔一面墙的两个舱室 → `Wall(a,b,area,material)`；
- 门/活板门打开（conductance>0）→ 两舱合并；
- 嵌套：内舱与外舱是不同 compartment，靠 `Wall` 边相邻；
- `thermos(graph, nodes)`：每舱一个 `ThermoSystem`（volume / temperature / pressure / contents），`P = Σ amount·T/300/volume`；
- `contacts(nodes, cells)`：每节点对每个非开放面生成 `GasContact`（面积、压强、温度、表面材质、parts），供后续反应动力学使用。

命令：

```
/elesora gas rooms [radius]     # compartments / walls / gasContacts + 前三个舱室 P/T
```

测试：`GasCompartmentTest`（共用壁、开门合并、嵌套、热压、接触面）。

---

## 5. 守恒与审计

```
mass: injected - vented = stored
pressure: P = amount·T / 300 / volume
bodies: 连通分量，体积=节点数
```

- 只有 `ventBody`（未密封）会减少质量；
- 密封区质量守恒；
- 节点数受 `gasNodeBudget`（默认 4096）限制。

---

## 6. 持久化

- 世界气体写入 `GasSavedData`（`elesora_gas`，每维度一份）；
- 每 200 tick 捕获一次 + 服务器停止时保存；
- 保存 `x/y/z/amount/temperature/color/density/parts`，重载后完整恢复；
- 客户端不持久化，只有服务端权威数据。

`GasSavedDataTest`：注入红/蓝两团 → save → load → 质量、组分、位置一致。

---

## 7. 已知边界（下一版）

- 相变（气↔液）未接；
- 真空容器/抽气机制未做；
- 压力流只做节点间均衡，未做“破口喷流”的定向冲量；
- 大气只作汇，未作为可交互储层；
- 分子组成目前只体现为颜色/密度，未接元素组成。
