# 生成传统启动图标 PNG（API 24-25 使用；API 26+ 用 mipmap-anydpi-v26 的自适应图标）
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path $PSScriptRoot -Parent
$sizes = [ordered]@{ 'mdpi' = 48; 'hdpi' = 72; 'xhdpi' = 96; 'xxhdpi' = 144; 'xxxhdpi' = 192 }

foreach ($kv in $sizes.GetEnumerator()) {
    $s = [int]$kv.Value
    $bmp = New-Object System.Drawing.Bitmap($s, $s)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $g.Clear([System.Drawing.Color]::Transparent)

    $r = [single]($s * 0.22)
    $p = New-Object System.Drawing.Drawing2D.GraphicsPath
    $p.AddArc(0, 0, $r * 2, $r * 2, 180, 90)
    $p.AddArc($s - $r * 2, 0, $r * 2, $r * 2, 270, 90)
    $p.AddArc($s - $r * 2, $s - $r * 2, $r * 2, $r * 2, 0, 90)
    $p.AddArc(0, $s - $r * 2, $r * 2, $r * 2, 90, 90)
    $p.CloseFigure()

    $orange = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::FromArgb(255, 242, 107, 29))
    $g.FillPath($orange, $p)

    $k = [single]($s / 108.0)
    $points = [System.Drawing.PointF[]]@(
        [System.Drawing.PointF]::new(30 * $k, 34 * $k),
        [System.Drawing.PointF]::new(78 * $k, 34 * $k),
        [System.Drawing.PointF]::new(59 * $k, 57 * $k),
        [System.Drawing.PointF]::new(59 * $k, 78 * $k),
        [System.Drawing.PointF]::new(49 * $k, 73 * $k),
        [System.Drawing.PointF]::new(49 * $k, 57 * $k)
    )
    $white = New-Object System.Drawing.SolidBrush([System.Drawing.Color]::White)
    $g.FillPolygon($white, $points)

    $dir = Join-Path $root "app\res\mipmap-$($kv.Key)"
    New-Item -ItemType Directory -Force $dir | Out-Null
    $bmp.Save((Join-Path $dir 'ic_launcher.png'), [System.Drawing.Imaging.ImageFormat]::Png)

    $g.Dispose()
    $bmp.Dispose()
    $p.Dispose()
    $orange.Dispose()
    $white.Dispose()
    Write-Output "icon $($kv.Key) ${s}px"
}
