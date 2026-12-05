$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing

$assets = Join-Path $PSScriptRoot '../witchery-neoforge-26.2/src/main/resources/assets/witchery'
$testedModels = @{}

foreach ($block in 'fumefunnel', 'filteredfumefunnel') {
    $blockState = Get-Content (Join-Path $assets "blockstates/$block.json") -Raw | ConvertFrom-Json -AsHashtable
    foreach ($facing in 'north', 'east', 'south', 'west') {
        $variant = @($blockState.multipart | Where-Object {
            $_.when.on_oven -eq 'true' -and $_.when.facing -eq $facing
        })
        if ($variant.Count -ne 1) {
            throw "${block}/${facing}: expected exactly one model for the chimney above the oven."
        }

        $modelId = $variant[0].apply.model
        if ($testedModels.ContainsKey($modelId)) {
            continue
        }
        $modelPath = $modelId -replace '^witchery:', ''
        $model = Get-Content (Join-Path $assets "models/$modelPath.json") -Raw | ConvertFrom-Json -AsHashtable
        if (-not $model.elements.Count) {
            throw "${modelId}: the chimney has no visible geometry."
        }

        foreach ($element in $model.elements) {
            foreach ($face in 'north', 'east', 'south', 'west', 'up', 'down') {
                $faceData = $element.faces[$face]
                $textureId = $model.textures[$faceData.texture.TrimStart('#')]
                $texturePath = $textureId -replace '^witchery:', ''
                $bitmap = [System.Drawing.Bitmap]::new((Resolve-Path (Join-Path $assets "textures/$texturePath.png")).Path)
                try {
                    $u1, $v1, $u2, $v2 = $faceData.uv
                    $left = [Math]::Min($u1, $u2) * $bitmap.Width / 16
                    $right = [Math]::Max($u1, $u2) * $bitmap.Width / 16
                    $top = [Math]::Min($v1, $v2) * $bitmap.Height / 16
                    $bottom = [Math]::Max($v1, $v2) * $bitmap.Height / 16
                    for ($y = [int][Math]::Floor($top); $y -lt $bottom; $y++) {
                        for ($x = [int][Math]::Floor($left); $x -lt $right; $x++) {
                            if ($bitmap.GetPixel($x, $y).A -lt 128) {
                                $origin = $element.from -join ', '
                                throw "${block}/${facing}: chimney element at [$origin], $face face uses a transparent pixel at ($x, $y)."
                            }
                        }
                    }
                } finally {
                    $bitmap.Dispose()
                }
            }
        }
        $testedModels[$modelId] = $true
    }
    Write-Output "$block has opaque chimney faces above the oven in all four directions."
}
