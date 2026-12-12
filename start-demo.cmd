@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
set "SPA_JAVA="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "SPA_JAVA=%JAVA_HOME%\bin\java.exe"
if not defined SPA_JAVA (
    for /f "delims=" %%J in ('where.exe "$PATH:java.exe" 2^>nul') do (
        if not defined SPA_JAVA (
            "%%J" -version >nul 2>&1
            if errorlevel 0 if not errorlevel 1 set "SPA_JAVA=%%J"
        )
    )
)
if not defined SPA_JAVA (
    echo Установите Java 21 или новее и укажите папку JDK в JAVA_HOME.
    pause
    exit /b 1
)
set "SPA_DEMO=true"
if exist "author.local.cmd" call "author.local.cmd"
set "SPA_JAR=target\spa-salon-1.0.0.jar"
if exist "spa-salon-1.0.0.jar" set "SPA_JAR=spa-salon-1.0.0.jar"
if not exist "%SPA_JAR%" (
    for %%J in ("%SPA_JAVA%") do set "PATH=%%~dpJ;%PATH%"
    call mvn -Ppostgres package
    if errorlevel 1 (
        pause
        exit /b 1
    )
)
"%SPA_JAVA%" -jar "%SPA_JAR%"
if errorlevel 1 pause
