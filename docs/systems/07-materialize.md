# 07 · Materialize · 气体 / 液体 / Form

等离子体的物质、能量、原版火焰与攻击衔接及实施边界见 [等离子体设计](19-plasma.md)。它复用气体库存，以逐物种电离份额及电离能表示状态；客户端视觉只读，暂不模拟电荷分离。具体现状以代码和后续验收为准，不能将相态枚举视为完整实现。

实现切片：气体组分保存电离 mol 与电离能，并随输运和持久化转移；无法承载电离能的提取入口只取中性部分。原版火焰和灵魂火本身是等离子态锚点，火球是等离子态攻击；已有物质的电离/复合在显热与电离能间结算，投射物命中向未被遮挡的气体输入有限能量。脱离原版火焰锚点的电离物质使用火焰表现，同一节点不重复绘制气体烟雾。气体混温现按组分热容加权，温度松弛、带温差输运及逸散的能量变化记入环境；燃烧物料、气液边界和跨存储恢复仍需继续处理。

掉落物参与接触、部分溶解、称重及漏斗搬运的新增设计见 [掉落物反应、测重与原版搬运](17-dropped-material-analysis.md)。现有 `FormItemHeat` 已处理部分掉落物热交换和相变，通用掉落物反应、连续部分件与跨持有者崩溃恢复尚待实现。原版测重板保留原版红石行为，质量读数为独立服务端观测。


<a id="play-07"></a>

## 原版玩法实验 · 从滴水收集到熔液冷却（设计提案）

标记沿用[接入与验收说明](../MC_INTEGRATION.md#play-guide)。下列均为待验证目标，原版动作与新增效果分别说明。

### 组合 · 滴水石锥下放炼药锅

**玩家操作**。搭两套相同高度的滴水石锥和空锅，先用原版水源做参照，再让受管槽通过可计量出口供液。等首滴入锅后换成满锅，再移开接收端。

**接入与结算**。原版滴水判定和锅的接收规则完整保留。扩展要求出口能证明来源、路径和接收容量，按实际可接收量一次移交。若锅只能表示离散层级且无法保留组分和余量，则拒绝接入。含水方块标志不能充当可无限扣取的槽。

**画面与反馈**。原版水滴保留。受管出口按实际转移显示短滴迹，锅面随库存上升。满锅时不播放成功入锅的涟漪。观察滴迹不能证明已到账。

**对照验收**。堵住路径、换锅、区块卸载再加载，核对源减少等于接收增加。原版水和熔岩参照组仍按原版概率与条件工作。

### 扩展 · 海绵取水后观察浓缩和冷却

**玩家操作**。把同批溶液平分到两池，只在一侧放海绵。再把同批高温熔液分放在干壁与水冷壁旁，隔着安全距离举望远镜观察。

**接入与结算**。普通水走原版吸收。受管池仅在湿海绵能携带并释放库存时开放，按孔隙容量和组分迁移规则转移，不能默认得到纯水。熔岩按高温熔液处理，水冷壁只传热，直接接触才另算传质与反应。

**画面与反馈**。先看液面和湿海绵外观，再看是否出现过饱和后的析晶。熔液按温度改变亮度，凝固边界从实际失热位置推进。近看用粗糙度和晶粒区分快慢冷却，远看保留固相轮廓，未凝固不能画硬壳。

**对照验收**。称量两池、湿海绵和析出物，烘干时水必须有去向。交换冷壁位置后比较温度曲线。关闭粒子、换观察者、破坏湿海绵均不得重算产物。

**稳定与变化**。亲和、相图参数和光学响应受世界快照约束。冷却史决定结构，微纹理可按稳定局部坐标采样。有限液体的分相、流速和结晶不依赖相机、帧率或粒子预算。

---

## 操作与反馈 · L13、L16、L19、L23–L25（实施提案）

洗脱、煮汤和合金分离共用有限库存与相间转移。逐步限制源量、饱和度、出口容量与热量。低含量组分即使不单独绘制也须可核算。

**验收场景**。同一块着色材料先后接触新鲜浴液和饱和浴液。固定其余条件，验证第二次仍受剩余附着量和当前溶剂容量限制。若发生反应，按实际产物重新判断能否回收。

**视觉**。由同一次快照生成液面、分层与取样提示；固体边缘浸润独立于内部液面。玩家跨层移动时雾与浸没判定应使用同一接触层。

[原版接入与回退](../MC_INTEGRATION.md) · [任务分工](../SYSTEM_REVIEW.md)

---

> 状态：**已实现 v1**（气体物理、液体账本与分层、两相分数分配/萃取、reservoir、Form 系统）。
> 代码：`com.agsl.elesora.materialize`（`gas/engine`、`liquid`、Form 相关类）。

---

<a id="inventory-review"></a>
## 跨系统库存与相变（讨论稿 Q1–Q3）

**Q1 先定计量基准。** 物种 i 的量用 nᵢ 表示，元素 e 的总量为 Σᵢ aₑᵢ nᵢ，质量为 Σᵢ Mᵢ nᵢ。a 是每个计量单元的元素数，M 与该单元一致。同分异构体分别记量，核芯差异按元素层规则核对。配平方程整体缩放时反应进度反向缩放。化简显示式不得改变库存。单一已知物质可由质量除以摩尔质量求量；混合物仅有总体积或总质量时一般无唯一解。

- 合金配方的件数比不是摩尔分数。若两组原料各用四件，先分别取每件实际质量与物种组成，再求各自 nᵢ。质量分数 wᵢ 已知时 nᵢ = m wᵢ / Mᵢ。若已知的是摩尔分数 xᵢ，则总量为 m / Σᵢ xᵢ Mᵢ。仅有配方件数的视图不可用作物理分离依据。
- 通道以带符号计量数 νᵢ 表示。正向上限为所有反应物 nᵢ / (−νᵢ) 的最小值；逆向先反转符号。多个通道按 RX1–RX2 先给出候选进度，再对每种共享原料汇总需求。可先用各通道涉及原料的最小供需缩放因子限制进度，未使用部分留到下一步。此近似可能降低吞吐量，优先测试无超扣与遍历顺序无关。
- 例：2A + B → C，有 A 3 mol、B 2 mol，若无其他限制，最多生成 C 1.5 mol，B 余 0.5 mol。若只能容纳 C 1 mol，则至多消耗 A 2 mol、B 1 mol。按 RX5 检查元素及能量，不要求总 mol 相等。

**Q2 转移一次只扣一次。** 在同一服务端步骤读取源和目的端，按目标空余与相容性预演，复核源仍足量，再同时写入。卸载、目标变化、放置失败时不得只提交一端。容量换算必须说明体积模型；整块固化需要物料足够，剩余液体必须有去处。容器存档与场镜像仅计一次。视图分层或物种预算不足时可合并显示，不能丢掉微量物种的身份或可用量。

**Q3 先保证能玩，再提高精度。** 熔岩用熔融混合物表达，留存矿物组分。液液互溶、固体溶解、发生反应分别判定；密度只决定已分相后的上下顺序。自由能的正负可做初筛，部分互溶要比较单相与允许的多相方案在同一整体组成下的总自由能。资料不足时先支持可验证的二元样例，未知组合不强制反应。温度变化须与显热、潜热及外界交换一致。

**原版边界。** 空腔含水、表面湿润和吸收体内部库存分开。耕地湿度只能作为状态观测，不能反向生成水；是否耗水由实际转移规则决定。海绵接近饱和时只移走可容纳的部分，析出或排水不能丢掉溶质。自然含水尚未取得有限库存时不能同时视为可反复抽取的独立水格。下文自然含水渲染有不同阶段记录，验收按同一位置同一帧只有一个水面提供者、切换无闪烁、渲染不改库存执行，当前覆盖范围需另验。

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
| 扩散 | **按组分**各向同性梯度扩散：`diffusion`（默认 0.05）× 迁移率 × 温度因子；6 个方向同等对待 |
| 湍流/搅拌 | `turbulence`（默认 0.004）：无浓度差也会把质量搅进邻格，负责"边界横向蠕变" |
| 卷吸 | `entrainment`（默认 0.8）× `|v_y|`：上升/下沉越快，横向卷吸越强，羽流越升越宽 |
| 压力 | `P = amount·R·T / volume`（`R = rules/thermodynamics.json` 的 `gas_constant`，唯一真相）；只有 `P > ambient_pressure` 才产生压力膨胀/平流，低压不再无限稀释 |
| 浮力 | 相对 `atmosphere_density`（默认 0.5）：低于大气上浮、高于下沉 |
| 浮力稀释 | 有效密度随浓度趋近大气：`(density-0.5)×min(1, amount/0.2)`，稀薄气团自然停止上升 |
| 平流 | 节点速度场：压力梯度 + 浮力驱动，阻尼/限速后按 x/y/z 三个分量搬运质量（不是只沿主轴） |
| 气团 | 连通分量 + **近邻合并**（bbox 间隙 ≤2.5），避免碎成大量 `gas 0.0` body |
| 碰撞 | 满方块/关闭的门是墙；台阶/楼梯/活板门/栅栏/玻璃板等**不完整方块可部分通过**（面覆盖乘积） |
| 密封 | `EnclosureScanner` 三态 + `boundary_vent`（默认 true）；密封区不 vent |
| 逸散/稀疏化 | 未密封气团按暴露面比例流失：`boundary_vent_rate`（默认 0.003）；低于 `critical_amount`（默认 0.006）加速消散并删除 |
| 混合 | 每个节点保存 `parts: color → 质量`；显示色按质量加权，扩散按组分分别进行 |
| 实体力 | 只在节点压力 >1.6 且存在开放边时施力，限幅 0.015；开通大气不产生整体推力 |
| 温度 | 每 tick 向环境温度松弛 15%；节流时按 `throttle_cooling` 降温 |
| 透明度 | `gasRenderAlpha`（0.1–1.0）为基值，实际 alpha 随浓度/密度变化 |

**扩散行为由谁决定**（互不替代，可分别调）：

| 想要的观感 | 调什么（`data/elesora/rules/gas.json`） | 机制 |
|---|---|---|
| 气团慢慢摊平、边缘模糊 | `diffusion` | 浓度梯度扩散，填满即停 |
| 静止时也在向四周渗 | `turbulence` | 无梯度搅拌 |
| 上升时像蘑菇云一样变宽 | `entrainment` | 与竖直速度成正比 |
| 升得更快/更高 | `buoyancy` | 浮力加速度 |
| 更大范围但更淡 | `critical_amount` 调低 | 可见体积 ≈ 总质量 / 临界浓度 |
| 消失得更快/更慢 | `boundary_vent_rate` | 开放边界流失速率 |
| 爆开更猛（注入口/高压） | `pressureFlow/pressureAccel`（内部常量） | P>1 时各向同性压力流 |
| 上升/下沉的**位移** | `buoyancy` + `critical_amount` | 浮力给速度，临界浓度决定气团能撑多久继续移动 |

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
| 节流膨胀 | 隔板只留一个 1 格小孔 | 气体经小孔流到低压侧；质量守恒；`throttle_cooling > 0` 时下游最低温度更低 |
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
- `thermos(graph, nodes)`：每舱一个 `ThermoSystem`（volume / temperature / pressure / contents），`P = Σ amount·R·T/volume`；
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
pressure: P = amount·R·T / volume
bodies: 连通分量，体积=节点数
```

- 只有 `ventBody`（未密封）会减少质量；
- 密封区质量守恒；
- 节点数受 `gasNodeBudget`（默认 4096）限制。
- 液体分层同步受 `liquidLayerBudget`（默认 8）限制：按摩尔数保留最大的层，丢弃数按 200 tick 节流记日志。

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

---

---

## 8. 液体载体（单一注册项）

**一个载体，所有液体**：`ModFluids` 只注册一组 `elesora:substance`（`FluidType` + `SubstanceFlowing` source/flowing + `SubstanceLiquidBlock`），不按物质注册，不写物质分支。

### 8.1 数据 → 游戏

放置时把 `CompositionData`（身份）与 `LiquidProperties`（派生性质）写进 block entity，之后只读：

| 数据 | 现实映射 |
|---|---|
| `density` / `density_cohesion` | `FluidType.getDensity(pos)` |
| `viscosity` / `viscosity_cohesion` | `getViscosity(pos)`，同时决定 hot 档（贴图/音效/亮度） |
| `light_base` / `light_energy` | `getLightLevel(pos)`（0..15） |
| `motion_base` / `motion_cohesion` | `motionScale(Entity)`（阻力/推进） |
| `buoyancy_base` / `buoyancy_cohesion` | `LiquidProperties.buoyancy`（浮力，供后续气液/物体沉浮消费） |
| `fall_base` / `fall_cohesion` | `getFallDistanceModifier(Entity)`（落液减伤） |
| `flow.distance` / `flow.drop_off` / `flow.rate` | `getSlopeFindDistance` / `getDropOff` / `getTickDelay`（流长、每格衰减、流速） |
| `can_swim` / `can_drown` | `canSwim(Entity)` / `canDrownIn(LivingEntity)` |
| `anchors.neutral` / `anchors.hot` | 世界锚点：水/岩浆的密度、黏度、亮度、温度、tint；空组成回退 neutral，hot 档取 hot 的亮度与 tint |
| `sounds.*` | `FluidType.getSound(SoundAction)`：`bucket_fill` / `bucket_empty` / `vaporize` / `cauldron_drip` |
| `tint` | 程序化上色：`getTintColor(pos)`、水下雾色 |

位置相关的 getter 用 `LiquidProbe` 读 BE，所以**同一注册项，每个液体 body 性质不同**；`flow.*`/`can_*` 仍是全局规则（原版接口只给 `LevelReader`，不给坐标）。

### 8.2 贴图怎么处理

1. 取锚点材质：`assets/minecraft/textures/block/water_still|water_flow|lava_still|lava_flow`（原版动画条带，16×512 / 32×1024 / 16×320 / 32×512）。
2. **去色成灰度**：转亮度 `0.45 + L·0.55`，保留 alpha 与每一帧的高度（帧数不变），另存为 `fluid_still_cool` / `fluid_flow_cool` / `fluid_still_hot` / `fluid_flow_hot`。
3. **连同 `.mcmeta` 一起复制**，所以动画节奏与原版一致，不是静止贴图。
4. 渲染时颜色来自数据：`getTintColor` 返回 `properties.tint()`，GPU 做 multiply，于是同一张灰度条带能表现任意液体。
5. 档位由数据选：`properties.hot()`（黏度 ≥ `hot_viscosity`）用 hot 条带，否则 cool 条带；`getStillTexture(pos)` / `getFlowingTexture(pos)` 按坐标取。
6. 水/岩浆原贴图保持原样（`assets/minecraft`），作为世界锚点，不被我们改写。

### 8.3 声音与粒子

- 声音走 `rules/fluid.json` 的 `sounds` 表（动作 → 声音 id），运行时 `BuiltInRegistries.SOUND_EVENT` 查表；没有就返回 `null`，让原版回退。
- 粒子暂未接入：原版 `FluidType` 没有环境粒子钩子，需要客户端 tick 采样 + `effects` 数据（粒子 id、频率、条件），属于下一步。

### 8.4 氧气

`LivingEntity.baseTick` 把呼吸交给 `CommonHooks.onLivingBreathe`：眼睛所在格的 `FluidType` 若不是空气，且 `canDrownInFluidType(...)` 为真，就扣氧气；`ILivingEntityExtension.canDrownInFluidType` 直接调 `FluidType.canDrownIn(entity)`。
我们的实现读 `rules/fluid.json` 的 `can_drown`（当前 `true`），所以玩家眼睛进入本模组液体即开始掉氧气、耗尽后受伤。后续按组成（溶解氧/可呼吸性）逐 body 决定，接口已就位。

### 8.5 容器（暂缓）

桶/罐/锅能不能装属于“材料问题”（shell 耐蚀/耐温/密封），等 `container` 的 `Boundary`/`enclosure` 判定接上再做，避免先写死白名单。

### 8.6 测试

`LiquidPropertiesTest`：内聚度↑ → 密度/黏度/阻力↑、浮力↓；能量↑ → 亮度↑且夹 0..15；黏度跨阈值 → hot 档并使用 hot 锚点亮度；空组成回退 neutral 锚点；tint 确定性且 24 位；codec 往返；`FluidRules` 部分字段可解析；锚点与声音按名取。

---

## 9. 广义含水（ContentField）与混合

### 9.1 数据

- `ContentCell`：`volume`（原版 level 即体积）+ `Map<组成身份, 摩尔数>`；**不存层**，层是派生视图；
- `LiquidLayers.of(table, cell)`：先按 `liquidSpeciesBudget`（默认 24）取摩尔最大的物种，其余按“最接近的已选物种密度”并入；按 `canonicalKey` 排序后做贪心地标分组，保证同组任意两者极性差 ≤ `mixing.polarity_gap`（密度只用于排序与质量份额分摊）；按密度降序（索引 0 为最重/最底层），层体积按**质量份额**（moles × density）分摊，无质量时回落摩尔份额；Σ层体积 = cell 体积、Σ层摩尔 = cell 摩尔，不落存档；
- `ContentField`：每维度 `SavedData`，`BlockPos -> ContentCell`，只存有液体/内容的位置；只持久化组成与体积；
- `LiquidFieldManager`：`add`（容量溢出按方向推送）/ `remove` / `mix`（只转移，不堆层）/ `takeLayer`（按点击高度选层）/ `spill`（方块放入时挤开液体）/ `sync`；
- `ContentCapacity`：自由方块容量 1.0；固体按 `Porosity` 算孔隙容量；`AbsorbentSpec` 可覆盖海绵类容量；
- `LiquidVolume`：`level 0 = 1.0`、`1..7 = (8-level)/8`、`level 8 = 1.0`。

### 9.2 行为

- 任意可容方块（空气 / 可替换 / 带 `WATERLOGGED` / 孔隙固体）都能含任意液体或 content；
- 互溶判据：极性差 ≤ `mixing.polarity_gap`（默认 0.5）即可混为一层；密度只决定层的上下顺序；
- 反应锚优先：命中 `reactions` 的物种即使分属不同层，也在**相邻层界面**反应（`LiquidReaction.react` 只检查相邻层）；不再有 `stack` 分支，`mix` 只转移体积/摩尔；
- 账本格每 20 tick 向相邻格扩散（`SHARE = 0.4`，按组分比例，拒绝量不扣）；固体孔隙内容不流动，只有自由液体格扩散；
- 方块放入液体会触发 `spill`：液体按方向挤到邻居，挤不下的部分记为环境损失并 debug 记录；
- 扩散到**空气格**时，把被移出的 `ContentCell` 原样交给目标 `SubstanceLiquidBlockEntity.setCell`（同一 tick 内完成，不再用 `tell` 延迟任务）；目标 BE 缺失或该份 `mixture()` 四舍五入后为空时，回退方块并用 `LiquidFieldManager.restore` 把液体放回原格，不静默丢质量；`ContentCapacity.of` 对 `SubstanceLiquidBlock` 返回 0，避免同一格同时存在格子账本与 BE 内容；
- 采样瓶（`elesora:vial`）保留但不再进入新路径；**通用载体 `elesora:compound_sample`** 用 `COMPOSITION` 组件读写液体，`CompoundSampleItem` 按点击局部 Y 选层；
- 反应锚（`rules/fluid.json` 的 `reactions`）在混合后触发，水+岩浆 → 蒸汽，质量进气体场；
- 浸入效果：减速、掉氧、游泳上浮、游泳/入水音效与气泡粒子。

### 9.3 渲染现状（已知边界）

- 开放液体：原版 `LiquidBlockRenderer` + 我们的灰度贴图 × 组成 tint（正常）；
- 账本液体在**干燥方块**上：自写 `LiquidFieldRenderer` 按 `shape.toAabbs()` 画顶面/侧面；payload 带每层高度与 tint，客户端从下往上堆叠；单层时高度=体积（不再用 `0.5+0.5*volume`）；
- 账本液体在 `WATERLOGGED` 方块上：**含水 = 空腔**。容量取 `1 − shape AABB 体积`（满方块空腔 0，只湿不存水）；水只画在空腔（`complement(shape)`，16³ 采样缓存），不画进实体 AABB；含水是封闭的，`add` 不向邻居溢出，抽空后把 `WATERLOGGED` 清回 false；mixin 仍只对“账本格且不是 `SubstanceLiquidBlock`”抑制原版水，避免原版整块水盖住实体；
- 浸润：`Wetting.of(state)` 派生（waterlogged=1；带 `MOISTURE` 的耕地按湿度；吸收体湿态按 `binding/absorbent` 的 `wet`）；`LiquidFieldRenderer` 在实体表面外扩 `0.003` 画低透明度水色薄壳，吸收体（海绵）存液也只画浸润层，不画内部液柱；
- 不完整方块的容量分类：`WATERLOGGED` → 空腔（含水）；可替换方块（草、雪层等）→ 整块；吸收体 → 吸收容量；其余**非 waterlogged 的不完整实体**（门/墙/栅栏板/地毯/漏斗/酿造台等）→ 容量 0，只允许表面浸润，不把水塞进实体；
- 蒸发：`LiquidFieldTicker.evaporate` 每 20 tick 最多处理 64 格；用 `max(cell温度, 方块环境温度)` + `PhaseResolver` 判 GAS/PLASMA，按 `FluidRules.evaporation.fraction × 0.05` 逐物种移出并注入气体场，同时按 `LatentHeat` 扣显热；低于沸点不蒸发；
- 准星不再画世界内色条；分层信息只在按住 Shift 的物品/液体 tooltip 里显示；
- 干净预览/容器也可直接用 `elesora:content_display`（透明块，无原版水），层按 `shape` 的 Y 范围绘制；
- 含水渲染细节：水面高度取原版 `LEVELS/(LEVELS+1)`（8/9），不再画到方块顶（消除“多一层”）；纯水（neutral anchor tint）用 `BiomeColors.getAverageWaterColor` 取群系水色，非水液体仍用组成 tint；只画朝向空气/外的面，实体内部与相邻空腔之间的面被剔除，光照取 `LevelRenderer.getLightColor`；
- 无账本格的自然 waterlogged 方块：客户端 `NaturalWaterlogged` 每 20 tick 扫描玩家 16 格内、`ContentCapacity.containedVoid` 成立的方块，绕过原版整块水，按同一套“空腔水 + 浸润壳”渲染；满方块（空腔 0）仍保留原版；
- 相邻 waterlogged 方块不再触发原版水扩散：`WaterloggedFluidMixin` 在 `FlowingFluid.tick` HEAD 处，对 `WATERLOGGED=true` 的位置直接 cancel（含相邻方块 `updateShape` 调度的 water tick）；因此含水始终封闭，`debugscene` 的相邻自然方块也不需要拉开距离；
- 调试场景：`/elesora debugscene <pos> <radius> confirm` 清空半径内账本格、铺石台、放相邻 waterlogged 台阶并注入两层；不带 `confirm` 只返回提示、不改世界；`ELESORA_LIQUID_SCENE=1` + quickplay 输出 `liquid_scene_a/b.png` 与液体内部 `liquid_inside.png`；`ELESORA_TOOLTIP_SCENE=1` 输出 `tooltip_closed.png` / `tooltip_open.png` 对比 Shift 门控；
- 覆盖：`WaterloggedWettingGameTests` 枚举注册表中全部 `WATERLOGGED` 方块（当前 337 种）与全部非 waterlogged 不完整实体（当前 287 种），校验“waterlogged 容量 = 空腔、solid 容量 = 0、waterlogged 必湿”；`partialBlockCategoriesBehaveByKind` 再按 18 个大类（楼梯/台阶/栅栏/活板门/铁轨/门/墙/板/地毯/箱子/炼药锅/漏斗/酿造台/草/雪/海绵×2/耕地）逐类断言；`naturalWaterloggedUsesContainedVoidPolicy` 锁定“无账本格的自然 waterlogged 部分方块也走空腔策略，满方块保留原版”；另测含水不溢出、破坏后下一 tick 流出、海绵 BFS 不穿墙、耕地湿度单调、热液体蒸发并注入气体场、冷液体不蒸发；
- 空气格不再绘制（避免孤立方块）。

**结论**：waterlogged 方块现在按“空腔含水 + 实体浸润”处理，不再把整块水或实体内部液柱画出来；自然生成、没有账本格的水logged 方块仍由原版渲染。自定义容器（锅/罐/槽）后续沿用同一套 void/wetting 视图。

### 9.4 验证

- `LiquidLayersTest.derivedLayersAreOrderedAndConserveVolumeAndMoles`：派生层按密度降序、Σ层体积 = cell 体积、Σ层摩尔 = cell 摩尔；
- `LiquidLayersTest.miscibilityUsesTheDensityGap`：同物种可混、超密度差不可混；
- `LiquidCellTest.removingASpeciesMapConservesFractionsAndVolume`：按物种扣量后体积/摩尔守恒；
- `LiquidCellTest.spilledMixtureKeepsEverySpeciesElement`：扩散入空气格时，放置组成保留所有组分的元素；
- `LiquidGameTests.immiscibleLiquidsFormLayers`：密度差超阈值 → 目标格派生 2 层，顺序与守恒；
- `LiquidGameTests.openLiquidsReactAfterMixing`：反应锚优先于互溶判据；
- `LiquidGameTests.compoundSampleFillsAndPoursBack`：通用载体读写账本。

---

## 10. 孔隙与固体 content

- `PorosityRules`（`rules/porosity.json`）：按 `StructureKind` 给基准，再用环/支化/堆积修正，输出 φ ∈ [0, 0.95]；
- `Porosity.of(BlockState)`：binding 的 formula → `CompoundGenerator` 图 → `GraphDescriptors`；opaque/未绑定返回 `opaque`（默认 0）；
- `ContentCapacity.of(level, pos)`：自由方块 1.0；固体取 φ；`AbsorbentSpec` 可覆盖；
- `SpongeContent`：把半径内账本液体的体积/摩尔按比例吸进海绵格（容量上限），方块转 `wet`；右键用 `compound_sample` 挤干，转回 `dry`；
- 数据 `binding/absorbent/<id>.json`：`blocks` / `capacity` / `radius` / `wet` / `dry`；代码不写具体方块名。

---

## 10.5 温度与热容

- `ContentCell` 现在带 `temperature`（K），随 cell 存档；旧存档缺省 `standard`（300K）。
- `rules/heat.json`（`HeatRules`）：
  - `phase_specific`：固/液/气/等离子体相态热容系数（默认 2 / 4 / 1 / 0.5）；
  - `energy_scale`：按元素能焓修正；
  - `standard/min/max`：温度基准与夹紧；
  - `ambient_relax`：每 tick 向环境温度松弛的比例。
- `HeatCapacity`：
  - `c_i = mass_i × phase_specific(phase) × (1 + energy_scale × energy_i)`
  - cell 热容 `C = Σ n_i · c_i`
  - 混合温度 `T = (T_a·C_a + T_b·C_b) / (C_a + C_b)`
- `LiquidFieldManager.add(..., temperature)`：入液与现有 cell 按热容加权混合；`remove/takeLayer/mix/spill` 都保留温度。
- `LiquidFieldTicker` / `SubstanceLiquidBlockEntity.diffuse` 每 tick 向 `FieldManager.temperatureAt` 松弛；`LiquidProperties` 用 cell 温度，hot 档随温度变化。
- 相变读数 `probe` 取 `max(cell.temperature, FieldManager.temperatureAt)`；`evolve`/`condense`/`evaporateUnchecked` 用 cell 温度重算 properties 并把温度带进气体注入，`setContent` 不再把热液体打回 300K。
- `LatentHeat`：`Q = 相变原子数 × phase.latent_scale`；蒸发扣热量 `ΔT = −Q / C_剩余`，冷凝加热量 `ΔT = +Q / C_合并`，温度夹在 `HeatRules` 范围；气体注入用相变后的液体温度。
- 验证：`LatentHeatTest`（能量随原子数增长、蒸发降/冷凝升）、`LiquidGameTests.evaporationDeductsLatentHeat`（热液体蒸发后 cell 温度下降）。
- 相邻 `ContentCell` 热传导（`HeatConduction`，`HeatRules.conduction` 默认 0.25）：
  - `Q = k·(T_b−T_a)·C_a·C_b/(C_a+C_b)`
  - `T_a += Q/C_a`，`T_b −= Q/C_b`，因此 `Σ C_i·T_i` 严格守恒；
  - `LiquidFieldTicker.conduct` 每 tick 处理一次唯一相邻对，再单独做环境松弛（环境交换不纳入 cell 间守恒）。
  - 验证：`HeatConductionTest`、`LiquidGameTests.liquidConductionConservesHeat`。
- 验证：`HeatCapacityTest`（加权混合、热容随质量/能量增长、cell 温降）、`ContentCellTest.temperatureRoundTripsThroughFieldTag`、`LiquidGameTests.mixtureTemperatureUsesHeatCapacity`。

## 11. Reservoir（惰性读取）

- `rules/reservoir.json`：流体 tag → 组成物品 + 温度；默认 `#minecraft:water` → `water_bucket` 300K，`#minecraft:lava` → `lava_bucket` 1300K；
- `Reservoir.at(level, pos)`：只读；已存在账本格则返回 null（账本优先）；自然水/岩浆返回纯相组成与温度；
- `LiquidCarrier.fill` / 水桶从 reservoir 取液，不创建逐格 cell；
- 容量/回灌/封闭转换按讨论押后：本版 reservoir 只做“可采样”，不做枯竭与围水转有限系统。
- `ReservoirHeat`（每维度 `SavedData`）：每个 reservoir entry 存 `heat / volume / base_volume / base_temperature / heat_capacity / recharge`；
  - `C_eff = heat_capacity × volume / base_volume`，`T = heat / C_eff`；
  - 瓶/桶取液走 `Reservoir.extract`，同时扣 `heat` 与 `volume`；
  - `LiquidFieldTicker.conduct` 对相邻 cell 与 reservoir 按同一 `Q = k·ΔT·C_a·C_b/(C_a+C_b)` 交换热量，reservoir 扣/加 `heat`；
  - `ReservoirHeat.tick` 每 tick 按 `recharge` 把 `volume`/`temperature` 拉回 base；数据来自 `rules/reservoir.json` 的 `heat_capacity/base_volume/recharge`。
  - 验证：`ReservoirHeatTest`、`LiquidGameTests.reservoirExtractionDebitsHeatBudget`、`liquidReservoirConductionMovesHeat`。
- reservoir 按**连通流体体**分状态：`ReservoirBody` 做有界 BFS（2048 格），key = `fluid|anchor`；
  - 超出预算时不再用 `large:` 区域键：按 16³ section 坐标维护 `SectionUnionFind` 索引（每维度每 fluid 一份），`flood` 只用 16×16 共享面（两侧都要有流体）判定邻居并合并，key = `fluid|body:<root 的 section 坐标>`，root 取最小 section；
  - 索引按 section 打内容哈希（`sectionHash`）：缓存命中前重算查询 section 的流体位哈希，变化就清空该 bucket 的并查集/缓存并重扫；`STALE_TICKS` 降为 20；
  - 每次 `flood` 为**所有访问过的 section** 记录 `SIGNATURES`（不再只记录被查询那一个，避免从另一侧查询时误清并查集根）；并查集 root 取最小 section，查询顺序不影响 key；
  - 维度版本号 `VERSIONS` 在 `invalidate` 时自增，命中缓存的条目带版本；版本变化即清空并查集/签名/缓存，跨 section 的改动必然触发重扫；
  - `ReservoirBodyGameTests.sectionIndexSplitsOnBlockRemoval` 复现并锁定该场景：两 section 水体同 key → 共享面整列改为石头 → 两侧 key 分离且多次查询稳定；去掉版本/失效两条路径时该测试失败；
  - 方块放置/破坏（`BlockEvent`）、`BlockEvent.NeighborNotifyEvent`（靠水的邻居变更）与服务器启动都会让索引失效；每 20 tick 的 ticker 不再清空索引；
  - `ReservoirBody.floodCount()` / `resetFloodCount()` 暴露 flood 次数用于测试；
  - **没有分区数量上限**（`max_partitions` 已从 datapack 删除），索引本身不截断；
  - 分区只是索引单位，逻辑状态仍按合并后的 body 共享：同一物理大水体取液/传导影响整个合并体；
  - 同 entry 的**不连通**水体 key 不同，互不影响；
  - 验证：`reservoirBodiesAreIsolated`、`oversizedBodyUsesStablePartitionKey`、`oversizedBodySpansManyPartitions`（80 section）、`bodyIndexHasNoPartitionCap`（260 section）、`bodyIndexIsReusedWithinStaleTicks`（窗口内复用、`clear()` 后重算）、`sectionIndexSplitsOnBlockRemoval`（拆掉两段之间的连接后 key 不再相同）、《`SectionUnionFindTest.unionsThousandsOfSectionsWithoutTruncation`（5000 次 union 仍是单根）。
  - 状态回收：`ReservoirHeat` 为每个 body key 记一个代表位置（最后一次取用的点），并随 `SavedData` 持久化（`representative` 字段）；**旧存档缺该字段时在 `load` 阶段从 key 反推**：`fluid|<asLong>` 直接反序列化，`fluid|body:cx,cy,cz` 取 section 基址 `(cx<<4, cy<<4, cz<<4)`；`prune` 每 tick 校验该位置流体是否仍匹配 key 的 fluid —— 区块未加载则跳过，流体消失则移除状态并把残余 `heat` 记入 `HeatLedger.environment`；body key 若代表位置所在 section 只是“角上没水”，会扫描该 section 找到真实流体点并回写（之后恢复 O(1) 判定）；
  - 回收验证：`vanishedReservoirStateIsReclaimed`、`representativesSurviveReload`、`legacySaveIsPrunedWithoutAccess`、`ReservoirHeatTest.backfillParsesAnchorAndBodyKeys` / `oldSaveWithoutRepresentativeIsBackfilledOnLoad`。
- reservoir 组成按 species 存：`ReservoirHeat.State` 用 `Map<CompositionData, Double>`（分数归一化）；取液按 `Selector.DOMINANT/POLAR/NONPOLAR` 选一种 species，只扣该 species 的体积并重归一化；`Reservoir.inject` 按新旧体积把新 species 并入；`Reservoir.sample` 返回该 species 的组成。`compound_sample` 倒进自然水体走 `Reservoir.inject`。验证：`reservoirCompositionIsBodyLocal`（混合后选择性抽取只改本体 species，异体不变）。
- `POLAR/NONPOLAR` 由溶解度模型选择，不再直接用 `CompoundMetrics.polarity()`：`Solubility.of(table, species, T, mediumPolarity)`：
  - `p_norm = tanh(polarity / polarity_scale)`；
  - `ΔG = polarity_weight·|p_norm − medium| + cohesion_weight·cohesion`；
  - `s = base · exp(−ΔG / (gas_constant · T))`；
  - 打分 `score = fraction · s`；
  - 系数在 `rules/reservoir.json` 的 `solubility` 段（`base/polarity_scale/polarity_weight/cohesion_weight/gas_constant/polar_medium/nonpolar_medium`）。
- **χ 由元素原语推导（Hildebrand）**：每个元素的溶解度参数由元素表直接算出，**没有可调权重**
  ```text
  V_e = 10 + 2·cohesion_e                      （与气体分子量同一代理）
  δ_e = sqrt(cohesion_e · energy_e / V_e)
  δ_species = Σ count_e · δ_e / Σ count_e
  χ_ij = hildebrand.molar_volume · (δ_i − δ_j)² / (gas_constant · T)
  ```
  `hildebrand` 只剩一个单位换算常数 `molar_volume`；`pairs` 只在需要世界事实（anchor）时覆盖，启动时若仍有只用 seed 相关的 `a`/`b`（元素索引）或 `a_formula`/`b_formula` 的条目会打 WARN 提示改用 `a_species`/`b_species`。
  验证：`SolubilityTest.hildebrandChiFollowsElementData`（空 `pairs` 下 χ 精确等于 `V·(Δδ)²/(R·T)`，δ 由元素 cohesion/energy 算出）、`hildebrandScalesWithTemperature`（600K 的 χ 是 300K 的一半）、`warnsOnSeedDependentPairKeys`（元素索引与 formula 各产生一条警告，`a_species` 不警告）。
- **活度系数（Margules 二尾式 + 三元项，带温度依赖）**：`χ_ij = interaction · (p_norm_i − p_norm_j)²`；`χ_ij(T) = χ_ij · (chi_temperature / T + chi_entropy)`（焓项 1/T + 熵项常数）；`γ_i = exp(Σ_j χ_ij(T) · x_j² + ternary · Σ_{j<k, j,k≠i} (p_i−p_j)(p_i−p_k)·x_j·x_k)`；取液打分 `score_i = x_i · s_i / γ_i`。
  - `ternary` 默认 0.0 —— 为 0 时第三项被完全跳过，行为与只算二尾式一致；`mixture.size() < 3` 时也返回 0（两项模型下不存在三元项）。
  - 三元项对 `j<k` 按 `CompositionData.toString()` 排序后求和，避免 HashMap 迭代顺序影响浮点和。
  - `ContentCell` 在构造器里按物种签名（`formula` + `counts`）排序后存入不可变 `LinkedHashMap`，`moles()/fractions()` 迭代顺序与插入顺序无关；下游传输、热容、分层不再受哈希顺序影响。
  - 验证：`SolubilityTest.ternaryTermNeedsThirdSpecies`（二元混合体里 γ 与三元模型完全相同；加入第三组分后 γ 变大）、`ternaryContributionMatchesFormula`（`ln γ_三元 − ln γ_二元` 精确等于 `ternary·(p_i−p_j)(p_i−p_k)·x_j·x_k`）。
  - `pairs` 显式覆盖按三级身份匹配：① `a_species` / `b_species` = `[{period, group, variant, count}]`（**与种子无关**，运行时按当前 `ElementTable` 的 period/group 解析成元素索引）；② `a` / `b` = `[{element, variant, count}]` 计数表（按 (element,variant) 合并排序后比较）；③ `a_formula` / `b_formula` 字符串兜底。前一级存在但不匹配时不会降级到下一级，只有字段为空才继续降级。
  - `a_species` 的同槽位歧义（异常元素）不再做组合枚举：每个 key 的候选元素索引与物种条目做**二分匹配**（增广路，要求变体/计数一致且元素索引在候选集内），无候选数上限、不会因候选多而漏匹配。
  - 验证：`SolubilityTest.coDissolvedSpeciesFlipsRanking`、`chiShrinksAsTemperatureRises`、`temperatureFlipsSelectionRanking`、`interactionGrowsWithPolarityMismatch`、`pairKeysUseElementCountsNotFormula`、`pairKeysResolveAcrossSeeds`（两个不同种子的 `ElementTable` 用同一 `period/group` 描述符解析到各自元素并得到同一 χ）、`ambiguousSlotMatchesEveryCandidate`、`descriptorResolvesBeyondEightyCandidates`（80 个同槽位候选仍能命中）、`descriptorAssignmentIsInjective`（两个 key 不能被同一物种条目重复占用）、`pairFormulaStaysAsFallback`、`unknownSpeciesDescriptorFallsBack`。
- **介质极性按 body 加权推导**：`medium = (Σ fraction_i · p_norm_i + target) / 2`（`Solubility.mixedPolarity` / `mediumPolarity`），`target` 才是 datapack 的 `polar_medium` / `nonpolar_medium`；组分为空时退回 `target`。极性溶剂池与油性池因此对同一对溶质给出不同选择；`POLAR/NONPOLAR` 会跳过主导组分本身（多组分时），只抽溶质。
  - 同极性的两个物种也会因内聚能不同而分开；溶解度随温度上升（`ΔG/(RT)` 变小）。
  - 验证：`SolubilityTest`（介质互斥、同极性靠内聚分离、随温度上升、medium 混合式）、`LiquidGameTests.reservoirSelectionFollowsSolubility`、`reservoirMediumFollowsDominantSolvent`（两种主导溶剂 → 介质不同 → 同一对溶质抽出不同 species）。
- 相态过滤取液：`ReservoirHeat.PhaseFilter` 用 `PhaseResolver.resolve(compound, bodyT, P, rules)` 给每个 species 标 SOLID/LIQUID/GAS；`P` 来自 **reservoir body 平均压力**，不是取样点单点：`ReservoirBody.averagePressure` 对 body 成员求 `gasPressureAt + columnPressure·(topY−y)` 的平均（`column_pressure` 进 `rules/reservoir.json`）。`Reservoir.extractLiquid/extractGas/extractSolid` 是独立入口，`State.extract(..., selector, phaseFilter, P)` 只允许选中相态的 species。验证：`phaseFilteredExtractionOnlyTouchesPhase`、`localPressureChangesPhaseFilter`、`sameBodyUsesAveragePressure`（同一 body 不同点相态过滤一致）。
- `HeatLedger`（每维度 `SavedData`）：
  - `Report = cells + gas + reservoirs + latent + environment`；
  - cell 热 = `C·T`，来源两处：`ContentField` 的格子账本 + `LiquidCellIndex` 里**已加载**的 `SubstanceLiquidBlockEntity`（真实流体方块；区块未加载则不计，避免总量跳动）；
  - gas 热 = `Σ_parts moles·HeatCapacity(species, "gas")·T`（same formula as liquid, gas phase coefficient；synthetic 无组成的气体才退回 `amount·density·phaseSpecific`）；reservoir 热 = `heat`；
  - `LiquidGameTests.heatLedgerConservesCellAndReservoir` 验证 cell↔reservoir 传导前后 `cells+reservoirs` 不变；`heatLedgerTracksLatentHeat` 验证 latent 账。

- `ContentLedger`（每维度 `SavedData`，`elesora_content_ledger`）：记录液体环境损失 `environmentMoles` / `environmentVolume`；`spill` 未能安置的剩余与 `add` 溢出被拒的部分都写入该账本（不再只打 debug log）；`LiquidSpillGameTests.unrecoverableLossEntersTheContentLedger` 验证。
- 非玩家方块变更（活塞/爆炸/命令 `/setblock`）：`BlockEvent.NeighborNotifyEvent` 在 `pos` 上发现“有 content cell 但新方块无法容纳”时调用 `spill`，不再留幽灵格；`LiquidSpillGameTests.nonPlayerPlacementSpillsInsteadOfLeavingAGhostCell` 用 `setBlockAndUpdate(barrier)` 验证。
  - 相变闭环：`evolve`/`condense`/`evaporateUnchecked` 在操作前后取 `HeatLedger.Report`，`balanceSensible` 把 `cells+gas` 的变化写回 latent，因此总量在蒸发/冷凝前后守恒。
  - 验证：`LiquidGameTests.evaporationConservesEnthalpyLedger`、`condensationConservesEnthalpyLedger`。
  - 环境交换进账：`LiquidFieldTicker.relax` 与 `SubstanceLiquidBlockEntity.diffuse` 用 relax 前后的 `C·T` 差写 `environment = −Δ(C·T)`；`ReservoirHeat.tick` 的 `recharge` 把 reservoir `heat` 增量同样写进 `environment`。因此一次 `LiquidFieldTicker.tick` 前后 `cells+gas+reservoirs+latent+environment` 守恒。
  - 未加载区块的液体方块：`LiquidCellArchive`（每维度 `SavedData`，`pos → C·T`）在 `SubstanceLiquidBlockEntity.setChanged()` 时写入、`onRemove` 时清除；`HeatLedger.report` 对 `getChunkNow == null` 的条目把 `C·T` 计入 `cells`，因此区块卸载不会让账面掉一块；
  - 对账：`SubstanceLiquidBlockEntity.onLoad` 会用加载后的 `C·T` 覆盖档案条目（缺失或不一致才写）；`LiquidCellArchive.reconcile(level)` 每 200 tick 跑一次，删除「区块已加载但该位置没有流体 BE」的条目、修正数值不一致的条目，因此崩溃/异常退出留下的陈旧热不会永久留在账上；
  - 验证：`LiquidGameTests.unloadedChunkSummaryKeepsLedger`（真实 BE 已入档、加载区块不重复计数；一个远端未加载条目的增删精确改变 `cells`）、`staleArchiveEntryIsReconciled`（写入双倍热与幽灵条目 → reconcile 修正/删除，总账不变）、`ambientRelaxConservesLedger`、`blockEntityRelaxConservesLedger`。

---

## 11.5 Form 词表与 binding 对齐（v1，2026-12-15）

- `rules/forms.json`（22 条，有序列表，声明顺序匹配首个命中）：
  - 手持 `item`：`shard / brick / nugget / dust / raw / gem / ingot / plate / rod`
  - 方块 `block`：`slab / stairs / wall / fence / fence_gate / door / trapdoor / pane / bars / pillar / cluster / carpet / block`
- 匹配复用 `preds/` 原版 predicate 语义：`elesora:target_tag`、`elesora:item`、`elesora:item_id`、`elesora:block_item`；不新增选择器语言。
- `binding/form`（`FormRules` / `FormRulesHolder` / `FormProjection`）：
  - `FormRules` 解码规则，重复 id/缺失 when/未知 placement 打 WARN 并跳过；
  - `FormProjection.Result`：`OK` / `UNKNOWN`（无规则命中）/ `VIOLATION`（`placement=block` 命中非 `BlockItem`）；
  - `BindingSnapshotPayload.Entry.form`、`BindingDump` 与 `BindingAudit` 输出 form；`BindingAudit` 日志 `binding forms: unknown=... violation=...` 与 `formUnknown`/`formViolation` 计数；
  - 不新增 `BindingSavedData` 持久列：form 是编译期派生投影；`binding/volume/*.json` 仍是体积唯一 owner。
- 原版对齐：`#minecraft:wool`→`block`、`#minecraft:wool_carpets`+`moss_carpet`→`carpet`（材质组成仍可由 `binding/domain/wool.json` 统一）；`#c:ingots/nuggets/dusts/gems/plates/rods/raw_materials` 与 `#minecraft:slabs/stairs/walls/fences/fence_gates/doors/trapdoors/logs` 等对齐 volume 标签；其余方块物品兜底 `block`。
- 删除 `elesora:vial` 独立物品（`VialItem` / 模型 / 语言项 / 相关测试）；Ponder 无 vial 引用；旧样本迁移测试改用原版空瓶 `minecraft:glass_bottle`，hover/tooltip 仍读栈上组成数据，不改原版瓶子行为。
- `SubstanceView.Form` 改名 `CompositionForm`（`presentation/text` 与详情页、测试同步）。
- 程序化灰度贴图（2026-12-15，沿用 liquid 的“灰度贴图 × 组成 tint”套路）：`tools/generate_form_textures.py` 从原版 assets 去色为 16×16 RGBA（亮度映射 `0.45 + 0.55·L`，保留 alpha），输出 `assets/elesora/textures/item/form_{raw,nugget,dust,gem,ingot,plate,rod,brick,shard,door}.png` 与 `block/form_{block,pillar_side,pillar_top,pane,bars,door_bottom,door_top,trapdoor,carpet,cluster}.png`。
- 通用 Form 物品模板（`material × form → item`，2026-12-15 已实现）：
  - 9 个手持 Form 注册为 `elesora:form_{raw,nugget,dust,gem,ingot,plate,rod,brick,shard}`，物品类 `FormItem`，材料本体存 `elesora:composition` 组件；`FormMaterializer.item(formId, material)` 产出带组成组件与正确 Form 身份的栈，`FormMaterializer.extract(stack)` 返回 `(form, material, stack)`。
  - 每个 Form 具备 `models/item/form_<form>.json`（生成模型，灰度贴图 layer0）。
- 通用 Form 方块模板（2026-12-15 已实现）：
  - 13 个方块 Form 注册为 `elesora:form_{block,slab,stairs,wall,fence,fence_gate,door,trapdoor,pane,bars,pillar,carpet,cluster}`，同时注册 `FormBlockItem`；方块类由 `FormBlocks` 内嵌类复用原版形状类并实现 `FormBlock`/`EntityBlock`（`stairs`/`wall`/`fence`/`fence_gate`/`door`/`trapdoor`/`pane`/`bars`/`pillar`/`carpet`/`cluster`）。
  - 共享 `FormBlockEntity`（`ModBlockEntities.FORM` 注册名 `elesora:form`）保存 `elesora:composition`；放置时通过 `BlockItem` 的隐式组件回填 `applyImplicitComponents`，门上下半共享同一组成；破坏经 `FormDrops.playerDestroy` 按同 Form + 组成回吐 `FormBlockItem`，`FormBlockEntity` 支持 NBT 持久化与 `getUpdateTag`/`getUpdatePacket` 客户端同步。
  - 模型/方块状态由 `tools/generate_form_models.py` 从原版 assets 递归展平生成（全部面加 `tintindex: 0`，透明类设 `minecraft:cutout`），方块状态覆盖原版全部状态变体；`FormAssetReferenceTest` 校验 13 个 blockstate、43 个方块模型、22 个物品模型与所有贴图引用。
  - 客户端 tint：`presentation/client/FormTint` 注册 `RegisterColorHandlersEvent.Item`（手持/方块物品读栈上 `composition`）与 `RegisterColorHandlersEvent.Block`（读 `FormBlockEntity.composition()`），经 `SubstanceTint.of(ElementTableState.table(), counts)` 计算颜色；渲染只读账本/组件。
- 验证：`FormRulesTest`、`FormTextureTest`、`FormAssetReferenceTest`、`BindingSnapshotPayloadTest`、`FormBindingGameTests`、`FormMaterializationGameTests`（9 个手持 Form 往返 + 13 个方块 Form 放置/组成同步/破坏掉落往返）；`runGameTestServer` 114/114 通过，启动日志 `forms: 22 entries`、`binding audit formUnknown=277 formViolation=0`。

---

## 11.6 Form 属性投影 / 性质 / 相变反应 / 形变合成（2026-12-15 已实现）

### A/C：材质 → Form 派生属性视图

- 数据规则：`data/elesora/rules/form_properties.json`（`FormPropertiesRules`，`RuleDefaults` 合并加载）。
  - `base`：硬度/爆炸抗性/发光/摩擦/声音/热导/导电/可燃性的公式系数与上下限；
  - `forms`：22 个 Form 的形状修正与可行性约束（`hardness/blast/light/friction/sound_volume/sound_pitch/thermal_conductivity/heat_capacity/conductivity/flammability` 乘数与 `min_cohesion/min_stability/max_porosity/max_polarity`）。
- 派生视图：`materialize/form/FormProperties`：
  - 由 `ElementTable` + `CompositionData` → `CompoundGenerator` / `CompoundMetrics` / `PropertyCalculator` / `HeatCapacity` / `PorosityRules` 计算；
  - 输出 `hardness / blastResistance / light / friction / soundVolume / soundPitch / thermalConductivity / heatCapacity / conductivity / flammability / porosity / energy / stability / formValid`；
  - 同一材质换 Form 只改变形状修正，不复制元素数值；空组成退化为中性默认；`FormMaterializer.item/blockItem` 物化前检查 `formValid`；
  - 不写入 blockstate、不写回 BE；材料变化只让派生视图失效。
- 方块动态逻辑（`FormBlockBehavior` + `FormBlocks` 13 个内嵌类覆盖）：
  - `getDestroyProgress`（硬度）、`getExplosionResistance`（爆炸抗性）、`getFriction`（摩擦）、`getSoundType`（音量/音高，保留原版音效事件）、`getLightEmission` + `hasDynamicLightEmission`（发光）；
  - 无 BE/无组成时回退原版静态属性；固有形状类（slab/stairs/wall/fence/fence_gate/door/trapdoor/pane/bars/pillar/carpet/cluster）的连接/朝向/开关状态逻辑完全保留，material 不进入 blockstate。
- 验证：`FormPropertiesTest`（规则覆盖全部 Form、材质驱动属性差异、形态改变属性、约束判定 formValid、空材料中性）；`FormMaterializationGameTests.formBlockPropertiesProjectFromMaterial`（同 form 不同 material 的 blockstate 相同，硬度/爆炸抗性/发光/摩擦/声音取值与投影一致，且与 BE 组成同步）。

### B：温度 / 相变 / 表面反应

- 热状态原语：`FormBlockEntity` 保存 `composition` 与 `temperature`（clamp 到 `rules/heat.json`），支持 NBT 持久化与 `getUpdateTag/getUpdatePacket` 同步；`HeatData` + `elesora:heat` 条件 DataComponent 用于物品温度，`FormHeat` 量化（0.1K）、仅当 `T > ambient + ε` 时保留、冷却自动删除；方块破坏掉落时保留热量组件，门上下半共享。
- 相变：`FormThermal.state` 用 `PhaseResolver` 从 material + T/P 派生 `Phase`、熔/沸点、热容、潜热；`FormThermal.tryTransition` 在非固相时将 Form 方块物化为液体（`LiquidFieldManager.add`）或气体（`FieldManager.injectGas`），写 `HeatLedger.balanceSensible` + latent/environment 闭合；`FormBlock` 默认 ticker 每 20 tick 松弛温度并尝试相变（仅 `rules/form_kinetics.json` 配置的间隔；未加热/无温差不会误触发）。
- 反应：`FormReaction` 把 BE 组成 / 邻近气体作为反应物调用 `ReactionEngine.evaluate(ReactionContext)`；`find` 只接受非 phase、速率 > 0、原子守恒且组成确实变化的通道；`reactAt` 吸收气体（`FieldManager.absorbGas`）并把通道 `productAtoms` 派生为新 `CompositionData` 更新 BE，ΔG 通过 `FormHeat.exchange` 记入热账；反应只改状态原语，不写 blockstate（必要时再走 Form 切换/相变）。规则：`rules/form_kinetics.json`（松弛/反应间隔、气体反应半径/摩尔量/热量缩放）。
- 验证：`FormThermalTest`（温压相态、反应通道原子守恒与产物组成）；`FormMaterializationGameTests.formHeatTransitionsToLiquidAndConservesLedger`（升温固→液、BEs/物品加热组件量化与冷却移除、热账守恒）；`formReactionUpdatesCompositionWithoutBlockstateChange`（产物组成由通道派生、更新 BE 且 blockstate 不变）。

### D：Form 形变合成（数量单位单一 owner）

- `rules/form_conversions.json`（`FormConversionRules`）：
  - `units` 为每个 Form 的 canonical material 单位（`nugget/shard=1`，`ingot/dust/raw/gem/brick=9`，`plate/rod=3`，`block/pillar=81`，`slab/stairs/wall/fence/fence_gate/door/trapdoor=27`，`pane/bars/carpet/cluster=9`）；
  - `conversions` 是有序形变规则（`id/input/output/station`）：机械/形状变换在 `crafting`，粉碎在 `grinding`，还原/熔炼在 `furnace` 等；材料身份不变，只改 Form 与数量。
  - 形态变换单位与 `binding/volume/*.json` 的物理体积分开：volume 仍归 `VolumeModel`；Form 换算数量唯一归 `rules/form_conversions.json`，不在配方里写死 9/3。
- 纯逻辑：`FormConversion`：`plan` 校验规则/整除/堆叠上限，`convertUnits`/`convertStack`/`convert` 产出目标 Form 栈，复制组成与热量组件；不整除（如单个 ingot→block）返回空。
- 原版适配：`ModRecipes` 注册 `elesora:form_conversion`（`FormConversionRecipe` 基于 `CustomRecipe`，`SimpleCraftingRecipeSerializer`），`data/elesora/recipe/form_conversion.json` 启动加载；合成格只接受同 Form/同组成的 Form 物品，按槽位数量汇总 unit，调用 `FormConversion` 输出；`CraftingComposition` 跳过已有 `composition` 的产物避免覆盖。
- 验证：`FormConversionTest`（规则覆盖、单位整除守恒、station 过滤）；`FormMaterializationGameTests.formConversionItemsConserveAtomsAndHeat`（block→9 ingot、ingot→3 plate、单 ingot→block 拒绝、9 ingot→block 往返、组成/热量保留与原子守恒）；`formConversionRecipeTransformsGridAndIsLoaded`（配方已加载、合成格 block→9 ingot 输出）。

### 特殊性质 capability 层（TNT / 红石等）

- `rules/form_capabilities.json`（`FormCapabilitiesRules`）：
  - `capabilities` 用派生标量阈值划分能力：`conductive`、`explosive`、`flammable`、`thermal_conductor`、`structural`；不写具体物品/元素/材料名；
  - `electrical.max_attenuation` 控制导电体的信号衰减；`explosive.radius_base/radius_energy_scale/radius_max` 由 material 能量派生爆炸半径。
- 通用行为：`FormCapabilities.of(FormProperties)` 返回 capability 集；`FormElectrical.conductive/transmit` 计算导电资格与信号衰减；`FormExplosive.explosive/power/detonate` 按能力 + 能量计算爆炸半径并走通用 `Level.explode`（不写 TNT 类特判）。后续可把原版 TNT/红石通过 binding/adapter 接到同一能力，逻辑组件（中继器/比较器/活塞等）仍留 domain/assembly。
- 验证：`FormPropertiesTest.capabilitiesDeriveElectricalAndExplosiveBehavior`（导通/绝缘材料区分、信号衰减、爆炸 power/非爆炸物 0）；规则启动日志 `form capabilities: 5 entries`。

### 显示 / 连接 / 命名 / 有效性修复（2026-12-15 追加）

- **物品全透明**：`ItemRenderer.renderQuadList` 按 ARGB32 乘色，`FormTint` 原先返回 `0xRRGGBB`（alpha=0）导致所有带 `tintindex:0` 的 Form 物品与手持方块物品完全透明。现统一返回 `0xFF000000 | rgb`，无组成/未同步元素表时使用不透明 `SubstanceTint.NEUTRAL`；方块颜色也统一不透明。
- **门/活板门透明**：`tools/generate_form_models.py` 为 `door`/`trapdoor` 全部模型写入 `render_type: minecraft:cutout`（与 pane/bars/cluster 一致）；贴图保留 alpha。
- **手持/GUI 显示错位**：模型生成器递归展平时原先用子模型 `display` 整块覆盖父 `display`，丢失 `block/block`、`thin_block` 的 thirdperson/firstperson/gui/fixed 变换；现改为按 transform 键深合并。`FormAssetReferenceTest` 校验 wall/fence/fence_gate/stairs/trapdoor 的 gui/fixed/thirdperson_righthand/firstperson_righthand 均存在。
- **贴图对比度**：贴图生成器对每张可见像素亮度做 min/max 拉伸并映射到 0.22–1.0，避免浅色材料（如 brick/iron_block）在白 tint 下近似空白；重新生成全部 item/block Form 贴图。
- **连接行为**：Form fence 覆写 `connectsTo` 连接同 Form 栅栏与栅栏门；Form wall 实现与 Form wall/fence gate/IronBars 的连接状态更新；Form fence gate 覆写 `getStateForPlacement/updateShape` 识别 Form wall 的 `IN_WALL`；Form pane/bars 覆写 `getStateForPlacement/updateShape` 连接 Form wall/IronBars。新增 `FormMaterializationGameTests.formConnectionsAndFenceGateWork` 验证 fence↔fence、wall↔wall、pane↔wall、fence↔gate 连接及 gate 右键开关。
- **动态名称/属性**：`presentation/text/FormNames` + `FormItem`/`FormBlockItem` overrides `getDescriptionId/getName`：有 `composition` 时显示 `formula + form 名`（`elesora.form.named`），无组成时显示形态名；13 个 `FormBlock` 内嵌类覆写 `Block.getName()`；`BindingTooltip` 在 Shift 详情中追加 `FormProperties` 的 hardness/blast/light/thermal/conductivity/flammability 行。语言键加入 `assets/elesora/lang/en_us.json` 与 `zh_cn.json`（`elesora.form.<form>`、`elesora.form.named`、`elesora.form.tooltip.*`）。
- **Form 有效性**：`FormProperties` 增加派生 `phase` 与 `envelopeSolid` 字段；`formValid` 要求世界温度包络（`PhaseEnvelopeHolder` min/max）两端都是 `Phase.SOLID`、满足 profile 与 `forms.json` 的 `requires`。`forms.json` 已接入 `requires`（`elesora:material_property` 派生属性谓词与组合子，拒绝物品白名单）；pane/bars/pillar/carpet/gem/ingot/plate/rod/brick/shard 的约束已迁入 `requires`，`form_properties.json` 不再重复保存这些阈值。
- 验证：`FormAssetReferenceTest`（cutout 与 display 完整性）、`FormTextureTest`（灰度高对比贴图）、`FormPropertiesTest.formValidityRejectsNonSolidAndUnsuitableGlass`、`FormMaterializationGameTests.formConnectionsAndFenceGateWork`、`formNamesAndValidityBindToMaterial`。

### Form 物理/热/反应/能力后续固化（2026-12-15 追加）

- **固相热账与物品热 tick**：`FormBlockIndex`/`FormBlockArchive` 将已加载和未加载 Form 方块热计入 `HeatLedger.Report.solids`；`HeatLedger.Report.items` 汇总背包/物品实体显热；`FormItemHeat` 按环境温度冷却并写 `environment`，过热物品通过 `FormThermal.overheatItem` 转入 liquid/gas 并闭合 total。`FormHeat.exchangeItem/merge/capacity(ItemStack)` 提供统一热量算子。
- **相变闭环与潜热平台**：`FormThermal.tryTransition` 在 `T_m/T_b` 处钉温，按过量显热累积 `phaseChangeProgress`（持久化于 `FormBlockEntity`），进度满 1 才完成液相/气相物化；`FormThermal.solidifyLiquid/depositGas` 实现 liquid/gas→solid 反向物化；`saturationLimited` 对密封 enclosure 中的气相/等离子体相变施加 R4 饱和蒸气压限制。
- **结构态与热物性**：`FormBlockEntity`/ItemStack 组件 `elesora:structure` 持久化加工结构；冷却穿过 `T_m/3` 时用 `J = J₀·exp(−B/(ΔT²·T))`、`Da = |dT/dt|/J` 与 `rules/heat.json` 阈值判定 `AMORPHOUS/POLYCRYSTAL/SINGLE_CRYSTAL`，`T>T_m` 清除；`FormProperties` 输出 `solidThermalConductivity`(k_solid) 与经 `InsulationModel` 的 `thermalConductivity`(k_eff)，孔隙率使用实际 `StructureKind`；`InsulationModel` 提供 `surfaceArea/conductance/characteristicLength/biotNumber/lumpedValid`；`EnclosureThermal.wallHeatCapacity/loadWall/saveWall` 与 `EnclosureWallSavedData` 按几何键持久化 `T_wall/C_wall`。
- **多相反应升级**：`FormReaction` 支持固-气/固-固/固-液接触；`Catalyst` 字段与 `catalystAt`/`regenerateCatalyst` 实现高孔隙率催化表面、位点占用/失活/恢复；`specificSurface/diffusionFactor/diffusionGradientFactor/progressStep/equilibriumFactor` 进入进度与平衡/逆向选择；`reversePartnerMoles` 按 `StoichEntry.coefficient` 计量，`releasePartner` 向多邻接气/液/固格回吐并闭合热账，支持 blocked fallback。
- **能力接线**：爆炸型 Form 在 `neighborChanged` 收到红石信号时调用 `FormExplosive.detonate`；导电型 Form 通过 `isSignalSource/getSignal` 与 `FormElectrical.transmit` 实现逐格衰减发射（带递归访问保护）。
- **FormPhysical 与 units/volume 统一**：`rules/form_conversions.json` 的 22 个 units 以 `S=2073600` 与 `VolumeModel` 体积统一（`volume = units / S`，例如 block=2073600、ingot=230400、nugget=25600、slab=1036800）；`binding/volume/form_*.json` 为 9 个手持 Form 提供精确 ID 体积，`VolumeModel` 精确 ID 优先于 tag/默认值；`FormPhysical` 提供 `volume/mass/density/volumeOfUnits/conservesMass/conservesVolume`，全 22 Form 体积/units 比例与密度一致性由 GameTest 校验。
- 验证：最新基线 `gradlew test --rerun-tasks` 434/0、`runGameTestServer` 135/135、`gradlew build` 成功。

---

## 12. 本版押后（与讨论一致）

- 原版 source/flow 的物理守恒重写：A1 只对工程边界与我们的流体严格守恒；
- 围起来的水转有限系统（A2/A3）；
- 液体 + 气体 + 桶瓶的跨账本总审计（Q5 a；`HeatLedger` 仅覆盖热账）；
- 下雨打湿的天气钩子；
- 分层流动（哪一层先流出去）。

已移除的旧押后项：reservoir 容量/回灌/取液扣热、温度进 cell、热容加权混合、野外岩浆储库已在 §10.5 / §11 实现（LQ11–LQ19）。
