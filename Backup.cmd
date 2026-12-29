@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\install-backup-task.ps1"
if errorlevel 1 (
    pause
    exit /b 1
)
