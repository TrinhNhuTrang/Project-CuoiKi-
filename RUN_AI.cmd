@echo off
powershell.exe -NoProfile -File "%~dp0app\backend\run-backend.ps1" -Background
if errorlevel 1 pause
