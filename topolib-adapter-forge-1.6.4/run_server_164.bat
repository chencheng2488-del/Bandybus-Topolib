@echo off
rem Forge 1.6.4 dedicated server launcher for Topolib tests.
setlocal
cd /d "%~dp0"
"D:\Java\jdk8u504-b01\bin\java.exe" -Xmx1G -jar minecraftforge-universal-1.6.4-9.11.1.1345.jar nogui
endlocal
