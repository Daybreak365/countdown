@echo off
set JAVA=java
if exist "%~dp0java\bin\java.exe" set JAVA="%~dp0java\bin\java.exe"
%JAVA% -Xms8G -Xmx24G -jar fabric-server.jar nogui
pause>nul