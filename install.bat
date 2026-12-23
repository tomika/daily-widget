@echo off
rem Builds the debug version and installs it on the connected device, keeping the settings of the app.
rem Usage: install.bat [serial number, if there are several devices]
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0"

if not defined JAVA_HOME set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not exist "%ADB%" (echo adb was not found in "%ANDROID_HOME%". Set ANDROID_HOME to the Android SDK. & exit /b 1)

set "SERIAL=%~1"
if defined SERIAL goto :build
rem Emulators do not count: they are only used when named.
set "COUNT=0"
"%ADB%" start-server >nul 2>&1
for /f "skip=1 tokens=1,2" %%a in ('call "%ADB%" devices') do (
    if "%%b"=="unauthorized" echo %%a: allow USB debugging on its screen, then try again.
    if "%%b"=="device" echo %%a| findstr /b /c:"emulator-" >nul || (
        set "SERIAL=%%a"
        set /a COUNT+=1
    )
)
if "%COUNT%"=="0" (echo No device is connected with USB debugging switched on. & exit /b 1)
if not "%COUNT%"=="1" (
    echo Several devices are connected. Name one of them: install.bat SERIAL
    "%ADB%" devices -l
    exit /b 1
)

:build
call "%~dp0gradlew.bat" assembleDebug
if errorlevel 1 (echo Build failed. & exit /b 1)

rem Only for the owner of the device: without --user the app would appear in every account.
echo Installing on %SERIAL%
"%ADB%" -s "%SERIAL%" install --user 0 -r app\build\outputs\apk\debug\app-debug.apk
if errorlevel 1 goto :failed
echo Install succeeded.
exit /b 0

:failed
echo Install failed. If the signatures do not match, the device has the app from Google Play or from another computer:
echo that has to be uninstalled first, which also deletes its settings.
exit /b 1
