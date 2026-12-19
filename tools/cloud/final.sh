#!/bin/bash
set -e
VER=${1:-0.2.3}
cd /home/claude/work
/home/claude/build.sh /tmp/stage.jar src/srg/java/overdrive/MinecraftRuntime.java src/main/java/overdrive/AreaMining.java src/main/java/overdrive/mixin/SharpnessDamage.java src/main/java/overdrive/ExtendedLuck.java src/main/java/overdrive/mixin/LevelsPerCraft.java src/main/java/overdrive/mixin/HarderExtraBlocks.java src/main/java/overdrive/LavaCrystalItem.java src/main/java/overdrive/LavaCrystalTooltip.java >/dev/null
# swap in the version-patched TinkersOverdrive.class (client-dependent class kept from the previous Windows build)
ASM=$(find /home/claude/srv/libraries -name 'asm-debug-all*.jar'); J=/usr/lib/jvm/java-8-openjdk-amd64/bin
cp /tmp/old/overdrive/TinkersOverdrive.class /tmp/bj/overdrive/TinkersOverdrive.class
$J/java -cp /home/claude/patchver:$ASM PatchVersion /tmp/bj/overdrive/TinkersOverdrive.class $VER 2>&1 | grep -v Picked
printf "Manifest-Version: 1.0\r\nFMLCorePlugin: overdrive.EarlyMixins\r\nFMLCorePluginContainsFMLMod: true\r\n\r\n" > /tmp/manifest.txt
rm -rf /tmp/bj/META-INF
OUT=/home/claude/dist/tinkersoverdrive-$VER.jar; mkdir -p /home/claude/dist; rm -f $OUT
cd /tmp/bj && find . -exec touch -d "2026-12-13 12:00:00" {} + && $J/jar cfm $OUT /tmp/manifest.txt $(ls) 2>&1 | grep -v Picked || true
ls -la $OUT; sha256sum $OUT
