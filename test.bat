@echo off
cd /d "%~dp0"
call "C:\Users\mirri\AppData\Local\Programs\apache-maven-3.9.16\bin\mvn.cmd" clean test
exit /b %errorlevel%
