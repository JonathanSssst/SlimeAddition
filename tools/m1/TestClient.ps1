param([string]$Mode='m0',[int]$Port=25847,[string]$Name='Reader')
$ErrorActionPreference='Stop'
$base=(Resolve-Path "$PSScriptRoot\..\..").Path
Set-Location $base
$dest="$base\run\m1\client"
New-Item -ItemType Directory -Force "$dest\run" | Out-Null
Copy-Item settings.gradle,build.gradle -Destination $dest
Copy-Item -Recurse -Force src,shared -Destination $dest
$entry=if($Mode -eq 'ui') { 'UiSmoke' } else { 'LinkSmoke' }
$test=if($Mode -eq 'ui') { 'tools\UiSmoke.java' } else { 'tools\m1\LinkSmoke.java' }
Copy-Item $test "$dest\src\main\java\dev\slimeaddition\"
if ($Mode -eq 'wrong') {
    $wire="$dest\shared\src\main\java\dev\slimeaddition\protocol\AnalyzerWire.java"
    (Get-Content $wire -Raw).Replace('VERSION = 1,', 'VERSION = 99,') | Set-Content $wire -Encoding utf8NoBOM
}
$json="$dest\src\main\resources\fabric.mod.json"
(Get-Content $json -Raw).Replace('"dev.slimeaddition.SlimeAdditionClient"',('"dev.slimeaddition.SlimeAdditionClient", "dev.slimeaddition.'+$entry+'"')) | Set-Content $json -Encoding utf8NoBOM
@'
loom {
    runs {
        client {
            programArgs '--username', project.property('labName'), '--width', '854', '--height', '480'
            vmArgs '-DlabMode=' + project.property('mode'), '-DlabPort=' + project.property('port'), '-Xmx1600M', '-XX:ActiveProcessorCount=4'
        }
    }
}
tasks.named('runClient') {
    doFirst {
        def launch = allJvmArgs + ['-cp', classpath.asPath, mainClass.get()] + args
        file('peer.args').text = launch.collect { '"' + it.replace('\\','/') + '"' }.join('\n')
    }
}
'@ | Add-Content "$dest\build.gradle"
& 'E:\Dev\tools\gradle-9.8.0\bin\gradle.bat' --project-dir $dest --gradle-user-home "$base\.gradle-home" --offline --console plain "-Pmode=$Mode" "-Pport=$Port" "-PlabName=$Name" runClient *> "$base\run\m1\$Mode-client.log"
Get-Content "$base\run\m1\$Mode-client.log" -Tail 14
$expected=if($Mode -eq 'ui') { 'SA2 UI SMOKE PASSED' } else { "LAB PASSED $Mode" }
if ($LASTEXITCODE -or !(Select-String -Quiet $expected "$base\run\m1\$Mode-client.log")) {
    throw "Client test failed. Check run/m1/$Mode-client.log"
}
