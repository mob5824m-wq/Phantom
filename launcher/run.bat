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
if not exist build\classes\phantom\launcher\LauncherApp.class (
  echo Launcher classes are missing. Building first...
  rem Launcher classes only: running should not force a full Gradle jar build.
  call build.bat --launcher-only
  if errorlevel 1 (
    echo Launcher build failed.
    endlocal
    exit /b 1
  )
)
java -cp "%CP%" phantom.launcher.LauncherApp %*
endlocal
