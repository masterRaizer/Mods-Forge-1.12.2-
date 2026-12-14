#!/bin/bash
# compile test sources against the given overdrive jar and rebuild overdrivecheck.jar
set -e
CP=$(cat /home/claude/cp.txt); J=/usr/lib/jvm/java-8-openjdk-amd64/bin
rm -rf /tmp/tc /tmp/odj; mkdir -p /tmp/tc /tmp/odj; (cd /tmp/odj && unzip -q $1)
MODS=$(ls /home/claude/srv/mods/*.jar | tr '\n' ':')
$J/javac -nowarn -proc:none -encoding UTF-8 -source 8 -target 8 -cp "$CP:$MODS:/tmp/odj:/tmp/oldtest" -d /tmp/tc $(ls /home/claude/work/tests/overdrivecheck/*.java | grep -v "/ClientProbe.java\|IntegratedProbe.java\|RecipeClientProbe.java") 2>&1 | { grep -v "Picked\|Note:" || true; }; test -d /tmp/tc/overdrivecheck
ls /tmp/tc/overdrivecheck | wc -l
/home/claude/mktest.sh
ls -la /home/claude/srv/mods/overdrivecheck.jar
