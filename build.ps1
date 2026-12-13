param(
    [Parameter(Mandatory)] [string] $Jdk8,
    [string] $Server = 'C:/minecraft-server/servers/sborka',
    [Parameter(Mandatory)] [string] $MappedMinecraft,
    [Parameter(Mandatory)] [string] $Guava,
    [string] $Lwjgl = (Join-Path $env:APPDATA 'PrismLauncher/libraries/org/lwjgl/lwjgl/lwjgl/2.9.4-nightly-20150209/lwjgl-2.9.4-nightly-20150209.jar')
)

$ErrorActionPreference = 'Stop'
$minecraftServer = Join-Path $Server 'minecraft_server.1.12.2.jar'
$forge = Join-Path $Server 'forge-1.12.2-14.23.5.2860.jar'
$log4j = Join-Path $Server 'libraries/org/apache/logging/log4j/log4j-api/2.15.0/log4j-api-2.15.0.jar'
$build = Join-Path $PSScriptRoot 'build'
$classes = Join-Path $build ([Guid]::NewGuid().ToString('N'))
$sources = @(Get-ChildItem (Join-Path $PSScriptRoot 'src/main/java') -Recurse -Filter '*.java' | ForEach-Object FullName)
$jar = Join-Path $build 'tinkersoverdrive-0.1.0-dev.jar'

$tconstruct = Join-Path $Server 'mods/TConstruct-1.12.2-2.13.0.183.jar'
$mantle = Join-Path $Server 'mods/Mantle-1.12-1.3.3.55.jar'

$srgMinecraft = Join-Path (Split-Path -Parent $MappedMinecraft) 'srg_merged_minecraft.jar'
$srgSources = @(Get-ChildItem (Join-Path $PSScriptRoot 'src/srg/java') -Recurse -Filter '*.java' | ForEach-Object FullName)
$mixin = Join-Path $Server 'mods/!mixinbooter-10.7.jar'
foreach ($dependency in $forge, $log4j, $MappedMinecraft, $tconstruct, $mantle, $guava, $mixin, $srgMinecraft, $minecraftServer, $Lwjgl) {
    if (!(Test-Path -LiteralPath $dependency -PathType Leaf)) {
        throw "Missing dependency: $dependency"
    }
}

New-Item -ItemType Directory -Path $classes | Out-Null
& (Join-Path $Jdk8 'bin/javac.exe') -proc:none -encoding UTF-8 -source 8 -target 8 -classpath "$srgMinecraft;$guava;$tconstruct;$mantle" -d $classes @srgSources
if ($LASTEXITCODE -ne 0) { throw "SRG bridge compilation failed with exit code $LASTEXITCODE" }
& (Join-Path $Jdk8 'bin/javac.exe') -proc:none -encoding UTF-8 -source 8 -target 8 -classpath "$MappedMinecraft;$forge;$log4j;$tconstruct;$mantle;$guava;$mixin;$classes;$minecraftServer;$Lwjgl" -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed with exit code $LASTEXITCODE" }
$manifest = Join-Path $classes 'manifest.txt'
"Manifest-Version: 1.0`r`nFMLCorePlugin: overdrive.EarlyMixins`r`nFMLCorePluginContainsFMLMod: true`r`n`r`n" | Set-Content -Encoding ascii -LiteralPath $manifest -NoNewline
& (Join-Path $Jdk8 'bin/jar.exe') cfm $jar $manifest -C $classes overdrive -C (Join-Path $PSScriptRoot 'src/main/resources') .
if ($LASTEXITCODE -ne 0) { throw "jar failed with exit code $LASTEXITCODE" }
Get-FileHash -LiteralPath $jar -Algorithm SHA256










