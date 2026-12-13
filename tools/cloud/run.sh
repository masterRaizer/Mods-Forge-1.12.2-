run () 
{ 
    rm -rf world-baseline crash-reports;
    cp -r /home/claude/world-snap world-baseline;
    cp $1 mods/tinkersoverdrive-0.1.0-dev.jar;
    PROPS="-Dtinkersoverdrive.areaProbe=true -Dtinkersoverdrive.areaProbeTicks=300 $3" timeout 590 /home/claude/runsrv.sh /home/claude/srv $2 300 OVERDRIVE_AREA_THROUGHPUT_OK > /dev/null;
    grep -a "OVERDRIVE_AREA_THROUGHPUT\|Exception\|Caused" $2 | sed 's/.*\]: //' | head -3
}
