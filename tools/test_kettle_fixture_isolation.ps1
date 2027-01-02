$ErrorActionPreference = 'Stop'
$mod = Join-Path $PSScriptRoot '../witchery-neoforge-26.2'
$fixture = '../tools/fixtures/jei-kettle.init.gradle'

function Invoke-Gradle {
    & .\gradlew.bat --offline @args
    if ($LASTEXITCODE) { throw "Gradle failed with exit code $LASTEXITCODE" }
}

function Get-PreparedClient($profile, $classFile) {
    $build = @("build/step14.5/gradle-$profile", 'build') |
        Where-Object { Test-Path -LiteralPath (Join-Path $_ "classes/java/main/$classFile") } |
        Select-Object -First 1
    if (!$build) { throw "The $profile client was prepared without $classFile" }
    @("classes/java/main/$classFile", 'moddev/clientRunProgramArgs.txt', 'moddev/clientRunVmArgs.txt') |
        ForEach-Object { Get-FileHash -LiteralPath (Join-Path $build $_) }
}

function Assert-PreparedClient($files) {
    foreach ($file in $files) {
        if (!(Test-Path -LiteralPath $file.Path) -or (Get-FileHash -LiteralPath $file.Path).Hash -ne $file.Hash) {
            throw "Switching Gradle profiles changed the prepared client file $($file.Path)"
        }
    }
}

Push-Location $mod
try {
    $jeiClass = 'com/witcheryport/client/jei/JeiKettleFixture.class'
    $plainClass = 'com/witcheryport/PlainKettleFixture.class'

    Invoke-Gradle -I $fixture --no-configuration-cache --project-cache-dir .gradle/step14.5/plain classes prepareClientRun prepareServerRun
    $plain = Get-PreparedClient 'plain' $plainClass
    Invoke-Gradle -I $fixture --no-configuration-cache --project-cache-dir .gradle/step14.5/jei '-PwithJei=true' classes prepareClientRun
    $jei = Get-PreparedClient 'jei' $jeiClass
    Invoke-Gradle build

    Assert-PreparedClient $plain
    Assert-PreparedClient $jei

    $version = (Select-String -Path gradle.properties -Pattern '^mod_version=(.+)$').Matches.Groups[1].Value
    $archive = Get-Item -LiteralPath "build/libs/witchery-$version.jar"
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $zip = [IO.Compression.ZipFile]::OpenRead($archive.FullName)
    try {
        if ($zip.GetEntry($jeiClass) -or $zip.GetEntry($plainClass)) {
            throw 'Kettle fixture classes leaked into the Witchery JAR'
        }
    } finally { $zip.Dispose() }
} finally { Pop-Location }

Write-Output 'Kettle fixture isolation passed'
