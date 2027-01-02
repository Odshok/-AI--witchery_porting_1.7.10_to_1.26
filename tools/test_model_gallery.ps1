param(
    [Parameter(Mandatory = $true)][string]$ClientDirectory,
    [ValidateSet('fluids-level-0-7', 'fluids-level-8-15', 'brew-clouds')][string[]]$VerifiedWorldScene
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$coverage = Join-Path $ClientDirectory 'coverage'
$shots = Join-Path $ClientDirectory 'screenshots'
$gallery = Import-Csv (Join-Path $coverage 'gallery.tsv') -Delimiter "`t"
$captured = @{}
$observed = @{}
$world = @{}
Import-Csv (Join-Path $coverage 'captures.tsv') -Delimiter "`t" | ForEach-Object { $captured[$_.image] = $true }
foreach ($scene in $VerifiedWorldScene) {
    if (!(Test-Path -LiteralPath (Join-Path $shots "$scene.png"))) { throw "Missing screenshot for $scene" }
    foreach ($entry in (Import-Csv (Join-Path $coverage "$scene.tsv") -Delimiter "`t")) {
        if ($entry.'state observed' -ne 'true') { throw "World state absent from $scene for $($entry.id) $($entry.variant)" }
        $world["$($entry.id)/$($entry.variant)"] = $entry.scene
    }
}

function Test-NearColor([Drawing.Color]$pixel, [int]$r, [int]$g, [int]$b) {
    return [Math]::Abs($pixel.R - $r) -le 3 -and [Math]::Abs($pixel.G - $g) -le 3 -and [Math]::Abs($pixel.B - $b) -le 3
}

foreach ($page in ($gallery | Group-Object image)) {
    $name = $page.Name + '.png'
    $path = Join-Path $shots $name
    if (!$captured.ContainsKey($name) -or !(Test-Path -LiteralPath $path)) { continue }
    $image = [Drawing.Bitmap]::new((Resolve-Path -LiteralPath $path).Path)
    try {
        $header = $image.GetPixel(2, 2)
        if (!(Test-NearColor $header 37 39 49)) {
            Write-Warning "$name does not show the gallery"
            continue
        }
        $checkEquipment = $page.Group[0].group -eq 'equipment' -and $page.Group[0].variant -eq 'undressed control'
        foreach ($cell in $page.Group) {
            $i = [int]$cell.index
            $x = 2 * (7 + ($i % 14) * 44)
            $y = 2 * (20 + [Math]::Floor($i / 14) * 44)
            if ($x + 72 -gt $image.Width -or $y + 72 -gt $image.Height) { continue }
            $different = 0
            $missing = 0
            $worn = 0
            for ($dy = 2; $dy -lt 70; $dy += 3) {
                for ($dx = 2; $dx -lt 70; $dx += 3) {
                    $pixel = $image.GetPixel($x + $dx, $y + $dy)
                    if ($pixel.R -ne 81 -or $pixel.G -ne 84 -or $pixel.B -ne 99) { $different++ }
                    if ($pixel.R -ge 225 -and $pixel.G -le 35 -and $pixel.B -ge 225) { $missing++ }
                    if ($checkEquipment -and $i -ne 0) {
                        $bare = $image.GetPixel(14 + $dx, 40 + $dy)
                        if (!(Test-NearColor $pixel $bare.R $bare.G $bare.B)) { $worn++ }
                    }
                }
            }
            $key = "$name#$i"
            $observed[$key] = if ($different -eq 0) { 'empty picture' }
                elseif ($missing -gt 12 -and $missing -ge ($different * 0.35)) { 'possible missing-texture checker' }
                elseif ($checkEquipment -and $i -ne 0 -and $worn -lt 5) { 'no visible equipment compared with the undressed stand' }
                else { 'shown' }
        }
    } finally { $image.Dispose() }
}

$rows = Import-Csv (Join-Path $coverage 'coverage.tsv') -Delimiter "`t"
foreach ($row in $rows) {
    if ($row.group -eq 'block' -and $row.result -eq 'pending') {
        $liquid = "$($row.id)/$($row.variant)"
        $cloud = "$($row.id)/particles"
        if ($world.ContainsKey($liquid)) {
            $row.result = 'shown'
            $row.scene = 'fluid world scene'
            $row.'image or error' = $world[$liquid]
        } elseif ($world.ContainsKey($cloud)) {
            $row.result = if ($row.variant -eq 'spread=0') { 'shown' } else { 'grouped' }
            $row.scene = 'brew particle world scene'
            $row.'image or error' = if ($row.variant -eq 'spread=0') { $world[$cloud] }
                else { "spread changes propagation only, same particles as spread=0 in $($world[$cloud])" }
        }
    }
    if ($row.result -ne 'queued') { continue }
    $key = $row.'image or error'
    if ($observed[$key] -eq 'shown') {
        $row.result = 'shown'
    } elseif ($observed.ContainsKey($key)) {
        $row.result = 'review'
        $row.'image or error' = "$key $($observed[$key])"
    } else {
        $row.result = 'pending'
    }
}
$rows | Export-Csv (Join-Path $coverage 'observed.tsv') -Delimiter "`t" -UseQuotes AsNeeded
$rows | Group-Object group,result | Sort-Object Name | ForEach-Object { '{0,-30} {1,6}' -f $_.Name, $_.Count }
$unresolved = @($rows | Where-Object result -in 'pending', 'review', 'error')
if ($unresolved.Count -gt 0) {
    $unresolved | Select-Object -First 10 group,id,variant,result,'image or error' | Format-Table -Wrap
    throw "$($unresolved.Count) model audit rows still need review. See $coverage/observed.tsv."
}
