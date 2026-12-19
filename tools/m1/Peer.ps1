param([string]$Name, [string]$Mode='watch', [int]$Port=25849)
$ErrorActionPreference='Stop'
if ($Name -notmatch '^[a-zA-Z0-9_]{1,16}$' -or $Mode -notmatch '^[a-z]+$') {throw 'Invalid test identity'}
$lab=(Resolve-Path "$PSScriptRoot\..\..\run\m1").Path
$peer="$lab\peer-$Name"
New-Item -ItemType Directory -Force $peer | Out-Null
Copy-Item "$lab\client\run\options.txt","$lab\client\run\resourcepacks" -Destination $peer -Force -Recurse
Set-Location $peer
Get-Content "$lab\client\peer.args" | Where-Object { $_ -notmatch '^"@' } | ForEach-Object {
    $_ -replace 'labMode=\w+', "labMode=$Mode" -replace 'labPort=\d+', "labPort=$Port" -replace 'Xmx1600M', 'Xmx1100M' -replace 'ActiveProcessorCount=4','ActiveProcessorCount=3'
} | Set-Content peer.txt -Encoding utf8NoBOM
java '@peer.txt' --username $Name --width 854 --height 480 *> "$lab\$Name-client.log"
Get-Content "$lab\$Name-client.log" -Tail 8
if (!(Select-String -Quiet "LAB PASSED" "$lab\$Name-client.log")) { throw 'LinkSmoke failed' }
