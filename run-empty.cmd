@echo off
setlocal
cd /d "%~dp0"
call mvn -ntp javafx:run "-Dauditlens.args=--empty"
exit /b %ERRORLEVEL%
