# Draws the two greyscale 16x16 layers of the Witchery spawn eggs (the egg and its spots). The item definitions tint
# them with the legacy egg colours (tools/gen_spawn_eggs.pl). Run from witchery_port_to1.21:
#   powershell -ExecutionPolicy Bypass -File tools\gen_spawn_egg_textures.ps1
Add-Type -AssemblyName System.Drawing
$out = Join-Path $PSScriptRoot '..\witchery-neoforge-26.2\src\main\resources\assets\witchery\textures\item'

# O outline, S shade, B body, H highlight, s spot shade, X spot
$egg = @(
    '................',
    '......OOOO......',
    '.....OHHBBO.....',
    '....OHHBBBBO....',
    '....OHBBBBBO....',
    '...OHBBBBBBSO...',
    '...OHBBBBBBSO...',
    '..OBBBBBBBBBSO..',
    '..OBBBBBBBBBSO..',
    '..OBBBBBBBBBSO..',
    '..OBBBBBBBBSSO..',
    '..OSBBBBBBBSSO..',
    '...OSBBBBBSSO...',
    '....OSSSSSSO....',
    '.....OOOOOO.....',
    '................'
)
$spots = @(
    '................',
    '................',
    '................',
    '......XX........',
    '......Xs........',
    '................',
    '..........XX....',
    '..........Xs....',
    '....XX..........',
    '....Xs..........',
    '................',
    '.........XX.....',
    '.........Xs.....',
    '................',
    '................',
    '................'
)
# keys are case sensitive ('S' and 's' differ), which a PowerShell @{} literal is not
$colours = New-Object System.Collections.Hashtable ([StringComparer]::Ordinal)
$colours['O'] = [System.Drawing.Color]::FromArgb(255, 80, 80, 80)
$colours['S'] = [System.Drawing.Color]::FromArgb(255, 190, 190, 190)
$colours['B'] = [System.Drawing.Color]::FromArgb(255, 232, 232, 232)
$colours['H'] = [System.Drawing.Color]::FromArgb(255, 255, 255, 255)
$colours['X'] = [System.Drawing.Color]::FromArgb(255, 255, 255, 255)
$colours['s'] = [System.Drawing.Color]::FromArgb(255, 200, 200, 200)

function Save-Layer($rows, $name) {
    $bmp = New-Object System.Drawing.Bitmap 16, 16, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
    for ($y = 0; $y -lt 16; $y++) {
        for ($x = 0; $x -lt 16; $x++) {
            $c = [string]$rows[$y][$x]
            if ($colours.ContainsKey($c)) {
                $bmp.SetPixel($x, $y, $colours[$c])
            } else {
                $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0))
            }
        }
    }
    $bmp.Save((Join-Path $out $name), [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}

Save-Layer $egg 'spawn_egg.png'
Save-Layer $spots 'spawn_egg_overlay.png'
