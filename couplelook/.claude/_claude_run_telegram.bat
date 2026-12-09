@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo RUN START %date% %time% > _claude_tg_run_log.txt
call "%~dp0_RUN_TELEGRAM.BAT" < nul >> _claude_tg_run_log.txt 2>&1
echo EXITCODE=%errorlevel% >> _claude_tg_run_log.txt
echo RUN END %date% %time% >> _claude_tg_run_log.txt
