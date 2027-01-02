param(
    [Parameter(Mandatory)] [string] $Gradle,
    [Parameter(Mandatory)] [string] $RunDirectory,
    [Parameter(Mandatory)] [string] $RconScript,
    [ValidateSet('world', 'legacy')] [string] $World = 'world'
)

$ErrorActionPreference = 'Stop'
$directory = (Resolve-Path -LiteralPath $RunDirectory).Path
$logName = if ($World -eq 'legacy') { 'packed-persistence-legacy' } else { 'packed-persistence' }
$gradlePath = (Resolve-Path -LiteralPath $Gradle).Path
$rcon = (Resolve-Path -LiteralPath $RconScript).Path
$settings = Join-Path $directory 'packed-server/server.properties'
$initial = [IO.File]::ReadAllBytes($settings)
$env:WITCHERY_TEST_RCON_PORT = '25886'
$process = $null
$tickets = $false
$distillery = '134 232 131'
$kettle = '136 232 131'

function Send-Command([string] $Line) {
    $result = & node $rcon $Line
    if ($LASTEXITCODE) { throw "Local RCON failed: $Line" }
    ($result -join ' ').Trim() | Tee-Object -FilePath "$directory/$logName.log" -Append
}

function Require([bool] $Passed, [string] $Description) {
    if (!$Passed) { throw $Description }
}

function Wait-Until([scriptblock] $Condition, [int] $Seconds, [string] $Description) {
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        if (& $Condition) { return }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw $Description
}

function Start-Server([string] $Phase) {
    $log = "$directory/$logName-$Phase.log"
    $argList = @('--offline', '--no-configuration-cache', '--project-cache-dir', '.gradle/step14.8/packed-server',
        '-I', '../tools/fixtures/jei-packaged.init.gradle', '-PpackagedProfile=server', '-x', 'downloadAssets', 'runServer')
    $script:process = Start-Process -FilePath $gradlePath -ArgumentList $argList -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $log -RedirectStandardError "$directory/$logName-$Phase.err.log"
    Wait-Until {
        if ($script:process.HasExited) { throw "Packed server stopped during $Phase" }
        (Test-Path -LiteralPath $log) -and (Select-String -Quiet -Path $log -Pattern 'RCON running')
    } 150 "Packed server startup timed out during $Phase"
    Require (Select-String -Quiet -Path $log -SimpleMatch "Preparing level `"$World`"") "Server did not open $World"
    Send-Command 'tick freeze'
    Send-Command 'forceload add 128 128'
    $script:tickets = $true
    Wait-Until { (Send-Command "execute if loaded $distillery") -match 'Test passed' } 40 'Machine chunk did not load'
}

function Stop-Server {
    if (!$script:process -or $script:process.HasExited) { return }
    if ($script:tickets) {
        Send-Command 'forceload remove 128 128'
        $script:tickets = $false
    }
    Send-Command 'forceload query'
    Send-Command 'save-all flush'
    Send-Command 'stop'
    Wait-Process -Id $script:process.Id -Timeout 45
}

function Read-Block([string] $Position, [string] $Path) {
    Send-Command "data get block $Position $Path"
}

function Read-GameTime {
    $reply = Send-Command 'time query gametime'
    $match = [regex]::Match($reply, 'The game time is (\d+) tick\(s\)')
    Require $match.Success "Could not read game time: $reply"
    [long]$match.Groups[1].Value
}

function Saved-State([string] $Altar) {
    [ordered]@{
        Progress = Read-Block $distillery 'CookTime'
        Slots = Read-Block $distillery 'Items'
        Charge = Read-Block $Altar 'Power'
        Water = Read-Block $kettle 'Water'
        Kettle = Read-Block $kettle 'Items'
    }
}

try {
    (Get-Content -Raw -LiteralPath $settings) -replace '(?m)^enable-rcon=.*$', 'enable-rcon=true' `
        -replace '(?m)^level-name=.*$', "level-name=$World" `
        -replace '(?m)^rcon.password=.*$', 'rcon.password=witchery-local-test' `
        -replace '(?m)^pause-when-empty-seconds=.*$', 'pause-when-empty-seconds=0' | Set-Content -LiteralPath $settings
    Start-Server 'before'
    Send-Command 'fill 128 229 128 143 234 143 minecraft:air'
    Send-Command 'fill 128 231 128 143 231 143 minecraft:stone'
    Send-Command 'fill 129 232 135 138 232 142 minecraft:grass_block'
    Send-Command 'fill 129 233 135 138 233 142 minecraft:oak_leaves[persistent=true]'
    Send-Command 'fill 129 230 135 138 230 139 minecraft:oak_log'
    Send-Command 'setblock 139 232 139 minecraft:dragon_egg'
    Send-Command 'fill 137 232 128 139 232 129 witchery:altar'
    Send-Command 'tick step 30'
    Start-Sleep -Seconds 4
    $core = $null
    foreach ($x in 137..139) {
        foreach ($z in 128..129) {
            $position = "$x 232 $z"
            $encoded = (([long]$x -shl 38) -bor ([long]$z -shl 12) -bor 232)
            if ((Read-Block $position 'Core') -match "block data: ${encoded}L?\b") { $core = $position }
        }
    }
    Require ([bool]$core) 'Natural altar did not form'
    Send-Command "data merge block $core {Power:600.0f}"
    Send-Command "setblock $distillery witchery:distilleryidle"
    Send-Command "item replace block $distillery container.0 with minecraft:ender_pearl"
    Send-Command "item replace block $distillery container.2 with witchery:ingredient_clayjar 6"
    Send-Command 'setblock 136 230 131 minecraft:netherrack'
    Send-Command 'setblock 136 231 131 minecraft:fire'
    Send-Command "setblock $kettle witchery:kettle"
    Send-Command "data merge block $kettle {Water:1000}"
    $ingredients = @('minecraft:poppy', 'witchery:ingredient_whiffofmagic', 'witchery:ingredient_artichoke',
        'minecraft:golden_carrot', 'minecraft:lily_pad', 'minecraft:cocoa_beans')
    for ($slot = 0; $slot -lt $ingredients.Count; $slot++) {
        Send-Command "item replace block $kettle container.$slot with $($ingredients[$slot])"
    }
    Send-Command "item replace block $kettle container.7 with minecraft:glass_bottle 3"
    Send-Command 'tick step 120'
    Wait-Until { (Read-Block $distillery 'CookTime') -match 'block data: 120\b' } 30 'Distillery did not process 120 ticks'
    $before = Saved-State $core
    Require ($before.Slots -match 'ender_pearl' -and $before.Slots -match 'count: 6') 'Distillery inputs were altered before restart'
    Require ($before.Kettle -match 'ingredient_brewlove' -and $before.Water -match 'block data: 1000') 'Kettle did not brew love'
    Stop-Server

    Start-Server 'after'
    $after = Saved-State $core
    foreach ($key in $before.Keys) {
        Require ($before[$key] -eq $after[$key]) "Saved $key changed through restart"
    }
    Send-Command 'tick step 800'
    Wait-Until { (Read-Block $distillery 'Items') -match 'ingredient_enderdew' } 65 'Distillery did not finish after restart'
    $finished = Read-Block $distillery 'Items'
    Require ($finished -notmatch 'ender_pearl|ingredient_clayjar' -and
        [regex]::Matches($finished, 'ingredient_enderdew').Count -eq 3 -and
        [regex]::Matches($finished, 'ingredient_whiffofmagic').Count -eq 1) 'Unexpected distillery output'
    $products = @('ingredient_enderdew', 'ingredient_enderdew', 'ingredient_enderdew', 'ingredient_whiffofmagic')
    $counts = @(2, 2, 1, 1)
    foreach ($index in 0..3) {
        $slot = Read-Block $distillery "Items[{Slot:$($index + 3)b}]"
        Require ($slot -match $products[$index] -and $slot -match "count: $($counts[$index])\b") "Wrong distillery output in slot $($index + 3)"
    }
    $targetTime = (Read-GameTime) + 800
    Send-Command 'tick step 820'
    Wait-Until { (Read-GameTime) -ge $targetTime } 65 'Extra empty-input cycle did not tick'
    Require ((Read-Block $distillery 'Items') -eq $finished) 'Distillery produced another batch with empty input'
    'Packed distillery and kettle restart passed' | Tee-Object -FilePath "$directory/$logName.log" -Append
} finally {
    if ($process -and !$process.HasExited) {
        try { Stop-Server } catch { Write-Warning $_ }
    }
    [IO.File]::WriteAllBytes($settings, $initial)
    Remove-Item Env:WITCHERY_TEST_RCON_PORT -ErrorAction SilentlyContinue
}
