@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist "%USERPROFILE%\.jdks\jbr-21.0.11\bin\javac.exe" set "JAVA_HOME=%USERPROFILE%\.jdks\jbr-21.0.11"
echo Forge Companion - local RuneLite development client
echo Gradle downloads RuneLite and build dependencies on the first run.
call gradlew.bat test run
if errorlevel 1 pause
endlocal
