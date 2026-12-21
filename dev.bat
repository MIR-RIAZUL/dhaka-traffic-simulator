@echo off
setlocal
cd /d "%~dp0"
rem Portable dev launcher: Maven Wrapper or mvn on PATH; Node via Maven frontend plugin or PATH.
set "MVN=mvn.cmd"
if exist "mvnw.cmd" set "MVN=mvnw.cmd"
where %MVN% >nul 2>nul
if errorlevel 1 (
    echo ERROR: Maven not found. Install JDK 17+ and Maven 3.9+, or add mvn to PATH.
    pause
    exit /b 1
)
if not exist "frontend\node\node.exe" (
    where node >nul 2>nul
    if errorlevel 1 (
        echo Installing local Node and npm via Maven...
        call %MVN% frontend:install-node-and-npm
        if errorlevel 1 exit /b %errorlevel%
    )
)
set "NPM=npm.cmd"
if exist "frontend\node\npm.cmd" set "NPM=%cd%\frontend\node\npm.cmd"
if exist "frontend\node\node.exe" set "PATH=%cd%\frontend\node;%PATH%"
if not exist "frontend\node_modules" (
    echo Installing frontend dependencies...
    call "%NPM%" --prefix "%cd%\frontend" ci
    if errorlevel 1 call "%NPM%" --prefix "%cd%\frontend" install
    if errorlevel 1 exit /b %errorlevel%
)
echo Starting Spring Boot backend on port 8080...
start "Dhaka Traffic Backend" cmd /c %MVN% spring-boot:run
echo Starting Vite dev server on http://localhost:5173 ...
call "%NPM%" --prefix "%cd%\frontend" run dev
