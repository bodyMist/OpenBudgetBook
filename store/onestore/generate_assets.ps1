# 실제 런처 심볼과 맑은 고딕으로 원스토어 제출 이미지를 생성합니다.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$assetDir = Join-Path $PSScriptRoot 'assets'
[IO.Directory]::CreateDirectory($assetDir) | Out-Null
$scale = 3
$indigo = [Drawing.ColorTranslator]::FromHtml('#4338CA')
$dark = [Drawing.ColorTranslator]::FromHtml('#1E1B4B')
$white = [Drawing.SolidBrush]::new([Drawing.Color]::White)
$brand = [Drawing.SolidBrush]::new($indigo)
$fonts = [Drawing.Text.PrivateFontCollection]::new()
$fonts.AddFontFile('C:\Windows\Fonts\malgun.ttf')
$fonts.AddFontFile('C:\Windows\Fonts\malgunbd.ttf')

function New-Canvas([int]$width, [int]$height) {
    $bitmap = [Drawing.Bitmap]::new(($width * $scale), ($height * $scale))
    $graphics = [Drawing.Graphics]::FromImage($bitmap)
    $graphics.SmoothingMode = [Drawing.Drawing2D.SmoothingMode]::HighQuality
    $graphics.PixelOffsetMode = [Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $graphics.TextRenderingHint = [Drawing.Text.TextRenderingHint]::AntiAliasGridFit
    $graphics.ScaleTransform($scale, $scale)
    return @{ Bitmap = $bitmap; Graphics = $graphics }
}

function New-RoundedPath([single]$x, [single]$y, [single]$width, [single]$height, [single]$radius) {
    $p = [Drawing.Drawing2D.GraphicsPath]::new()
    $d = $radius * 2
    $p.AddArc($x, $y, $d, $d, 180, 90)
    $p.AddArc(($x + $width - $d), $y, $d, $d, 270, 90)
    $p.AddArc(($x + $width - $d), ($y + $height - $d), $d, $d, 0, 90)
    $p.AddArc($x, ($y + $height - $d), $d, $d, 90, 90)
    $p.CloseFigure()
    return ,$p
}

function Draw-Symbol($graphics, [single]$x, [single]$y, [single]$size) {
    # ic_launcher_foreground.xml의 108 좌표계와 베지어 제어점을 그대로 사용합니다.
    $state = $graphics.Save()
    $graphics.TranslateTransform($x, $y)
    $graphics.ScaleTransform(($size / 108), ($size / 108))
    $left = [Drawing.Drawing2D.GraphicsPath]::new()
    $left.StartFigure()
    $left.AddBezier(30, 38, 38, 35, 46, 35, 52, 39)
    $left.AddLine(52, 39, 52, 71)
    $left.AddBezier(52, 71, 46, 67, 38, 67, 30, 70)
    $left.CloseFigure()
    $right = [Drawing.Drawing2D.GraphicsPath]::new()
    $right.StartFigure()
    $right.AddBezier(78, 38, 70, 35, 62, 35, 56, 39)
    $right.AddLine(56, 39, 56, 71)
    $right.AddBezier(56, 71, 62, 67, 70, 67, 78, 70)
    $right.CloseFigure()
    $graphics.FillPath($white, $left)
    $graphics.FillPath($white, $right)
    foreach ($line in @(@(60,50), @(60,57), @(36,50), @(36,57))) {
        $graphics.FillRectangle($brand, [single]$line[0], [single]$line[1], 12, 3)
    }
    $left.Dispose()
    $right.Dispose()
    $graphics.Restore($state)
}

function Save-Canvas($canvas, [int]$width, [int]$height, [string]$name) {
    $result = [Drawing.Bitmap]::new($width, $height)
    $g = [Drawing.Graphics]::FromImage($result)
    $g.InterpolationMode = [Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
    $g.PixelOffsetMode = [Drawing.Drawing2D.PixelOffsetMode]::HighQuality
    $g.DrawImage($canvas.Bitmap, [Drawing.Rectangle]::new(0, 0, $width, $height))
    $path = Join-Path $assetDir $name
    $result.Save($path, [Drawing.Imaging.ImageFormat]::Png)
    $g.Dispose()
    $result.Dispose()
    $canvas.Graphics.Dispose()
    $canvas.Bitmap.Dispose()
    $file = Get-Item -LiteralPath $path
    if ($file.Length -gt 1000000) { throw "이미지가 1MB를 초과했습니다: $name" }
    Write-Output "$name : ${width}x${height}, $($file.Length) 바이트"
}

$icon = New-Canvas 512 512
$icon.Graphics.Clear($indigo)
Draw-Symbol $icon.Graphics 0 0 512
Save-Canvas $icon 512 512 'icon-512x512.png'

$banner = New-Canvas 1024 578
$g = $banner.Graphics
$gradient = [Drawing.Drawing2D.LinearGradientBrush]::new([Drawing.Rectangle]::new(0, 0, 1024, 578), $indigo, $dark, [single]25)
$g.FillRectangle($gradient, 0, 0, 1024, 578)
$circle = [Drawing.SolidBrush]::new([Drawing.Color]::FromArgb(12, 255, 255, 255))
$g.FillEllipse($circle, -140, -230, 600, 600)
$g.FillEllipse($circle, 740, 310, 520, 520)
$outline = [Drawing.Pen]::new([Drawing.Color]::FromArgb(22, 255, 255, 255), [single]1)
$g.DrawEllipse($outline, 690, -300, 630, 630)

$shadow = New-RoundedPath 86 168 224 224 46
$shadowBrush = [Drawing.SolidBrush]::new([Drawing.Color]::FromArgb(32, 0, 0, 0))
$g.FillPath($shadowBrush, $shadow)
$tile = New-RoundedPath 80 156 224 224 46
$g.FillPath($brand, $tile)
$g.DrawPath($outline, $tile)
Draw-Symbol $g 80 156 224

$titleFont = [Drawing.Font]::new($fonts.Families[0], [single]66, [Drawing.FontStyle]::Bold, [Drawing.GraphicsUnit]::Pixel)
$bodyFont = [Drawing.Font]::new($fonts.Families[0], [single]25, [Drawing.FontStyle]::Regular, [Drawing.GraphicsUnit]::Pixel)
$badgeFont = [Drawing.Font]::new($fonts.Families[0], [single]20, [Drawing.FontStyle]::Bold, [Drawing.GraphicsUnit]::Pixel)
$soft = [Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#E0E7FF'))
$format = [Drawing.StringFormat]::GenericTypographic.Clone()
$format.FormatFlags = [Drawing.StringFormatFlags]::NoWrap
$title = '오픈가계부'
$subtitle = '광고 없이, 서버 없이, 내 기기 안에서만'
if ($g.MeasureString($title, $titleFont, 2000, $format).Width -gt 590) { throw '제목이 영역을 초과했습니다.' }
if ($g.MeasureString($subtitle, $bodyFont, 2000, $format).Width -gt 590) { throw '설명이 영역을 초과했습니다.' }
$g.DrawString($title, $titleFont, $white, [Drawing.PointF]::new(350, 179), $format)
$g.DrawString($subtitle, $bodyFont, $soft, [Drawing.PointF]::new(354, 284), $format)

$pillBrush = [Drawing.SolidBrush]::new([Drawing.Color]::FromArgb(23, 255, 255, 255))
$pillFormat = [Drawing.StringFormat]::new()
$pillFormat.Alignment = [Drawing.StringAlignment]::Center
$pillFormat.LineAlignment = [Drawing.StringAlignment]::Center
$pillFormat.FormatFlags = [Drawing.StringFormatFlags]::NoWrap
$x = [single]80
foreach ($text in @('100% 오프라인', '결제 알림 자동 입력', '복식부기 자산·통계')) {
    $width = [single]([Math]::Ceiling($g.MeasureString($text, $badgeFont, 2000, $format).Width) + 40)
    if (($x + $width) -gt 944) { throw '배지가 영역을 초과했습니다.' }
    $pill = New-RoundedPath $x 436 $width 54 27
    $g.FillPath($pillBrush, $pill)
    $g.DrawPath($outline, $pill)
    $g.DrawString($text, $badgeFont, $white, [Drawing.RectangleF]::new($x, 436, $width, 54), $pillFormat)
    $pill.Dispose()
    $x += $width + 16
}
Save-Canvas $banner 1024 578 'banner-1024x578.png'
foreach ($resource in @($white, $brand, $fonts, $gradient, $circle, $outline, $shadow, $shadowBrush,
        $tile, $titleFont, $bodyFont, $badgeFont, $soft, $format, $pillBrush, $pillFormat)) {
    $resource.Dispose()
}
