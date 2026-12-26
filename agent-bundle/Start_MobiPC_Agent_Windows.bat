@echo off
title MobiPC Agent
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0MobiPC_Agent.ps1"
pause
