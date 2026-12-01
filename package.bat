@echo off
rem Builds the installable Phantom launcher (self-contained app image with a bundled Java runtime plus
rem the Windows installers). Needs a JDK 21+; pass --help for the options.
setlocal
cd /d "%~dp0"
call launcher\package.bat %*
set "RESULT=%errorlevel%"
endlocal & exit /b %RESULT%
