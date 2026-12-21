@echo off
setlocal
cd /d "%~dp0"
rem Portable: prefer Maven Wrapper, fall back to mvn on PATH.
if exist "mvnw.cmd" (
    call mvnw.cmd spring-boot:run
) else (
    where mvn.cmd >nul 2>nul
    if errorlevel 1 (
        echo ERROR: Maven not found. Install JDK 17+ and Maven 3.9+, or add mvn to PATH.
        echo See README "Prerequisites".
        pause
        exit /b 1
    )
    call mvn.cmd spring-boot:run
)
if errorlevel 1 (
    echo.
    echo Application failed to start or exited with an error.
    pause
    exit /b %errorlevel%
)
