$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$assets = Join-Path $PSScriptRoot '../witchery-neoforge-26.2/src/main/resources/assets/witchery'

foreach ($name in 'decursedirected', 'decurseteleport') {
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

Write-Output 'Witchery statue bases and mirror textures: all checks passed'
