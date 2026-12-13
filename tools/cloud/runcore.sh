#!/bin/bash
# runcore.sh <jar> <log> <timeout> <props> markers...
JAR=$1; LOG=$2; TO=$3; P=$4; shift 4
cd /home/claude/srv && rm -rf world-baseline crash-reports logs && cp -r /home/claude/world-snap world-baseline
rm -f mods/tinkersoverdrive-*.jar; cp $JAR mods/
PROPS="$P" /home/claude/runsrv.sh /home/claude/srv $LOG $TO "$@"
