$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$inkColor = [System.Drawing.ColorTranslator]::FromHtml('#223938')
$sageColor = [System.Drawing.ColorTranslator]::FromHtml('#6D9E8F')
$accentColor = [System.Drawing.ColorTranslator]::FromHtml('#D9663D')
$grassColor = [System.Drawing.ColorTranslator]::FromHtml('#4F7A45')
$grassLight = [System.Drawing.ColorTranslator]::FromHtml('#79A85D')
$grassDark = [System.Drawing.ColorTranslator]::FromHtml('#365B36')
$soilColor = [System.Drawing.ColorTranslator]::FromHtml('#936343')
$soilDark = [System.Drawing.ColorTranslator]::FromHtml('#704B36')
$soilLight = [System.Drawing.ColorTranslator]::FromHtml('#B08A5F')

$ink = New-Object System.Drawing.SolidBrush($inkColor)
$sage = New-Object System.Drawing.SolidBrush($sageColor)
$accent = New-Object System.Drawing.SolidBrush($accentColor)
$grass = New-Object System.Drawing.SolidBrush($grassColor)
$grassHi = New-Object System.Drawing.SolidBrush($grassLight)
$grassLo = New-Object System.Drawing.SolidBrush($grassDark)
$soil = New-Object System.Drawing.SolidBrush($soilColor)
$soilLo = New-Object System.Drawing.SolidBrush($soilDark)
$soilHi = New-Object System.Drawing.SolidBrush($soilLight)
$outline = New-Object System.Drawing.Pen($inkColor, 1)

function Fill-LogicalRect {
    param($Graphics, $Brush, [int]$X, [int]$Y, [int]$Width, [int]$Height)
    $Graphics.FillRectangle($Brush, $X, $Y, $Width, $Height)
}

function Draw-LogicalFace {
    param($Graphics, $Brush, $Pen, [int[]]$Coordinates)
    $pointCount = [int]($Coordinates.Count / 2)
    $points = New-Object 'System.Drawing.Point[]' $pointCount
    for ($i = 0; $i -lt $pointCount; $i++) {
        $points[$i] = New-Object System.Drawing.Point($Coordinates[$i * 2], $Coordinates[$i * 2 + 1])
    }
    $Graphics.FillPolygon($Brush, $points)
    $Graphics.DrawPolygon($Pen, $points)
}

function Draw-LogicalNode {
    param($Graphics, [int]$X, [int]$Y, $FaceBrush)
    $outerRows = @(@(2,4), @(1,6), @(0,8), @(0,8), @(0,8), @(0,8), @(1,6), @(2,4))
    for ($row = 0; $row -lt 8; $row++) {
        Fill-LogicalRect $Graphics $ink $($X + $outerRows[$row][0]) $($Y + $row) $outerRows[$row][1] 1
    }
    $innerRows = @(@(2,2), @(1,4), @(0,6), @(0,6), @(1,4), @(2,2))
    for ($row = 0; $row -lt 6; $row++) {
        Fill-LogicalRect $Graphics $FaceBrush $($X + $innerRows[$row][0]) $($Y + $row + 1) $innerRows[$row][1] 1
    }
}

$logical = New-Object System.Drawing.Bitmap(32, 32, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
$graphics = [System.Drawing.Graphics]::FromImage($logical)
$graphics.Clear([System.Drawing.Color]::Transparent)
$graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::None
$graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half

try {
    # Four ports extend from the central block, echoing the cover's trunk-and-branch network.
    Fill-LogicalRect $graphics $ink 8 16 3 1
    Fill-LogicalRect $graphics $ink 21 16 3 1
    Fill-LogicalRect $graphics $ink 16 8 1 2
    Fill-LogicalRect $graphics $ink 16 22 1 3

    Draw-LogicalFace $graphics $soil $outline @(10,12, 16,15, 16,23, 10,20)
    Draw-LogicalFace $graphics $soilLo $outline @(16,15, 22,12, 22,20, 16,23)
    Draw-LogicalFace $graphics $grass $outline @(16,9, 22,12, 16,15, 10,12)

    # Sparse block pixels keep the cube readable without turning it into a texture.
    Fill-LogicalRect $graphics $grassHi 15 10 2 1
    Fill-LogicalRect $graphics $grassLo 18 12 1 1
    Fill-LogicalRect $graphics $grassHi 12 12 1 1
    Fill-LogicalRect $graphics $soilHi 12 15 1 1
    Fill-LogicalRect $graphics $soilLo 14 18 1 1
    Fill-LogicalRect $graphics $soil 19 17 1 1
    Fill-LogicalRect $graphics $soilHi 20 14 1 1

    Draw-LogicalNode $graphics 1 12 $sage
    Draw-LogicalNode $graphics 23 12 $sage
    Draw-LogicalNode $graphics 12 1 $accent
    Draw-LogicalNode $graphics 12 23 $sage

    $docs = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
    foreach ($size in @(128, 512)) {
        $target = New-Object System.Drawing.Bitmap($size, $size, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        $scaleGraphics = [System.Drawing.Graphics]::FromImage($target)
        try {
            $scaleGraphics.Clear([System.Drawing.Color]::Transparent)
            $scaleGraphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::NearestNeighbor
            $scaleGraphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::Half
            $scaleGraphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::None
            $scaleGraphics.DrawImage($logical, [System.Drawing.Rectangle]::new(0, 0, $size, $size), [System.Drawing.Rectangle]::new(0, 0, 32, 32), [System.Drawing.GraphicsUnit]::Pixel)
            $suffix = if ($size -eq 128) { '' } else { '-512' }
            $target.Save((Join-Path $docs "topolib-logo-v2$suffix.png"), [System.Drawing.Imaging.ImageFormat]::Png)
        }
        finally {
            $scaleGraphics.Dispose()
            $target.Dispose()
        }
    }
}
finally {
    $graphics.Dispose()
    $logical.Dispose()
    $ink.Dispose(); $sage.Dispose(); $accent.Dispose()
    $grass.Dispose(); $grassHi.Dispose(); $grassLo.Dispose()
    $soil.Dispose(); $soilLo.Dispose(); $soilHi.Dispose(); $outline.Dispose()
}
