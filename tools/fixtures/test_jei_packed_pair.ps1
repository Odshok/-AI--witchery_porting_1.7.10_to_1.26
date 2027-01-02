param(
    [Parameter(Mandatory)] [string] $RunDirectory,
    [Parameter(Mandatory)] [string] $RconScript,
    [ValidateSet('world', 'legacy')] [string] $World = 'world'
)

$ErrorActionPreference = 'Stop'
$directory = (Resolve-Path -LiteralPath $RunDirectory).Path
$logName = if ($World -eq 'legacy') { 'packed-pair-legacy' } else { 'packed-pair' }
$rcon = (Resolve-Path -LiteralPath $RconScript).Path
$gradle = (Resolve-Path -LiteralPath gradlew.bat).Path
$settings = Join-Path $directory 'packed-server/server.properties'
$initial = [IO.File]::ReadAllBytes($settings)
$env:WITCHERY_TEST_RCON_PORT = '25886'
$server = $null
$clients = @{}
$ticket = $false
$markers = @('pair-ready', 'pair-collect', 'pair-release', 'pair-finish', 'pair-abort')
$distiller = '134 232 131'
$pot = '136 232 131'
$altar = '139 232 129'

function Send-Command([string] $Line) {
    $result = & node $rcon $Line
    if ($LASTEXITCODE) { throw "Local RCON failed: $Line" }
    ($result -join ' ').Trim() | Tee-Object -FilePath "$directory/$logName-automated.log" -Append
}

function Wait-Until([scriptblock] $Condition, [int] $Seconds, [string] $Description) {
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        if (& $Condition) { return }
        Start-Sleep -Seconds 2
    } while ((Get-Date) -lt $deadline)
    throw $Description
}

function Wait-Log([string] $File, [string] $Pattern, $Process) {
    Wait-Until {
        if (Select-String -Quiet -Path $File -Pattern $Pattern) { return $true }
        if ($Process.HasExited) { throw "Process stopped before $Pattern in $File" }
        $false
    } 190 "Missing $Pattern in $File"
}

function Mark([string] $Profile, [string] $Signal) {
    New-Item -ItemType File -Force -Path "$directory/packed-$Profile/$Signal" | Out-Null
}

function Clear-Markers {
    foreach ($profile in 'Plain', 'Jei') {
        foreach ($marker in $markers) {
            $path = "$directory/packed-$profile/$marker"
            if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path }
        }
    }
}

function Launch([string] $Profile, [string] $Phase, [string] $User) {
    $log = "$directory/$logName-$Phase-$Profile.log"
    $arguments = @('--offline', '--no-configuration-cache', '--project-cache-dir', ".gradle/step14.8/packed-$Profile",
        '-I', '../tools/fixtures/jei-packaged.init.gradle', "-PpackagedProfile=$Profile", '-x', 'downloadAssets')
    if ($Profile -eq 'server') {
        $arguments += 'runServer'
    } else {
        $arguments += @("-PpackagedUser=$User", '-PpackagedSoloProbe=true', '-PpackagedPairProbe=true',
            '-PpackagedTarget=127.0.0.1:25885', 'runClient')
    }
    Start-Process -FilePath $gradle -ArgumentList $arguments -WindowStyle Hidden -PassThru `
        -RedirectStandardOutput $log -RedirectStandardError "$directory/$logName-$Phase-$Profile.err.log"
}

function Start-Server([string] $Phase) {
    $script:server = Launch 'server' $Phase ''
    $log = "$directory/$logName-$Phase-server.log"
    Wait-Log $log 'RCON running' $script:server
    if (!(Select-String -Quiet -Path $log -SimpleMatch "Preparing level `"$World`"")) { throw "Server did not open $World" }
    Send-Command 'tick freeze'
    Send-Command 'forceload add 128 128'
    $script:ticket = $true
    Wait-Until { (Send-Command "execute if loaded $distiller") -match 'Test passed' } 40 'Machine chunk did not load'
}

function Stop-Server {
    if (!$script:server -or $script:server.HasExited) { return }
    if ($script:ticket) {
        Send-Command 'forceload remove 128 128'
        $script:ticket = $false
    }
    Send-Command 'forceload query'
    Send-Command 'save-all flush'
    Send-Command 'stop'
    Wait-Process -Id $script:server.Id -Timeout 45
}

function Get-Machines {
    @(
        (Send-Command "data get block $distiller CookTime"),
        (Send-Command "data get block $distiller Items"),
        (Send-Command "data get block $altar Power"),
        (Send-Command "data get block $pot Water"),
        (Send-Command "data get block $pot Items")
    )
}

function Read-GameTime {
    $reply = Send-Command 'time query gametime'
    $match = [regex]::Match($reply, 'The game time is (\d+) tick\(s\)')
    if (!$match.Success) { throw "Could not read game time: $reply" }
    [long]$match.Groups[1].Value
}

function Validate-Portions([int] $Count) {
    $reply = Send-Command "data get block $pot Items[{Slot:6b}]"
    if ($Count -eq 0) {
        if ($reply -notmatch 'Found no elements matching') { throw 'Kettle kept a result after the last bottle' }
    } elseif ($reply -notmatch "count: $Count\b" -or $reply -notmatch 'ingredient_brewlove') {
        throw "Expected $Count remaining brews: $reply"
    }
}

function Play([string] $Phase, [string] $Reader, [string] $Collector) {
    Clear-Markers
    $clients['Jei'] = Launch 'Jei' $Phase $Reader
    $clients['Plain'] = Launch 'Plain' $Phase $Collector
    $serverLog = "$directory/$logName-$Phase-server.log"
    Wait-Log $serverLog "$Reader joined the game" $clients['Jei']
    Wait-Log $serverLog "$Collector joined the game" $clients['Plain']
    foreach ($player in $Reader, $Collector) {
        Send-Command "gamemode survival $player"
        Send-Command "clear $player"
    }
    Send-Command "tp $Reader 134.5 232 128.5 0 20.5"
    Send-Command "tp $Collector 134.5 232 134.5 180 20.5"
    if ($Phase -eq 'initial') {
        Send-Command "item replace block $distiller container.0 with minecraft:ender_pearl"
        Send-Command "item replace block $distiller container.2 with witchery:ingredient_clayjar 6"
        Send-Command 'tick step 150'
    } else {
        Send-Command 'tick unfreeze'
        Wait-Until { (Send-Command "data get block $distiller CookTime") -match 'block data: 0\b' } 65 'Restored batch did not finish'
    }
    Mark 'Jei' 'pair-ready'
    Mark 'Plain' 'pair-ready'
    $jeiLog = "$directory/$logName-$Phase-Jei.log"
    $plainLog = "$directory/$logName-$Phase-Plain.log"
    Wait-Log $jeiLog 'Packed paired client viewing distillery recipes' $clients['Jei']
    Mark 'Plain' 'pair-collect'
    Wait-Log $plainLog 'Packed paired client collected \d+ Ender Dew' $clients['Plain']
    Mark 'Jei' 'pair-release'

    Send-Command "tp $Collector 136.5 232 128.5 0 20.5"
    Send-Command "item replace entity $Collector weapon.mainhand with minecraft:glass_bottle"
    Wait-Log $plainLog 'Packed paired client bottled one brew' $clients['Plain']
    if ($Phase -eq 'initial') {
        Mark 'Jei' 'pair-finish'
        Validate-Portions 2
    } else {
        Validate-Portions 1
        Send-Command "tp $Reader 136.5 232 134.5 180 20.5"
        Send-Command "item replace entity $Reader weapon.mainhand with minecraft:glass_bottle"
        Wait-Log $jeiLog 'Packed paired client bottled one brew' $clients['Jei']
        Validate-Portions 0
    }
    foreach ($process in $clients.Values) {
        if (!$process.HasExited) { Wait-Process -Id $process.Id -Timeout 45 }
    }
}

try {
    (Get-Content -Raw -LiteralPath $settings) -replace '(?m)^enable-rcon=.*$', 'enable-rcon=true' `
        -replace '(?m)^level-name=.*$', "level-name=$World" `
        -replace '(?m)^rcon.password=.*$', 'rcon.password=witchery-local-test' `
        -replace '(?m)^pause-when-empty-seconds=.*$', 'pause-when-empty-seconds=0' | Set-Content -LiteralPath $settings
    Start-Server 'initial'
    Validate-Portions 3
    $ready = Send-Command "data get block $distiller Items"
    if ($ready -notmatch 'ingredient_enderdew' -or $ready -match 'ender_pearl|ingredient_clayjar') {
        throw 'Expected a completed distillation with empty inputs before connecting players'
    }
    $targetTime = (Read-GameTime) + 800
    Send-Command 'tick step 820'
    Wait-Until { (Read-GameTime) -ge $targetTime } 65 'Extra empty-input cycle did not tick'
    if ((Send-Command "data get block $distiller Items") -ne $ready) { throw 'Empty-input cycle changed distillery output' }
    Play 'initial' 'PackagedJei' 'PackagedPlain'
    $before = Get-Machines
    if ($before[0] -notmatch 'block data: 150\b') { throw "Expected partial progress before shutdown: $($before[0])" }
    Stop-Server

    Start-Server 'swapped'
    $after = Get-Machines
    if (Compare-Object $before $after -SyncWindow 0) { throw 'Progress, ingredients, charge or remaining brew changed on reload' }
    Play 'swapped' 'PackagedPlain' 'PackagedJei'
    if ((Send-Command "data get block $pot Water") -notmatch 'block data: 0\b') { throw 'Kettle did not reset after the last bottle' }
    Send-Command "data merge block $distiller {Items:[]}"
    Send-Command "data merge block $pot {Items:[]}"
    Send-Command 'fill 128 229 128 143 234 143 minecraft:air'
    'Packed paired acceptance passed in both directions' | Tee-Object -FilePath "$directory/$logName-automated.log" -Append
} finally {
    foreach ($profile in $clients.Keys) {
        $process = $clients[$profile]
        if (!$process.HasExited) { Mark $profile 'pair-abort' }
    }
    if ($server -and !$server.HasExited) {
        try { Stop-Server } catch { Write-Warning $_ }
    }
    [IO.File]::WriteAllBytes($settings, $initial)
    foreach ($process in $clients.Values) {
        if (!$process.HasExited) { Wait-Process -Id $process.Id -Timeout 30 -ErrorAction SilentlyContinue }
    }
    Clear-Markers
    Remove-Item Env:WITCHERY_TEST_RCON_PORT -ErrorAction SilentlyContinue
}
