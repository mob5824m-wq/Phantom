@echo off
rem Starts the portable Phantom launcher. Prefers the unpacked application image next to this script
rem (@NAME@\@NAME@.exe, which brings its own Java runtime); otherwise runs phantom-launcher-*.jar with
rem a Java 21+ found on this system (JAVA_HOME, then PATH). Arguments are passed to the launcher.
setlocal enabledelayedexpansion
cd /d "%~dp0"

if exist "@NAME@\@NAME@.exe" (
  start "" "@NAME@\@NAME@.exe" %*
  exit /b 0
)

set "JAR="
for %%j in (phantom-launcher-*.jar) do set "JAR=%%j"
if not defined JAR (
  echo No @NAME@ application image or phantom-launcher-*.jar was found next to run.bat.
  exit /b 1
)

set "JAVA_BIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javaw.exe" set "JAVA_BIN=%JAVA_HOME%\bin\javaw.exe"
if not defined JAVA_BIN (
  for /f "delims=" %%i in ('where javaw.exe 2^>nul') do if not defined JAVA_BIN set "JAVA_BIN=%%~fi"
)
if not defined JAVA_BIN (
  echo Java 21 or newer was not found. Install it from https://adoptium.net or set JAVA_HOME, then run run.bat again.
  exit /b 1
)

rem javaw prints nothing, so ask java.exe from the same folder for the version.
set "JAVA_EXE=%JAVA_BIN:javaw.exe=java.exe%"
set "VERSION_FILE=%TEMP%\phantom-java-version.txt"
"%JAVA_EXE%" -version > "%VERSION_FILE%" 2>&1
set "JV="
for /f "tokens=3" %%v in ('findstr /c:"version" "%VERSION_FILE%"') do set "JV=%%~v"
del /q "%VERSION_FILE%" >nul 2>nul
set "MAJOR="
for /f "tokens=1 delims=. _" %%m in ("!JV!") do set "MAJOR=%%m"
if not defined MAJOR (
  echo Could not determine the Java version of "%JAVA_EXE%". Set JAVA_HOME to a Java 21+ and try again.
  exit /b 1
)
if !MAJOR! LSS 21 (
  echo "%JAVA_EXE%" is Java !JV!; Phantom needs Java 21 or newer. Install it from https://adoptium.net or set JAVA_HOME.
  exit /b 1
)

start "" "%JAVA_BIN%" -jar "%JAR%" %*
exit /b 0
