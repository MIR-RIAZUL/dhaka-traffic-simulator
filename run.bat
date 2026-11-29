@echo off
cd /d "%~dp0"
call "C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd" spring-boot:run
if errorlevel 1 (
    echo.
    echo Application failed to start or exited with an error.
    pause
    exit /b %errorlevel%
)
