@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo BUILD START %date% %time% > _claude_tg_build_log.txt
call "%~dp0_BUILD_Telegram.BAT" nopause >> _claude_tg_build_log.txt 2>&1
echo EXITCODE=%errorlevel% >> _claude_tg_build_log.txt
echo BUILD END %date% %time% >> _claude_tg_build_log.txt
