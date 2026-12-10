#!/bin/sh
# Lance Smart Parking. Options : demo, sniffer   (ex. ./run.sh demo)
[ -d build ] || ./build.sh
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "lib/jade.jar:build" smartparking.Main "$@"
