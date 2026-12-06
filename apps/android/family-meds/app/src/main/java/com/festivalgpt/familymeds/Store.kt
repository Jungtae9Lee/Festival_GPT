package com.festivalgpt.familymeds

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStore
import kotlinx.coroutines.flow.first
import java.io.InputStream
import java.io.OutputStream

private object AppDataSerializer : Serializer<AppData> {
    override val defaultValue: AppData = AppData()

    override suspend fun readFrom(input: InputStream): AppData =
        try {
            Codec.decode(input.readBytes().toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw CorruptionException("데이터를 읽을 수 없음", e)
        }

    override suspend fun writeTo(t: AppData, output: OutputStream) {
        output.write(Codec.encode(t).toByteArray(Charsets.UTF_8))
    }
}

private val Context.appStore: DataStore<AppData> by dataStore(
    fileName = "family_meds.json",
    serializer = AppDataSerializer,
    // (round2) 읽을 수 없는 파일은 지우기 전에 보관함으로 옮겨 두고, 화면에 한 번 알린다
    corruptionHandler = ReplaceFileCorruptionHandler { StoreHealth.onCorrupt(); AppData() },
)

/** (round2) 기기 저장소 상태: 읽기 실패·손상 복구를 화면에 알리기 위한 표시 */
object StoreHealth {
    @Volatile
    private var app: Context? = null
    val recovered = kotlinx.coroutines.flow.MutableStateFlow(false)

    fun init(ctx: Context) { app = ctx.applicationContext }

    fun onCorrupt() {
        val ctx = app
        if (ctx != null) runCatching {
            val f = java.io.File(ctx.filesDir, "datastore/family_meds.json")
            if (f.exists()) f.copyTo(java.io.File(java.io.File(ctx.filesDir, LocalBackups.DIR).apply { mkdirs() }, "unreadable_${System.currentTimeMillis()}.json"))
        }
        recovered.value = true
    }
}

/** 기기 안 저장소. 화면·알림·재부팅 수신기가 모두 이 한 곳을 쓴다. */
object Repo {
    fun store(ctx: Context): DataStore<AppData> = ctx.applicationContext.appStore

    suspend fun current(ctx: Context): AppData = store(ctx).data.first()

    /**
     * (v0.8) 앱이 켜지거나 업데이트·재부팅 뒤 한 번: 옛 기본 시각을 새 기본값으로 옮긴다([SlotDefaults]).
     * [update]를 거치므로 가족 공유 중이면 가족 문서의 시간대에도 반영되고 알림도 새 시각으로 다시 맞춘다.
     */
    suspend fun migrate(ctx: Context): AppData {
        val cur = current(ctx)
        if (cur.settings.slotDefaults >= SlotDefaults.CURRENT) return cur
        return update(ctx) { it.copy(settings = SlotDefaults.migrate(it.settings)) }
    }

    /**
     * 데이터를 바꾸고 다음 알림을 다시 맞춘다.
     * 가족 공유 중이면 바뀐 부분만 Firestore에 보낸다(오프라인이면 Firestore가 보관했다가 나중에 보냄).
     */
    suspend fun update(ctx: Context, transform: (AppData) -> AppData): AppData {
        var before: AppData? = null
        val result = store(ctx).updateData { before = it; transform(it) }
        val fam = result.family
        val old = before
        if (fam != null && old != null && old.family?.familyId == fam.familyId && Cloud.available) {
            val uid = Cloud.currentUid() ?: runCatching { Cloud.uid() }.getOrNull()
            if (uid != null) Cloud.push(fam.familyId, FamilySchema.diff(old, result, uid), old, result)
        }
        Reminders.reschedule(ctx.applicationContext, result)
        return result
    }
}

/**
 * (v0.9 round2) 기기 안 기록 보관 파일. 초대 코드로 참여하기 직전, 되살리기 직전에 한 장씩 남긴다(덮어쓰지 않음).
 * 이름·순서·되살리기 규칙은 [LocalBackups].
 */
object Backups {
    private fun dir(ctx: Context) = java.io.File(ctx.filesDir, LocalBackups.DIR).apply { mkdirs() }

    private fun files(ctx: Context): List<java.io.File> =
        (dir(ctx).listFiles()?.toList().orEmpty() + java.io.File(ctx.filesDir, LocalBackups.LEGACY)).filter { it.isFile }

    fun save(ctx: Context, kind: LocalBackups.Kind, d: AppData, at: Long = System.currentTimeMillis()) {
        var t = at
        while (java.io.File(dir(ctx), LocalBackups.fileName(kind, t)).exists()) t++
        java.io.File(dir(ctx), LocalBackups.fileName(kind, t)).writeText(Codec.encode(d.copy(family = null)))
    }

    fun list(ctx: Context): List<LocalBackups.Entry> = LocalBackups.newestFirst(
        files(ctx).mapNotNull { f ->
            val (kind, at) = LocalBackups.parse(f.name, f.lastModified()) ?: return@mapNotNull null
            val d = runCatching { Codec.decode(f.readText()) }.getOrNull() ?: return@mapNotNull null
            LocalBackups.Entry(f.name, kind, at, DataCounts.of(d))
        }
    )

    private fun read(ctx: Context, name: String): AppData? =
        files(ctx).firstOrNull { it.name == name }?.let { f -> runCatching { Codec.decode(f.readText()) }.getOrNull() }

    /** 보관본으로 되돌린다. 지금 기록이 있으면 먼저 '되살리기 전 기록'으로 보관. 가족 공유 중이면 하지 않는다. */
    suspend fun restore(ctx: Context, name: String): Boolean {
        val backup = read(ctx, name) ?: return false
        val cur = Repo.current(ctx)
        if (!LocalBackups.canRestore(cur)) return false
        if (LocalBackups.worthKeeping(cur)) save(ctx, LocalBackups.Kind.RESTORE, cur)
        Repo.update(ctx) { if (LocalBackups.canRestore(it)) LocalBackups.restored(it, backup) else it }
        return true
    }
}
