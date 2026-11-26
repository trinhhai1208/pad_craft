@echo off
setlocal
echo ==========================================================
echo [PadCraft] Testing, Building Release R8 APK, Verifying ^& Deploying
echo ==========================================================

if defined ANDROID_HOME (
    set "SDK_DIR=%ANDROID_HOME%"
) else if exist "C:\AndroidSDK" (
    set "SDK_DIR=C:\AndroidSDK"
) else (
    echo [ERROR] ANDROID_HOME not set and C:\AndroidSDK not found.
    exit /b 1
)
set "PATH=%SDK_DIR%\platform-tools;%PATH%"

call .\gradlew.bat testDebugUnitTest assembleRelease
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Test or Release build failed!
    exit /b %ERRORLEVEL%
)

set "APK_PATH=app\build\outputs\apk\release\app-release.apk"
if not exist "%APK_PATH%" (
    echo [ERROR] Release APK not found at %APK_PATH%
    exit /b 1
)

echo.
echo [1/3] Checking Release APK size...
powershell -NoProfile -Command "$f = Get-Item '%APK_PATH%'; Write-Host ('Release APK: {0} ({1} MB / {2} bytes)' -f $f.Name, [math]::Round($f.Length/1MB, 2), $f.Length)"

echo.
echo [2/3] Verifying APK signature...
call "%SDK_DIR%\build-tools\35.0.0\apksigner.bat" verify --print-certs "%APK_PATH%"
if %ERRORLEVEL% neq 0 (
    echo [ERROR] APK signature verification failed!
    exit /b %ERRORLEVEL%
)

echo.
echo [3/3] Installing app-release.apk and launching PadCraft...
adb install -r "%APK_PATH%"
if %ERRORLEVEL% neq 0 (
    echo [ERROR] ADB install failed! Check USB connection, USB Debugging, and Install via USB.
    exit /b %ERRORLEVEL%
)

adb shell am start -n com.personal.padcraft/com.personal.padcraft.ui.MainActivity
if %ERRORLEVEL% neq 0 (
    echo [ERROR] Failed to launch MainActivity!
    exit /b %ERRORLEVEL%
)

echo [DONE] PadCraft Release deployed and launched successfully!
endlocal
