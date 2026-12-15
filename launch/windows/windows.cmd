@echo off
setlocal DisableDelayedExpansion
chcp 65001 >nul
if not exist "build\StarIsles.jar" (
    echo 缺少 build\StarIsles.jar，请先完整解压游戏。
    exit /b 1
)
set "JAVA_BIN=java.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_BIN=%JAVA_HOME%\bin\java.exe"
if exist "runtime\bin\java.exe" set "JAVA_BIN=runtime\bin\java.exe"
"%JAVA_BIN%" --dry-run -cp "build\StarIsles.jar" arena.client.ClientMain >nul 2>&1
if errorlevel 1 (
    echo 未找到可用的 Java，请安装桌面版 Java 17 或更高版本。
    exit /b 1
)
"%JAVA_BIN%" -Dfile.encoding=UTF-8 -cp "build\StarIsles.jar" %*
if errorlevel 1 (
    echo 启动失败，请检查 Java 版本是否为 17 或更高版本，并查看上方错误信息。
    exit /b 1
)
exit /b 0
