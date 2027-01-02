param(
    [Parameter(Mandatory = $true)][string]$BossScreenshots,
    [Parameter(Mandatory = $true)][string]$ItemScreenshots
)

# Uses the boss fixture camera and 70-degree FOV. Coordinates are relative to a 1280x960 viewport.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$images = @{}
$bounds = @{
    Huntsman = @(272, 460, 310, 485)
    Gulg = @(497, 509, 515, 535)
    Mog = @(634, 511, 648, 540)
    Goblin = @(775, 529, 792, 544)
    Death = @(936, 485, 942, 495)
    Background = @(380, 420, 394, 435)
}

function Read-Shot([string]$directory, [string]$name) {
    $path = Join-Path $directory "$name.png"
    $image = [Drawing.Bitmap]::new((Resolve-Path -LiteralPath $path).Path)
    $images[$name] = $image
}

function Get-FixturePixel([Drawing.Bitmap]$image, [int]$x, [int]$y) {
    $scale = $image.Height / 960.0
    return $image.GetPixel([Math]::Round($image.Width / 2 + ($x - 640) * $scale), [Math]::Round($y * $scale))
}

function Get-MeanColor([string]$name, [string]$region) {
    $left, $top, $right, $bottom = $bounds[$region]
    $sum = @(0.0, 0.0, 0.0)
    $count = 0
    for ($y = $top; $y -le $bottom; $y += 3) {
        for ($x = $left; $x -le $right; $x += 3) {
            $pixel = Get-FixturePixel $images[$name] $x $y
            $sum[0] += $pixel.R
            $sum[1] += $pixel.G
            $sum[2] += $pixel.B
            $count++
        }
    }
    return ,@(($sum[0] / $count), ($sum[1] / $count), ($sum[2] / $count))
}

function Test-BossColors([string]$off, [string]$on) {
    foreach ($boss in 'Huntsman', 'Gulg', 'Mog', 'Goblin', 'Death') {
        $before = Get-MeanColor $off $boss
        $after = Get-MeanColor $on $boss
        $red = $after[0] - $before[0]
        $green = $after[1] - $before[1]
        $blue = $after[2] - $before[2]
        $expected = switch ($boss) {
            'Huntsman' { $green -gt 6 -and [Math]::Abs($red) -lt 3 -and [Math]::Abs($blue) -lt 3 }
            'Goblin' { [Math]::Abs($red) -lt 2 -and [Math]::Abs($green) -lt 2 -and [Math]::Abs($blue) -lt 2 }
            'Death' { [Math]::Abs($red) -lt 4 -and [Math]::Abs($green) -lt 4 -and [Math]::Abs($blue) -lt 4 }
            default { $green -gt 7 -and $blue -gt 7 -and [Math]::Abs($red) -lt 5 }
        }
        if (!$expected) {
            throw ("Wrong glint for {0} in {1}. RGB change {2:F1}, {3:F1}, {4:F1}" -f $boss, $on, $red, $green, $blue)
        }
    }
}

function Test-HeldColor([string]$item) {
    $off = $images["$item-first-off"]
    $on = $images["$item-first-on"]
    $count = 0
    for ($y = 515; $y -le 845; $y += 4) {
        for ($x = 1010; $x -le 1275; $x += 4) {
            $before = Get-FixturePixel $off $x $y
            $after = Get-FixturePixel $on $x $y
            $red = $after.R - $before.R
            $green = $after.G - $before.G
            $blue = $after.B - $before.B
            if ($item -eq 'cane') {
                if ($blue -gt 5 -and $blue -gt $green + 4 -and $red -gt $green + 1) {
                    $count++
                }
            } elseif ($green -gt 5 -and $green -gt $red + 4 -and $green -gt $blue + 4) {
                $count++
            }
        }
    }
    if ($count -lt 20) {
        throw "Glint color is missing in the first-person $item screenshot."
    }
}

try {
    foreach ($shot in 'boss-day-off', 'boss-day-on', 'boss-day-on-2', 'boss-night-off', 'boss-night-on', 'boss-wall-on') {
        Read-Shot $BossScreenshots $shot
    }
    foreach ($shot in 'boss-reload', 'boss-removed') {
        Read-Shot $ItemScreenshots $shot
    }
    Test-BossColors 'boss-day-off' 'boss-day-on'
    Test-BossColors 'boss-day-off' 'boss-day-on-2'
    Test-BossColors 'boss-night-off' 'boss-night-on'
    Test-BossColors 'boss-day-off' 'boss-reload'

    $a = $images['boss-day-on']
    $b = $images['boss-day-on-2']
    $changed = 0
    for ($y = 461; $y -le 484; $y += 2) {
        for ($x = 272; $x -le 310; $x += 2) {
            $first = Get-FixturePixel $a $x $y
            $second = Get-FixturePixel $b $x $y
            if ([Math]::Abs($first.G - $second.G) -gt 4) {
                $changed++
            }
        }
    }
    if ($changed -lt 10) {
        throw 'The glint pattern did not move across the Huntsman chest.'
    }
    $wall = Get-MeanColor 'boss-wall-on' 'Background'
    $backdrop = Get-MeanColor 'boss-removed' 'Background'
    foreach ($boss in 'Huntsman', 'Gulg', 'Mog') {
        $occluded = Get-MeanColor 'boss-wall-on' $boss
        $removed = Get-MeanColor 'boss-removed' $boss
        if ([Math]::Abs($occluded[1] - $wall[1]) -gt 12 -or
            [Math]::Abs($occluded[1] - $occluded[2]) -gt 5 -or
            [Math]::Abs($removed[1] - $backdrop[1]) -gt 12 -or
            [Math]::Abs($removed[1] - $removed[2]) -gt 6) {
            throw "A model layer is visible through the wall or after removing $boss."
        }
    }
    foreach ($item in 'spear', 'branch', 'cane') {
        Read-Shot $ItemScreenshots "$item-first-off"
        Read-Shot $ItemScreenshots "$item-first-on"
        Test-HeldColor $item
    }
    'Boss and held item glint screenshots passed.'
} finally {
    foreach ($image in $images.Values) {
        $image.Dispose()
    }
}
