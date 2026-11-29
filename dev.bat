@echo off
setlocal
cd /d "%~dp0"

if not exist "frontend\node\node.exe" (
    echo Installing local Node and npm via Maven...
    call "C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd" frontend:install-node-and-npm
    if errorlevel 1 exit /b %errorlevel%
)

if not exist "frontend\node_modules" (
    echo Installing frontend dependencies...
    set "PATH=%cd%\frontend\node;%PATH%"
    call "%cd%\frontend\node\npm.cmd" --prefix "%cd%\frontend" install
    if errorlevel 1 exit /b %errorlevel%
)

echo Starting Spring Boot backend on port 8080...
start "Dhaka Traffic Backend" cmd /c "C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd" spring-boot:run

echo Starting Vite dev server on http://localhost:5173 ...
set "PATH=%cd%\frontend\node;%PATH%"
call "%cd%\frontend\node\npm.cmd" --prefix "%cd%\frontend" run dev
