$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$assets = Join-Path $PSScriptRoot '../witchery-neoforge-26.2/src/main/resources/assets/witchery'

foreach ($name in 'decursedirected', 'decurseteleport') {
    $variants = (Get-Content (Join-Path $assets "blockstates/$name.json") -Raw | ConvertFrom-Json -AsHashtable).variants
    $rotation = 0
    foreach ($direction in 'north', 'east', 'south', 'west') {
        $variant = $variants["facing=$direction"]
        if ($variant.model -ne "witchery:block/$name" -or [int]$variant.y -ne $rotation) {
            throw "$name should show its front facing $direction."
        }
        $rotation += 90
    }
    $model = Get-Content (Join-Path $assets "models/block/$name.json") -Raw | ConvertFrom-Json
    $modelBase = ($model.elements | ForEach-Object { $_.from[1] } | Measure-Object -Minimum).Minimum
    if ($modelBase -ne 0) {
        throw "$name has a gap between its base and the supporting block."
    }
    $texture = $model.textures.all.Replace('witchery:', '')
    $bitmap = [Drawing.Bitmap]::new((Resolve-Path (Join-Path $assets "textures/$texture.png")).Path)
    try {
        foreach ($element in $model.elements | Where-Object { $_.from[1] -eq $modelBase }) {
            foreach ($direction in 'north', 'east', 'south', 'west') {
                $uv = $element.faces.$direction.uv
                $left = [Math]::Min([double]$uv[0], [double]$uv[2]) * $bitmap.Width / 16
                $right = [Math]::Max([double]$uv[0], [double]$uv[2]) * $bitmap.Width / 16
                $top = [Math]::Min([double]$uv[1], [double]$uv[3]) * $bitmap.Height / 16
                $bottom = [Math]::Max([double]$uv[1], [double]$uv[3]) * $bitmap.Height / 16
                for ($y = [int]$top; $y -lt $bottom; $y++) {
                    for ($x = [int]$left; $x -lt $right; $x++) {
                        if ($bitmap.GetPixel($x, $y).A -ne 255) {
                            throw "$name has a transparent texel in a base side ($direction)."
                        }
                    }
                }
            }
        }
    } finally {
        $bitmap.Dispose()
    }
}

$statueState = Get-Content (Join-Path $assets 'blockstates/statuegoddess.json') -Raw | ConvertFrom-Json -AsHashtable
$statueItem = Get-Content (Join-Path $assets 'items/statuegoddess.json') -Raw | ConvertFrom-Json
$itemModelPath = $statueItem.model.model.Replace('witchery:', '')
$itemModel = Get-Content (Join-Path $assets "models/$itemModelPath.json") -Raw | ConvertFrom-Json
$rotation = 0
foreach ($direction in 'north', 'east', 'south', 'west') {
    $variant = $statueState.variants["facing=$direction"]
    if ($itemModel.parent -ne $variant.model -or [int]$variant.y -ne $rotation) {
        throw "The goddess statue facing $direction must show the item model's statue with the correct rotation."
    }
    $rotation += 90
}
$statueModelPath = $itemModel.parent.Replace('witchery:', '')
$statue = Get-Content (Join-Path $assets "models/$statueModelPath.json") -Raw | ConvertFrom-Json
$atlas = $statue.textures.all.Replace('witchery:', '')
if ($atlas -ne 'block/statuegoddess') {
    throw 'The goddess statue must use its original texture atlas.'
}
$bitmap = [Drawing.Bitmap]::new((Resolve-Path (Join-Path $assets "textures/$atlas.png")).Path)
try {
    $frontFaces = @($statue.elements | ForEach-Object {
        ($_.faces.north.uv | ForEach-Object { $_ * $bitmap.Width / 16 }) -join ','
    })
    if ($bitmap.Width -ne 64 -or $bitmap.Height -ne 64 -or
        $frontFaces -notcontains '8,8,16,16' -or
        $frontFaces -notcontains '8,53,20,60') {
        throw 'The goddess statue front must show the face and the lower dress from the original atlas.'
    }
    foreach ($element in $statue.elements) {
        foreach ($face in $element.faces.PSObject.Properties) {
            $uv = $face.Value.uv
            if ($face.Value.texture -ne '#all' -or $uv.Count -ne 4 -or
                ($uv | Where-Object { $_ -lt 0 -or $_ -gt 16 }) -or
                ($uv -join ',') -eq '0,0,16,16') {
                throw "The goddess statue $($face.Name) face does not use a region of its texture atlas."
            }
        }
    }
} finally {
    $bitmap.Dispose()
}

foreach ($suffix in 'still', 'flow') {
    $brewPath = Join-Path $assets "textures/block/brew_$suffix.png"
    $mirrorPath = Join-Path $assets "textures/block/mirrorwall_$suffix.png"
    $brew = [Drawing.Bitmap]::new((Resolve-Path $brewPath).Path)
    try {
        $mirror = [Drawing.Bitmap]::new((Resolve-Path $mirrorPath).Path)
        try {
            if ($mirror.Width -ne $brew.Width -or $mirror.Height -ne $brew.Height -or
                (Get-Content "$mirrorPath.mcmeta" -Raw).Trim() -ne (Get-Content "$brewPath.mcmeta" -Raw).Trim()) {
                throw "Mirror $suffix must have the same animation layout and timing as brew."
            }
            for ($y = 0; $y -lt $mirror.Height; $y++) {
                for ($x = 0; $x -lt $mirror.Width; $x++) {
                    $pixel = $mirror.GetPixel($x, $y)
                    $original = $brew.GetPixel($x, $y)
                    if ($pixel.A -ne 255 -or $pixel.R -ne $original.R -or $pixel.G -ne $original.G -or $pixel.B -ne $original.B) {
                        throw "Mirror $suffix must keep the brew colors at full opacity."
                    }
                }
            }
        } finally {
            $mirror.Dispose()
        }
    } finally {
        $brew.Dispose()
    }
}

Write-Output 'Witchery statue models and mirror textures: all checks passed'
