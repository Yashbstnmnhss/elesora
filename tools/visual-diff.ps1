param(
    [Parameter(Mandatory = $true)][string]$Dir,
    [string]$Manifest,
    [int]$Step = 8,
    [double]$SpikePct = 25,
    [int]$FrozenTicks = 3
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

if ($Step -lt 1) { throw 'Step must be >= 1' }
if (-not (Test-Path -LiteralPath $Dir -PathType Container)) { throw "Screenshots directory not found: $Dir" }
if ($Manifest -and -not (Test-Path -LiteralPath $Manifest -PathType Leaf)) { throw "Manifest not found: $Manifest" }

$inv = [System.Globalization.CultureInfo]::InvariantCulture

function Get-Prop {
    param($Object, [string]$Name, $Default)
    if ($null -eq $Object) { return $Default }
    $prop = $Object.PSObject.Properties[$Name]
    if ($null -eq $prop -or $null -eq $prop.Value) { return $Default }
    return $prop.Value
}

function Compare-Png {
    param([string]$From, [string]$To, [int]$Step)
    $a = [System.Drawing.Bitmap]::FromFile($From)
    $b = [System.Drawing.Bitmap]::FromFile($To)
    try {
        $w = [Math]::Min($a.Width, $b.Width)
        $h = [Math]::Min($a.Height, $b.Height)
        $sizeDiff = ($a.Width -ne $b.Width) -or ($a.Height -ne $b.Height)
        $sampled = 0
        $changed = 0
        $sum = 0.0
        for ($y = 0; $y -lt $h; $y += $Step) {
            for ($x = 0; $x -lt $w; $x += $Step) {
                $pa = $a.GetPixel($x, $y)
                $pb = $b.GetPixel($x, $y)
                $d = [Math]::Abs([int]$pa.R - [int]$pb.R) + [Math]::Abs([int]$pa.G - [int]$pb.G) + [Math]::Abs([int]$pa.B - [int]$pb.B)
                $sum += $d / 3.0
                if ($d -ne 0) { $changed++ }
                $sampled++
            }
        }
        if ($sizeDiff) {
            $pct = 100.0
        } elseif ($sampled -gt 0) {
            $pct = 100.0 * $changed / $sampled
        } else {
            $pct = 0.0
        }
        $mean = if ($sampled -gt 0) { $sum / $sampled } else { 0.0 }
        return [pscustomobject]@{
            Sampled      = $sampled
            ChangedPixels = $changed
            ChangedPct   = [Math]::Round($pct, 2)
            MeanDelta    = [Math]::Round($mean, 2)
            SizeDiff     = $sizeDiff
        }
    } finally {
        $a.Dispose()
        $b.Dispose()
    }
}

$rows = New-Object System.Collections.ArrayList
$spikeCount = 0
$frozenCount = 0
$errorCount = 0

if ($Manifest) {
    $data = Get-Content -LiteralPath $Manifest -Raw | ConvertFrom-Json
    $entries = @(Get-Prop $data 'entries' @())
    $groups = @{}
    foreach ($entry in $entries) {
        $file = Get-Prop $entry 'file' $null
        $case = [string](Get-Prop $entry 'case' 'unknown')
        $angle = [string](Get-Prop $entry 'angle' 'unknown')
        $variant = [string](Get-Prop $entry 'variant' 'elesora')
        $sample = [string](Get-Prop $entry 'sample' '')
        $tick = Get-Prop $entry 'tick' (Get-Prop $entry 'clientTick' 0)
        $group = if ($sample) { "$variant/$sample/$case/$angle" } else { "$variant/$case/$angle" }
        if (-not $groups.ContainsKey($group)) { $groups[$group] = New-Object System.Collections.ArrayList }
        [void]$groups[$group].Add([pscustomobject]@{
            Group = $group
            File  = $file
            Tick  = [double]$tick
            Path  = if ($file) { Join-Path $Dir $file } else { $null }
        })
    }

    foreach ($group in ($groups.Keys | Sort-Object)) {
        $existing = @($groups[$group] | Sort-Object Tick | Where-Object { $_.Path -and (Test-Path -LiteralPath $_.Path -PathType Leaf) })
        $run = 0
        for ($i = 1; $i -lt $existing.Count; $i++) {
            $from = $existing[$i - 1]
            $to = $existing[$i]
            $flags = New-Object System.Collections.ArrayList
            try {
                $diff = Compare-Png -From $from.Path -To $to.Path -Step $Step
                if ($diff.SizeDiff) { [void]$flags.Add('SIZE') }
                if ($diff.ChangedPct -eq 0) { $run++ } else { $run = 0 }
                if ($run -gt $FrozenTicks) { [void]$flags.Add('FROZEN') }
                if ($diff.ChangedPct -gt $SpikePct) { [void]$flags.Add('SPIKE') }
            } catch {
                $diff = [pscustomobject]@{ Sampled = 0; ChangedPixels = 0; ChangedPct = 0; MeanDelta = 0; SizeDiff = $false }
                [void]$flags.Add('ERROR')
                $errorCount++
            }
            if ($flags -contains 'SPIKE') { $spikeCount++ }
            if ($flags -contains 'FROZEN') { $frozenCount++ }
            [void]$rows.Add([pscustomobject]@{
                Group        = $group
                From         = $from.File
                To           = $to.File
                TickFrom     = $from.Tick
                TickTo       = $to.Tick
                Sampled      = $diff.Sampled
                ChangedPixels = $diff.ChangedPixels
                ChangedPct   = $diff.ChangedPct
                MeanDelta    = $diff.MeanDelta
                Flags        = ($flags -join ',')
            })
        }
    }
} else {
    $files = @(Get-ChildItem -LiteralPath $Dir -Filter '*.png' -File | Sort-Object Name)
    for ($i = 1; $i -lt $files.Count; $i++) {
        $from = $files[$i - 1]
        $to = $files[$i]
        $flags = New-Object System.Collections.ArrayList
        try {
            $diff = Compare-Png -From $from.FullName -To $to.FullName -Step $Step
            if ($diff.SizeDiff) { [void]$flags.Add('SIZE') }
        } catch {
            $diff = [pscustomobject]@{ Sampled = 0; ChangedPixels = 0; ChangedPct = 0; MeanDelta = 0; SizeDiff = $false }
            [void]$flags.Add('ERROR')
            $errorCount++
        }
        [void]$rows.Add([pscustomobject]@{
            Group        = 'directory'
            From         = $from.Name
            To           = $to.Name
            TickFrom     = ''
            TickTo       = ''
            Sampled      = $diff.Sampled
            ChangedPixels = $diff.ChangedPixels
            ChangedPct   = $diff.ChangedPct
            MeanDelta    = $diff.MeanDelta
            Flags        = ($flags -join ',')
        })
    }
}

$auditRows = New-Object System.Collections.ArrayList
$auditCount = 0

if ($Manifest) {
    foreach ($entry in $entries) {
        $file = Get-Prop $entry 'file' '?'
        $cells = @(Get-Prop $entry 'cells' @())
        for ($ci = 0; $ci -lt $cells.Count; $ci++) {
            $cell = $cells[$ci]
            $pos = Get-Prop $cell 'pos' $null
            $posText = if ($pos) { ($pos -join ',') } else { '?' }
            $volume = Get-Prop $cell 'volume' $null
            $species = @(Get-Prop $cell 'species' @())
            $layers = @(Get-Prop $cell 'layers' @())
            $issues = New-Object System.Collections.ArrayList
            if ($layers.Count -gt 0 -and $species.Count -eq 0) { [void]$issues.Add('layers-without-species') }
            if ($species.Count -gt 0 -and ($null -eq $volume -or [double]$volume -le 0)) { [void]$issues.Add('species-without-volume') }
            if ($null -ne $volume -and [double]$volume -lt 0) { [void]$issues.Add('negative-cell-volume') }
            $layerSum = 0.0
            $layerVolumesComplete = $true
            foreach ($layer in $layers) {
                $lv = Get-Prop $layer 'volume' $null
                if ($null -eq $lv) {
                    $layerVolumesComplete = $false
                } else {
                    $layerSum += [double]$lv
                    if ([double]$lv -lt 0) { [void]$issues.Add('negative-layer-volume') }
                }
            }
            if ($null -ne $volume -and $layers.Count -gt 0 -and $layerVolumesComplete -and [Math]::Abs($layerSum - [double]$volume) -gt 0.001) {
                [void]$issues.Add('layer-volume-mismatch')
            }
            foreach ($s in $species) {
                $m = Get-Prop $s 'moles' $null
                if ($null -ne $m -and [double]$m -lt 0) { [void]$issues.Add('negative-moles') }
            }
            if ($issues.Count -gt 0) {
                $auditCount += $issues.Count
                [void]$auditRows.Add([pscustomobject]@{
                    File   = $file
                    Cell   = $ci
                    Pos    = $posText
                    Issue  = ($issues -join ',')
                    Detail = "layers=$($layers.Count) species=$($species.Count) layerSum=$([Math]::Round($layerSum, 6)) volume=$volume"
                })
            }
        }
    }
}

Write-Output ''
Write-Output '== Pair diffs =='
if ($rows.Count -gt 0) {
    $rows | Format-Table -AutoSize Group, From, To, TickFrom, TickTo, ChangedPct, MeanDelta, Flags | Out-String -Width 240 | Write-Output
} else {
    Write-Output 'no pairs'
}

if ($Manifest) {
    Write-Output '== Manifest audit =='
    if ($auditRows.Count -gt 0) {
        $auditRows | Format-Table -AutoSize File, Cell, Pos, Issue, Detail | Out-String -Width 240 | Write-Output
    } else {
        Write-Output 'no audit issues'
    }
}

$csvPath = Join-Path (Get-Location) ('run/elesora/visual-matrix/diff.csv'.Replace('/', [System.IO.Path]::DirectorySeparatorChar))
$csvDir = Split-Path -Parent $csvPath
if (-not (Test-Path -LiteralPath $csvDir)) { [void](New-Item -ItemType Directory -Path $csvDir -Force) }
$rows | Select-Object Group, From, To, TickFrom, TickTo, Sampled, ChangedPixels, ChangedPct, MeanDelta, Flags |
    Export-Csv -LiteralPath $csvPath -NoTypeInformation -Encoding ASCII

Write-Output "CSV: $csvPath"
Write-Output ("Summary: pairs={0} spikes={1} frozen={2} audit={3} errors={4}" -f $rows.Count, $spikeCount, $frozenCount, $auditCount, $errorCount)

$issues = $spikeCount + $frozenCount + $auditCount + $errorCount
if ($issues -gt 0) { exit 1 }
exit 0
