#!/bin/sh
# Lance Smart Parking avec l'interface 3D (http://localhost:8080). Options : demo, sniffer
[ -d build ] || ./build.sh
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "lib/jade.jar:build" smartparking.Main 3d "$@"
