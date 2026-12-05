package com.festivalgpt.familymeds

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 복용 알림. 알람은 항상 "다음 한 번"만 맞춘다.
 * 울리면 그 시각에 먹을 것을 가족별 알림으로 보여 주고, 곧바로 그다음 알람을 맞춘다.
 * 재부팅·시간 변경·앱 업데이트 뒤에는 [RescheduleReceiver]가 다시 맞춘다.
 */
object Reminders {
    private const val CHANNEL = "dose"
    const val ACTION_FIRE = "com.festivalgpt.familymeds.FIRE"
    const val ACTION_TAKEN = "com.festivalgpt.familymeds.TAKEN"
    const val EXTRA_DAY = "day"
    const val EXTRA_MINUTE = "minute"
    const val EXTRA_MEMBER = "member"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "복용 시간 알림", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "등록한 약·영양제를 먹을 시간에 알려 줍니다"
                }
            )
        }
    }

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun notificationsEnabled(ctx: Context): Boolean = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    fun reschedule(ctx: Context, all: AppData) {
        val data = all.forReminders()
        val am = ctx.getSystemService(AlarmManager::class.java)
        val base = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE)
        PendingIntent.getBroadcast(ctx, 0, base, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE)
            ?.let { am.cancel(it); it.cancel() }
        if (!data.settings.reminders) return
        val next = Schedule.nextReminder(data, LocalDateTime.now()) ?: return
        val intent = base
            .putExtra(EXTRA_DAY, next.toLocalDate().toEpochDay())
            .putExtra(EXTRA_MINUTE, next.hour * 60 + next.minute)
        val pi = PendingIntent.getBroadcast(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (canExact(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            // '알람 및 리마인더' 권한이 없으면 몇 분 늦을 수 있는 방식으로라도 알린다.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun notificationId(day: Long, memberId: String, minute: Int): Int = "$day|$memberId|$minute".hashCode()

    fun cancel(ctx: Context, day: Long, memberId: String, minute: Int) {
        NotificationManagerCompat.from(ctx).cancel(notificationId(day, memberId, minute))
    }

    fun post(ctx: Context, data: AppData, date: LocalDate, minute: Int) {
        if (!notificationsEnabled(ctx)) return
        ensureChannel(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val day = date.toEpochDay()
        Schedule.dueAt(data.forReminders(), date, minute).forEach { (member, doses) ->
            val id = notificationId(day, member.id, minute)
            val slotName = doses.first().time.slot?.label
            val title = if (slotName != null) "${member.name} · $slotName 챙길 시간" else "${member.name} · ${formatClock(minute)} 챙길 시간"
            val body = doses.joinToString(", ") { d ->
                buildString {
                    append(d.med.name)
                    if (d.med.amount.isNotBlank()) append(" ").append(d.med.amount)
                    if (d.med.memo.isNotBlank()) append(" (").append(d.med.memo).append(")")
                }
            }
            val open = PendingIntent.getActivity(
                ctx, id,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val taken = PendingIntent.getBroadcast(
                ctx, id,
                Intent(ctx, TakenReceiver::class.java).setAction(ACTION_TAKEN)
                    .putExtra(EXTRA_DAY, day).putExtra(EXTRA_MINUTE, minute).putExtra(EXTRA_MEMBER, member.id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_pill)
                .setColor(0xFF2F6B55.toInt())
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open)
                .setAutoCancel(true)
                .addAction(0, "먹었음", taken)
                .build()
            try {
                nm.notify(id, n)
            } catch (_: SecurityException) {
                // 알림 권한이 막 꺼진 경우
            }
        }
    }
}

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try {
            block()
        } finally {
            pending.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Reminders.ACTION_FIRE) return
        val ctx = context.applicationContext
        val day = intent.getLongExtra(Reminders.EXTRA_DAY, LocalDate.now().toEpochDay())
        val minute = intent.getIntExtra(Reminders.EXTRA_MINUTE, -1)
        runAsync {
            // 가족 공유 중이면 다른 가족이 이미 체크했는지 서버에서 잠깐 확인(안 되면 기기 데이터로)
            runCatching { Cloud.refreshDay(ctx, day) }
            val data = Repo.current(ctx)
            if (minute >= 0 && data.settings.reminders) Reminders.post(ctx, data, LocalDate.ofEpochDay(day), minute)
            Reminders.reschedule(ctx, data)
        }
    }
}

/** 알림의 "먹었음" 버튼: 그 가족이 그 시각에 먹을 것을 모두 먹음으로 기록한다. */
class TakenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Reminders.ACTION_TAKEN) return
        val ctx = context.applicationContext
        val day = intent.getLongExtra(Reminders.EXTRA_DAY, -1)
        val minute = intent.getIntExtra(Reminders.EXTRA_MINUTE, -1)
        val member = intent.getStringExtra(Reminders.EXTRA_MEMBER) ?: return
        if (day < 0 || minute < 0) return
        Reminders.cancel(ctx, day, member, minute)
        runAsync {
            Repo.update(ctx) { data ->
                val keys = Schedule.dosesOn(data, LocalDate.ofEpochDay(day), member)
                    .filter { it.minute == minute && !it.taken }.map { it.key }
                Schedule.markTaken(data, keys, System.currentTimeMillis(), data.family?.meId)
            }
        }
    }
}

/** 재부팅, 앱 업데이트, 시간·시간대 변경, 정확한 알람 권한 변경 뒤 알람을 다시 맞춘다. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        runAsync { Reminders.reschedule(ctx, Repo.current(ctx)) }
    }
}
