@echo off
chcp 65001 >nul
cd /d "%~dp0"
call :main > _claude_tg_display_test.txt 2>&1
exit /b
:main
call "%~dp0telegram_config.bat"
curl -s -o "%TEMP%\tg_getme.json" "https://api.telegram.org/bot%BOT_TOKEN%/getMe"
echo [before send]
powershell -NoProfile -Command "$m = (Get-Content -Raw -Encoding UTF8 (Join-Path $env:TEMP 'tg_getme.json') | ConvertFrom-Json).result; Write-Host ('  봇 이름  : ' + $m.first_name + '  (@' + $m.username + ')'); try { $c = (Invoke-RestMethod ('https://api.telegram.org/bot' + $env:BOT_TOKEN + '/getChat?chat_id=' + $env:CHAT_ID)).result; $n = @($c.title, (($c.first_name + ' ' + $c.last_name).Trim())) | Where-Object { $_ } | Select-Object -First 1; if ($c.username) { $n = $n + '  (@' + $c.username + ')' }; Write-Host ('  받는 곳  : ' + $n + '  [' + $c.type + ']'); if ($c.type -eq 'private') { Write-Host ('  폰 텔레그램에서 [' + $m.first_name + '] 봇 대화방을 여세요') } } catch { Write-Host '  받는 곳  : (확인 실패)' }"
[after send]
powershell -NoProfile -Command "$m = (Get-Content -Raw -Encoding UTF8 (Join-Path $env:TEMP 'tg_getme.json') | ConvertFrom-Json).result; $j = Get-Content -Raw -Encoding UTF8 (Join-Path $env:TEMP 'tg_clock.json') | ConvertFrom-Json; $c = $j.result.chat; $n = @($c.title, (($c.first_name + ' ' + $c.last_name).Trim())) | Where-Object { $_ } | Select-Object -First 1; if ($c.username) { $n = $n + '  (@' + $c.username + ')' }; Write-Host ('  보낸 봇  : ' + $m.first_name + '  (@' + $m.username + ')'); Write-Host ('  받은 곳  : ' + $n + '  [' + $c.type + ']'); Write-Host ('  파일     : ' + $j.result.document.file_name + '  / 설명: ' + $j.result.caption)"
exit /b
