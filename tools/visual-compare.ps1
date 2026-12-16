param(
    [Parameter(Mandatory = $true)][string]$Manifest,
    [string]$Out,
    [string]$Sample,
    [string]$Case
)

$ErrorActionPreference = 'Stop'
$inv = [System.Globalization.CultureInfo]::InvariantCulture

if (-not (Test-Path -LiteralPath $Manifest -PathType Leaf)) {
    throw "Manifest not found: $Manifest"
}
if (-not $Out) {
    $Out = Join-Path (Split-Path -Parent $Manifest) 'compare.csv'
}

function Get-Prop {
    param($Object, [string]$Name, $Default)
    if ($null -eq $Object) { return $Default }
    $prop = $Object.PSObject.Properties[$Name]
    if ($null -eq $prop -or $null -eq $prop.Value) { return $Default }
    return $prop.Value
}

function Format-Number {
    param($Value)
    if ($null -eq $Value) { return '' }
    return ([double]$Value).ToString('0.######', $inv)
}

function Cell-Moles {
    param($Entry)
    $total = 0.0
    foreach ($cell in @(Get-Prop $Entry 'cells' @())) {
        foreach ($species in @(Get-Prop $cell 'species' @())) {
            $total += [double](Get-Prop $species 'moles' 0)
        }
    }
    return $total
}

function Cell-Volume {
    param($Entry)
    $state = Get-Prop $Entry 'cellAfter' $null
    return [double](Get-Prop $state 'volume' 0)
}

function Cell-Formula {
    param($Entry)
    $state = Get-Prop $Entry 'cellAfter' $null
    return [string](Get-Prop $state 'formula' '')
}

$data = Get-Content -LiteralPath $Manifest -Raw | ConvertFrom-Json
$entries = @(Get-Prop $data 'entries' @())

$pairs = @{}
foreach ($entry in $entries) {
    $file = [string](Get-Prop $entry 'file' '')
    $key = $file -replace '_water\.png$', '' -replace '\.png$', ''
    if (-not $pairs.ContainsKey($key)) { $pairs[$key] = @{} }
    $variant = [string](Get-Prop $entry 'variant' 'elesora')
    $pairs[$key][$variant] = $entry
}

$rows = New-Object System.Collections.ArrayList
$keys = $pairs.Keys | Sort-Object {
    $pair = $pairs[$_]
    $head = if ($pair['elesora']) { $pair['elesora'] } else { $pair['water'] }
    '{0}/{1}/{2}/t{3:D2}/{4}' -f (Get-Prop $head 'sample' '?'),
        (Get-Prop $head 'case' '?'), (Get-Prop $head 'angle' '?'),
        [int](Get-Prop $head 'tickOffset' 0), $_
}
foreach ($key in $keys) {
    $pair = $pairs[$key]
    $ours = $pair['elesora']
    $water = $pair['water']
    $head = if ($ours) { $ours } else { $water }
    $parts = @([string](Get-Prop $head 'sample' '?'), [string](Get-Prop $head 'case' '?'))
    if ($Sample -and $parts[0] -ne $Sample) { continue }
    if ($Case -and $parts[1] -ne $Case) { continue }
    $flags = New-Object System.Collections.ArrayList
    if ($null -eq $ours) { [void]$flags.Add('missing-elesora') }
    if ($null -eq $water) { [void]$flags.Add('missing-water') }
    if ($null -ne $ours -and $null -ne $water) {
        $oursBlock = [string](Get-Prop $ours 'blockAfter' '')
        $waterBlock = [string](Get-Prop $water 'blockAfter' '')
        if ($oursBlock -ne $waterBlock) { [void]$flags.Add('block-differs') }
        $oursVolume = Cell-Volume $ours
        $waterVolume = Cell-Volume $water
        if ([Math]::Abs($oursVolume - $waterVolume) -gt 1.0e-6) { [void]$flags.Add('volume-differs') }
        if ([string](Get-Prop $water 'fluidAfter' 'empty') -ne 'empty') {
            [void]$flags.Add('water-fluid')
        }
    }
    $row = [pscustomobject]@{
        Sample      = $parts[0]
        Case        = $parts[1]
        Tick        = [int](Get-Prop $head 'tickOffset' 0)
        OursBlock   = if ($ours) { [string](Get-Prop $ours 'blockAfter' '') } else { '' }
        OursHolder  = if ($ours) { [string](Get-Prop $ours 'holderAfter' '') } else { '' }
        OursFormula = if ($ours) { Cell-Formula $ours } else { '' }
        OursVolume  = if ($ours) { Format-Number (Cell-Volume $ours) } else { '' }
        OursMoles   = if ($ours) { Format-Number (Cell-Moles $ours) } else { '' }
        WaterBlock  = if ($water) { [string](Get-Prop $water 'blockAfter' '') } else { '' }
        WaterFluid  = if ($water) { [string](Get-Prop $water 'fluidAfter' 'empty') } else { '' }
        WaterAmount = if ($water) { Get-Prop $water 'fluidAmount' 0 } else { '' }
        Flags       = ($flags -join ',')
    }
    [void]$rows.Add($row)
}

$csvDir = Split-Path -Parent $Out
if ($csvDir -and -not (Test-Path -LiteralPath $csvDir)) {
    [void](New-Item -ItemType Directory -Path $csvDir -Force)
}
$rows | Export-Csv -LiteralPath $Out -NoTypeInformation -Encoding UTF8

Write-Output '| sample | case | t | ours block | holder | cell | vol | moles | water block | water fluid | amount | flags |'
Write-Output '|---|---|---|---|---|---|---|---|---|---|---|---|'
foreach ($row in $rows) {
    Write-Output ('| {0} | {1} | {2} | {3} | {4} | {5} | {6} | {7} | {8} | {9} | {10} | {11} |' -f
        $row.Sample, $row.Case, $row.Tick, $row.OursBlock, $row.OursHolder,
        $row.OursFormula, $row.OursVolume, $row.OursMoles, $row.WaterBlock,
        $row.WaterFluid, $row.WaterAmount, $row.Flags)
}
Write-Output ''
Write-Output "CSV: $Out"
Write-Output ("Summary: paired={0} missing-elesora={1} missing-water={2} block-differs={3} volume-differs={4}" -f
    $rows.Count,
    @($rows | Where-Object { $_.Flags -match 'missing-elesora' }).Count,
    @($rows | Where-Object { $_.Flags -match 'missing-water' }).Count,
    @($rows | Where-Object { $_.Flags -match 'block-differs' }).Count,
    @($rows | Where-Object { $_.Flags -match 'volume-differs' }).Count)
