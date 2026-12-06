package com.festivalgpt.parking

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 셔터 한 번 = 기록 한 건.
 * [takenAt]은 셔터를 누른 시각, [text]는 그 사진에서 ML Kit가 읽은 글자 그대로(고치거나 추측하지 않음).
 */
data class Shot(
    val takenAt: Long,
    val photo: String,
    val status: Status,
    val text: String = "",
) {
    enum class Status {
        /** 글자를 읽는 중 */
        Reading,
        /** 글자를 읽었다([text]에 있음) */
        Read,
        /** 사진에서 글자를 하나도 찾지 못했다 */
        NoText,
        /** 사진을 열지 못했거나 인식기가 실패했다 */
        Failed,
    }

    val date: String get() = ShotFormat.date(takenAt)
    val time: String get() = ShotFormat.time(takenAt)
}

object ShotFormat {
    fun date(at: Long): String = SimpleDateFormat("yyyy.MM.dd (E)", Locale.KOREAN).format(Date(at))
    fun dateShort(at: Long): String = SimpleDateFormat("yyyy.MM.dd", Locale.KOREAN).format(Date(at))
    fun weekday(at: Long): String = SimpleDateFormat("EEEE", Locale.KOREAN).format(Date(at))
    fun time(at: Long): String = SimpleDateFormat("HH:mm:ss", Locale.KOREAN).format(Date(at))

    /** 읽은 글자를 표에 그대로 보여 줄 수 없을 때 대신 쓰는 말. 읽은 글자로 오해하지 않게 따로 표시한다. */
    fun notRead(status: Shot.Status): String? = when (status) {
        Shot.Status.Reading -> "읽는 중…"
        Shot.Status.NoText -> "글자를 못 읽었어요"
        Shot.Status.Failed -> "글자 인식 실패"
        Shot.Status.Read -> null
    }
}

/** shots.json 직렬화. 순서는 항상 최신(셔터 시각이 늦은 것)이 먼저. */
object ShotCodec {
    fun encode(shots: List<Shot>): String = JSONArray().apply {
        shots.forEach {
            put(JSONObject().put("takenAt", it.takenAt).put("photo", it.photo).put("status", it.status.name).put("text", it.text))
        }
    }.toString()

    fun decode(json: String): List<Shot> = runCatching {
        val arr = JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val status = runCatching { Shot.Status.valueOf(o.getString("status")) }.getOrDefault(Shot.Status.Failed)
            Shot(
                takenAt = o.getLong("takenAt"),
                photo = o.getString("photo"),
                // 앱이 읽는 도중 꺼졌다면 결과가 없으므로 실패로 보인다(지어낸 글자 없음).
                status = if (status == Shot.Status.Reading) Shot.Status.Failed else status,
                text = o.optString("text", ""),
            )
        }
    }.getOrDefault(emptyList()).let(::newestFirst)

    fun newestFirst(shots: List<Shot>): List<Shot> = shots.sortedByDescending { it.takenAt }
}

/** 기록은 앱 전용 폴더의 shots.json 하나, 사진은 files/shots/에만 둔다. 갤러리에 저장하지 않는다. */
class ShotRepository(context: Context) {
    private val dir = File(context.filesDir, "shots").apply { mkdirs() }
    private val index = File(context.filesDir, "shots.json")
    private val lock = Mutex()
    private val _shots = MutableStateFlow<List<Shot>>(emptyList())
    val shots: StateFlow<List<Shot>> = _shots

    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock {
            _shots.value = if (index.exists()) ShotCodec.decode(index.readText()) else emptyList()
        }
    }

    fun newPhotoFile(takenAt: Long): File = File(dir, "s_$takenAt.jpg")

    suspend fun upsert(shot: Shot) = edit { list -> listOf(shot) + list.filter { it.takenAt != shot.takenAt } }

    suspend fun remove(shot: Shot) {
        edit { list -> list.filter { it.takenAt != shot.takenAt } }
        withContext(Dispatchers.IO) { runCatching { File(shot.photo).delete() } }
    }

    private suspend fun edit(change: (List<Shot>) -> List<Shot>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val next = ShotCodec.newestFirst(change(_shots.value))
            val tmp = File(index.parentFile, "shots.json.tmp")
            tmp.writeText(ShotCodec.encode(next))
            tmp.renameTo(index)
            _shots.value = next
        }
    }
}

object PhotoStore {
    private const val MAX_SIDE = 1600

    /** 카메라가 찍은 원본을 EXIF 방향대로 세우고 긴 변 1600px JPEG로 줄여 다시 저장한다. */
    suspend fun shrinkInPlace(file: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = decode(file.absolutePath, MAX_SIDE) ?: return@runCatching false
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            true
        }.getOrDefault(false)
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
}
