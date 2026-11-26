@echo off
setlocal
echo ==========================================================
echo [PadCraft] Building Debug APK, Installing via ADB ^& Launching
echo ==========================================================

if defined ANDROID_HOME (
    set "PATH=%ANDROID_HOME%\platform-tools;%PATH%"
) else if exist "C:\AndroidSDK\platform-tools" (
    set "PATH=C:\AndroidSDK\platform-tools;%PATH%"
)

call .\gradlew.bat assembleDebug
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Debug build failed!
    exit /b %ERRORLEVEL%
)

echo.
echo [1/2] Installing app-debug.apk to connected Android device...
adb install -r app\build\outputs\apk\debug\app-debug.apk
if %ERRORLEVEL% neq 0 (
    echo [ERROR] ADB install failed! Check USB connection, USB Debugging, and Install via USB.
    exit /b %ERRORLEVEL%
)

echo.
echo [2/2] Starting PadCraft (Debug) MainActivity...
adb shell am start -n com.personal.padcraft.debug/com.personal.padcraft.ui.MainActivity
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Failed to launch MainActivity!
    exit /b %ERRORLEVEL%
)

echo [DONE] PadCraft (Debug) deployed and launched successfully!
endlocal
