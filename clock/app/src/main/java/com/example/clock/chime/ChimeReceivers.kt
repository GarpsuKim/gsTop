package com.example.clock.chime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import com.example.clock.Periodic
import com.example.clock.auto.AutoEvent
import com.example.clock.auto.AutoStore
import com.example.clock.auto.ClockWaker
import java.time.Instant
import java.time.ZoneId

/** 정각 알람 수신: 시보 연주를 시작하고 다음 정각 알람을 맞춤. (외부 앱은 보낼 수 없음: exported=false) */
class ChimeAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ChimeScheduler.ACTION_CHIME) return
        // 다음 정각부터 먼저 맞춤 (연주 시작이 실패해도 시보가 끊기지 않게)
        ChimeScheduler.update(context)

        val s = ChimeStore.load(context)
        if (!s.enabled || !s.hasFile) return
        // 폰이 꺼져 있었거나 해서 정각보다 많이 늦게 깨어난 경우에는 연주하지 않음 (예: 3시 37분에 울리지 않게)
        val target = intent.getLongExtra(ChimeScheduler.EXTRA_TARGET_MS, 0L)
        if (target > 0L && System.currentTimeMillis() - target > LATE_LIMIT_MS) return
        // 건너뛸 시각이면 울리지 않음 (알람을 맞춘 뒤에 설정을 바꾼 경우 대비. 판단은 원래 울릴 시각 기준)
        val hour = Instant.ofEpochMilli(if (target > 0L) target else System.currentTimeMillis())
            .atZone(ZoneId.systemDefault()).hour
        if (s.isSkipped(hour)) return

        ChimeService.play(context)
        // 이벤트 때 화면 켜기: 시계 화면을 켜서 보여 줌 (그 뒤 화면 꺼짐은 시스템 설정대로)
        ClockWaker.bring(context, AutoEvent.CHIME)
    }

    private companion object {
        const val LATE_LIMIT_MS = 2 * 60_000L
    }
}

/**
 * 재부팅·시각 변경·시간대 변경·앱 업데이트 때 정각 알람을 다시 맞춤.
 * (재부팅하면 알람이 모두 지워지고, 시간대가 바뀌면 "정각" 이 달라질 수 있으므로)
 * 이 방송들은 시스템만 보낼 수 있는 보호된 방송이라 exported=true 여도 안전.
 */
class ChimeRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                // 시보·약·시간표 알람, 자동 실행, Wi-Fi·충전 감시, 위젯을 모두 다시 맞춤 (지킴이와 같은 목록)
                Periodic.refreshAll(context)
                // 진짜 부팅인지는 한 번만 판단 (판단하면서 "이번 부팅 처리함" 을 저장하므로 두 번 부르면 두 번째는 늘 false)
                val realBoot = intent.action == Intent.ACTION_BOOT_COMPLETED && isRealBoot(context)
                // 폰이 새로 켜졌으면 "내 차에 연결됨" 기록은 지움 (차에 다시 붙으면 연결 방송이 옴)
                if (realBoot) com.example.clock.auto.CarStore.setConnected(context, false)
                // 도난 방지: 새로 켜졌으면 블루투스 연결 상태를 실제에 맞춤 (모르면 "끊김, 지금부터")
                if (realBoot) runCatching { com.example.clock.auto.BtGuard.refresh(context, boot = true) }
                // CCTV: 침입탐지 중에 폰이 꺼졌다 켜졌으면 텔레그램·카카오톡으로 알림
                if (realBoot) runCatching { com.example.clock.auto.Cctv.onBoot(context) }
                // 부팅 때 시계 켜기 (자동 기능 스위치, 기본 꺼짐): 폰을 켜고 잠금을 푼 뒤 시계 화면
                // (부팅 방송은 처음 잠금을 풀 때 오고, 여러 앱에 차례로 보내므로 잠금 해제 뒤 조금 늦게 올 수 있음)
                if (realBoot && AutoStore.load(context).wakeOnBoot) {
                    ClockWaker.bring(context, AutoEvent.BOOT)
                }
            }
        }
    }

    /**
     * 진짜 부팅인지: 강제 중지했던 앱을 다시 열면 시스템이 BOOT_COMPLETED 를 다시 보내므로
     * (폰은 켜져 있던 그대로) 부팅 횟수당 한 번만. 한 번 부르면 "이번 부팅 처리함" 이 저장되므로 부팅 방송마다 한 번만 부를 것.
     * 부팅 방송은 처음 잠금을 풀 때 오므로 켜진 뒤 시간이 얼마나 지났는지는 보지 않음
     * (켜 놓고 한참 뒤에 잠금을 풀어도 시계가 뜨게). 부팅 횟수를 모르는 폰에서만 "켜진 지 30분 안" 으로 판단.
     */
    private fun isRealBoot(context: Context): Boolean {
        val count = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        if (count < 0) return SystemClock.elapsedRealtime() < 30 * 60_000L
        val p = context.getSharedPreferences("boot", Context.MODE_PRIVATE)
        if (p.getInt("handled_boot_count", -1) == count) return false
        p.edit().putInt("handled_boot_count", count).apply()
        return true
    }
}
