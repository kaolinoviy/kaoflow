@echo off
title kaoFlow Crypto Signal Platform
echo ============================================
echo  kaoFlow — Crypto Signal Platform
echo ============================================
echo.

REM Check if Maven is installed
where mvn >nul 2>&1
if %ERRORLEVEL% == 0 (
    echo [INFO] Using system Maven
    mvn javafx:run
) else if exist "C:\maven\apache-maven-3.9.6\bin\mvn.cmd" (
    echo [INFO] Using local Maven at C:\maven
    set "PATH=C:\maven\apache-maven-3.9.6\bin;%PATH%"
    mvn javafx:run
) else (
    echo [INFO] Maven not found in PATH, using Maven Wrapper...
    call mvnw.cmd javafx:run
)

if %ERRORLEVEL% NEQ 0 (
    echo.
    echo [ERROR] Failed to start kaoFlow. Check logs above.
    pause
)
