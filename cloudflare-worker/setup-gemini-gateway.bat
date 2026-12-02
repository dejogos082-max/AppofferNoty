@echo off
setlocal
cd /d "%~dp0"

echo ==========================================
echo App Offer - Gateway FrontMK setup
echo Target Worker: appoffer-media-api
echo ==========================================
echo.

where node >nul 2>nul
if errorlevel 1 (
  echo ERROR: Node.js is not installed or is not on PATH.
  echo Install Node.js LTS, then run this file again.
  pause
  exit /b 1
)

echo Checking Cloudflare authentication...
call npx wrangler whoami
if errorlevel 1 (
  echo.
  echo Please sign in to Cloudflare in the browser.
  call npx wrangler login
  if errorlevel 1 goto :error
)

echo.
echo Next, Wrangler will ask for the secret value.
echo Paste your Gemini API key only into that terminal prompt.
echo The key is not written into this script or the APK.
echo.
call npx wrangler secret put GEMINI_API_KEY
if errorlevel 1 goto :error

echo.
echo Publishing the App Offer Worker...
call npx wrangler deploy
if errorlevel 1 goto :error

echo.
echo Gateway FrontMK secret configured and Worker deployed.
echo Test the Gateway FrontMK channel inside App Offer.
echo Revoke or rotate the temporary Gemini key after testing.
pause
exit /b 0

:error
echo.
echo Setup failed. Check the Wrangler error above and try again.
pause
exit /b 1
