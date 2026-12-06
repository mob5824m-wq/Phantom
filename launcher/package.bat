@echo off
rem Builds the installable Phantom launcher with jpackage: a self-contained application image that
rem bundles the JDK's Java runtime and the built mod jars (so no Java install is needed to run it), the
rem Windows installer (.exe and .msi) and a portable zip of the image. Needs a JDK (not a JRE);
rem use JDK 25+ so the installed app can launch Minecraft 26.3 (classes are compiled for Java 21).
rem and, for .exe/.msi, WiX 3 (choco install wixtoolset --version 3.14.1); without WiX only the app
rem image and the zip are produced. Windows equivalent of package.sh.
rem
rem   package.bat                     - app image + .exe + .msi + portable zip
rem   package.bat --version 1.2.0     - explicit app version (default: mod_version from gradle.properties)
rem   package.bat --types app-image   - only the unpacked image and the portable zip
rem   package.bat --mod-jars DIR      - bundle the Phantom mod jars found in DIR
rem                                     (default: the checkout's build\libs folders)
rem   package.bat --require-mod-jars  - fail unless the NeoForge, Fabric and Forge jars are all bundled
rem
rem Output goes to dist\ (ignored by git) and is listed at the end. Everything runs through
rem packaging\Packager.java; run it with --help for all options.
setlocal
rem Relative --mod-jars/--dest paths belong to the caller's directory, not to launcher\.
if not defined PHANTOM_INVOCATION_DIR set "PHANTOM_INVOCATION_DIR=%CD%"
cd /d "%~dp0"

call build.bat --launcher-only
if errorlevel 1 (
  endlocal
  exit /b 1
)

rem The packager needs a JDK (javac to compile it, jpackage to run it): JAVA_HOME first, then javac on PATH.
rem JDK_BIN always ends with a backslash (%%~dpi of where's result does too).
set "JDK_BIN="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JDK_BIN=%JAVA_HOME%\bin\"
if not defined JDK_BIN (
  for /f "delims=" %%i in ('where javac.exe 2^>nul') do if not defined JDK_BIN set "JDK_BIN=%%~dpi"
)
if not defined JDK_BIN (
  echo A JDK ^(javac and jpackage^) was not found. Set JAVA_HOME and try again.
  endlocal
  exit /b 1
)

if not exist build\tools mkdir build\tools
"%JDK_BIN%javac.exe" --release 21 -encoding UTF-8 -d build\tools packaging\Packager.java
if errorlevel 1 (
  endlocal
  exit /b 1
)
"%JDK_BIN%java.exe" -cp build\tools Packager %*
set "RESULT=%errorlevel%"
endlocal & exit /b %RESULT%
