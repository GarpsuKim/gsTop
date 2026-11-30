package com.example.clock.auto

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log

/**
 * [충전 시작 때 시계 켜기] (상시 감시 없이, 시스템 예약 작업 JobScheduler 로).
 * 안드로이드 8 이후로는 "충전기 꽂힘" 방송으로 꺼져 있는 앱을 깨울 수 없어서,
 * "충전 중일 때 실행" 조건의 예약 작업을 걸어 둠 → 충전기를 꽂으면 시스템이 앱을 깨움 (보통 수 초 ~ 1~2분 뒤).
 *
 * 순서: ① 충전 대기 작업 → 꽂으면 실행 → 시계 화면 ② 충전 중에는 15분마다 뽑혔는지만 확인
 *       → 뽑혔으면 다시 ① (같은 충전 중에 여러 번 켜지 않게). 그래서 뽑고 15분 안에 다시 꽂으면 못 알아챌 수 있음.
 */
object ChargeWatch {
    internal const val TAG = "ChargeWatch"
    internal const val JOB_CHARGE = 9201   // 충전 시작 기다림
    internal const val JOB_UNPLUG = 9202   // 충전 중: 뽑혔는지 확인
    private const val UNPLUG_CHECK_MS = 15 * 60_000L
    private const val UNPLUG_SLACK_MS = 5 * 60_000L

    private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)

    /** 설정대로 예약 작업을 걸거나 지움 (앱 시작·설정 저장·재부팅·지킴이 때). */
    fun update(context: Context) {
        val js = scheduler(context) ?: return
        if (!AutoStore.load(context).wakeOnCharge) {
            js.cancel(JOB_CHARGE)
            js.cancel(JOB_UNPLUG)
            return
        }
        // 이미 걸려 있으면 그대로 (충전 중 확인 단계면 그것을 이어 감)
        if (js.getPendingJob(JOB_CHARGE) != null || js.getPendingJob(JOB_UNPLUG) != null) return
        scheduleCharge(context)
    }

    /** ① 충전 대기: 충전기를 꽂으면 실행. */
    internal fun scheduleCharge(context: Context) = schedule(context, JOB_CHARGE, "충전 대기") {
        setRequiresCharging(true)
    }

    /** ② 충전 중: 15분 뒤 뽑혔는지 확인. */
    internal fun scheduleUnplugCheck(context: Context) = schedule(context, JOB_UNPLUG, "뽑힘 확인") {
        setMinimumLatency(UNPLUG_CHECK_MS)
        setOverrideDeadline(UNPLUG_CHECK_MS + UNPLUG_SLACK_MS)
    }

    private inline fun schedule(context: Context, jobId: Int, what: String, conditions: JobInfo.Builder.() -> Unit) {
        val info = JobInfo.Builder(jobId, ComponentName(context, ChargeJobService::class.java))
            .apply(conditions)
            .setPersisted(true) // 재부팅 뒤에도 유지
            .build()
        runCatching { scheduler(context)?.schedule(info) }.onFailure { Log.w(TAG, "$what 예약 실패", it) }
    }

    /** 지금 충전기(전원)가 꽂혀 있는지. */
    internal fun plugged(context: Context): Boolean {
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        return b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }
}

/** 예약 작업 실행: 충전 시작 → 시계 화면 (이미 보이면 그대로) / 충전 중 → 뽑혔는지 확인. */
class ChargeJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val ctx = applicationContext
        if (!AutoStore.load(ctx).wakeOnCharge) return false
        val plugged = ChargeWatch.plugged(ctx)
        Log.i(ChargeWatch.TAG, "작업 ${params.jobId} 실행: 전원 연결=$plugged")
        if (plugged && params.jobId == ChargeWatch.JOB_CHARGE) {
            Log.i(ChargeWatch.TAG, "충전 시작 → 시계 화면 (보이는 중=${AutoUi.appVisible})")
            if (!AutoUi.appVisible) ClockWaker.bring(ctx, AutoEvent.CHARGE)
        }
        // 꽂혀 있으면 뽑힐 때까지 확인, 뽑혀 있으면 다시 충전 대기
        if (plugged) ChargeWatch.scheduleUnplugCheck(ctx) else ChargeWatch.scheduleCharge(ctx)
        return false // 할 일 끝
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}
