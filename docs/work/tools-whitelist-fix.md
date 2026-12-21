# 本地审计工具白名单修复（D7/D9，2026-12-21）

状态：修改主目录本地 gitignored 工具 `tools/audit-datapack.py`（`.gitignore:10` `tools`），未改生产代码/数据。该文件不进入 git 提交，提交只含文档记录。

## 问题回顾

- D7：`contribution` 白名单缺 `entities`（3 个合法文件假阳性）；39 个 binding 类型目录中仅 25 个有白名单，14 个（`absorbent/alloy/count/environment/equipment/field/firework/food/geo_environment/motif/organ/potion/storage/value`）完全不检查键名。
- D9：`container_view` 白名单缺 `fluid_carrier`（`milk_bucket.json` 假阳性）。

## 修改

`tools/audit-datapack.py` 的 `WHITELIST`：

1. `container_view` 增加 `fluid_carrier`。
2. `contribution` 增加 `entities`。
3. 为 14 个缺失目录补键集合，字段依据对应 codec/Spec 源码核对（`AbsorbentSpec`、`AlloySpec`、`biology/EnvironmentSpec`、`EquipmentSpec`、`FieldSpec`、`firework/FireworkSpec`、`domain/food/FoodOverrideSpec`、`GeoEnvironmentSpec`、`MotifSpec`、`biology/OrganSpec`、`PotionSpec`、`StorageSpec`、`NumberProviders` 的 `type/value`；`count` 为标量 provider 无对象键，白名单为空集）。

## 验证输出

```
python tools/audit-datapack.py
files: 377
periodic law variation:
  no-variation: none
lookup-table violations:
  none
unknown keys:
  none
duplicate definitions:
  conversion entries= 1615 duplicates= 0
  projection entries= 8 duplicates= 0
  reaction entries= 64 duplicates= 0
  variant entries= 40 duplicates= 0
```

目录覆盖核对（`check_wl.py`）：`dirs 39 whitelist 39`、`unchecked: []`、`obsolete: []`。

## 边界

- 只验证了当前工作树数据（377 文件，含主目录未提交的 3 个 `physical_raw_*.json`）；未运行 GameTest/单测（纯工具脚本改动）。
- 若后续新增 binding 类型目录，需同步补白名单，否则 `unchecked` 会重新出现。
- D7/D9 已在 `docs/BUGS.md` 标记已修复；本地工具修改无法通过 git 追踪，证据为本记录与命令输出。
