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

$junitLog = Join-Path $build 'h1-drop-perf-junit.log'
$gametestLog = Join-Path $build 'h1-drop-perf-gametest.log'
$commands = Join-Path $build 'h1-drop-perf-commands.txt'

$junitCommand = '.\gradlew.bat test --tests "com.agsl.elesora.dropped.H1DropPerfBenchmark" --console=plain --rerun-tasks'
$gametestCommand = '.\gradlew.bat runGameTestServer --console=plain'

function Invoke-Logged([string]$command, [string]$log) {
    Add-Content -Path $log -Value "### START $(Get-Date -Format o)"
    Add-Content -Path $log -Value "CMD: $command"
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    Invoke-Expression $command *>&1 | Tee-Object -FilePath $log -Append | Out-Null
    $ErrorActionPreference = $previous
    $code = $LASTEXITCODE
    Add-Content -Path $log -Value "### EXIT=$code END $(Get-Date -Format o)"
    return $code
}

$junitCode = Invoke-Logged $junitCommand $junitLog
$gametestCode = Invoke-Logged $gametestCommand $gametestLog

$lines = @(
    "START $(Get-Date -Format o)",
    "JUNIT: $junitCommand",
    "JUNIT_EXIT=$junitCode",
    "GAMETEST: $gametestCommand",
    "GAMETEST_EXIT=$gametestCode",
    "END $(Get-Date -Format o)"
)
Set-Content -Path $commands -Value $lines -Encoding UTF8
Write-Host "JUNIT_EXIT=$junitCode GAMETEST_EXIT=$gametestCode"
Write-Host "COMMANDS=$commands"
