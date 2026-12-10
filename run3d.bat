@echo off
REM Lance Smart Parking avec l'interface 3D (http://localhost:8080) + la fenetre Swing.
REM Options possibles en plus : demo, sniffer      Exemple : .\run3d.bat demo
if not exist build call build.bat
chcp 65001 >nul
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -cp "lib\jade.jar;build" smartparking.Main 3d %*
