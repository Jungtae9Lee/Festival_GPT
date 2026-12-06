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
    corruptionHandler = ReplaceFileCorruptionHandler { AppData() },
)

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
            if (uid != null) Cloud.push(fam.familyId, FamilySchema.diff(old, result, uid))
        }
        Reminders.reschedule(ctx.applicationContext, result)
        return result
    }
}
