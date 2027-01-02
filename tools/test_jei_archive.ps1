param(
    [Parameter(Mandatory)]
    [string] $Archive
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $Archive).Path)
try {
    $foreignEntries = @($zip.Entries | Where-Object {
        $_.FullName -match '(?i)^(mezz/|assets/jei/|data/jei/)' -or
        $_.FullName -match '(?i)(^|/)[^/]*(jei|mezz)[^/]*\.jar$'
    })
    if ($foreignEntries.Count) {
        throw "JEI files in Witchery archive: $($foreignEntries.FullName -join ', ')"
    }

    foreach ($entry in $zip.Entries | Where-Object FullName -Like '*.jar') {
        $nested = [IO.Compression.ZipArchive]::new($entry.Open(), [IO.Compression.ZipArchiveMode]::Read)
        try {
            if ($nested.Entries.FullName -match '(?i)^(mezz/|assets/jei/|data/jei/)') {
                throw "JEI files in nested archive $($entry.FullName)"
            }
        } finally {
            $nested.Dispose()
        }
    }

    $forbidden = @($zip.Entries | Where-Object {
        $_.FullName -match '(?i)^acceptance/|(^|/)(datapacks|witchery_test|logs|config|defaultconfigs)/|(^|/)(options\.txt|server\.properties|eula\.txt)$|\.log$|/[^/$]*Fixture(\$[^/]*)?\.class$'
    })
    if ($forbidden.Count) {
        throw "Acceptance or runtime files in Witchery archive: $($forbidden.FullName -join ', ')"
    }

    $metadata = $zip.GetEntry('META-INF/neoforge.mods.toml')
    if (-not $metadata) { throw 'Compiled Witchery mod metadata is missing' }
    $reader = [IO.StreamReader]::new($metadata.Open())
    try { $toml = $reader.ReadToEnd() } finally { $reader.Dispose() }
    foreach ($section in ($toml -split '(?m)^\s*\[\[')) {
        if ($section -match '(?m)^\s*modId\s*=\s*"jei"' -and
            $section -notmatch '(?m)^\s*type\s*=\s*"optional"') {
            throw 'Witchery requires JEI in its mod metadata'
        }
    }
    if (-not $zip.GetEntry('data/witchery/recipe/craft_witchesovenidle_1.json')) {
        throw 'Witches oven crafting recipe is missing from the archive'
    }
    foreach ($name in 'WitcheryJeiPlugin', 'JeiOvenCategory', 'JeiDistilleryCategory', 'JeiSpinningCategory',
            'JeiKettleCategory', 'JeiCauldronCategory') {
        if (-not $zip.GetEntry("com/witcheryport/client/jei/$name.class")) {
            throw "Missing JEI integration class $name"
        }
    }
    foreach ($locale in 'en_us', 'ru_ru') {
        if (-not $zip.GetEntry("assets/witchery/lang/$locale.json")) {
            throw "Missing Witchery translation $locale"
        }
    }
    $fixtures = @(
        'com/witcheryport/OvenProfileCheck.class',
        'com/witcheryport/client/jei/JeiSearchCheck.class',
        'com/witcheryport/client/jei/JeiSyncFixture.class',
        'com/witcheryport/client/jei/JeiOvenFixture.class',
        'com/witcheryport/client/jei/JeiDistilleryFixture.class',
        'com/witcheryport/client/jei/JeiSpinningFixture.class',
        'com/witcheryport/client/jei/BaselineJeiProbe.class'
    )
    foreach ($fixture in $fixtures) {
        if ($zip.GetEntry($fixture)) { throw "Development fixture in Witchery archive: $fixture" }
    }
    Write-Output "JEI archive check passed: $Archive"
} finally {
    $zip.Dispose()
}
