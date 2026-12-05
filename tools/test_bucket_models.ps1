$ErrorActionPreference = 'Stop'
$assets = Join-Path $PSScriptRoot '../witchery-neoforge-26.2/src/main/resources/assets/witchery'

$expected = @{
    bucketspirit = 'bucket_spirit'
    buckethollowtears = 'bucket_hollowtears'
    bucketbrew = 'bucket_brew_overlay', 'bucket_brew'
}

foreach ($item in $expected.Keys) {
    $definition = Get-Content (Join-Path $assets "items/$item.json") -Raw | ConvertFrom-Json
    if ($definition.model.model -ne "witchery:item/$item") {
        throw "$item does not use its bucket model."
    }

    $model = Get-Content (Join-Path $assets "models/item/$item.json") -Raw | ConvertFrom-Json
    $textures = @($expected[$item])
    for ($index = 0; $index -lt $textures.Count; $index++) {
        if ($model.textures."layer$index" -ne "witchery:item/$($textures[$index])") {
            throw "$item does not use its original bucket texture on layer$index."
        }
    }
    foreach ($layer in $model.textures.PSObject.Properties) {
        if ($layer.Value -notmatch '^witchery:item/([a-z_]+)$' -or $Matches[1] -eq 'taglockkit' -or
            -not (Test-Path -PathType Leaf (Join-Path $assets "textures/item/$($Matches[1]).png"))) {
            throw "$item has an invalid texture on $($layer.Name)."
        }
    }
}

$brew = Get-Content (Join-Path $assets 'items/bucketbrew.json') -Raw | ConvertFrom-Json
if ($brew.model.tints.Count -ne 1 -or $brew.model.tints[0].type -ne 'minecraft:constant' -or
    $brew.model.tints[0].value -ne 0x008000) {
    throw 'The brew bucket must tint the liquid layer with its original default green.'
}

Write-Output 'Witchery bucket models: all checks passed'
