#!/bin/bash
# build.sh <out.jar> <java files...>  : compile given sources and overlay onto the existing JAR contents
set -e
OUT=$1; shift
CP=$(cat /home/claude/cp.txt); J=/usr/lib/jvm/java-8-openjdk-amd64/bin
rm -rf /tmp/bc /tmp/bj; mkdir -p /tmp/bc; cp -r /tmp/old /tmp/bj
# srg bridge first, then main
SRG=$(printf "%s\n" "$@" | grep "src/srg" || true); MAIN=$(printf "%s\n" "$@" | grep -v "src/srg" || true)
if [ -n "$SRG" ]; then $J/javac -nowarn -proc:none -encoding UTF-8 -source 8 -target 8 -cp "$CP:/tmp/old" -d /tmp/bc $SRG > /tmp/javac.log 2>&1 || { grep -v Picked /tmp/javac.log; exit 1; }; fi
if [ -n "$MAIN" ]; then $J/javac -nowarn -proc:none -encoding UTF-8 -source 8 -target 8 -cp "$CP:/tmp/bc:/tmp/old" -d /tmp/bc $MAIN > /tmp/javac.log 2>&1 || { grep -v Picked /tmp/javac.log; exit 1; }; fi
# remove stale nested classes of recompiled top-level classes
for f in $(cd /tmp/bc && find . -name '*.class' ! -name '*$*'); do b=${f%.class}; rm -f "/tmp/bj/$b"\$*.class; done
cp -r /tmp/bc/. /tmp/bj/
# refresh resources
cp -r /home/claude/work/src/main/resources/. /tmp/bj/
cd /tmp/bj && rm -f "$OUT" && $J/jar cfm "$OUT" META-INF/MANIFEST.MF $(ls | grep -v META-INF) 2>&1 | grep -v Picked || true
ls -la "$OUT"
