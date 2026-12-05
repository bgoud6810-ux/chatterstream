# Generates the bundled demo artwork without any external dependency.
# Windows PowerShell 5.1+ with System.Drawing is enough. The files are
# committed alongside the project, so this script is only needed to rebuild
# the artwork from scratch.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$root = Split-Path -Parent $PSScriptRoot
$seedImages = Join-Path $root 'seed-media\images'
$assets = Join-Path $root 'assets'
New-Item -ItemType Directory -Force -Path $seedImages, $assets | Out-Null

function C([string]$hex) { [System.Drawing.ColorTranslator]::FromHtml($hex) }

function Solid([string]$hex, [int]$alpha = 255) {
    $c = C $hex
    return [System.Drawing.SolidBrush]::new(
        [System.Drawing.Color]::FromArgb($alpha, $c.R, $c.G, $c.B))
}

function New-Canvas([int]$w, [int]$h, [string]$from, [string]$to, [float]$angle = 90) {
    $bitmap = [System.Drawing.Bitmap]::new($w, $h)
    $graphics = [System.Drawing.Graphics]::FromImage($bitmap)
    $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::AntiAlias
    $rect = [System.Drawing.Rectangle]::new(0, 0, $w, $h)
    $brush = [System.Drawing.Drawing2D.LinearGradientBrush]::new(
        $rect, (C $from), (C $to), $angle)
    $graphics.FillRectangle($brush, $rect)
    $brush.Dispose()
    return [pscustomobject]@{ Bitmap = $bitmap; Graphics = $graphics; Width = $w; Height = $h }
}

function Save-Canvas($canvas, [string]$path) {
    $canvas.Bitmap.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
    $canvas.Graphics.Dispose()
    $canvas.Bitmap.Dispose()
}

function Fill-Poly($g, $brush, [System.Drawing.Point[]]$points) {
    $g.FillPolygon($brush, $points)
}

function Draw-Line($g, [string]$hex, [int]$width, [int]$x1, [int]$y1, [int]$x2, [int]$y2) {
    $pen = [System.Drawing.Pen]::new((C $hex), $width)
    $pen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
    $pen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
    $g.DrawLine($pen, $x1, $y1, $x2, $y2)
    $pen.Dispose()
}

# ---------- Login background ----------
$c = New-Canvas 1200 1600 '#c9b6ff' '#8fb8ff' 90
$g = $c.Graphics
$g.FillEllipse((Solid '#ffffff' 54), -220, -180, 780, 780)
$g.FillEllipse((Solid '#7c5cff' 34), 720, 120, 620, 620)
$g.FillEllipse((Solid '#ffffff' 38), 340, 980, 900, 900)
$g.FillEllipse((Solid '#5b8def' 28), -260, 1120, 720, 720)
$wave = [System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(0, 1450), [System.Drawing.Point]::new(300, 1380),
    [System.Drawing.Point]::new(620, 1480), [System.Drawing.Point]::new(900, 1400),
    [System.Drawing.Point]::new(1200, 1470), [System.Drawing.Point]::new(1200, 1600),
    [System.Drawing.Point]::new(0, 1600))
Fill-Poly $g (Solid '#ffffff' 26) $wave
for ($i = 0; $i -lt 26; $i++) {
    $x = 60 + ($i * 47) % 1080
    $y = 180 + ($i * 89) % 1240
    $g.FillEllipse((Solid '#ffffff' 26), $x, $y, 10, 10)
}
Save-Canvas $c (Join-Path $assets 'login-bg.png')

# ---------- Sunset coast ----------
$c = New-Canvas 1200 900 '#2b1055' '#ff9a5a' 90
$g = $c.Graphics
$g.FillEllipse((Solid '#ffd9a0' 70), 650, 390, 320, 320)
$g.FillEllipse((Solid '#ffe9c4' 235), 760, 500, 170, 170)
Fill-Poly $g (Solid '#3a1f4d') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(0, 640), [System.Drawing.Point]::new(230, 520),
    [System.Drawing.Point]::new(430, 660), [System.Drawing.Point]::new(620, 560),
    [System.Drawing.Point]::new(860, 690), [System.Drawing.Point]::new(1200, 590),
    [System.Drawing.Point]::new(1200, 900), [System.Drawing.Point]::new(0, 900)))
Fill-Poly $g (Solid '#241238') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(0, 760), [System.Drawing.Point]::new(300, 690),
    [System.Drawing.Point]::new(560, 800), [System.Drawing.Point]::new(900, 730),
    [System.Drawing.Point]::new(1200, 810), [System.Drawing.Point]::new(1200, 900),
    [System.Drawing.Point]::new(0, 900)))
for ($i = 0; $i -lt 3; $i++) {
    Draw-Line $g '#1b0d2a' 8 (360 + $i * 52) (640 - $i * 10) (392 + $i * 52) (618 - $i * 10)
}
Save-Canvas $c (Join-Path $seedImages 'sunset-01.png')

# ---------- Sunset city ----------
$c = New-Canvas 1200 900 '#1a1a40' '#ff8c42' 90
$g = $c.Graphics
$g.FillEllipse((Solid '#ffd9a0' 225), 860, 470, 150, 150)
$buildings = @(70, 150, 120, 210, 90, 170, 130, 60, 180, 110)
$x = 0
$shade = 0
foreach ($w in $buildings) {
    $h = 220 + (($shade * 97) % 280)
    $y = 760 - $h
    $g.FillRectangle((Solid '#12122b'), $x, $y, $w, $h)
    for ($wx = $x + 16; $wx -lt $x + $w - 14; $wx += 26) {
        for ($wy = $y + 24; $wy -lt 740; $wy += 42) {
            if ((($wx + $wy + $shade) % 3) -eq 0) {
                $g.FillRectangle((Solid '#ffcf7a' 210), $wx, $wy, 10, 16)
            }
        }
    }
    $x += $w + 8
    $shade++
}
for ($i = 0; $i -lt 10; $i++) {
    Draw-Line $g '#ffcf7a' 4 (60 + $i * 120) 790 (100 + $i * 120) 840
}
Save-Canvas $c (Join-Path $seedImages 'sunset-02.png')

# ---------- Coffee table ----------
$c = New-Canvas 1200 900 '#f4e3cf' '#d9b38c' 90
$g = $c.Graphics
$g.FillRectangle((Solid '#8a5a3b'), 0, 610, 1200, 290)
$g.FillRectangle((Solid '#a06b46'), 0, 580, 1200, 40)
$g.FillEllipse((Solid '#f9f5ee'), 330, 510, 520, 170)
$g.FillEllipse((Solid '#ffffff'), 390, 430, 390, 220)
$g.FillEllipse((Solid '#6b3e26'), 430, 465, 310, 135)
$g.FillEllipse((Solid '#d9b38c' 160), 500, 480, 170, 60)
for ($i = 0; $i -lt 3; $i++) {
    $pen = [System.Drawing.Pen]::new((Solid '#ffffff' 120), 10)
    $g.DrawArc($pen, 470 + $i * 45, 320 - $i * 18, 80, 130, 200, 140)
    $pen.Dispose()
}
$g.FillEllipse((Solid '#d99a4e'), 840, 560, 220, 120)
$g.FillEllipse((Solid '#f2c879'), 880, 575, 140, 80)
for ($i = 0; $i -lt 8; $i++) {
    $g.FillEllipse((Solid '#f7e3bd'), 900 + ($i * 17), 600 + (($i % 3) * 8), 26, 14)
}
Save-Canvas $c (Join-Path $seedImages 'coffee-01.png')

# ---------- Coffee bar ----------
$c = New-Canvas 1200 900 '#2a1a14' '#6b4632' 90
$g = $c.Graphics
for ($i = 0; $i -lt 14; $i++) {
    $x = 40 + ($i * 173) % 1100
    $y = 60 + ($i * 127) % 560
    $size = 40 + ($i * 31) % 120
    $g.FillEllipse((Solid '#ffcf8a' (24 + ($i * 7) % 40)), $x, $y, $size, $size)
}
$g.FillRectangle((Solid '#1b100c'), 0, 640, 1200, 260)
$g.FillEllipse((Solid '#e8d6c2'), 380, 590, 440, 150)
$g.FillEllipse((Solid '#ffffff'), 430, 500, 340, 200)
$g.FillEllipse((Solid '#6b3e26'), 465, 530, 270, 120)
$g.FillEllipse((Solid '#f7efe6'), 520, 555, 160, 70)
Fill-Poly $g (Solid '#6b3e26') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(600, 590), [System.Drawing.Point]::new(540, 540),
    [System.Drawing.Point]::new(600, 560), [System.Drawing.Point]::new(660, 540)))
$g.FillEllipse((Solid '#6b3e26'), 540, 530, 60, 55)
$g.FillEllipse((Solid '#6b3e26'), 600, 530, 60, 55)
Save-Canvas $c (Join-Path $seedImages 'coffee-02.png')

# ---------- Forest trail ----------
$c = New-Canvas 1200 900 '#0f3d2e' '#7fb069' 90
$g = $c.Graphics
Fill-Poly $g (Solid '#123b39') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(0, 620), [System.Drawing.Point]::new(250, 380),
    [System.Drawing.Point]::new(470, 600), [System.Drawing.Point]::new(720, 330),
    [System.Drawing.Point]::new(980, 590), [System.Drawing.Point]::new(1200, 430),
    [System.Drawing.Point]::new(1200, 900), [System.Drawing.Point]::new(0, 900)))
Fill-Poly $g (Solid '#2f6b4f') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(0, 740), [System.Drawing.Point]::new(300, 560),
    [System.Drawing.Point]::new(560, 760), [System.Drawing.Point]::new(860, 540),
    [System.Drawing.Point]::new(1200, 760), [System.Drawing.Point]::new(1200, 900),
    [System.Drawing.Point]::new(0, 900)))
Fill-Poly $g (Solid '#d9c29f') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(560, 900), [System.Drawing.Point]::new(620, 760),
    [System.Drawing.Point]::new(680, 700), [System.Drawing.Point]::new(720, 700),
    [System.Drawing.Point]::new(700, 900)))
for ($i = 0; $i -lt 16; $i++) {
    $x = 40 + ($i * 131) % 1120
    $y = 380 + ($i * 73) % 460
    $size = 34 + ($i * 19) % 70
    $g.FillEllipse((Solid '#4f8f5b' 220), $x, $y, $size, $size)
    $g.FillRectangle((Solid '#3c2a1e'), $x + ($size / 2), $y + $size, 10, 50)
}
for ($i = 0; $i -lt 5; $i++) {
    $g.FillEllipse((Solid '#ffffff' 30), 80 + $i * 240, 300 + ($i % 2) * 120, 320, 90)
}
Save-Canvas $c (Join-Path $seedImages 'trail-01.png')

# ---------- Summit ----------
$c = New-Canvas 1200 900 '#6fb1e8' '#dff3ff' 90
$g = $c.Graphics
$g.FillEllipse((Solid '#fff3c4' 220), 900, 100, 180, 180)
for ($i = 0; $i -lt 7; $i++) {
    $g.FillEllipse((Solid '#ffffff' 190), 50 + $i * 170, 120 + ($i % 3) * 70, 260, 90)
}
Fill-Poly $g (Solid '#6f8fb8') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(0, 650), [System.Drawing.Point]::new(260, 350),
    [System.Drawing.Point]::new(520, 650), [System.Drawing.Point]::new(760, 300),
    [System.Drawing.Point]::new(1030, 650), [System.Drawing.Point]::new(1200, 500),
    [System.Drawing.Point]::new(1200, 900), [System.Drawing.Point]::new(0, 900)))
Fill-Poly $g (Solid '#ffffff') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(180, 420), [System.Drawing.Point]::new(260, 350),
    [System.Drawing.Point]::new(340, 420), [System.Drawing.Point]::new(290, 405),
    [System.Drawing.Point]::new(260, 440), [System.Drawing.Point]::new(230, 405)))
Fill-Poly $g (Solid '#ffffff') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(680, 380), [System.Drawing.Point]::new(760, 300),
    [System.Drawing.Point]::new(840, 380), [System.Drawing.Point]::new(790, 365),
    [System.Drawing.Point]::new(760, 400), [System.Drawing.Point]::new(730, 365)))
$g.FillRectangle((Solid '#d96b3c'), 180, 640, 200, 190)
$g.FillRectangle((Solid '#b5522b'), 180, 640, 200, 34)
$g.FillEllipse((Solid '#e8a33d'), 230, 690, 100, 70)
for ($i = 0; $i -lt 20; $i++) {
    $g.FillEllipse((Solid '#7fb069' 180), 40 + ($i * 61) % 1120,
        760 + ($i * 29) % 120, 26, 26)
}
Save-Canvas $c (Join-Path $seedImages 'trail-02.png')

# ---------- Market produce ----------
$c = New-Canvas 1200 900 '#fff3e0' '#f6c28b' 90
$g = $c.Graphics
for ($i = 0; $i -lt 7; $i++) {
    $color = if ($i % 2 -eq 0) { '#d9534f' } else { '#f0f0f0' }
    $g.FillRectangle((Solid $color), $i * 180, 90, 180, 120)
}
$g.FillRectangle((Solid '#8a5a3b'), 0, 640, 1200, 260)
for ($row = 0; $row -lt 3; $row++) {
    for ($i = 0; $i -lt 12; $i++) {
        $palette = @('#d94b3d', '#f2a13b', '#7fb069', '#f7d154', '#c46a3a')
        $color = $palette[(($row * 3 + $i) % $palette.Length)]
        $g.FillEllipse((Solid $color), 40 + $i * 96, 300 + $row * 120,
            70, 70)
    }
}
Fill-Poly $g (Solid '#b07a4a') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(100, 690), [System.Drawing.Point]::new(1100, 690),
    [System.Drawing.Point]::new(1040, 840), [System.Drawing.Point]::new(160, 840)))
for ($i = 0; $i -lt 9; $i++) {
    $g.FillEllipse((Solid '#f4f4f4'), 240 + $i * 82, 690, 54, 54)
    $g.FillEllipse((Solid '#f2a13b'), 266 + $i * 82, 716, 16, 16)
}
for ($i = 0; $i -lt 5; $i++) {
    $g.FillEllipse((Solid '#7fb069'), 120 + $i * 42, 560 + ($i % 2) * 18, 38, 38)
    $g.FillEllipse((Solid '#ffffff'), 130 + $i * 42, 570 + ($i % 2) * 18, 18, 18)
}
Save-Canvas $c (Join-Path $seedImages 'food-01.png')

# ---------- Pasta plate ----------
$c = New-Canvas 1200 900 '#f3e2c7' '#d9b382' 90
$g = $c.Graphics
$g.FillRectangle((Solid '#b07a4a'), 0, 700, 1200, 200)
$g.FillEllipse((Solid '#ffffff'), 260, 300, 680, 470)
$g.FillEllipse((Solid '#f7f1e6'), 300, 330, 600, 410)
for ($i = 0; $i -lt 24; $i++) {
    $pen = [System.Drawing.Pen]::new((Solid '#e6b84f' 230), 14)
    $pen.StartCap = [System.Drawing.Drawing2D.LineCap]::Round
    $pen.EndCap = [System.Drawing.Drawing2D.LineCap]::Round
    $x = 380 + ($i * 47) % 390
    $y = 420 + ($i * 71) % 190
    $g.DrawArc($pen, $x, $y, 120, 70, 190, 150)
    $pen.Dispose()
}
for ($i = 0; $i -lt 16; $i++) {
    $x = 400 + ($i * 61) % 360
    $y = 390 + ($i * 83) % 200
    $g.FillEllipse((Solid '#4f8f5b'), $x, $y, 44, 26)
}
for ($i = 0; $i -lt 24; $i++) {
    $g.FillEllipse((Solid '#fff4d6'), 380 + ($i * 37) % 380,
        430 + ($i * 53) % 160, 12, 9)
}
Save-Canvas $c (Join-Path $seedImages 'food-02.png')

# ---------- Golden city street ----------
$c = New-Canvas 1200 900 '#ffb46b' '#5b3a8e' 90
$g = $c.Graphics
$g.FillEllipse((Solid '#ffe2a8' 220), 880, 90, 170, 170)
$buildings = @(0, 140, 260, 360, 470, 600, 740, 860, 980, 1110)
$heights = @(420, 520, 360, 560, 430, 610, 380, 500, 440, 330)
for ($i = 0; $i -lt $buildings.Length; $i++) {
    $g.FillRectangle((Solid '#3a2450'), $buildings[$i], 720 - $heights[$i],
        120, $heights[$i])
    for ($wy = 720 - $heights[$i] + 30; $wy -lt 690; $wy += 46) {
        for ($wx = $buildings[$i] + 18; $wx -lt $buildings[$i] + 100; $wx += 34) {
            if ((($wx + $wy + $i) % 4) -ne 0) {
                $g.FillRectangle((Solid '#e8b763' 200), $wx, $wy, 12, 18)
            }
        }
    }
}
Fill-Poly $g (Solid '#2a1c3d') ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(430, 900), [System.Drawing.Point]::new(560, 720),
    [System.Drawing.Point]::new(650, 720), [System.Drawing.Point]::new(810, 900)))
Draw-Line $g '#f7d28a' 6 900 900 640 720
$g.FillEllipse((Solid '#1c1428'), 250, 700, 90, 90)
$g.FillEllipse((Solid '#1c1428'), 370, 700, 90, 90)
Draw-Line $g '#1c1428' 8 295 745 370 745
Draw-Line $g '#1c1428' 8 295 745 270 690
Draw-Line $g '#1c1428' 8 370 745 400 690
Draw-Line $g '#1c1428' 8 335 705 335 780
Save-Canvas $c (Join-Path $seedImages 'city-01.png')

# ---------- Modern courtyard ----------
$c = New-Canvas 1200 900 '#dff3ff' '#a7c7e7' 90
$g = $c.Graphics
$g.FillRectangle((Solid '#bfe3f0'), 60, 100, 480, 520)
$g.FillRectangle((Solid '#d8f0f7'), 610, 100, 510, 520)
for ($i = 0; $i -lt 5; $i++) {
    Draw-Line $g '#ffffff' 4 90 (180 + $i * 90) 510 (180 + $i * 90)
}
for ($i = 0; $i -lt 5; $i++) {
    Draw-Line $g '#ffffff' 4 (660 + $i * 90) 130 (660 + $i * 90) 590
}
Fill-Poly $g (Solid '#7f9fbf' 120) ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(500, 900), [System.Drawing.Point]::new(760, 620),
    [System.Drawing.Point]::new(920, 620), [System.Drawing.Point]::new(1200, 900)))
Fill-Poly $g (Solid '#ffffff' 70) ([System.Drawing.Point[]]@(
    [System.Drawing.Point]::new(0, 680), [System.Drawing.Point]::new(320, 680),
    [System.Drawing.Point]::new(620, 900), [System.Drawing.Point]::new(0, 900)))
for ($i = 0; $i -lt 12; $i++) {
    $x = 80 + ($i * 97) % 1040
    $y = 700 + ($i * 47) % 140
    $size = 40 + ($i * 23) % 70
    $g.FillEllipse((Solid '#4f8f5b'), $x, $y, $size, $size)
    $g.FillEllipse((Solid '#7fb069' 190), $x + 8, $y - 10, $size - 10, $size - 10)
}
$g.FillRectangle((Solid '#d9b382'), 0, 820, 1200, 80)
Save-Canvas $c (Join-Path $seedImages 'city-02.png')

Write-Host "Generated login background and $((Get-ChildItem $seedImages -Filter *.png).Count) seed images."
