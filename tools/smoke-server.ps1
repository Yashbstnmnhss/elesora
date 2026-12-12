param(
    [int]$Seconds = 120,
    [string]$Root = 'D:\AGSLGame\workspace\mc\elesora'
)

$ErrorActionPreference = 'SilentlyContinue'
$log = Join-Path $Root 'run\logs\latest.log'
$gradlew = Join-Path $Root 'gradlew.bat'

if (Test-Path $log) { Remove-Item -Path $log -Force }

Get-CimInstance Win32_Process -Filter "name='java.exe'" |
    Where-Object { $_.CommandLine -match 'forgeserverdev' -or $_.CommandLine -match [regex]::Escape($Root) } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force }

$proc = Start-Process -FilePath $gradlew -ArgumentList 'runServer','--no-daemon','--console=plain' `
    -WorkingDirectory $Root -PassThru -WindowStyle Hidden

$started = Get-Date
$deadline = (Get-Date).AddSeconds($Seconds)
$seen = $false
$failed = $false
while ((Get-Date) -lt $deadline) {
    if (Test-Path $log) {
        $item = Get-Item $log
        if ($item.LastWriteTime -gt $started) {
            $content = Get-Content $log -Raw
            if ($content -match 'binding dump') { $seen = $true; break }
            if ($content -match 'Failed to start the minecraft server') { $failed = $true; break }
        }
    }
    Start-Sleep -Milliseconds 500
}

if (Test-Path $log) {
    Select-String -Path $log -Pattern 'binding rules loaded|recipe families|binding coverage|binding opaque|mixture e.g.|ingredientOnly e.g.|orphan e.g.|binding samples|binding dump|binding audit|Done \(' |
        ForEach-Object { $_.Line }
}

if (-not $seen) {
    if ($failed) {
        "SMOKE: server failed to start"
        Select-String -Path $log -Pattern 'Failed to start|DirectoryLock|locked|Exception' |
            Select-Object -First 3 | ForEach-Object { $_.Line }
    } else {
        "SMOKE: no coverage line within $Seconds s"
    }
}

Get-CimInstance Win32_Process -Filter "name='java.exe'" |
    Where-Object { $_.CommandLine -match 'forgeserverdev' -or $_.CommandLine -match [regex]::Escape($Root) } |
    ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
if (-not $proc.HasExited) { Stop-Process -Id $proc.Id -Force }
"SMOKE: stopped"
