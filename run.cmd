@echo off
setlocal
cd /d "%~dp0"
where mvn >nul 2>nul
if errorlevel 1 (
    echo Maven was not found on PATH. Add Maven 3.9.9's bin directory, then reopen your terminal.
    exit /b 1
)
call mvn -ntp javafx:run
set "RUN_RESULT=%ERRORLEVEL%"
if not "%RUN_RESULT%"=="0" (
    echo.
    echo Auditd Parser did not start. Check the Maven error above and the README troubleshooting section.
    pause
)
exit /b %RUN_RESULT%
