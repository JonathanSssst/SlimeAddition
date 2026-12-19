param([switch]$SelfTest, [switch]$WaitForGame)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$mods = 'E:\Minecraft\.minecraft\versions\DT-1.21.11-Fabric\mods'
$log = Join-Path $project 'run\install-2.4.0.log'
if ($SelfTest) {
    $mods = Join-Path $project ('run\install-test-' + [guid]::NewGuid())
    New-Item -ItemType Directory -Path $mods | Out-Null
    $log = Join-Path $mods 'test.log'
}
$old = Join-Path $mods 'slimeaddition2-2.3.0-alpha.1.jar'
$new = Join-Path $mods 'slimeaddition2-2.4.0-alpha.1.jar'
$stage = "$new.stage"
$backup = "$old.disabled"
$oldHash = 'ABD1FCE5BA1C2341AFA91143E1298A075A82CF4B09361C0A6C58105B125EFE35'
$newHash = '0648DCF17B5862D0BFC7F940F927546F3BC751CF8DAF388A5C1DEDBADDB438A4'
function Write-InstallLog([string]$Message) {
    Add-Content -LiteralPath $log -Value "$(Get-Date -Format s) $Message" -Encoding utf8
}
function Test-InstallFile([string]$Path, [string]$Hash) {
    return (Test-Path -LiteralPath $Path -PathType Leaf) -and ((Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash -eq $Hash)
}
try {
    if ($SelfTest) {
        Copy-Item -LiteralPath (Join-Path $project 'build\libs\slimeaddition2-2.3.0-alpha.1.jar') -Destination $old
        Copy-Item -LiteralPath (Join-Path $project 'build\libs\slimeaddition2-2.4.0-alpha.1.jar') -Destination $stage
    }
    if ($WaitForGame -and !$SelfTest) {
        $game = Get-Process -Id 19716 -ErrorAction SilentlyContinue
        if ($null -ne $game -and $game.StartTime.ToUniversalTime().Ticks -eq 639330141054415539) {
            Write-InstallLog 'WAITING for DT-1.21.11-Fabric PID 19716'
            if (!$game.WaitForExit(43200000)) { throw 'Game still running after 12h. No changes made.' }
        }
    }
    if (Test-InstallFile $new $newHash) { Write-InstallLog 'Already installed'; exit 0 }
    if (!(Test-InstallFile $old $oldHash) -or !(Test-InstallFile $stage $newHash) -or (Test-Path -LiteralPath $backup) -or
        @(Get-ChildItem -LiteralPath $mods -Filter 'slimeaddition2-*.jar').Count -ne 1) {
        throw 'Unexpected mod files or checksums. No changes made.'
    }
    Move-Item -LiteralPath $old -Destination $backup
    try {
        Move-Item -LiteralPath $stage -Destination $new
    } catch {
        Move-Item -LiteralPath $backup -Destination $old
        throw
    }
    if (!(Test-InstallFile $new $newHash) -or !(Test-InstallFile $backup $oldHash) -or
        @(Get-ChildItem -LiteralPath $mods -Filter 'slimeaddition2-*.jar').Count -ne 1) {
        throw 'Post-install verification failed.'
    }
    Write-InstallLog "INSTALLED 2.4.0-alpha.1 $newHash"
    if ($SelfTest) {
        Get-Content -LiteralPath $log
        Remove-Item -LiteralPath $new,$backup,$log
        Remove-Item -LiteralPath $mods
    }
} catch {
    Write-InstallLog "STOPPED $($_.Exception.Message)"
    throw
}
