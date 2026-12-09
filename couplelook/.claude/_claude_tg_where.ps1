$ErrorActionPreference = 'Continue'
$tok = $env:BOT_TOKEN; $cid = $env:CHAT_ID
function Desc($c) {
  if (-not $c) { return '(none)' }
  $n = @($c.title, ($(if ($c.username) {'@' + $c.username})), (($c.first_name + ' ' + $c.last_name).Trim())) | Where-Object { $_ }
  return (($n -join ' / ') + ' [type=' + $c.type + ', id=' + $c.id + ']')
}
"=== BOT (getMe) ==="
try { $me = Invoke-RestMethod "https://api.telegram.org/bot$tok/getMe"; "bot name: " + $me.result.first_name + "  @" + $me.result.username } catch { "getMe error: " + $_.Exception.Message }
"=== TARGET CHAT_ID (getChat) ==="
"CHAT_ID = $cid"
try { $gc = Invoke-RestMethod "https://api.telegram.org/bot$tok/getChat?chat_id=$cid"; "target: " + (Desc $gc.result) } catch { "getChat error: " + $_.Exception.Message }
"=== LAST SENDS (saved Telegram answers) ==="
foreach ($f in 'tg_clock.json','tg_clock2.json') {
  $p = Join-Path $env:TEMP $f
  if (Test-Path $p) {
    try {
      $j = Get-Content -Raw -Encoding UTF8 $p | ConvertFrom-Json
      $t = [DateTimeOffset]::FromUnixTimeSeconds([int64]$j.result.date).ToLocalTime().ToString('yyyy-MM-dd HH:mm:ss')
      "$f : ok=" + $j.ok + ", sent " + $t + ", to " + (Desc $j.result.chat) + ", file=" + $j.result.document.file_name + ", caption=" + $j.result.caption
    } catch { "$f : unreadable" }
  } else { "$f : not found" }
}
"=== CHATS THE BOT HAS SEEN (getUpdates) ==="
try {
  $u = Invoke-RestMethod "https://api.telegram.org/bot$tok/getUpdates"
  $u.result | ForEach-Object { $m = $_.message; if (-not $m) { $m = $_.channel_post }; if (-not $m) { $m = $_.my_chat_member }; if ($m) { Desc $m.chat } } | Sort-Object -Unique
} catch { "getUpdates error: " + $_.Exception.Message }
