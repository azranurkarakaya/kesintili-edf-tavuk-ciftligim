@echo off
chcp 65001 >nul
cd /d "%~dp0"
where java >nul 2>&1
if errorlevel 1 (
    echo Bu uygulama icin Java 8 veya uzerini yukleyin.
    pause
    exit /b 1
)
if not exist "dist\TavukCiftligi.jar" (
    call build.bat
    if errorlevel 1 exit /b 1
)
java -jar "dist\TavukCiftligi.jar"
if errorlevel 1 pause
