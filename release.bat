@echo off
rem Builds the signed app bundle that is uploaded to Google Play.
rem Passwords are only asked for by jarsigner itself: they are neither stored nor passed on by this script.
setlocal EnableExtensions DisableDelayedExpansion
cd /d "%~dp0"

if not defined JAVA_HOME set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
if not exist "%JAVA_HOME%\bin\jarsigner.exe" (
    echo No JDK found in "%JAVA_HOME%". Set JAVA_HOME to a JDK, for example the jbr folder of Android Studio.
    exit /b 1
)

rem --- Signing key: its place and alias are remembered in keystore.properties, which git ignores.
set "STORE_FILE="
set "KEY_ALIAS="
if exist keystore.properties for /f "usebackq eol=# tokens=1,* delims==" %%a in ("keystore.properties") do (
    if "%%a"=="storeFile" set "STORE_FILE=%%b"
    if "%%a"=="keyAlias" set "KEY_ALIAS=%%b"
)
if defined STORE_FILE if defined KEY_ALIAS goto :check_key
echo The upload key is needed for signing. If you have none yet, create it with:
echo   "%JAVA_HOME%\bin\keytool" -genkeypair -v -keystore "%USERPROFILE%\upload.jks" -alias upload -keyalg RSA -keysize 4096 -validity 10000
echo Keep the key and its password safe, and never put them into this folder.
echo.
set /p "STORE_FILE=Path of the keystore (.jks): "
set /p "KEY_ALIAS=Alias of the key: "
if not defined STORE_FILE goto :no_key
if not defined KEY_ALIAS goto :no_key
set "STORE_FILE=%STORE_FILE:"=%"
set "KEY_ALIAS=%KEY_ALIAS:"=%"
if not exist "%STORE_FILE%" goto :no_key
rem "set" writes the values without running anything in them, whatever characters they have.
set "storeFile=%STORE_FILE%"
set "keyAlias=%KEY_ALIAS%"
set storeFile>keystore.properties
set keyAlias>>keystore.properties
:check_key
if not exist "%STORE_FILE%" goto :no_key

rem --- Version: Google Play accepts every version code only once.
for /f "usebackq eol=# tokens=1,* delims==" %%a in ("version.properties") do (
    if "%%a"=="versionCode" set "OLD_CODE=%%b"
    if "%%a"=="versionName" set "OLD_NAME=%%b"
)
set "CODE=%OLD_CODE%"
set "NAME=%OLD_NAME%"
if exist "release\*-%OLD_CODE%.aab" set /a CODE=OLD_CODE+1
set /p "CODE=Version code, higher than the last upload [%CODE%]: "
set /p "NAME=Version name shown to the users [%NAME%]: "
rem Checked through "set", because "echo" would run a command typed after an ampersand.
set CODE| findstr /r /x "CODE=[1-9][0-9]*" >nul || (echo The version code has to be a whole number. & exit /b 1)
set NAME| findstr /r /x "NAME=[0-9A-Za-z.-][0-9A-Za-z.-]*" >nul || (echo The version name may only contain letters, digits, dots and hyphens. & exit /b 1)
if "%CODE%=%NAME%"=="%OLD_CODE%=%OLD_NAME%" goto :build
(
    echo # versionCode has to grow with every upload to Google Play; release.bat asks for both.
    echo versionCode=%CODE%
    echo versionName=%NAME%
)>version.properties

:build
call "%~dp0gradlew.bat" testDebugUnitTest bundleRelease
if errorlevel 1 (echo Build failed. & exit /b 1)

set "OUT=release\daily-widget-%NAME%-%CODE%.aab"
if not exist release mkdir release
if exist "%OUT%" del "%OUT%"
echo.
echo Signing with "%KEY_ALIAS%" from "%STORE_FILE%"
"%JAVA_HOME%\bin\jarsigner" -sigalg SHA256withRSA -digestalg SHA-256 -keystore "%STORE_FILE%" -signedjar "%OUT%" app\build\outputs\bundle\release\app-release.aab "%KEY_ALIAS%"
if errorlevel 1 goto :sign_failed
"%JAVA_HOME%\bin\jarsigner" -verify "%OUT%" | findstr /b /c:"jar verified" >nul
if errorlevel 1 goto :sign_failed

echo.
echo Ready to upload: "%~dp0%OUT%"
echo Commit version.properties if it has changed.
exit /b 0

:no_key
echo The keystore or its alias is missing. Delete keystore.properties to enter them again.
exit /b 1

:sign_failed
if exist "%OUT%" del "%OUT%"
echo Signing failed. If the keystore or the alias is wrong, delete keystore.properties and try again.
exit /b 1
