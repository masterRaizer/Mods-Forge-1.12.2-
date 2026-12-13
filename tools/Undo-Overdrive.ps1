[CmdletBinding(SupportsShouldProcess)]
param([Parameter(Mandatory)] [string] $Instance)

$ErrorActionPreference = 'Stop'
$instancePath = (Resolve-Path -LiteralPath $Instance).Path
$receipt = Join-Path $instancePath 'tinkersoverdrive-install.json'
$record = Get-Content -Raw -LiteralPath $receipt | ConvertFrom-Json
if ($record.jar -notmatch '^tinkersoverdrive-[a-zA-Z0-9._-]+\.jar$' -or
    $record.sha256 -notmatch '^[A-Fa-f0-9]{64}$') {
    throw 'The installation receipt is malformed.'
}
$mods = Get-Item -LiteralPath (Join-Path $instancePath 'mods')
if (!$mods.PSIsContainer -or ($mods.Attributes -band [IO.FileAttributes]::ReparsePoint)) {
    throw 'The target instance must contain a regular mods directory.'
}
$jar = Join-Path $mods.FullName $record.jar
if ((Get-FileHash -LiteralPath $jar -Algorithm SHA256).Hash -ne $record.sha256) {
    throw 'The installed JAR has changed since installation.'
}
if ($PSCmdlet.ShouldProcess($jar, 'Move the JAR outside mods in the stopped instance')) {
    $backupPath = Join-Path $instancePath ('tinkersoverdrive-rollback-' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $backupPath | Out-Null
    $archivedJar = Join-Path $backupPath $record.jar
    Move-Item -LiteralPath $jar -Destination $archivedJar -ErrorAction Stop
    try {
        Move-Item -LiteralPath $receipt -Destination $backupPath -ErrorAction Stop
    } catch {
        Move-Item -LiteralPath $archivedJar -Destination $jar -ErrorAction Stop
        throw
    }
    Get-Item -LiteralPath $archivedJar
}

