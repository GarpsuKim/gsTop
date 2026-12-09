@echo off
chcp 65001 >nul
cd /d "%~dp0"
call "%~dp0telegram_config.bat"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0_claude_tg_where.ps1" > _claude_tg_where_log.txt 2>&1
