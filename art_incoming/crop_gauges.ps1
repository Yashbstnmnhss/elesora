Add-Type -AssemblyName System.Drawing
$src = 'D:\AGSLGame\workspace\mc\elesora\run\screenshots\2026-12-12_11.06.57.png'
$img = [System.Drawing.Image]::FromFile($src)
$bmp = [System.Drawing.Bitmap]$img
$regions = @(
    @{ name = 'pressure_row'; x = 220; y = 165; w = 400; h = 70 },
    @{ name = 'thermo_row'; x = 140; y = 245; w = 560; h = 100 }
)
foreach ($r in $regions) {
    $crop = [System.Drawing.Bitmap]::new($r.w, $r.h)
    $g = [System.Drawing.Graphics]::FromImage($crop)
    $g.DrawImage($bmp, [System.Drawing.Rectangle]::new(0, 0, $r.w, $r.h),
        [System.Drawing.Rectangle]::new($r.x, $r.y, $r.w, $r.h), [System.Drawing.GraphicsUnit]::Pixel)
    $g.Dispose()
    $scale = 4
    $big = [System.Drawing.Bitmap]::new($r.w * $scale, $r.h * $scale)
    $g2 = [System.Drawing.Graphics]::FromImage($big)
    $g2.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
    $g2.DrawImage($crop, 0, 0, $big.Width, $big.Height)
    $g2.Dispose()
    $big.Save("D:\AGSLGame\workspace\mc\elesora\art_incoming\zoom_$($r.name).png", [System.Drawing.Imaging.ImageFormat]::Png)
    $big.Dispose()
    $crop.Dispose()
}
$bmp.Dispose()
Write-Output 'zoomed'
