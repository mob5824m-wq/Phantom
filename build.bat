@echo off
rem Builds everything: the Phantom launcher classes plus the NeoForge, Fabric and Forge mod jars.
rem Windows. Pass --launcher-only to build just the launcher (fast, dependency-free).
setlocal
cd /d "%~dp0"
call launcher\build.bat %*
endlocal
