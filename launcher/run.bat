@echo off
setlocal
cd /d "%~dp0"
set "CP=build\classes"
for %%j in (lib\*.jar) do call :addcp "%%j"
goto :run
:addcp
set "CP=%CP%;%~1"
goto :eof
:run
java -cp "%CP%" phantom.launcher.LauncherApp %*
endlocal
