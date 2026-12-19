# G11 审计：生物 domain 资源、运行期消费者与测试

状态：已完成（只读）。基线 `9918257`。未修改任何生产代码或数据。

## 分类表

| 数据族 | 文件数 | 可解码 | 运行期消费者 | 现有测试 | 判定 |
|---|---|---|---|---|---|
| `binding/organ` | 4 | `OrganSpec` | `OrganHolder` → `Biomass.of`、`DropBiologySource`、`GeneratedSources`、`BiologyAudit`、`BiologyTooltip` | `BiologyAuditTest`、`PlantDataShapeTest`、`RefactorDataShapeTest` | 使用中 |
| `binding/environment` | 6 | `EnvironmentSpec` | `EnvironmentHolder.derive` → `Biomass.of`、`BiologyAudit`、`BiologyTooltip` | 同上 | 使用中 |
| `binding/niche` | 9 | `NicheSpec` | `NicheHolder` → `Elesora` 装备属性生成（Elesora.java:2155,2209,2217） | `RefactorDataShapeTest` | 使用中 |
| `binding/medium` | 6 | `MediumSpec` | `MediumHolder` → `ReactionDelta`（item/role 查询） | `RefactorDataShapeTest` | 使用中 |
| `binding/role` | 10 | `RoleSpec` | `RoleHolder.select` → `Biomass`、`ReactionDelta`、`BiologyAudit` | `RefactorDataShapeTest` | 使用中 |
| `binding/absorbent` | 1 | `AbsorbentSpec` | `AbsorbentSpec.Holder.match` → `ContentCapacity`、`LiquidFieldManager`、`Wetting`、`SpongeContent`、`LiquidFieldRenderer` | `SpongeContentGameTests`、`H1WbSpongeBoundaryGameTests`、`WaterloggedWettingGameTests` | 使用中 |
| `binding/atmosphere` | 3 | `AtmosphereSpec` | 仅 `AtmosphereHolder.set/size`；`AtmosphereHolder.of` 无调用者 | 无专属测试（`RefactorSnapshotMovementTest` 只核对快照字段） | **只加载、未查询（草案）** |
| `binding/geo_environment` | 2 | `GeoEnvironmentSpec` | 仅 `GeoEnvironmentHolder.set`；`byId/all` 无调用者 | `MassFactorTest` 只解码并与质量因子算术对照，不读 Holder | **只加载、未查询（草案）** |

## 结论

- 生物材料生成实际使用 organ/environment/role/medium/niche/absorbent；没有发现“声明使用但 Holder 为空”的路径。
- `atmosphere` 与 `geo_environment` 目前是纯数据草案：能被 codec 解析并通过数据形状测试，但不影响运行期行为。不能据此声称大气或地质环境已参与物理。
- `binding/domain` 下的文件属于 domain 投影系统（`Domains.apply`），不在此表重复统计。

## 未覆盖

- 未运行服务端 smoke 或 GameTest；以上为静态引用与现有测试证据。
- 未审计各 JSON 条目的具体数值是否被玩家存档引用。
