# Elesora 命令速查

输入 `/elesora` 或 `/elesora help` 查看当前可用入口。输入分组名后按 Tab 补全参数。旧路径仍可用于已有脚本。

| 分组 | 子命令 | 用途 |
| --- | --- | --- |
| `inspect` | `biology food brewing fireworks equipment crops notation` | 查询生物、食物、酿造、烟花、装备、作物和记法 |
| `binding` | `hand stats verify audit dump sanity ignored reset` | 查看手持物绑定、校验、导出或重建绑定 |
| `liquid` | `cell layers evolve condense` | 放置液体、生成分层、推进演化和冷凝 |
| `gas` | `burst formula rooms clear` | 注入、检查或清除气体 |
| `container` | `get set clear` | 查询或修改容器内容 |
| `world` | `ambient enclosure field` | 查看环境、围护空间和场 |
| `science` | `table compounds thermo react` | 查看元素表、化合物、热力学和反应 |
| `item` | `potion defect enchant name` | 药水、缺陷、附魔和命名 |
| `debug` | `scene` | 预览或创建测试场景 |

检查矿物时，分别手持粗矿、锭、粒和储存块运行 `/elesora binding hand`，再用 `/elesora binding dump` 对照导出表。含脉石的矿石应核对矿物组分。块和粒的总质量按换算数量变化。

旧的 `mvp` 改用 `inspect`，`audit` 改用 `binding audit`，`liquidcell` 和 `liquidlayers` 分别改用 `liquid cell` 和 `liquid layers`。原来的环境、科学和物品命令分别加上表中的分组名。

**会改动世界的命令**包括裸命令 `/elesora liquid`、`/elesora binding reset` 和清除操作。`/elesora debug scene ~ ~ ~ 6` 仅预览，加上 `confirm` 会改写范围内的方块和液体账本。
