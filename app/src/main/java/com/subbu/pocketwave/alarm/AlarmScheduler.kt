package com.subbu.pocketwave.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.subbu.pocketwave.MainActivity
import com.subbu.pocketwave.data.AlarmSettings
import java.util.Calendar

object AlarmScheduler {
    private const val REQ_FIRE = 1
    private const val REQ_SHOW = 2

    fun canScheduleExact(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.canScheduleExactAlarms() else true
    }

    /** Monday = bit 0 ... Sunday = bit 6. */
    fun dayBit(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun nextTrigger(a: AlarmSettings, nowMs: Long = System.currentTimeMillis()): Long {
        val now = Calendar.getInstance().apply { timeInMillis = nowMs }
        for (d in 0..7) {
            val c = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, d)
                set(Calendar.HOUR_OF_DAY, a.hour)
                set(Calendar.MINUTE, a.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (c.after(now) && (a.days == 0 || (a.days shr dayBit(c)) and 1 == 1)) return c.timeInMillis
        }
        return nowMs + 24 * 3600_000L
    }

    private fun firePending(context: Context): PendingIntent = PendingIntent.getActivity(
        context, REQ_FIRE,
        Intent(context, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun showPending(context: Context): PendingIntent = PendingIntent.getActivity(
        context, REQ_SHOW, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Returns false when Android refuses exact alarms (the user must allow them in settings). */
    fun schedule(context: Context, a: AlarmSettings): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        am.cancel(firePending(context))
        if (!a.enabled) return true
        if (!canScheduleExact(context)) return false
        return setAt(context, nextTrigger(a))
    }

    fun snooze(context: Context, minutes: Int): Boolean =
        setAt(context, System.currentTimeMillis() + minutes * 60_000L)

    private fun setAt(context: Context, at: Long): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return runCatching {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showPending(context)), firePending(context))
        }.isSuccess
    }
}
