package com.festivalgpt.parking

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Location
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume

/** 사진은 앱 전용 폴더(files/photos)에만 둔다. 갤러리에 저장하지 않는다. */
object PhotoStore {
    private const val MAX_SIDE = 1600

    private fun dir(context: Context) = File(context.filesDir, "photos").apply { mkdirs() }

    fun newFile(context: Context): File = File(dir(context), "p_${System.currentTimeMillis()}.jpg")

    fun uriFor(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /** 카메라가 찍은 원본 파일을 회전 보정·축소해 다시 저장한다. */
    suspend fun shrinkInPlace(file: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decode(file.absolutePath, MAX_SIDE) ?: return@runCatching false
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            true
        }.getOrDefault(false)
    }

    /** 앨범에서 고른 사진을 앱 폴더로 복사·축소한다. */
    suspend fun importFrom(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val raw = File(dir(context), "raw_${System.currentTimeMillis()}")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(raw).use { input.copyTo(it) }
            } ?: return@runCatching null
            val out = newFile(context)
            val bmp = decode(raw.absolutePath, MAX_SIDE)
            raw.delete()
            bmp ?: return@runCatching null
            FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            out.absolutePath
        }.getOrNull()
    }

    /** 긴 변이 [maxSide] 근처가 되도록 줄여 읽고 EXIF 방향을 반영한다. */
    fun decode(path: String, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val rotation = runCatching {
            when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        val longSide = maxOf(bmp.width, bmp.height)
        val scale = if (longSide > maxSide) maxSide.toFloat() / longSide else 1f
        if (rotation == 0f && scale == 1f) return bmp
        val m = Matrix().apply { postScale(scale, scale); postRotate(rotation) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    fun delete(path: String?) {
        if (path != null) runCatching { File(path).delete() }
    }
}

/** 위치는 사용자가 "야외 주차" 위치 저장을 켰을 때 한 번만 읽는다. Google Play 서비스 없이 LocationManager만 쓴다. */
object LocationHelper {
    val PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun hasPermission(context: Context): Boolean = PERMISSIONS.any {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    suspend fun current(context: Context, timeoutMs: Long = 20_000): Location? {
        if (!hasPermission(context)) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) add(LocationManager.GPS_PROVIDER)
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) add(LocationManager.NETWORK_PROVIDER)
        }
        for (p in providers) {
            val loc = withTimeoutOrNull(timeoutMs / providers.size.coerceAtLeast(1)) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    runCatching {
                        LocationManagerCompat.getCurrentLocation(lm, p, signal, ContextCompat.getMainExecutor(context)) {
                            if (cont.isActive) cont.resume(it)
                        }
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            }
            if (loc != null) return loc
        }
        // 마지막으로 알려진 위치(10분 이내)만 대체로 쓴다.
        return providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time < 10 * 60_000 }
            .minByOrNull { it.accuracy }
    }
}

/** 저장한 좌표까지 지도 앱으로 길 안내. 앱이 없으면 false. */
object MapLauncher {
    enum class App(val label: String) { GOOGLE("구글 지도"), KAKAO("카카오맵") }

    fun open(context: Context, app: App, lat: Double, lng: Double): Boolean {
        val intent = when (app) {
            App.GOOGLE -> Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$lat,$lng&mode=w"))
                .setPackage("com.google.android.apps.maps")
            App.KAKAO -> Intent(Intent.ACTION_VIEW, Uri.parse("kakaomap://route?ep=$lat,$lng&by=FOOT"))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent); true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** 아무 지도 앱으로 좌표 열기. */
    fun openAny(context: Context, lat: Double, lng: Double): Boolean = try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode("내 차")})"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ); true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** 주차 N시간 경과 알림. 정확한 알람 권한 없이 10분 창(setWindow)으로 예약한다(최대 10분 늦을 수 있음). */
object Reminder {
    private const val CHANNEL = "parking_elapsed"
    private const val REQUEST = 7001
    private const val NOTIFY_ID = 7001

    fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    private fun pending(context: Context, session: ParkingSession?, hours: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
        if (session != null) {
            intent.putExtra("label", session.placeLabel).putExtra("parkedAt", session.parkedAt).putExtra("hours", hours)
        }
        return PendingIntent.getBroadcast(context, REQUEST, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(context: Context, session: ParkingSession, hours: Int) {
        cancel(context)
        if (hours <= 0) return
        val at = session.parkedAt + hours * 3_600_000L
        if (at <= System.currentTimeMillis()) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000L, pending(context, session, hours))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, null, 0))
        NotificationManagerCompat.from(context).cancel(NOTIFY_ID)
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, label: String, hours: Int) {
        if (!canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "주차 경과 알림", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "주차한 지 설정한 시간이 지나면 알려 줍니다."
            })
        }
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_parking)
            .setContentTitle("주차한 지 ${hours}시간 지났어요")
            .setContentText("$label · 차 위치를 잊지 마세요")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFY_ID, n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra("label") ?: return
        val hours = intent.getIntExtra("hours", 0)
        Reminder.show(context, label, hours)
    }
}
