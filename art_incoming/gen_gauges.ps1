Add-Type -AssemblyName System.Drawing

$root = 'D:\AGSLGame\workspace\mc\elesora'
$modelDir = Join-Path $root 'src\main\resources\assets\elesora\models\block'
$stateDir = Join-Path $root 'src\main\resources\assets\elesora\blockstates'
$itemDir = Join-Path $root 'src\main\resources\assets\elesora\models\item'
$lootDir = Join-Path $root 'src\main\resources\data\elesora\loot_table\blocks'
New-Item -ItemType Directory -Force $modelDir, $stateDir, $itemDir, $lootDir | Out-Null

# This script never writes textures. The textures in assets/elesora/textures/block
# belong to the artist.
$tiers = 5

# Art layouts (16x16 sheet, pixel coordinates):
#   thermometer: frames 1px wide, 5px tall, at x = 0,2,4,6,8, bottom rows y 11..16
#   pressure:    4x4 frames at (0,0) (4,0) (0,4) (0,8) (0,12)
$pressureFrames = @(
    @(0, 0, 4, 4),
    @(0, 4, 4, 8),
    @(0, 8, 4, 12),
    @(0, 12, 4, 16),
    @(4, 0, 8, 4)
)

# ---- base models: keep only the static body ----
function Convert-Base($source, $dest, $dropIndexes) {
    $json = Get-Content (Join-Path 'D:\Users\yang\Documents\elesora' $source) -Raw | ConvertFrom-Json
    $kept = @()
    for ($i = 0; $i -lt $json.elements.Count; $i++) {
        if ($dropIndexes -contains $i) { continue }
        $kept += $json.elements[$i]
    }
    $json.elements = $kept
    $json | Add-Member -NotePropertyName parent -NotePropertyValue 'minecraft:block/block' -Force
    $json.textures = [pscustomobject]@{
        '1' = 'elesora:block/smooth_stone'
        '2' = 'elesora:block/panel'
        'particle' = 'elesora:block/panel'
    }
    if ($null -ne $json.PSObject.Properties['display']) {
        $json.PSObject.Properties.Remove('display')
    }
    $json | ConvertTo-Json -Depth 40 | Set-Content (Join-Path $modelDir $dest)
}

Convert-Base 'thermometer_block.json' 'thermometer_base.json' @(5, 6)
Convert-Base 'pressure_block.json' 'pressure_gauge_base.json' @(6)
Write-Output 'base models written'

# ---- dial quads on the north face (model is authored facing north) ----
function Write-NorthDial($file, $texture, $from, $to, $uv) {
    $json = @"
{
  "textures": { "0": "$texture" },
  "elements": [
    {
      "from": [$($from[0]), $($from[1]), 12.99],
      "to": [$($to[0]), $($to[1]), 12.99],
      "faces": {
        "north": { "uv": [$($uv[0]), $($uv[1]), $($uv[2]), $($uv[3])], "texture": "#0" }
      }
    }
  ]
}
"@
    Set-Content (Join-Path $modelDir $file) $json
}

for ($t = 0; $t -lt $tiers; $t++) {
    $u0 = $t * 2
    $u1 = $u0 + 1
    $thermoUv = @($u0, 11, $u1, 16)
    Write-NorthDial "thermometer_dial_left_$t.json" 'elesora:block/thermometer_left' @(5, 6) @(6, 11) $thermoUv
    Write-NorthDial "thermometer_dial_right_$t.json" 'elesora:block/thermometer_right' @(9, 6) @(10, 11) $thermoUv
    Write-NorthDial "pressure_dial_$t.json" 'elesora:block/pressure_screen' @(6, 6) @(10, 10) $pressureFrames[$t]
}
Write-Output 'dial models written'

# ---- blockstates: wall faces rotate only around Y, floor/ceiling around X ----
$rotations = [ordered]@{
    'up'    = ', "x": 270'
    'down'  = ', "x": 90'
    'north' = ''
    'south' = ', "y": 180'
    'east'  = ', "y": 90'
    'west'  = ', "y": 270'
}

$parts = @()
foreach ($face in $rotations.Keys) {
    $rot = $rotations[$face]
    if ($face -eq 'up' -or $face -eq 'down') {
        for ($r = 0; $r -lt 4; $r++) {
            $rrot = "$rot, `"y`": $($r * 90)"
            $parts += "    { `"when`": { `"facing`": `"$face`", `"rotation`": `"$r`" }, `"apply`": { `"model`": `"elesora:block/thermometer_base`"$rrot } }"
            for ($t = 0; $t -lt $tiers; $t++) {
                $parts += "    { `"when`": { `"facing`": `"$face`", `"rotation`": `"$r`", `"tier`": `"$t`" }, `"apply`": { `"model`": `"elesora:block/thermometer_dial_left_$t`"$rrot } }"
                $parts += "    { `"when`": { `"facing`": `"$face`", `"rotation`": `"$r`", `"tier`": `"$t`" }, `"apply`": { `"model`": `"elesora:block/thermometer_dial_right_$t`"$rrot } }"
            }
        }
    } else {
        $parts += "    { `"when`": { `"facing`": `"$face`" }, `"apply`": { `"model`": `"elesora:block/thermometer_base`"$rot } }"
        for ($t = 0; $t -lt $tiers; $t++) {
            $parts += "    { `"when`": { `"facing`": `"$face`", `"tier`": `"$t`" }, `"apply`": { `"model`": `"elesora:block/thermometer_dial_left_$t`"$rot } }"
            $parts += "    { `"when`": { `"facing`": `"$face`", `"tier`": `"$t`" }, `"apply`": { `"model`": `"elesora:block/thermometer_dial_right_$t`"$rot } }"
        }
    }
}
Set-Content (Join-Path $stateDir 'thermometer.json') "{`r`n  `"multipart`": [`r`n$($parts -join ",`r`n")`r`n  ]`r`n}`r`n"

$parts = @()
foreach ($face in $rotations.Keys) {
    $rot = $rotations[$face]
    if ($face -eq 'up' -or $face -eq 'down') {
        for ($r = 0; $r -lt 4; $r++) {
            $rrot = "$rot, `"y`": $($r * 90)"
            $parts += "    { `"when`": { `"facing`": `"$face`", `"rotation`": `"$r`" }, `"apply`": { `"model`": `"elesora:block/pressure_gauge_base`"$rrot } }"
            for ($t = 0; $t -lt $tiers; $t++) {
                $parts += "    { `"when`": { `"facing`": `"$face`", `"rotation`": `"$r`", `"tier`": `"$t`" }, `"apply`": { `"model`": `"elesora:block/pressure_dial_$t`"$rrot } }"
            }
        }
    } else {
        $parts += "    { `"when`": { `"facing`": `"$face`" }, `"apply`": { `"model`": `"elesora:block/pressure_gauge_base`"$rot } }"
        for ($t = 0; $t -lt $tiers; $t++) {
            $parts += "    { `"when`": { `"facing`": `"$face`", `"tier`": `"$t`" }, `"apply`": { `"model`": `"elesora:block/pressure_dial_$t`"$rot } }"
        }
    }
}
Set-Content (Join-Path $stateDir 'pressure_gauge.json') "{`r`n  `"multipart`": [`r`n$($parts -join ",`r`n")`r`n  ]`r`n}`r`n"
Write-Output 'blockstates written'

# ---- item models ----
function New-ItemBlockModel($baseFile, $outFile, $dials) {
    $json = Get-Content (Join-Path $modelDir $baseFile) -Raw | ConvertFrom-Json
    $textures = [ordered]@{
        '1' = 'elesora:block/smooth_stone'
        '2' = 'elesora:block/panel'
        'particle' = 'elesora:block/panel'
    }
    $elements = @()
    foreach ($element in $json.elements) {
        # Centre the thin wall plate in the item's holding space.
        $element.from[2] = [double]$element.from[2] - 6.5
        $element.to[2] = [double]$element.to[2] - 6.5
        $elements += $element
    }
    $slot = 3
    foreach ($dial in $dials) {
        $textures["$slot"] = $dial.texture
        $elements += [pscustomobject]@{
            from = @($dial.from[0], $dial.from[1], 6.49)
            to = @($dial.to[0], $dial.to[1], 6.49)
            faces = [pscustomobject]@{
                north = [pscustomobject]@{
                    uv = @($dial.uv)
                    texture = "#$slot"
                }
            }
        }
        $slot++
    }
    $json.elements = $elements
    $json.textures = [pscustomobject]$textures
    $json | ConvertTo-Json -Depth 40 | Set-Content (Join-Path $modelDir $outFile)
}

New-ItemBlockModel 'thermometer_base.json' 'thermometer_item.json' @(
    @{ texture = 'elesora:block/thermometer_left'; from = @(5, 6); to = @(6, 11); uv = @(4, 11, 5, 16) },
    @{ texture = 'elesora:block/thermometer_right'; from = @(9, 6); to = @(10, 11); uv = @(4, 11, 5, 16) }
)
New-ItemBlockModel 'pressure_gauge_base.json' 'pressure_gauge_item.json' @(
    @{ texture = 'elesora:block/pressure_screen'; from = @(6, 6); to = @(10, 10); uv = @(0, 8, 4, 12) }
)

$itemJson = @"
{
  "parent": "elesora:block/__BASE__",
  "display": {
    "gui": { "rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9] },
    "ground": { "translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4] },
    "fixed": { "scale": [0.8, 0.8, 0.8] },
    "thirdperson_righthand": { "rotation": [75, 45, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55] },
    "thirdperson_lefthand": { "rotation": [75, 45, 0], "translation": [0, 2, 0], "scale": [0.55, 0.55, 0.55] },
    "firstperson_righthand": { "rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.65, 0.65, 0.65] },
    "firstperson_lefthand": { "rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.65, 0.65, 0.65] }
  }
}
"@
Set-Content (Join-Path $itemDir 'thermometer.json') ($itemJson.Replace('__BASE__', 'thermometer_item'))
Set-Content (Join-Path $itemDir 'pressure_gauge.json') ($itemJson.Replace('__BASE__', 'pressure_gauge_item'))

# ---- loot tables ----
foreach ($id in @('thermometer', 'pressure_gauge')) {
    $loot = @"
{
  "type": "minecraft:block",
  "pools": [
    {
      "rolls": 1,
      "entries": [ { "type": "minecraft:item", "name": "elesora:$id" } ],
      "conditions": [ { "condition": "minecraft:survives_explosion" } ]
    }
  ]
}
"@
    Set-Content (Join-Path $lootDir "$id.json") $loot
}
Write-Output 'items + loot written (textures untouched)'
