@echo off
REM Compile le projet Smart Parking (Java 11 ou plus)
if exist build rmdir /s /q build
mkdir build
javac -encoding UTF-8 -cp lib\jade.jar -d build src\smartparking\*.java src\smartparking\agents\*.java src\smartparking\model\*.java src\smartparking\llm\*.java src\smartparking\gui\*.java src\smartparking\web\*.java
if errorlevel 1 (echo ECHEC de la compilation & exit /b 1)
REM la page 3D et les documents du RAG sont copies a cote des classes
xcopy /E /I /Y /Q src\web build\web >nul
xcopy /E /I /Y /Q src\knowledge build\knowledge >nul
echo Compilation reussie.
