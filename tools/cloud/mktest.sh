#!/bin/bash
# rebuild overdrivecheck.jar from /tmp/oldtest + /tmp/tc
rm -rf /tmp/tj && cp -r /tmp/oldtest /tmp/tj && cp -r /tmp/tc/. /tmp/tj/ && cd /tmp/tj && rm -f /home/claude/srv/mods/overdrivecheck.jar && zip -qr /home/claude/srv/mods/overdrivecheck.jar .
