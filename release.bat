@echo off
rem Builds the signed app bundle that is uploaded to Google Play and raises the version.
rem Usage: release.bat [minor | major | 1.2.3 | help]
setlocal
rem A PowerShell 7 window would pass on modules that Windows PowerShell cannot load.
set "PSModulePath="
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\release.ps1" %*
exit /b %ERRORLEVEL%
