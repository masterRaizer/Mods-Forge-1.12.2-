#!/bin/bash
# fullarea.sh <budgetMicros> <log>
cd /home/claude/full
rm -rf world-full crash-reports
sed -i "s/I:areaBudgetMicros=.*/I:areaBudgetMicros=$1/" config/tinkersoverdrive.cfg
PROPS="-Dtinkersoverdrive.areaProbe=true -Dtinkersoverdrive.areaProbeTicks=300"
/usr/lib/jvm/java-8-openjdk-amd64/bin/java -Xms2G -Xmx5500M -XX:+UseG1GC $PROPS -jar forge-1.12.2-14.23.5.2860.jar nogui < <(sleep 580; echo stop) > $2 2>&1 &
P=$!
while kill -0 $P 2>/dev/null; do grep -q "AREA_THROUGHPUT_OK\|Exception in server tick\|Caused by" $2 && break; sleep 5; done
pkill -f forge-1.12.2-14.23.5.2860.jar; sleep 5
grep -a "AREA_THROUGHPUT\|AREA_PROBE_STARTED\|Caused by" $2 | sed 's/.*\]: //' | head -4
