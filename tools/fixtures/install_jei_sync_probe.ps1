param(
    [Parameter(Mandatory)]
    [string] $World,
    [Parameter(Mandatory)]
    [ValidateSet('A', 'B', 'C', 'Saplings')]
    [string] $Variant,
    [switch] $WithOvenOverlap
)

$ErrorActionPreference = 'Stop'
$pack = Join-Path (Resolve-Path -LiteralPath $World).Path 'datapacks/witchery-sync-probe'
$recipeDirectory = Join-Path $pack 'data/witchery_test/recipe'
$tagDirectory = Join-Path $pack 'data/witchery_test/tags/item'
New-Item -ItemType Directory -Force $recipeDirectory, $tagDirectory | Out-Null

$metadata = @{ pack = @{ description = 'Witchery JEI sync test'; min_format = @(107, 1); max_format = @(107, 1) } }
$inputs = @('minecraft:amethyst_shard')
$result = @{ id = 'minecraft:charcoal'; count = 1 }
if ($Variant -eq 'B') {
    $inputs += 'minecraft:echo_shard'
    $result = @{ id = 'minecraft:baked_potato'; count = 2 }
}
if ($Variant -eq 'C') {
    $result = @{ id = 'minecraft:glass'; count = 1 }
}
$saplings = Join-Path $pack 'data/minecraft/tags/item'
$saplingTag = Join-Path $saplings 'saplings.json'
$probeRecipe = Join-Path $recipeDirectory 'oven_probe.json'
$probeTag = Join-Path $tagDirectory 'oven_inputs.json'
if ($Variant -eq 'Saplings') {
    New-Item -ItemType Directory -Force $saplings | Out-Null
    @{ replace = $false; values = @('minecraft:amethyst_shard') } | ConvertTo-Json -Depth 4 |
        Set-Content -Encoding utf8NoBOM $saplingTag
    foreach ($path in $probeRecipe, $probeTag) {
        if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
    }
} else {
    if (Test-Path -LiteralPath $saplingTag) { Remove-Item -LiteralPath $saplingTag }
    $recipe = @{
        type = 'minecraft:smelting'
        category = 'misc'
        ingredient = '#witchery_test:oven_inputs'
        result = $result
        experience = 0.0
        cookingtime = 20
    }
    $recipe | ConvertTo-Json -Depth 4 | Set-Content -Encoding utf8NoBOM $probeRecipe
    @{ replace = $true; values = $inputs } | ConvertTo-Json -Depth 4 |
        Set-Content -Encoding utf8NoBOM $probeTag
}
$metadata | ConvertTo-Json -Depth 4 | Set-Content -Encoding utf8NoBOM (Join-Path $pack 'pack.mcmeta')

# With variant B, amethyst must use oven_probe and flint must use the earlier, rejected result.
$overlaps = @{
    'oven_probe_z_competing' = @('minecraft:amethyst_shard', 'minecraft:coal')
    'oven_overlap_a_rejected' = @('minecraft:flint', 'minecraft:gold_nugget')
    'oven_overlap_b_allowed' = @('minecraft:flint', 'minecraft:charcoal')
}
foreach ($id in $overlaps.Keys) {
    $path = Join-Path $recipeDirectory "$id.json"
    if ($WithOvenOverlap -and $Variant -eq 'B') {
        $inputItem, $outputItem = $overlaps[$id]
        @{
            type = 'minecraft:smelting'
            category = 'misc'
            ingredient = $inputItem
            result = @{ id = $outputItem }
            experience = 0.0
            cookingtime = 20
        } | ConvertTo-Json -Depth 4 | Set-Content -Encoding utf8NoBOM -LiteralPath $path
    } elseif (Test-Path -LiteralPath $path) {
        Remove-Item -LiteralPath $path
    }
}
