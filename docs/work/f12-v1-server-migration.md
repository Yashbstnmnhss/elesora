# F12 证据：隔离服务端读取版本 1 主档并重启

状态：已完成（隔离服务端两轮运行）。基线 `188bc30`。worktree `f12-v1-server-migration`。
范围：正常启动/关服，**不是断电实验**；只证明服务端迁移入口与 v2 重载，不证明磁盘原子性。

## 旧档来源

- 文件：`build/h1-r7-checkpoint-evidence/checkpoint.v1.dat`（500 B），由 `FluidCheckpointTest` 的真实保存路径 `NbtIo.writeCompressed` 产出，不是玩家世界文件。
- SHA-256（预置前）：`F6DF9A515104D337A99DC25293BA44532146090A8584A6B715C0F0E750376D11`。
- 内容（临时 NBT 读取器实测）：`version=1`，`field.cells=1`，`reservoirs.states=1`，`gas.nodes=2`，无 `heat`/`environment`/`exchanges`。
- 预置位置：worktree 的 `run/world/data/elesora_fluids.dat`（overworld 维度数据，`FluidCheckpoint.NAME = elesora_fluids`）。

## 运行 A：服务端读取 v1

命令：`.\gradlew.bat runGameTestServer --offline`（worktree 内，`build/f12-runA.log`）。
结果：`BUILD SUCCESSFUL in 1m 3s`；`326 GAME TESTS COMPLETE`；`All 326 required tests passed :)`。
关服后文件：174 B，SHA-256 `F901A7D79CB90BDA115DC347B92C517EDE71A73B9A1AB9EB1C1BCB8DBC0D7583`。
读取结果：`version=2`，`reservoirs.states=1`，`field.cells=0`，`gas.nodes=0`，`heat.latent=2477790.30…`，`environment={moles=20.5, volume=3.8}`，`exchanges={}`。
没有 `Incomplete or unsupported legacy fluid checkpoint` / `Refusing to replace` 异常。

## 运行 B：v2 重启

命令：同上（`build/f12-runB.log`）。
结果：`BUILD SUCCESSFUL in 44s`；`326 GAME TESTS COMPLETE`；`All 326 required tests passed :)`。
关服后文件：SHA-256 `19B2B37791E984A7F6B6ED081A9208708EBE2A3BD02C198C8DB12BBCC39B1EA1`；仍为 `version=2`，无迁移异常。哈希变化来自运行期热量/环境账变化（这是活状态文件），不是格式变化。

## 能证明与不能证明

能证明：
- 隔离服务端能在真实世界加载路径上读入 v1、迁移为 v2 并正常跑完 326 个 GameTest，且 v2 可再次加载。
- reservoir 状态在迁移后保留（两轮均为 1 条）。

不能证明：
- **逐物种库存等价**：GameTest 会 `ContentField.clear()` / 清空气体，运行结束时 field/gas 已被测试清空，无法从最终文件判断迁移是否完整；该部分仍只有 `FluidCheckpointTest` 的内存级证据。
- 断电、跨文件原子性或磁盘写序；两轮都是正常关服。
- 玩家世界中带有 legacy 分档（`elesora_liquid` 等旧 SavedData）的真实迁移；本实验没有预置那些旧文件。

## 未覆盖

- 未使用 `tools/h1-r6-world-restore.ps1`（它需要带标记、无 `.git` 的完整隔离工程副本）；本实验用 worktree + 预置维度数据完成。
- 未做多轮“新旧文件组合”交换；该部分仍属 F08。
