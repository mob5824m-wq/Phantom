@echo off
setlocal
cd /d "%~dp0"

if exist build\classes rmdir /s /q build\classes
mkdir build\classes
dir /s /b src\*.java > build\sources.txt

set "COMPILER="
if defined JAVAC set "COMPILER=%JAVAC%"
if not defined COMPILER (
  where javac >nul 2>nul
  if not errorlevel 1 set "COMPILER=javac"
)
if not defined COMPILER if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "COMPILER=%JAVA_HOME%\bin\javac.exe"

if not defined COMPILER (
  echo javac ^(JDK 21^) was not found. Set JAVA_HOME or JAVAC and try again.
  exit /b 1
)

set "CP=build\classes"
for %%j in (lib\*.jar) do call :addcp "%%j"
goto :compile

:addcp
set "CP=%CP%;%~1"
goto :eof

:compile
"%COMPILER%" --release 21 -encoding UTF-8 -cp "%CP%" -d build\classes @build\sources.txt
if errorlevel 1 (
  echo Launcher build failed.
  exit /b 1
)

echo Built launcher classes into build\classes
endlocal
