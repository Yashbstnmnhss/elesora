Add-Type -AssemblyName System.Drawing
$root = 'D:\AGSLGame\workspace\mc\elesora\src\main\resources\assets\elesora\textures\block'
foreach ($n in @('pressure_screen')) {
    $path = Join-Path $root "$n.png"
    $img = [System.Drawing.Image]::FromFile($path)
    $bmp = [System.Drawing.Bitmap]$img
    Write-Output "=== $n  $($bmp.Width)x$($bmp.Height) ==="
    for ($y = 0; $y -lt $bmp.Height; $y++) {
        $row = ''
        for ($x = 0; $x -lt $bmp.Width; $x++) {
            $c = $bmp.GetPixel($x, $y)
            if ($c.A -lt 10) {
                $row += '.'
            } elseif ($c.R -gt 150 -and $c.G -lt 120) {
                $row += 'R'
            } elseif ($c.R -gt 170 -and $c.G -gt 150) {
                $row += 'W'
            } elseif ($c.R -lt 90 -and $c.G -lt 90) {
                $row += 'D'
            } else {
                $row += '#'
            }
        }
        Write-Output ("{0,2} {1}" -f $y, $row)
    }
    $bmp.Dispose()
}
