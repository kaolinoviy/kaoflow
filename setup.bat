@echo off
title kaoFlow Setup
echo ============================================
echo  kaoFlow Setup Wizard
echo ============================================
echo.

REM 1. Check Java
java -version >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Java not found! Install JDK 21+ from https://adoptium.net/
    pause
    exit /b 1
)
echo [OK] Java found
java -version 2>&1 | findstr version

REM 2. Check/install Maven via scoop or winget
where mvn >nul 2>&1
if %ERRORLEVEL% NEQ 0 (
    echo [INFO] Maven not in PATH — trying to install via winget...
    winget install Apache.Maven >nul 2>&1
    where mvn >nul 2>&1
    if %ERRORLEVEL% NEQ 0 (
        echo [WARN] Could not install Maven automatically.
        echo        Please install from https://maven.apache.org/download.cgi
        echo        Or just use run.bat — it will use the Maven Wrapper instead.
    ) else (
        echo [OK] Maven installed
    )
) else (
    echo [OK] Maven found
    mvn -version 2>&1 | findstr "Apache Maven"
)

echo.
echo ============================================
echo  Database Setup
echo ============================================
echo.
echo Make sure MySQL is running and edit config.properties:
echo   db.host=localhost
echo   db.port=3306
echo   db.name=kaoflow
echo   db.username=YOUR_USER
echo   db.password=YOUR_PASSWORD
echo.
echo Create the database manually if needed:
echo   CREATE DATABASE kaoflow CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
echo.
echo Schema will be applied automatically on first run.
echo.

echo ============================================
echo  Telegram Bot Setup
echo ============================================
echo.
echo 1. Create a bot via @BotFather in Telegram
echo 2. Copy the token to config.properties: bot.token=YOUR_TOKEN
echo 3. Set your Telegram ID as admin: bot.admin.ids=YOUR_TG_ID
echo.

echo ============================================
echo  Configuration File
echo ============================================
echo.
echo Edit config.properties in the project root.
echo After editing, run: run.bat
echo.
pause
