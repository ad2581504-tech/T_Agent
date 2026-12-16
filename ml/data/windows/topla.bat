@echo off
rem T-Agent data collector: runs topla.ps1 in this window.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0topla.ps1"
