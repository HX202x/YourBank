@echo off
setlocal
cd /d "%~dp0"
docker compose up -d --build
if errorlevel 1 (
  echo Start Docker Desktop and check the error above.
  pause
  exit /b 1
)
echo YourBank: http://127.0.0.1:8090
start "" "http://127.0.0.1:8090"
