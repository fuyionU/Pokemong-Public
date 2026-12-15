@echo off
setlocal DisableDelayedExpansion
pushd "%~dp0..\.." || exit /b 1
call launch\windows\windows.cmd arena.client.ClientMain --practice 2
set "rc=%errorlevel%"
popd
if not "%rc%"=="0" pause
exit /b %rc%
