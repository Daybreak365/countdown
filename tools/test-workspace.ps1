$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$workspace = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$fixtureBase = Join-Path $workspace ('.automation/tests/workflow test & path-' + [Guid]::NewGuid().ToString('N'))
$runner = Join-Path $PSScriptRoot 'workspace.ps1'
$utf8 = [Text.UTF8Encoding]::new($false)
function Assert($condition, [string]$message) { if (!$condition) { throw $message } }
function Jar([string]$path, [string]$id, [string]$version, [bool]$code = $true, [string]$marker = '') {
    $zip = [IO.Compression.ZipFile]::Open($path, 'Create')
    try {
        $entry = $zip.CreateEntry('fabric.mod.json')
        $writer = [IO.StreamWriter]::new($entry.Open(), $utf8)
        try { $writer.Write((@{id=$id; version=$version; depends=@{minecraft='~26.3'; java='>=25'}} | ConvertTo-Json)) }
        finally { $writer.Dispose() }
        if ($code) {
            $stream = $zip.CreateEntry('example/Test.class').Open()
            try { $bytes = [byte[]]@(0xca,0xfe,0xba,0xbe,0,0,0,69); $stream.Write($bytes,0,$bytes.Length) }
            finally { $stream.Dispose() }
        }
        if ($marker) {
            $writer = [IO.StreamWriter]::new($zip.CreateEntry('marker.txt').Open(), $utf8)
            try { $writer.Write($marker) } finally { $writer.Dispose() }
        }
    } finally { $zip.Dispose() }
}
function Hash([string]$path) { return (Get-FileHash -LiteralPath $path).Hash }
function Fixture([string]$name, [string]$builtVersion = '1.2.17') {
    $dir = Join-Path $fixtureBase $name
    foreach ($child in @('mod/build/libs','mod/stub','launcher/app/server-mods','launcher/app/assets','server/mods')) {
        $null = New-Item -ItemType Directory -Path (Join-Path $dir $child) -Force
    }
    [IO.File]::WriteAllText((Join-Path $dir 'mod/gradle.properties'), "# fixture`nmod_version=1.2.17`narchives_base_name=newyear-countdown`n", $utf8)
    # Stand-in for Gradle: logs each run, fails while stub/fail exists, otherwise "builds" stub/out.jar.
    [IO.File]::WriteAllText((Join-Path $dir 'mod/gradlew.bat'), "@echo off`r`necho %*>>stub\runs.txt`r`nif exist stub\fail exit /b 3`r`ncopy /y stub\out.jar build\libs\newyear-countdown-1.2.17.jar >nul`r`n", [Text.Encoding]::ASCII)
    Jar (Join-Path $dir 'mod/stub/out.jar') 'newyearcountdown' $builtVersion $true 'fresh'
    # A stale JAR of the same version and a newer-looking other version must both lose to the fresh build.
    Jar (Join-Path $dir 'mod/build/libs/newyear-countdown-1.2.17.jar') 'newyearcountdown' '1.2.17' $true 'stale'
    Jar (Join-Path $dir 'mod/build/libs/newyear-countdown-9.9.9.jar') 'newyearcountdown' '9.9.9'
    (Get-Item -LiteralPath (Join-Path $dir 'mod/build/libs/newyear-countdown-9.9.9.jar')).LastWriteTimeUtc = [DateTime]::UtcNow.AddDays(1)
    foreach ($child in @('launcher/app/server-mods','server/mods')) {
        Jar (Join-Path $dir ($child+'/renamed-old.jar')) 'newyearcountdown' '1.2.16'
        Jar (Join-Path $dir ($child+'/fabric-api.jar')) 'fabric-api' '1.0'
    }
    [IO.File]::WriteAllText((Join-Path $dir 'launcher/app/assets/submitted-file.json'), '{"mod":{"name":"renamed-old.jar"},"fabricApi":{"sentinel":"keep"}}', $utf8)
    $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
    $listener.Start()
    try { $port = $listener.LocalEndpoint.Port } finally { $listener.Stop() }
    [IO.File]::WriteAllText((Join-Path $dir 'server/server.properties'), "server-port=$port", $utf8)
    return $dir
}
function Run-Sync([string]$dir, [int]$expected, [switch]$Preview) {
    $params = @('-NoProfile','-ExecutionPolicy','Bypass','-File',$runner,'-Action','Sync','-WorkspaceRoot',$dir)
    if ($Preview) { $params += '-DryRun' }
    # Child stderr (cmd errors) must not end the harness before the exit code is checked.
    $ErrorActionPreference = 'Continue'
    $output = & powershell.exe @params 2>&1
    Assert ($LASTEXITCODE -eq $expected) ("Unexpected exit code: $LASTEXITCODE; " + ($output -join "`n"))
}
function Assert-Untouched([string]$dir, [string]$message) {
    foreach ($child in @('launcher/app/server-mods','server/mods')) {
        Assert (Test-Path -LiteralPath (Join-Path $dir ($child+'/renamed-old.jar'))) $message
        Assert (!(Test-Path -LiteralPath (Join-Path $dir ($child+'/newyear-countdown-1.2.17.jar')))) $message
    }
}

$normal = Fixture 'normal'
$runs = Join-Path $normal 'mod/stub/runs.txt'
$fresh = Hash (Join-Path $normal 'mod/stub/out.jar')
$other = Hash (Join-Path $normal 'server/mods/fabric-api.jar')
$metadataPath = Join-Path $normal 'launcher/app/assets/submitted-file.json'
$metadataBefore = [IO.File]::ReadAllText($metadataPath)
Run-Sync $normal 0 -Preview
Assert (Test-Path -LiteralPath (Join-Path $normal 'server/mods/renamed-old.jar')) 'Dry run removed an old mod.'
Assert (!(Test-Path -LiteralPath (Join-Path $normal '.automation'))) 'Dry run wrote workflow state.'
Assert (!(Test-Path -LiteralPath $runs)) 'Dry run built the mod.'
Assert ([IO.File]::ReadAllText($metadataPath) -eq $metadataBefore) 'Dry run changed metadata.'
Run-Sync $normal 0
Assert ((@(Get-Content -LiteralPath $runs) -join '|') -eq 'build') 'Sync did not run gradlew build exactly once.'
foreach ($child in @('launcher/app/server-mods','server/mods')) {
    Assert ((Hash (Join-Path $normal ($child+'/newyear-countdown-1.2.17.jar'))) -eq $fresh) 'The fresh build was not the one installed.'
    Assert (!(Test-Path -LiteralPath (Join-Path $normal ($child+'/renamed-old.jar')))) 'Renamed old mod was not removed.'
    Assert (@(Get-ChildItem -LiteralPath (Join-Path $normal $child) -Filter '*.jar').Count -eq 2) 'Unwanted or duplicate mod was installed.'
}
Assert ((Hash (Join-Path $normal 'server/mods/fabric-api.jar')) -eq $other) 'Fabric API changed.'
$metadata = Get-Content -LiteralPath $metadataPath -Raw | ConvertFrom-Json
Assert ($metadata.mod.version -eq '1.2.17' -and $metadata.mod.classCount -eq 1 -and $metadata.fabricApi.sentinel -eq 'keep') 'Metadata was not refreshed correctly.'
Assert ($metadata.mod.sha256 -eq $fresh.ToLowerInvariant()) 'Metadata hash differs.'
Run-Sync $normal 0
Assert (@(Get-Content -LiteralPath $runs).Count -eq 2) 'Repeat sync did not build again.'
Write-Host 'PASS: dry run skips the build, sync builds first, the fresh build beats stale and newer files, renamed mod, unrelated mod, metadata, repeat sync.'

# A failed build must not install the leftover JAR from an earlier build.
Remove-Item -LiteralPath (Join-Path $normal 'mod/build/libs/newyear-countdown-1.2.17.jar')
Jar (Join-Path $normal 'mod/build/libs/newyear-countdown-1.2.17.jar') 'newyearcountdown' '1.2.17' $true 'leftover'
$null = New-Item -ItemType File -Path (Join-Path $normal 'mod/stub/fail')
$metadataNow = [IO.File]::ReadAllText($metadataPath)
Run-Sync $normal 1
Assert ((Hash (Join-Path $normal 'server/mods/newyear-countdown-1.2.17.jar')) -eq $fresh) 'Failed build changed the installed mod.'
Assert ([IO.File]::ReadAllText($metadataPath) -eq $metadataNow) 'Failed build changed metadata.'
Write-Host 'PASS: a failed build changes nothing.'

$mismatch = Fixture 'mismatch' '1.2.16'
Run-Sync $mismatch 1
Assert-Untouched $mismatch 'A build whose version differs from gradle.properties was installed.'
$broken = Fixture 'broken'
[IO.File]::WriteAllText((Join-Path $broken 'mod/stub/out.jar'), 'unfinished build', $utf8)
Run-Sync $broken 1
Assert-Untouched $broken 'An unreadable build was installed.'
Write-Host 'PASS: wrong-version and unreadable builds are rejected.'

$rollback = Fixture 'rollback'
$meta = Join-Path $rollback 'launcher/app/assets/submitted-file.json'
$original = [IO.File]::ReadAllText($meta)
$held = [IO.File]::Open($meta, 'Open', 'Read', 'Read')
try { Run-Sync $rollback 1 } finally { $held.Dispose() }
Assert-Untouched $rollback 'Transaction did not restore the previous mod.'
Assert ([IO.File]::ReadAllText($meta) -eq $original) 'Failed metadata write changed the original.'
Write-Host 'PASS: failed metadata write rolls both mod directories back.'

$busy = Fixture 'busy'
$listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback, 0)
$listener.Start()
try {
    [IO.File]::WriteAllText((Join-Path $busy 'server/server.properties'), ('server-port='+$listener.LocalEndpoint.Port), $utf8)
    Run-Sync $busy 1
    Assert (Test-Path -LiteralPath (Join-Path $busy 'server/mods/renamed-old.jar')) 'Running server guard changed a mod.'
    Assert (!(Test-Path -LiteralPath (Join-Path $busy 'mod/stub/runs.txt'))) 'Running server guard still built the mod.'
} finally { $listener.Stop() }
Write-Host 'PASS: occupied server port refuses changes.'
Write-Host "Workflow tests passed. Fixtures: $fixtureBase"
