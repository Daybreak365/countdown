@echo off
setlocal
title Countdown - Build Mac Launcher
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\workspace.ps1" -Action BuildMac %*
set "result=%errorlevel%"
echo.
if not "%result%"=="0" echo Mac launcher build failed. See the message above.
pause
exit /b %result%
