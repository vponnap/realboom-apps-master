@echo off
REM Builds rou-shared-lib, packs it, and copies the .tgz into Rider_Web and Rider_AdminWeb.
echo Installing dependencies...
call npm install

echo Building rou-shared-lib...
call npx ng build

IF %ERRORLEVEL% EQU 0 (
    cd dist\rou-shared-lib\
    del rou-shared-lib*.tgz 2>nul
    echo Packing npm module...
    call npm pack
    copy /Y rou-shared-lib-*.tgz ..\..\..\Rider_Web\
    copy /Y rou-shared-lib-*.tgz ..\..\..\Rider_AdminWeb\
) ELSE (
    echo Error in compile
    exit /b 1
)
