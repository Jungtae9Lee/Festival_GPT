package com.festivalgpt.parking

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File

private val Context.parkingStore by preferencesDataStore(name = "parking")

data class ParkingState(
    val current: ParkingSession?,
    val history: List<ParkingSession>,
    val settings: AppSettings,
    val watchTargets: List<WatchTarget> = emptyList(),
    val lastCheck: SpotCheck? = null,
)

/** 모든 데이터는 기기 안 DataStore(Preferences)에 JSON 문자열로 저장한다. */
class ParkingRepository(private val context: Context) {
    private val store = context.applicationContext.parkingStore

    private object Keys {
        val CURRENT = stringPreferencesKey("current")
        val HISTORY = stringPreferencesKey("history")
        val REMINDER = intPreferencesKey("reminder_hours")
        val LOT_NAME = stringPreferencesKey("lot_name")
        val LOT_FLOORS = stringPreferencesKey("lot_floors")
        val WATCH = stringPreferencesKey("watch_targets")
        val LAST_CHECK = stringPreferencesKey("last_spot_check")
    }

    val state: Flow<ParkingState> = store.data.map { it.toState() }

    suspend fun snapshot(): ParkingState = store.data.first().toState()

    private fun Preferences.toState(): ParkingState {
        return ParkingState(
            current = ParkingCodec.decode(this[Keys.CURRENT]),
            history = ParkingCodec.decodeList(this[Keys.HISTORY]),
            settings = AppSettings(
                reminderHours = this[Keys.REMINDER] ?: 0,
                lot = FavoriteLot(
                    name = this[Keys.LOT_NAME].orEmpty(),
                    floors = ParkingLogic.decodeFloors(this[Keys.LOT_FLOORS]),
                ),
            ),
            watchTargets = SpotCodec.decodeTargets(this[Keys.WATCH]),
            lastCheck = SpotCodec.decodeCheck(this[Keys.LAST_CHECK]),
        )
    }

    suspend fun setWatchTargets(list: List<WatchTarget>) {
        store.edit { it[Keys.WATCH] = SpotCodec.encodeTargets(list) }
    }

    suspend fun setLastCheck(c: SpotCheck) {
        store.edit { it[Keys.LAST_CHECK] = SpotCodec.encodeCheck(c) }
    }

    /** 새 주차 시작. 이전 주차가 남아 있으면 그 시각으로 종료 처리해 기록으로 옮긴다. */
    suspend fun park(session: ParkingSession) {
        var dropped: List<ParkingSession> = emptyList()
        store.edit { p ->
            val history = ParkingCodec.decodeList(p[Keys.HISTORY]).toMutableList()
            ParkingCodec.decode(p[Keys.CURRENT])?.let { old ->
                history.add(0, old.copy(endedAt = session.parkedAt))
            }
            dropped = history.drop(ParkingLogic.HISTORY_LIMIT)
            p[Keys.HISTORY] = ParkingCodec.encodeList(history.take(ParkingLogic.HISTORY_LIMIT))
            p[Keys.CURRENT] = ParkingCodec.encode(session)
        }
        dropped.forEach { deletePhoto(it.photoPath) }
    }

    /** 출차 완료: 현재 주차를 기록 맨 앞으로. */
    suspend fun leave(at: Long) {
        var dropped: List<ParkingSession> = emptyList()
        store.edit { p ->
            val cur = ParkingCodec.decode(p[Keys.CURRENT]) ?: return@edit
            val history = ParkingCodec.decodeList(p[Keys.HISTORY]).toMutableList()
            history.add(0, cur.copy(endedAt = at))
            dropped = history.drop(ParkingLogic.HISTORY_LIMIT)
            p[Keys.HISTORY] = ParkingCodec.encodeList(history.take(ParkingLogic.HISTORY_LIMIT))
            p.remove(Keys.CURRENT)
        }
        dropped.forEach { deletePhoto(it.photoPath) }
    }

    suspend fun updateCurrent(transform: (ParkingSession) -> ParkingSession) {
        store.edit { p ->
            val cur = ParkingCodec.decode(p[Keys.CURRENT]) ?: return@edit
            p[Keys.CURRENT] = ParkingCodec.encode(transform(cur))
        }
    }

    suspend fun deleteHistory(parkedAt: Long) {
        var removed: ParkingSession? = null
        store.edit { p ->
            val history = ParkingCodec.decodeList(p[Keys.HISTORY])
            removed = history.firstOrNull { it.parkedAt == parkedAt }
            p[Keys.HISTORY] = ParkingCodec.encodeList(history.filterNot { it.parkedAt == parkedAt })
        }
        deletePhoto(removed?.photoPath)
    }

    suspend fun clearHistory() {
        var all: List<ParkingSession> = emptyList()
        store.edit { p ->
            all = ParkingCodec.decodeList(p[Keys.HISTORY])
            p.remove(Keys.HISTORY)
        }
        all.forEach { deletePhoto(it.photoPath) }
    }

    suspend fun setReminderHours(hours: Int) {
        store.edit { it[Keys.REMINDER] = hours }
    }

    suspend fun setLot(lot: FavoriteLot) {
        store.edit {
            it[Keys.LOT_NAME] = lot.name
            it[Keys.LOT_FLOORS] = ParkingLogic.encodeFloors(ParkingLogic.sortFloors(lot.floors))
            // v0.1의 주차비 설정 값은 더 쓰지 않는다.
            listOf("fee_base_min", "fee_base_won", "fee_unit_min", "fee_unit_won", "fee_day_max")
                .forEach { k -> it.remove(intPreferencesKey(k)) }
        }
    }

    private fun deletePhoto(path: String?) {
        if (path != null) runCatching { File(path).delete() }
    }
}
