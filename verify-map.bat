@echo off
setlocal
cd /d "%~dp0"

set "OUT_FILE=%~1"
if "%OUT_FILE%"=="" set "OUT_FILE=docs\screenshots\map.png"
set "VIEW=%~2"
if "%VIEW%"=="" set "VIEW=corridor"
set "ZOOM=%~3"
if "%ZOOM%"=="" set "ZOOM=18"
set "BASE=%~4"
if "%BASE%"=="" set "BASE=satellite"

for /f %%S in ('curl.exe -s -o nul -w "%%{http_code}" http://localhost:8080/api/health') do set "HEALTH_STATUS=%%S"
if not "%HEALTH_STATUS%"=="200" (
    echo ERROR: http://localhost:8080/api/health returned HTTP %HEALTH_STATUS% ^(expected 200^).
    exit /b 1
)
echo OK: /api/health returned HTTP 200

for /f %%S in ('curl.exe -s -o nul -w "%%{http_code}" http://localhost:8080/api/network') do set "NETWORK_STATUS=%%S"
if not "%NETWORK_STATUS%"=="200" (
    echo ERROR: http://localhost:8080/api/network returned HTTP %NETWORK_STATUS% ^(expected 200^).
    exit /b 1
)
echo OK: /api/network returned HTTP 200

set "BROWSER="
if exist "%ProgramFiles%\Google\Chrome\Application\chrome.exe" set "BROWSER=%ProgramFiles%\Google\Chrome\Application\chrome.exe"
if not defined BROWSER if exist "%ProgramFiles(x86)%\Google\Chrome\Application\chrome.exe" set "BROWSER=%ProgramFiles(x86)%\Google\Chrome\Application\chrome.exe"
if not defined BROWSER if exist "%LocalAppData%\Google\Chrome\Application\chrome.exe" set "BROWSER=%LocalAppData%\Google\Chrome\Application\chrome.exe"
if not defined BROWSER if exist "%ProgramFiles(x86)%\Microsoft\Edge\Application\msedge.exe" set "BROWSER=%ProgramFiles(x86)%\Microsoft\Edge\Application\msedge.exe"
if not defined BROWSER if exist "%ProgramFiles%\Microsoft\Edge\Application\msedge.exe" set "BROWSER=%ProgramFiles%\Microsoft\Edge\Application\msedge.exe"
if not defined BROWSER if exist "%LocalAppData%\Microsoft\Edge\Application\msedge.exe" set "BROWSER=%LocalAppData%\Microsoft\Edge\Application\msedge.exe"

if not defined BROWSER (
    echo ERROR: Neither Chrome nor Edge executable was found in standard locations.
    exit /b 1
)
echo Using browser: "%BROWSER%"

if not exist "docs\screenshots" mkdir "docs\screenshots"
"%BROWSER%" --headless=new --disable-gpu --virtual-time-budget=5000 --window-size=1400,900 --screenshot="%cd%\%OUT_FILE%" "http://localhost:8080/?view=%VIEW%&zoom=%ZOOM%&base=%BASE%"
if errorlevel 1 (
    echo ERROR: Browser screenshot command failed.
    exit /b 1
)

if not exist "%OUT_FILE%" (
    echo ERROR: Screenshot was not created at %OUT_FILE%.
    exit /b 1
)

echo OK: Saved screenshot to %OUT_FILE%
exit /b 0
