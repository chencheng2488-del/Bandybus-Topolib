@echo off
rem Launch the standalone Forge 1.21.1 test server (server/ install).
setlocal
cd /d "%~dp0server"
set "JAVA_HOME=D:\Java\jdk-21"
"%JAVA_HOME%\bin\java.exe" @user_jvm_args.txt @libraries/net/minecraftforge/forge/1.21.1-52.1.21/win_args.txt --nogui
endlocal