@echo off
rem Builds the Phantom launcher classes and (by default) the NeoForge, Fabric and Forge mod jars so
rem the launcher's auto-injection can find them. Windows equivalent of build.sh; needs a JDK 21.
rem
rem   build.bat                 - launcher classes + all three mod jars (needs network for Gradle)
rem   build.bat --launcher-only - just the launcher classes (fast, dependency-free)
setlocal enabledelayedexpansion
cd /d "%~dp0"

set "WITH_JARS=1"
:parseargs
if "%~1"=="" goto argsdone
if /i "%~1"=="--launcher-only" goto setno
if /i "%~1"=="--no-jars" goto setno
if /i "%~1"=="--with-jars" goto setyes
if /i "%~1"=="--jars" goto setyes
if /i "%~1"=="--help" goto usage
if /i "%~1"=="-h" goto usage
echo Unknown option: %~1 ^(use --launcher-only or --with-jars^)
endlocal
exit /b 1
:setno
set "WITH_JARS=0"
shift
goto parseargs
:setyes
set "WITH_JARS=1"
shift
goto parseargs
:usage
echo Usage: build.bat [--launcher-only^|--with-jars]
endlocal
exit /b 0
:argsdone

if exist build\classes rmdir /s /q build\classes
mkdir build\classes

rem Write the source list quoted and with forward slashes so javac's @argfile parsing survives
rem checkout paths that contain spaces or backslashes (e.g. C:\Users\John Doe\Phantom).
type nul > build\sources.txt
for /r src %%f in (*.java) do (
  set "SRCFILE=%%f"
  echo "!SRCFILE:\=/!">> build\sources.txt
)

set "COMPILER="
if defined JAVAC set "COMPILER=%JAVAC%"
if not defined COMPILER (
  where javac >nul 2>nul
  if not errorlevel 1 set "COMPILER=javac"
)
if not defined COMPILER if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "COMPILER=%JAVA_HOME%\bin\javac.exe"

if not defined COMPILER (
  echo javac ^(JDK 21^) was not found. Set JAVA_HOME or JAVAC and try again.
  endlocal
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
  endlocal
  exit /b 1
)
echo Built launcher classes into build\classes

if "%WITH_JARS%"=="0" goto done

rem Build the mod jars used by auto-injection. Each loader is independent: a failure warns and
rem continues so the others - and the launcher - still build.
set "ROOT=%~dp0.."
pushd "%ROOT%"
if not exist gradlew.bat (
  echo WARNING: Gradle wrapper gradlew.bat not found; skipping mod jars.
  popd
  goto done
)
call :buildjar "NeoForge" "gradlew.bat" "build"
call :buildjar "Fabric" "gradlew.bat" "-p fabric build"
if not exist "forge\build\libs\phantom-forge-*.jar" call gradlew.bat --stop >nul 2>nul
call :buildjar "Forge" "forge\gradlew.bat" "-p forge build"
popd
echo Mod jars (when built): build\libs\, fabric\build\libs\, forge\build\libs\
goto done

:buildjar
echo Building %~1 mod jar...
call %~2 %~3 --console=plain
if errorlevel 1 (
  echo WARNING: %~1 mod jar build failed ^(needs JDK 21 + network access^).
  echo          The launcher still works; auto-injection reports the jar as missing until built.
) else (
  echo Built %~1 mod jar.
)
goto :eof

:done
endlocal
