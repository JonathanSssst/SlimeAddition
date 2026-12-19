# Test-only JAR. Build against the libraries of the disposable Paper distribution.
param([string]$PaperHome="$PSScriptRoot\..\..\run\m1\paper")
$ErrorActionPreference='Stop'
$base=(Resolve-Path "$PSScriptRoot\..\..").Path
$lab="$base\run\m1"
$out="$lab\fixture-classes"
New-Item -ItemType Directory -Force $out | Out-Null
$cp=@(Get-ChildItem "$PaperHome\libraries" -Recurse -Filter '*.jar' | ForEach-Object FullName)
$cp+="$base\server-bridge\third-party\Slimefun.jar"
$cp+="$base\run\recipe-server\plugins\NetworksExpansion-2.1.123.jar"
('"' + ($cp -join ';').Replace('\','/') + '"') | Set-Content "$lab\fixture-cp.txt" -Encoding utf8NoBOM
javac -encoding UTF-8 -proc:none -d $out -cp "@$lab\fixture-cp.txt" "$PSScriptRoot\Fixture.java"
if($LASTEXITCODE) {throw 'Fixture compilation failed'}
@'
name: M1Fixture
main: lab.Fixture
version: '1'
api-version: '1.21'
depend: [Slimefun, Networks]
'@ | Set-Content "$out\plugin.yml" -Encoding utf8NoBOM
jar cf "$lab\fixture.jar" -C $out .
if ($LASTEXITCODE) {throw 'Fixture packaging failed'}
Write-Output "$lab\fixture.jar"
