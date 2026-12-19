# F08 证据：隔离世界正常重启与新旧文件组合

状态：已完成（隔离世界四轮真实服务端运行）。基线 `e542208`。
范围：全部为正常启动/`stop` 关服，**不是断电实验**；文件交换在关服后离线进行。

## 设置

- 源快照：worktree `f08-source`（HEAD 快照，无并行未提交改动）。
- 隔离副本：`C:\Users\yang\AppData\Local\Temp\opencode\f08-isolated`，复制时排除 `.git` 文件，写入 `.h1-isolated-project` 标记。
- 工具：`tools/h1-r6-world-restore.ps1 -Root <副本> -SkipBuild`（脚本在已有实验目录时拒绝覆盖；不删除世界）。
- 每轮由 `H1ServerRunner` 启动真实服务端，放置 `elesora:substance` 液格，等待流动后 `save-all`/`stop`。
- 实验报告：副本内 `build/h1-r6-world-restore-report.md`；逐轮日志 `p1/p2/r1/r2.out.log`。

## 四轮结果（均为 exit=0）

| 轮 | 模式 | 结果 |
|---|---|---|
| p1 | producer16（x=15/16） | 初始 15 格 1.0 体积/4 mol、16 格 0.2 体积/0.8 mol；12 s 后两格均 0.6 体积/2.4 mol（已找平）；WAL 754 B `sha256=52FEB4D9…`；heat 100 B `29D4B210…` |
| p2 | producer512（x=511/512） | 先放 512 侧 0.2 体积/0.8 mol 并 `save-all flush`，抓取提交前 `r.1.0.mca`；再放 511 侧（1.0/4.0）并保存；WAL 754 B `4922410E…`；heat 105 B `1AB1191E…` |
| r1 | restart16（复制 p1 世界） | 恢复后 15/16 两格仍为 0.6 体积/2.4 mol，`liquid_revision=1`；温度从 320.5 松弛到 318.8；WAL 哈希不变 `52FEB4D9…`，heat 变为 `57AC801F…` |
| r2 | restart512（复制 p2 世界，把 512 侧 `r.1.0.mca` 换回提交前副本） | `swapped: True`；511 格保持 0.6/2.4（revision 1）；**512 格日志 `Liquid recovery conflict ... revision 0, retaining saved inventory`**，保留旧存档 0.2/0.8，没有部分回放；WAL 哈希不变 `4922410E…`，heat 变为 `FBFEFE5D…` |

## 解释

- **正常重启**（r1）：双方库存完整保留，只有温度按环境松弛，说明正常保存/加载路径不丢物种与体积。
- **新旧文件组合**（r2）：一侧 region 回到提交前、另一侧已是提交后。WAL 的世代/前值校验发现不一致，选择保留磁盘现场并 WARN，而不是把已读到的帧前缀强行回放。这与 `recover` 的“冲突时返回原存档”契约一致。
- 代价是这一对格子会保持**不一致**（一侧 2.4 mol，另一侧 0.8 mol），系统不猜测、不自动补发；需要人工/强模型恢复。跨文件原子性不是已实现保证（`ARCHITECTURE.md:3`）。

## 不能证明

- 断电、磁盘缓存、目录项持久化或真实写序；所有轮次都是正常关服。
- 玩家/实体数据与区块数据的交错保存；本实验只涉及液格方块、维度主档和 WAL。
- 多维度或多次交换后的恢复。

## 复现命令

```
robocopy <worktree> C:\Users\yang\AppData\Local\Temp\opencode\f08-isolated /E /XD .git
# 删除副本中的 .git 文件并写入 .h1-isolated-project
& tools\h1-r6-world-restore.ps1 -Root C:\Users\yang\AppData\Local\Temp\opencode\f08-isolated -SkipBuild
```

## 未覆盖

- 未提交原始世界文件；证据来自脚本报告与日志，重建需按上述命令重跑。
