@echo off
chcp 65001 >nul
cd /d "%~dp0"
where javac >nul 2>&1
if errorlevel 1 (
    echo Derlemek icin Java JDK 8 veya uzeri gerekli.
    pause
    exit /b 1
)
if not exist build\classes mkdir build\classes
if not exist dist mkdir dist
javac --help 2>nul | findstr /c:"--release" >nul
if errorlevel 1 (
    javac -encoding UTF-8 -source 8 -target 8 -d build\classes src\farm\*.java
) else (
    javac -encoding UTF-8 --release 8 -Xlint:-options -d build\classes src\farm\*.java
)
if errorlevel 1 exit /b 1
jar cfm dist\TavukCiftligi.jar scripts\MANIFEST.MF -C build\classes farm
if errorlevel 1 exit /b 1
echo Hazir: dist\TavukCiftligi.jar
