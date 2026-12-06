package com.festivalgpt.parking

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 자리 확인 진행 상태(앱 화면용, 프로세스 안에서만). */
object SpotCheckBus {
    enum class Phase { Idle, Sharing, Reading }

    private val _phase = MutableStateFlow(Phase.Idle)
    val phase: StateFlow<Phase> = _phase
    /** 마지막으로 읽은 줄 전체. 디스크에 저장하지 않고 메모리에만 둔다(다른 앱 화면 글자이므로). */
    private val _lines = MutableStateFlow<Pair<Long, List<String>>?>(null)
    val lines: StateFlow<Pair<Long, List<String>>?> = _lines

    internal fun set(p: Phase) { _phase.value = p }
    internal fun setLines(at: Long, l: List<String>) { _lines.value = at to l }
}

/** 아우어티(com.ourt.ourt_app) 앱을 여는 것만 한다. 그 앱 안의 동작(새로고침 등)은 자동화하지 않는다. */
object OurtLauncher {
    const val PACKAGE = "com.ourt.ourt_app"

    fun isInstalled(context: Context): Boolean = context.packageManager.getLaunchIntentForPackage(PACKAGE) != null

    fun open(context: Context): Boolean {
        val i = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
        return runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }
}

/**
 * 사용자가 시작한 "자리 확인" 화면 공유 한 번.
 *
 * 1. 앱의 "자리 확인" → 시스템 화면 캡처 동의 → 이 서비스를 mediaProjection 포그라운드 서비스로 시작.
 *    공유하는 동안 Android의 화면 공유 표시와 이 앱의 알림("지금 읽기"/"끝내기")이 떠 있다.
 * 2. 사용자가 아우어티에서 직접 새로고침하고 알림의 "지금 읽기"(이후 "다시 읽기")를 누를 때마다,
 *    알림창이 닫힌 뒤 화면 한 장을 비트맵으로 만들어 기기 안 ML Kit로 읽는다. 그 사이 프레임은 보관하지 않고 버린다.
 * 3. 지켜보는 건물의 층이 기준 이하이면 알림. 5분 동안 읽지 않거나 "끝내기"/시스템에서 공유를 끄면 끝난다.
 * 백그라운드에서 스스로 읽거나 반복하지 않는다.
 */
class SpotCheckService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    /** 가장 최근 프레임 하나만 들고 있다(다음 프레임이 오면 닫는다). 읽기 요청 때만 비트맵으로 바꾼다. */
    private var latest: Image? = null
    private var width = 0
    private var height = 0
    private var idleJob: Job? = null
    private var busy = false
    private var reads = 0
    /** 공유 중 마지막 읽기에서 기준 이하였던 층. 공유가 끝날 때 따로 남기는 알림에 쓴다. */
    private var lastLow: List<LowSpot> = emptyList()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(intent)
            ACTION_READ -> if (projection != null && !busy) scope.launch { read() }
            ACTION_STOP -> end("자리 확인을 끝냈어요")
            else -> if (projection == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        ensureChannels(this)
        val n = sharingNotification("아우어티 남은 자리 화면을 띄우고 '지금 읽기'를 누르세요")
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFY_ONGOING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NOTIFY_ONGOING, n)
        if (projection != null) return // 이미 공유 중
        val code = intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(EXTRA_DATA, Intent::class.java) else intent.getParcelableExtra(EXTRA_DATA)
        val mpm = getSystemService(MediaProjectionManager::class.java)
        val p = runCatching { if (data != null) mpm.getMediaProjection(code, data) else null }.getOrNull()
        if (p == null) {
            save(SpotCheck(System.currentTimeMillis(), SpotCheck.Status.Failed, message = "화면 공유를 시작하지 못했어요"))
            shutdown()
            return
        }
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                if (projection != null) end("화면 공유가 꺼져 자리 확인을 끝냈어요")
            }
        }, handler)
        projection = p
        if (!openDisplay(p)) {
            save(SpotCheck(System.currentTimeMillis(), SpotCheck.Status.Failed, message = "화면을 받을 준비를 하지 못했어요"))
            shutdown()
            return
        }
        SpotCheckBus.set(SpotCheckBus.Phase.Sharing)
        armIdleTimeout()
    }

    /** Android 14부터 MediaProjection 하나에 가상 디스플레이는 한 번만 만들 수 있어, 공유하는 동안 하나를 유지한다. */
    @SuppressLint("WrongConstant")
    private fun openDisplay(p: MediaProjection): Boolean = runCatching {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(metrics)
        var w = metrics.widthPixels
        var h = metrics.heightPixels
        val long = maxOf(w, h)
        if (long > MAX_SIDE) { w = w * MAX_SIDE / long; h = h * MAX_SIDE / long }
        width = w; height = h
        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
        r.setOnImageAvailableListener({ rr ->
            val img = runCatching { rr.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            latest?.close()
            latest = img
        }, handler)
        reader = r
        display = p.createVirtualDisplay("spot-check", w, h, metrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler)
        display != null
    }.getOrDefault(false)

    private suspend fun read() {
        busy = true
        idleJob?.cancel()
        SpotCheckBus.set(SpotCheckBus.Phase.Reading)
        updateOngoing("읽는 중…")
        delay(SHADE_SETTLE_MS) // 알림창이 닫히고 아래 화면이 다 그려질 때까지
        val bmp = latest?.let { toBitmap(it) }
        val at = System.currentTimeMillis()
        val result = if (bmp == null) {
            SpotCheck(at, SpotCheck.Status.Failed, message = "화면 한 장을 받지 못했어요. 다시 읽어 주세요")
        } else {
            val lines = SignScanner.readScreen(bmp)
            bmp.recycle()
            if (lines == null) SpotCheck(at, SpotCheck.Status.Failed, message = "화면 글자를 읽지 못했어요")
            else {
                SpotCheckBus.setLines(at, lines.map { it.text })
                val targets = ParkingRepository(this).snapshot().watchTargets
                val parsed = OurtParser.parse(lines)
                val seen = targets.filter { t -> parsed.buildings.any { OurtParser.sameBuilding(it.name, t.building) } }
                SpotCheck(
                    at, SpotCheck.Status.Read, parsed.buildings, OurtParser.lowSpots(parsed.buildings, targets),
                    watchedMissing = (targets - seen.toSet()).map { it.building }, watchedSeen = seen.size, lineCount = lines.size,
                )
            }
        }
        reads++
        save(result)
        lastLow = result.low
        if (projection != null) {
            SpotCheckBus.set(SpotCheckBus.Phase.Sharing)
            // 알림을 둘로 나누면 Android가 한 묶음으로 접어 '다시 읽기'가 숨는다.
            // 공유 중에는 이 알림 하나를 남은 자리 알림(중요 채널, 소리)으로 바꿔 띄운다.
            if (result.low.isNotEmpty()) postOngoing(lowNotification(this, result.low, withActions = true))
            else updateOngoing(ParkingLogic.hhmm(at) + " " + result.headline + " · 새로고침 후 '다시 읽기'")
            armIdleTimeout()
        } else if (result.low.isNotEmpty()) postLow(this, result.low)
        busy = false
    }

    private fun toBitmap(img: Image): Bitmap? = runCatching {
        val plane = img.planes[0]
        val rowPx = plane.rowStride / plane.pixelStride
        val full = Bitmap.createBitmap(rowPx, height, Bitmap.Config.ARGB_8888)
        plane.buffer.rewind()
        full.copyPixelsFromBuffer(plane.buffer)
        if (rowPx == width) full else Bitmap.createBitmap(full, 0, 0, width, height).also { full.recycle() }
    }.getOrNull()

    private fun armIdleTimeout() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_LIMIT_MS)
            end("5분 동안 읽지 않아 화면 공유를 끝냈어요")
        }
    }

    /** 사용자가 끝내거나 시간이 다 되어 공유를 끝낸다. 읽은 적이 없을 때만 그 이유를 결과로 남긴다. */
    private fun end(reason: String) {
        if (projection == null && display == null) { shutdown(); return }
        if (reads == 0) save(SpotCheck(System.currentTimeMillis(), SpotCheck.Status.Cancelled, message = reason))
        shutdown()
    }

    private fun save(c: SpotCheck) {
        val app = applicationContext
        scope.launch { ParkingRepository(app).setLastCheck(c) }
    }

    private fun release() {
        idleJob?.cancel()
        latest?.close(); latest = null
        display?.release(); display = null
        reader?.close(); reader = null
        val p = projection
        projection = null
        if (p != null) runCatching { p.stop() }
    }

    private fun shutdown() {
        release()
        SpotCheckBus.set(SpotCheckBus.Phase.Idle)
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        // 공유 알림이 사라지므로, 마지막 읽기가 기준 이하였다면 남은 자리 알림을 따로 남긴다(소리 없이).
        if (lastLow.isNotEmpty()) postLow(this, lastLow, quiet = true)
        lastLow = emptyList()
        stopSelf()
    }

    override fun onDestroy() {
        release()
        SpotCheckBus.set(SpotCheckBus.Phase.Idle)
        scope.cancel()
        super.onDestroy()
    }

    private fun updateOngoing(text: String) = postOngoing(sharingNotification(text))

    @SuppressLint("MissingPermission")
    private fun postOngoing(n: android.app.Notification) {
        if (canNotify(this)) NotificationManagerCompat.from(this).notify(NOTIFY_ONGOING, n)
    }

    private fun shareActions(b: NotificationCompat.Builder): NotificationCompat.Builder = b
        .addAction(0, if (reads == 0) "지금 읽기" else "다시 읽기",
            PendingIntent.getActivity(this, 1, Intent(this, ReadNowActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .addAction(0, "끝내기",
            PendingIntent.getService(this, 2, Intent(this, SpotCheckService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))

    private fun sharingNotification(text: String) = shareActions(NotificationCompat.Builder(this, CHANNEL_SHARE))
        .setSmallIcon(R.drawable.ic_stat_parking)
        .setContentTitle("자리 확인 · 화면 공유 중")
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text + "\n누를 때마다 화면 한 장만 읽어요. 5분 동안 읽지 않으면 저절로 끝나요."))
        .setOngoing(true)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .setCategory(NotificationCompat.CATEGORY_SERVICE)
        .setContentIntent(openApp(this))
        .build()

    companion object {
        const val ACTION_START = "com.festivalgpt.parking.spot.START"
        const val ACTION_READ = "com.festivalgpt.parking.spot.READ"
        const val ACTION_STOP = "com.festivalgpt.parking.spot.STOP"
        const val EXTRA_CODE = "code"
        const val EXTRA_DATA = "data"
        private const val CHANNEL_SHARE = "spot_check"
        private const val CHANNEL_LOW = "spot_low"
        private const val NOTIFY_ONGOING = 7101
        private const val NOTIFY_LOW = 7102
        private const val IDLE_LIMIT_MS = 5 * 60_000L
        private const val SHADE_SETTLE_MS = 900L
        private const val MAX_SIDE = 2400

        fun startIntent(context: Context, code: Int, data: Intent) =
            Intent(context, SpotCheckService::class.java).setAction(ACTION_START).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data)

        fun stopIntent(context: Context) = Intent(context, SpotCheckService::class.java).setAction(ACTION_STOP)

        fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

        private fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_SHARE) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_SHARE, "자리 확인 진행", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "직접 시작한 자리 확인(화면 공유) 동안 '지금 읽기' 버튼을 보여 줍니다."
                    setSound(null, null)
                })
            }
            if (nm.getNotificationChannel(CHANNEL_LOW) == null) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_LOW, "남은 자리 적음", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "지켜보는 건물·층의 남은 자리가 기준 이하로 읽혔을 때"
                })
            }
        }

        private fun openApp(context: Context) = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )

        private fun SpotCheckService.lowNotification(context: Context, low: List<LowSpot>, withActions: Boolean, quiet: Boolean = false): android.app.Notification {
            ensureChannels(context)
            val title = if (low.size == 1) "${low[0].building} ${low[0].floor} 남은 자리 ${low[0].count}"
            else "남은 자리 적은 층 ${low.size}곳"
            val body = low.joinToString("\n") { "${it.building} ${it.floor}: ${it.count} (기준 ${it.threshold} 이하)" }
            val b = NotificationCompat.Builder(context, CHANNEL_LOW)
                .setSmallIcon(R.drawable.ic_stat_parking)
                .setContentTitle(title)
                .setContentText(body.lineSequence().first())
                .setStyle(NotificationCompat.BigTextStyle().bigText(body + if (withActions) "\n아우어티에서 새로고침한 뒤 '다시 읽기'" else "\n화면에서 읽은 값이에요. 앱에서 읽은 내용을 확인하세요."))
                .setContentIntent(openApp(context))
                .setSilent(quiet)
            return if (withActions) shareActions(b.setOngoing(true).setCategory(NotificationCompat.CATEGORY_SERVICE)).build()
            else b.setAutoCancel(true).build()
        }

        @SuppressLint("MissingPermission")
        private fun SpotCheckService.postLow(context: Context, low: List<LowSpot>, quiet: Boolean = false) {
            if (!canNotify(context)) return
            NotificationManagerCompat.from(context).notify(NOTIFY_LOW, lowNotification(context, low, withActions = false, quiet = quiet))
        }
    }
}

/**
 * 알림의 "지금 읽기"용 투명 화면. 알림창이 닫히도록 활동으로 받은 뒤 서비스에 읽기를 맡기고 바로 끝난다.
 * 아무것도 그리지 않아 아래의 아우어티 화면이 그대로 보인다.
 */
class ReadNowActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startService(Intent(this, SpotCheckService::class.java).setAction(SpotCheckService.ACTION_READ))
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}
