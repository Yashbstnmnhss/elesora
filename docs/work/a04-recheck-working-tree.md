# A04 复跑：主目录当前工作树（含未提交液体改动）2026-12-21

状态：只读审计，未修改主目录任何文件，也未代用户提交其未提交改动。基线是 `D:\AGSLGame\workspace\mc\elesora` 当前工作树（69 行 `git status`，其中液体相关改动仍在进行中）；报告写在隔离 worktree。

## 命令与实际输出

`python tools/audit-datapack.py`（cwd = 主目录）：

```
files: 377
periodic law variation:
  no-variation: none
lookup-table violations:
  none
unknown keys:
  container_view container_view\milk_bucket.json ('fluid_carrier',)
  contribution contribution\heat\impact_dragon_fireball.json ('entities',)
  contribution contribution\heat\impact_fireball.json ('entities',)
  contribution contribution\heat\impact_small_fireball.json ('entities',)
duplicate definitions:
  conversion entries= 1615 duplicates= 0
  projection entries= 8 duplicates= 0
  reaction entries= 64 duplicates= 0
  variant entries= 40 duplicates= 0
```

相比 HEAD 基线（374 文件）多出 3 个 `binding/variant/physical_raw_*.json`；无 lookup-table 违规、无重复定义。

## 进行中数据/代码一致性核对

| 新字段/文件 | 数据 | 代码契约 | 结论 |
|---|---|---|---|
| `binding/container_view/milk_bucket.json` 的 `fluid_carrier` | `data/.../container_view/milk_bucket.json:4` `true` | `ContainerViewSpec.java:10,30` 解码 `fluid_carrier`；`ContainerView.java:77` 用它跳过 `"fluid"` reader 的双记账 | **合法且被消费**，工具报 unknown 是白名单漂移（D9） |
| `rules/fluid.json` 的 `mixing.diffusion_rate` | `diffusion_rate: 0.05` | `FluidRules.java:229,237` `Mixing` 有 `diffusionRate`，`optionalFieldOf("diffusion_rate", 0.05)` | 合法，默认值与数据一致 |
| `binding/variant/physical_raw_{iron,copper,gold}.json` | 各含 `kind=physical`、`base=minecraft:raw_*`、`members=[minecraft:raw_*_block]` | `VariantSpec.java:11,18-36` 要求 `kind/base/members`，members 非空；数据中字段名完全匹配 | 可解码；与 `binding/projection/raw_{iron,copper,gold}_family.json` 的 `elesora:item_id` 目标一致 |
| 3 个 `contribution/heat/impact*fireball.json` 的 `entities` | 既有数据 | `ContributionSpec.java:15,45-53` 解码；`BindingRules.java:108-115`、`BindingSolver.java:785,804` 消费 | D7 已知假阳性，仍成立 |

## 结论与边界

- 当前工作树数据层**未确认新缺陷**：没有答案落盘、没有重复、引用与变体合法，新字段都有 codec 与消费点。
- 工具白名单仍需修 `entities`（D7）与 `container_view.fluid_carrier`（D9，本轮新增登记）；这是本地 gitignored 工具的漂移，不影响运行期账本。
- 未运行 GameTestServer / 单测（本切片只读数据；329/329 的通过基线来自合并后的干净 HEAD，不含这里的新液体代码）。**用户提交其液体改动后必须在合并基线重跑**，本轮不代提交、不声称该基线已验证。

## 覆盖

scope `a04-working-tree-recheck`：上述 8 个文件由 `audit-coverage.ps1 -Record/-DeclareComplete` 登记，全部来自主目录当前工作树的绝对路径。
