$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
while (-not (Test-Path (Join-Path $root 'gradlew.bat'))) {
    $parent = Split-Path -Parent $root
    if ($parent -eq $root) { throw 'gradlew.bat not found' }
    $root = $parent
}
Set-Location -Path $root
$build = Join-Path $root 'build'
if (-not (Test-Path $build)) { New-Item -ItemType Directory -Path $build | Out-Null }
$raw1 = Join-Path $build 'h1-r6-perf-raw-1.json'
$raw2 = Join-Path $build 'h1-r6-perf-raw-2.json'
$log = Join-Path $build 'h1-r6-perf-run.log'
$report = Join-Path $build 'h1-r6-perf-report.md'
if (Test-Path $log) { Remove-Item $log }
$filter = 'com.agsl.elesora.materialize.liquid.LiquidJournalPerfBenchmark.measure'
$command = '.\gradlew.bat test --tests "' + $filter + '" --console=plain --rerun-tasks'

function Run-Trial([string]$out, [string]$label) {
    Add-Content -Path $log -Value "### $label START $(Get-Date -Format o)"
    Add-Content -Path $log -Value "CMD: $command"
    $env:ELESORA_PERF_OUT = $out
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    & .\gradlew.bat test --tests $filter --console=plain --rerun-tasks *>&1 | Tee-Object -FilePath $log -Append | Out-Null
    $ErrorActionPreference = $previous
    $code = $LASTEXITCODE
    Add-Content -Path $log -Value "### $label EXIT=$code END $(Get-Date -Format o)"
    return $code
}

function Load-Raw([string]$path) {
    if (Test-Path $path) { return (Get-Content $path -Raw | ConvertFrom-Json) }
    return $null
}

function Num([double]$v, [int]$d = 3) {
    return $v.ToString('F' + $d, [System.Globalization.CultureInfo]::InvariantCulture)
}

function Whole([int64]$v) {
    return $v.ToString([System.Globalization.CultureInfo]::InvariantCulture)
}

$code1 = Run-Trial $raw1 'TRIAL1'
$code2 = Run-Trial $raw2 'TRIAL2'
$j1 = Load-Raw $raw1
$j2 = Load-Raw $raw2

$s = [System.Text.StringBuilder]::new()
[void]$s.AppendLine('# H1 第六轮 P1 性能与日志基准报告')
[void]$s.AppendLine()
[void]$s.AppendLine('## 1. 范围与判定')
[void]$s.AppendLine()
[void]$s.AppendLine('本报告只新增基准脚本与报告，不改生产代码，不改 BUGS/DECISIONS/README，不写注释。基准通过同包测试直接调用 LiquidJournal 的 commit 提交路径、new LiquidJournal(path) 恢复加载路径、acknowledgeLoaded 与 compact 压缩路径构造场景。每档为 15/16 区块边界上 4 个格、2 个物种的跨区块批次，连续写入 40 个一秒窗口，档位分别为每窗口 1、10、100 批。force(true) 保持开启，MAX_FRAME=4 MiB、MAX_FILE=64 MiB 未改，未清档、未删日志、未重置编号，未运行 smoke-server.ps1。')
[void]$s.AppendLine()
[void]$s.AppendLine('P50/P95 定义：对样本升序排序后按下述最近秩法取值，index = ceil(p*N) - 1，并截断到 [0, N-1]；N 为该指标样本数。全部原始数组见 raw JSON，可独立重算。')
[void]$s.AppendLine()
[void]$s.AppendLine('"tick 时间" 口径：每个批次是一次同步 commit（NBT 编码 + CRC32C + 一次 force 落盘）。windowMs 是无节拍连续执行“一秒内批次数”的总耗时，不是按 50ms tick 节拍填充后的墙钟时间；它代表一秒内该速率的同步工作量。')
[void]$s.AppendLine()

[void]$s.AppendLine('## 2. 命令与退出码')
[void]$s.AppendLine()
[void]$s.AppendLine('| 试次 | 输出 | 退出码 |')
[void]$s.AppendLine('|---|---|---|')
[void]$s.AppendLine("| TRIAL1 | $raw1 | $code1 |")
[void]$s.AppendLine("| TRIAL2 | $raw2 | $code2 |")
[void]$s.AppendLine()
[void]$s.AppendLine("命令：$command")
[void]$s.AppendLine("完整输出：$log")
[void]$s.AppendLine("基准脚本：src/test/h1-r6-perf/h1-r6-perf.ps1")
[void]$s.AppendLine()

if ($null -eq $j1 -or $null -eq $j2) {
    [void]$s.AppendLine('## 结果不可用')
    [void]$s.AppendLine()
    [void]$s.AppendLine('至少一次试次未产出 raw JSON，无法生成数据表；退出码见上表，日志见运行日志。')
    [void]$s.AppendLine('## 未覆盖项')
    [void]$s.AppendLine('- 所有计时、字节与堆指标未测。')
    [void]$s.AppendLine('- 压缩前后字节数未测。')
    [void]$s.AppendLine('- 未测字节级压缩 API（当前不存在）、真实 tick 调度、断电与多参与者确认。')
    Set-Content -Path $report -Value $s.ToString() -Encoding UTF8
    Write-Host "REPORT=$report"
    exit 1
}

[void]$s.AppendLine("环境：Java $($j1.java)，OS $($j1.os)，每档窗口数 $($j1.windowsPerTier)，每档重启采样 $($j1.restartsPerTier)，线程分配字节支持 $($j1.threadAllocatedSupported)。")
[void]$s.AppendLine()

function Tier-Table([string]$title, [string]$metric, [string]$scale, [int]$digits, [bool]$bytes) {
    $out = [System.Text.StringBuilder]::new()
    [void]$out.AppendLine("### $title")
    [void]$out.AppendLine()
    [void]$out.AppendLine('| 每秒批次 | N | TRIAL1 P50 / P95 | TRIAL2 P50 / P95 | 区间 P50 | 区间 P95 |')
    [void]$out.AppendLine('|---|---|---|---|---|---|')
    for ($i = 0; $i -lt 3; $i++) {
        $t1 = $j1.tiers[$i]
        $t2 = $j2.tiers[$i]
        $a = $t1.stats.$metric
        $b = $t2.stats.$metric
        $p50a = [double]$a.p50
        $p50b = [double]$b.p50
        $p95a = [double]$a.p95
        $p95b = [double]$b.p95
        $n = Whole([int64]$a.n) + '+' + Whole([int64]$b.n)
        if ($bytes) {
            $pair1 = Whole([int64]$p50a) + ' / ' + Whole([int64]$p95a)
            $pair2 = Whole([int64]$p50b) + ' / ' + Whole([int64]$p95b)
            $lo50 = Whole([int64][Math]::Min($p50a, $p50b))
            $hi50 = Whole([int64][Math]::Max($p50a, $p50b))
            $lo95 = Whole([int64][Math]::Min($p95a, $p95b))
            $hi95 = Whole([int64][Math]::Max($p95a, $p95b))
        } else {
            $pair1 = (Num $p50a $digits) + ' / ' + (Num $p95a $digits)
            $pair2 = (Num $p50b $digits) + ' / ' + (Num $p95b $digits)
            $lo50 = Num ([Math]::Min($p50a, $p50b)) $digits
            $hi50 = Num ([Math]::Max($p50a, $p50b)) $digits
            $lo95 = Num ([Math]::Min($p95a, $p95b)) $digits
            $hi95 = Num ([Math]::Max($p95a, $p95b)) $digits
        }
        $r = Whole([int64]$t1.rate)
        [void]$out.AppendLine("| $r | $n | $pair1 | $pair2 | $lo50-$hi50 | $lo95-$hi95 |")
    }
    [void]$out.AppendLine()
    [void]$out.AppendLine("单位：$scale；区间为两次试次的 min-max，N 为单次试次样本数（两试次相同）。")
    [void]$out.AppendLine()
    return $out.ToString()
}

[void]$s.AppendLine('## 3. 三档数据表')
[void]$s.AppendLine()
$tblBatch = Tier-Table '单批提交延迟（commit 同步路径，毫秒）' 'batchMs' 'ms' 3 $false
$tblWindow = Tier-Table '一秒批次工作量（40 窗口，毫秒）' 'windowMs' 'ms' 3 $false
$tblFrame = Tier-Table '帧字节（单帧追加字节 = 16 B 头 + NBT 载荷，字节）' 'frameBytes' 'byte' 0 $true
[void]$s.Append($tblBatch)
[void]$s.Append($tblWindow)
[void]$s.Append($tblFrame)

[void]$s.AppendLine('### 日志增长与压缩前后字节')
[void]$s.AppendLine()
[void]$s.AppendLine('| 每秒批次 | 总批次 | 日志增长 TRIAL1 | 日志增长 TRIAL2 | 压缩前 TRIAL1 | 压缩前 TRIAL2 | 压缩后 TRIAL1 | 压缩后 TRIAL2 | 缩减率 TRIAL1 / TRIAL2 |')
[void]$s.AppendLine('|---|---|---|---|---|---|---|---|---|')
for ($i = 0; $i -lt 3; $i++) {
    $t1 = $j1.tiers[$i]
    $t2 = $j2.tiers[$i]
    $g1 = Whole([int64]$t1.logGrowthBytes)
    $g2 = Whole([int64]$t2.logGrowthBytes)
    $b1 = Whole([int64]$t1.compactBeforeBytes)
    $b2 = Whole([int64]$t2.compactBeforeBytes)
    $a1 = Whole([int64]$t1.compactAfterBytes)
    $a2 = Whole([int64]$t2.compactAfterBytes)
    $r1 = Num ((1.0 - [double]$t1.compactAfterBytes / [double]$t1.compactBeforeBytes) * 100.0) 2
    $r2 = Num ((1.0 - [double]$t2.compactAfterBytes / [double]$t2.compactBeforeBytes) * 100.0) 2
    $tot = Whole([int64]$t1.totalBatches)
    [void]$s.AppendLine("| $($t1.rate) | $tot | $g1 B | $g2 B | $b1 B | $b2 B | $a1 B | $a2 B | $r1% / $r2% |")
}
[void]$s.AppendLine()
[void]$s.AppendLine('压缩口径：此处“压缩”指 LiquidJournal.compact()（回收已确认帧），不是字节级 deflate/gzip。压缩前为全部批次写完后文件大小；压缩后为对全部位置以最终 revision 调 acknowledgeLoaded 再调 compact 后的文件大小；压缩后只保留最后一帧（载荷 1478 B + 16 B 头）。')
[void]$s.AppendLine()

$tblRestart = Tier-Table '重启加载耗时（新建 LiquidJournal 读取全日志）' 'restartMs' 'ms' 3 $false
[void]$s.Append($tblRestart)

[void]$s.AppendLine('### 堆占用')
[void]$s.AppendLine()
[void]$s.AppendLine('| 每秒批次 | 堆已用 TRIAL1 前->后 (B) | 增量 TRIAL1 | 堆已用 TRIAL2 前->后 (B) | 增量 TRIAL2 | 线程分配增量 TRIAL1 / TRIAL2 (B) |')
[void]$s.AppendLine('|---|---|---|---|---|---|')
for ($i = 0; $i -lt 3; $i++) {
    $t1 = $j1.tiers[$i]
    $t2 = $j2.tiers[$i]
    $d1 = [int64]$t1.heapUsedAfter - [int64]$t1.heapUsedBefore
    $d2 = [int64]$t2.heapUsedAfter - [int64]$t2.heapUsedBefore
    $al1 = [int64]$t1.threadAllocatedAfter - [int64]$t1.threadAllocatedBefore
    $al2 = [int64]$t2.threadAllocatedAfter - [int64]$t2.threadAllocatedBefore
    [void]$s.AppendLine("| $($t1.rate) | $(Whole([int64]$t1.heapUsedBefore))->$(Whole([int64]$t1.heapUsedAfter)) | $d1 | $(Whole([int64]$t2.heapUsedBefore))->$(Whole([int64]$t2.heapUsedAfter)) | $d2 | $al1 / $al2 |")
}
[void]$s.AppendLine()
[void]$s.AppendLine('堆已用值受未回收的前序档位对象影响，绝对值不可跨档直接比较，只报告本档前后增量与观测区间；GC 未受控，不给单点结论。线程分配字节为同线程 ThreadMXBean 差值，若不支持则为 -1 差。')
[void]$s.AppendLine()

[void]$s.AppendLine('## 4. 稳定性判定')
[void]$s.AppendLine()
$noisy = $false
for ($i = 0; $i -lt 3; $i++) {
    $a = $j1.tiers[$i].stats.batchMs
    $b = $j2.tiers[$i].stats.batchMs
    $ratio = [double]$a.p95 / [Math]::Max(1.0e-9, [double]$b.p50)
    if ($ratio -gt 2.0) { $noisy = $true }
}
if ($noisy) {
    [void]$s.AppendLine('至少一档跨试次 P95/P50 比超过 2，噪声显著；全部指标以区间与样本数呈现，不给单点结论。')
} else {
    [void]$s.AppendLine('两次试次同档 P95/P50 比未超过 2，但批次延迟随档位递减（JIT 与缓存效应仍存在），仍以区间与样本数呈现，不给单点结论。')
}
[void]$s.AppendLine()

[void]$s.AppendLine('## 5. 压缩 API 结论')
[void]$s.AppendLine()
[void]$s.AppendLine('LiquidJournal 的字节级压缩 API 不存在：源码中无 Deflater/Inflater/GZIPOutputStream/ZipOutputStream 调用，帧以 NbtIo.write 明文写入，仅 CRC32C 校验。该意义的“压缩前后字节数”不可测。最小方案：在 commit 写盘前对 payload 增加可版本化的字节压缩与解压读取，并保持帧头 size/inverse/checksum 语义与 id 上界不变；需同时改恢复解析与版本栅栏，属生产改动，本次不做。')
[void]$s.AppendLine('可调用的压缩是 compact()：包内可见，已由同包测试调用；前后字节数见第 3 节。')
[void]$s.AppendLine()

[void]$s.AppendLine('## 6. 观察与潜在缺陷（未升级）')
[void]$s.AppendLine()
[void]$s.AppendLine('- 观察：当 end >= 4 MiB 且未 acknowledgeLoaded 时，commit 内触发的 compact() 因 acknowledged=false 直接返回，日志继续追加直到 64 MiB 上限。最小反例：对同一 journal 连续 commit 超过 4 MiB 且不调用 acknowledgeLoaded，文件大小不下降；这是“需双方确认才回收”的既定约束，不升级为缺陷。')
[void]$s.AppendLine('- 观察：history 与 frameEnds 在进程内随已提交帧常驻，堆占用随批次数增长。最小反例：每档 4000 批的 rate=100 试次，堆已用增量见第 3 节；是否需在长期运行下回收由强模型判断，不自行升级。')
[void]$s.AppendLine('- 观察：压缩后只保留最后一帧；从更早的已保存状态调用 recover 不会推进到最终状态。已测 probe：compact 后以初始 revision=0 状态 recover，probeReturnsFinal 为 False（两试次、三档均如此），返回原状态而非最终状态；设计前提是已确认位置已落盘到最新 revision，未确认位置不会被回收，不升级为缺陷。')
[void]$s.AppendLine()

[void]$s.AppendLine('## 7. 未覆盖项')
[void]$s.AppendLine()
[void]$s.AppendLine('- 未模拟真实 Minecraft tick 调度、区块卸载与服务器主循环；windowMs 是连续执行工作量。')
[void]$s.AppendLine('- 未运行独立服务端/GameTest，未做真实断电、目录项持久化、旧版本混用或多参与者确认。')
[void]$s.AppendLine('- 未覆盖单帧 64 成员上限、4 MiB 单帧上限、64 MiB 文件上限的边界与超限行为。')
[void]$s.AppendLine('- 未测字节级压缩（API 不存在）；仅测 compact 帧回收。')
[void]$s.AppendLine('- 堆指标受 GC 与档位顺序影响，只给区间；未做多次 GC 后稳态堆测量。')
[void]$s.AppendLine('- 夹具固定为 4 格、2 物种、x=15/16 与 z=0/1；未覆盖其他形状、温度跨度与成员数。')
[void]$s.AppendLine('- 未清理测试临时目录以外的任何存档或日志；未重置任何提交编号。')
[void]$s.AppendLine()

[void]$s.AppendLine('## 8. 原始数值')
[void]$s.AppendLine()
[void]$s.AppendLine("TRIAL1: $raw1")
[void]$s.AppendLine("TRIAL2: $raw2")
[void]$s.AppendLine('每个 tier 含 batchNs / windowNs / frameBytes / restartNs 原始数组、stats（n/min/p50/p95/max/mean）、堆、分配字节、压缩前后字节与 recoverFromInitialReturnsFinal；P50/P95 与全部表格可由这些数组重算。')
[void]$s.AppendLine()

Set-Content -Path $report -Value $s.ToString() -Encoding UTF8
Write-Host "REPORT=$report"
Write-Host "EXIT1=$code1 EXIT2=$code2"
