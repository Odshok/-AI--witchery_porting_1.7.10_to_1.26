param(
    [Parameter(Mandatory = $true)][string]$Screenshots,
    [switch]$VerifyReload
)

# Uses the two camera positions from fixtures/entity-appearance.mjs at 1280x862 and 70-degree FOV.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$images = @{}

function Read-Shot([string]$name) {
    $path = Join-Path $Screenshots "$name.png"
    $image = [Drawing.Bitmap]::new((Resolve-Path -LiteralPath $path).Path)
    if ($image.Width -ne 1280 -or $image.Height -ne 862) {
        $image.Dispose()
        throw "Expected a 1280x862 screenshot for $name"
    }
    $images[$name] = $image
}

function Read-Patch([string]$name, [int]$x, [int]$y) {
    $totals = @(0.0, 0.0, 0.0)
    for ($dy = -2; $dy -le 2; $dy++) {
        for ($dx = -2; $dx -le 2; $dx++) {
            $pixel = $images[$name].GetPixel($x + $dx, $y + $dy)
            $totals[0] += $pixel.R / 25
            $totals[1] += $pixel.G / 25
            $totals[2] += $pixel.B / 25
        }
    }
    return ,$totals
}

function Measure-Change([string]$dark, [string]$light, [int]$x, [int]$y) {
    $a = Read-Patch $dark $x $y
    $b = Read-Patch $light $x $y
    return ([Math]::Abs($b[0] - $a[0]) + [Math]::Abs($b[1] - $a[1]) + [Math]::Abs($b[2] - $a[2])) / 3
}

function Count-TintedPixels([int]$center, [bool]$redSpirit) {
    $matching = 0
    for ($y = 418; $y -le 449; $y++) {
        for ($x = $center - 13; $x -le $center + 13; $x++) {
            $pixel = $images['ghost-dark'].GetPixel($x, $y)
            $difference = $pixel.R - $pixel.G
            if (($redSpirit -and $difference -gt 20) -or (!$redSpirit -and $difference -lt -20)) {
                $matching++
            }
        }
    }
    return $matching
}

try {
    'ghost-dark', 'ghost-light', 'familiar-dark', 'familiar-light' | ForEach-Object { Read-Shot $_ }
    $wall = Measure-Change 'ghost-dark' 'ghost-light' 200 340
    $obscured = Measure-Change 'ghost-dark' 'ghost-light' 239 380
    $revealed = Measure-Change 'ghost-dark' 'ghost-light' 377 380
    $banshee = Measure-Change 'ghost-dark' 'ghost-light' 508 380
    $poltergeist = Measure-Change 'ghost-dark' 'ghost-light' 640 380
    $husk = Measure-Change 'ghost-dark' 'ghost-light' 1037 380
    if ($wall -lt 100 -or $revealed -lt 10 -or $obscured -lt ($revealed + 12) -or $banshee -lt 8 -or $poltergeist -lt 25 -or $husk -gt 5) {
        throw ("Unexpected backdrop response. Wall {0:F1}, obscured {1:F1}, revealed {2:F1}, banshee {3:F1}, poltergeist {4:F1}, husk {5:F1}" -f
            $wall, $obscured, $revealed, $banshee, $poltergeist, $husk)
    }
    if ((Count-TintedPixels 768 $true) -lt 8 -or (Count-TintedPixels 898 $false) -lt 8) {
        throw 'The spirit colors are missing or exchanged.'
    }

    $idle = Read-Patch 'familiar-dark' 275 443
    $searching = Read-Patch 'familiar-dark' 398 442
    $owl = Read-Patch 'familiar-dark' 639 440
    $dyedOwl = Read-Patch 'familiar-dark' 764 440
    $familiar = Measure-Change 'familiar-dark' 'familiar-light' 275 443
    $pig = Measure-Change 'familiar-dark' 'familiar-light' 517 443
    if ($familiar -lt 25 -or $pig -gt 5 -or $idle[2] -lt ($idle[0] + 8) -or $searching[0] -lt ($idle[0] + 25) -or $dyedOwl[0] -gt ($owl[0] - 25)) {
        throw 'Familiar, pig or owl colors do not match the lit fixture.'
    }
    if ($VerifyReload) {
        'reversed-ghost-light', 'reversed-familiar-light', 'reloaded-ghost-light' | ForEach-Object { Read-Shot $_ }
        foreach ($name in 'reversed-ghost-light', 'reloaded-ghost-light') {
            if ((Measure-Change 'ghost-light' $name 239 380) -gt 5 -or
                (Measure-Change 'ghost-light' $name 640 380) -gt 5 -or
                (Measure-Change 'ghost-light' $name 1037 380) -gt 5) {
                throw "Ghost or opaque neighbor changed in $name"
            }
        }
        if ((Measure-Change 'familiar-light' 'reversed-familiar-light' 398 442) -gt 5 -or
            (Measure-Change 'familiar-light' 'reversed-familiar-light' 517 443) -gt 5) {
            throw 'Familiar or pig color changed with reverse spawn order.'
        }
    }
    'Entity appearance screenshots passed.'
} finally {
    foreach ($image in $images.Values) {
        $image.Dispose()
    }
}
