@echo off
REM Lance Smart Parking. Options : demo (voitures automatiques), sniffer (voir les messages JADE)
REM Exemple : .\run.bat demo sniffer
if not exist build call build.bat
chcp 65001 >nul
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -cp "lib\jade.jar;build" smartparking.Main %*
