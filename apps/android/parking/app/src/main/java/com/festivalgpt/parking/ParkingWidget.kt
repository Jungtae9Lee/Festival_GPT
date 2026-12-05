package com.festivalgpt.parking

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 홈 화면 위젯: 지금 주차한 층·구역과 경과 시간(Chronometer라 위젯이 스스로 초를 센다). */
class ParkingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val current = ParkingRepository(context).snapshot().current
                ids.forEach { manager.updateAppWidget(it, ParkingWidget.views(context, current)) }
            } finally {
                pending.finish()
            }
        }
    }
}

object ParkingWidget {
    fun push(context: Context, current: ParkingSession?) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, ParkingWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = views(context, current)
        ids.forEach { manager.updateAppWidget(it, views) }
    }

    fun views(context: Context, current: ParkingSession?): RemoteViews {
        val v = RemoteViews(context.packageName, R.layout.widget_parking)
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        v.setOnClickPendingIntent(R.id.widget_root, open)
        if (current == null) {
            v.setViewVisibility(R.id.widget_parked, View.GONE)
            v.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            v.setChronometer(R.id.widget_elapsed, SystemClock.elapsedRealtime(), null, false)
            return v
        }
        v.setViewVisibility(R.id.widget_parked, View.VISIBLE)
        v.setViewVisibility(R.id.widget_empty, View.GONE)
        val floor = current.floor.ifBlank { "P" }
        v.setTextViewText(R.id.widget_floor, floor)
        v.setTextViewText(R.id.widget_zone, current.zone.ifBlank { if (current.memo.isNotBlank()) current.memo else "구역 미입력" })
        v.setTextViewText(R.id.widget_since, "${ParkingLogic.hhmm(current.parkedAt)} 주차")
        val base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - current.parkedAt)
        v.setChronometer(R.id.widget_elapsed, base, "경과 %s", true)
        return v
    }
}
