[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)] [string] $Instance,
    [Parameter(Mandatory)] [string] $Jar
)

$ErrorActionPreference = 'Stop'
$instancePath = (Resolve-Path -LiteralPath $Instance).Path
$jarPath = (Resolve-Path -LiteralPath $Jar).Path
$name = Split-Path -Leaf $jarPath
if ($name -notmatch '^tinkersoverdrive-[a-zA-Z0-9._-]+\.jar$') {
    throw 'Select a built Tinkers Overdrive JAR.'
}
$mods = Get-Item -LiteralPath (Join-Path $instancePath 'mods')
if (!$mods.PSIsContainer -or ($mods.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
    throw 'The target instance must contain a regular mods directory.'
}

$destination = Join-Path $mods.FullName $name
$receipt = Join-Path $instancePath 'tinkersoverdrive-install.json'
if ((Test-Path -LiteralPath $receipt) -or (Get-ChildItem -LiteralPath $mods.FullName -Filter 'tinkersoverdrive-*.jar' -File | Select-Object -First 1)) {
    throw 'An Overdrive installation is already present.'
}

$hash = (Get-FileHash -LiteralPath $jarPath -Algorithm SHA256).Hash
if ($PSCmdlet.ShouldProcess($destination, 'Install Tinkers Overdrive in the stopped instance')) {
    $id = [Guid]::NewGuid().ToString('N')
    $stagedJar = Join-Path $mods.FullName ("overdrive-" + $id + '.tmp')
    $stagedReceipt = Join-Path $instancePath ("overdrive-receipt-" + $id + '.tmp')
    $record = @{ jar = $name; sha256 = $hash; installedAtUtc = [DateTime]::UtcNow.ToString('o') }
    $record | ConvertTo-Json | Set-Content -Encoding utf8 -LiteralPath $stagedReceipt
    Copy-Item -LiteralPath $jarPath -Destination $stagedJar
    if ((Get-FileHash -LiteralPath $stagedJar -Algorithm SHA256).Hash -ne $hash) {
        throw 'Staged copy failed SHA-256 verification.'
    }
    Move-Item -LiteralPath $stagedJar -Destination $destination -ErrorAction Stop
    try {
        Move-Item -LiteralPath $stagedReceipt -Destination $receipt -ErrorAction Stop
    } catch {
        Move-Item -LiteralPath $destination -Destination $stagedJar -ErrorAction Stop
        throw
    }
    Get-Item -LiteralPath $destination
}

