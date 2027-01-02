param(
    [Parameter(Mandatory)] [string] $RunDirectory,
    [Parameter(Mandatory)] [string] $RconScript,
    [switch] $SaplingsOnly,
    [string] $ClientLogName = 'client.log'
)

$ErrorActionPreference = 'Stop'
$directory = (Resolve-Path -LiteralPath $RunDirectory).Path
$rcon = (Resolve-Path -LiteralPath $RconScript).Path
$clientLog = Join-Path $directory $ClientLogName

function Invoke-Commands([string[]] $Commands) {
    $result = & node $rcon @Commands
    if ($LASTEXITCODE) { throw 'Local RCON failed' }
    $result
}

function Enable-Probe {
    $result = Invoke-Commands @('datapack list available', "datapack enable `"$pack`"")
    $result
    if ($result -match 'Unknown data pack') { throw 'Server did not find the reload probe' }
}

function Wait-Stage([int] $Stage) {
    New-Item -ItemType File -Force -Path "$directory/client/reload-stage-$Stage" | Out-Null
    $deadline = (Get-Date).AddSeconds(300)
    do {
        if (Test-Path -LiteralPath $clientLog) {
            $passed = Select-String -Path $clientLog -Pattern "JEI reload stage $Stage passed"
            if ($passed) { $passed.Line; return }
            $failure = Select-String -Path $clientLog -Pattern 'FAILURE: Build failed|IllegalStateException: JEI reload|JEI check .* failed:|Failed to wait for future Mod Construction'
            if ($failure) { throw ($failure.Line -join "`n") }
        }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw "Timeout waiting for JEI reload stage $Stage"
}

function Confirm-Loaded {
    Invoke-Commands @('forceload query', 'forceload add 0 0')
    $deadline = (Get-Date).AddSeconds(15)
    do {
        Start-Sleep -Seconds 2
        if ((Invoke-Commands @('execute if loaded 4 200 1')) -match 'Test passed') { return }
    } while ((Get-Date) -lt $deadline)
    throw 'Test chunk did not load'
}

function Test-Furnaces([string] $Furnace, [string] $Oven, [int] $Count = 1) {
    Invoke-Commands @('setblock 3 200 1 minecraft:air','setblock 4 200 1 minecraft:air',
        'setblock 3 200 1 minecraft:furnace','setblock 4 200 1 witchery:witchesovenidle',
        'item replace block 3 200 1 container.0 with minecraft:amethyst_shard',
        'item replace block 3 200 1 container.1 with minecraft:coal',
        'item replace block 4 200 1 container.0 with minecraft:amethyst_shard',
        'item replace block 4 200 1 container.1 with minecraft:coal')
    Start-Sleep -Seconds 11
    foreach ($x in 3, 4) {
        $reply = (Invoke-Commands @("data get block $x 200 1 Items[{Slot:2b}]")) -join ' '
        $reply
        $expected = if ($x -eq 3) { $Furnace } else { $Oven }
        if ($expected) {
            if ($reply -notmatch [regex]::Escape("id: `"$expected`"") -or $reply -notmatch "count: $Count\b") {
                throw "Unexpected product at $x"
            }
        } elseif ($reply -notmatch 'Found no elements matching') {
            throw "Unexpected smelting at $x"
        }
    }
}

$pack = 'file/witchery-sync-probe'
$started = @()
try {
    $ports = if ($SaplingsOnly) { @(25884) } else { @(25882, 25884) }
    foreach ($port in $ports) {
        $env:WITCHERY_TEST_RCON_PORT = "$port"
        $deadline = (Get-Date).AddSeconds(300)
        do {
            $socket = [Net.Sockets.TcpClient]::new()
            try {
                $result = $socket.ConnectAsync('127.0.0.1', $port).Wait(2000) -and $socket.Connected
            } catch {
                $result = $false
            } finally {
                $socket.Dispose()
            }
            if (!$result) { Start-Sleep -Seconds 2 }
        } while (!$result -and (Get-Date) -lt $deadline)
        if (!$result) { throw "RCON port $port did not start" }
        Confirm-Loaded
        $started += $port
    }

    if (!$SaplingsOnly) {
        $env:WITCHERY_TEST_RCON_PORT = '25882'
        $world = "$directory/server-primary/world"
        Wait-Stage 0
        Test-Furnaces '' ''
        & "$PSScriptRoot/install_jei_sync_probe.ps1" -World $world -Variant A
        Enable-Probe
        Wait-Stage 1
        Test-Furnaces 'minecraft:charcoal' 'minecraft:charcoal'
        foreach ($repeat in 2..4) {
            Invoke-Commands @('reload')
            Wait-Stage $repeat
        }
        & "$PSScriptRoot/install_jei_sync_probe.ps1" -World $world -Variant B
        Invoke-Commands @('reload')
        Wait-Stage 5
        Test-Furnaces 'minecraft:baked_potato' 'minecraft:baked_potato' 2
        & "$PSScriptRoot/install_jei_sync_probe.ps1" -World $world -Variant C
        Invoke-Commands @('reload')
        Wait-Stage 6
        Test-Furnaces 'minecraft:glass' ''
        Invoke-Commands @("datapack disable `"$pack`"")
        Wait-Stage 7
        Test-Furnaces '' ''
        & "$PSScriptRoot/install_jei_sync_probe.ps1" -World $world -Variant A
        Enable-Probe
        Wait-Stage 8
        Wait-Stage 9
    }

    $env:WITCHERY_TEST_RCON_PORT = '25884'
    $world = "$directory/server-clean/world"
    Wait-Stage 10
    Test-Furnaces '' ''
    & "$PSScriptRoot/install_jei_sync_probe.ps1" -World $world -Variant Saplings
    Enable-Probe
    Wait-Stage 11
    Test-Furnaces 'witchery:ingredient_ashwood' 'witchery:ingredient_ashwood'
    Invoke-Commands @("datapack disable `"$pack`"")
    Wait-Stage 12
    Test-Furnaces '' ''

    Invoke-Commands @('forceload add 420 420')
    try {
        $deadline = (Get-Date).AddSeconds(20)
        do {
            Start-Sleep -Seconds 2
            $loaded = (Invoke-Commands @('execute if loaded 420 240 420')) -match 'Test passed'
        } while (!$loaded -and (Get-Date) -lt $deadline)
        if (!$loaded) { throw 'Machine test chunk did not load' }
        $machines = Invoke-Commands @('witchery books machines')
        $machines
        if ($machines -notmatch 'Books machines selftest passed') { throw 'Books machines selftest failed' }
    } finally {
        Invoke-Commands @('forceload remove 420 420')
    }
} finally {
    foreach ($port in $started) {
        $env:WITCHERY_TEST_RCON_PORT = "$port"
        try {
            if ((Invoke-Commands @('datapack list enabled')) -match 'witchery-sync-probe') {
                Invoke-Commands @("datapack disable `"$pack`"")
            }
            Invoke-Commands @('setblock 3 200 1 minecraft:air','setblock 4 200 1 minecraft:air',
                'forceload remove 0 0','forceload query','save-all flush')
        } catch { Write-Warning $_ }
    }
    Remove-Item Env:WITCHERY_TEST_RCON_PORT -ErrorAction SilentlyContinue
    New-Item -ItemType File -Force -Path "$directory/client/reload-finished" | Out-Null
}
