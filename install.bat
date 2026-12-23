@echo off
setlocal

set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"

call "%~dp0gradlew.bat" installDebug
if errorlevel 1 (
    echo Install failed.
    exit /b 1
)

echo Install succeeded.
endlocal
