#!/bin/bash
# usage: runsrv.sh dir logname timeout_s marker... ; extra JVM props via $PROPS
D=$1; L=$2; TO=$3; shift 3
cd $D
/usr/lib/jvm/java-8-openjdk-amd64/bin/java -Xms1G -Xmx3G $PROPS -jar forge-1.12.2-14.23.5.2860.jar nogui < <(sleep $TO; echo stop; sleep 30) > $L 2>&1 &
PID=$!
end=$((SECONDS+TO))
while kill -0 $PID 2>/dev/null && [ $SECONDS -lt $end ]; do
  ok=1; for m in "$@"; do grep -q "$m" $L || ok=0; done
  [ $ok = 1 ] && break
  grep -q "Exception in server tick loop\|Encountered an unexpected exception" $L && break
  sleep 3
done
pkill -f "forge-1.12.2-14.23.5.2860.jar" ; sleep 5; pkill -9 -f forge-1.12.2 2>/dev/null
for m in "$@"; do grep -c "$m" $L | sed "s/^/$m: /"; done
