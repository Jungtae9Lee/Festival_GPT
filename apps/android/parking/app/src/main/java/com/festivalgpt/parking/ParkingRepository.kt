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
)

/** 모든 데이터는 기기 안 DataStore(Preferences)에 JSON 문자열로 저장한다. */
class ParkingRepository(private val context: Context) {
    private val store = context.applicationContext.parkingStore

    private object Keys {
        val CURRENT = stringPreferencesKey("current")
        val HISTORY = stringPreferencesKey("history")
        val REMINDER = intPreferencesKey("reminder_hours")
        val FEE_BASE_MIN = intPreferencesKey("fee_base_min")
        val FEE_BASE_WON = intPreferencesKey("fee_base_won")
        val FEE_UNIT_MIN = intPreferencesKey("fee_unit_min")
        val FEE_UNIT_WON = intPreferencesKey("fee_unit_won")
        val FEE_DAY_MAX = intPreferencesKey("fee_day_max")
    }

    val state: Flow<ParkingState> = store.data.map { it.toState() }

    suspend fun snapshot(): ParkingState = store.data.first().toState()

    private fun Preferences.toState(): ParkingState {
        val d = FeeRule()
        return ParkingState(
            current = ParkingCodec.decode(this[Keys.CURRENT]),
            history = ParkingCodec.decodeList(this[Keys.HISTORY]),
            settings = AppSettings(
                reminderHours = this[Keys.REMINDER] ?: 0,
                fee = FeeRule(
                    baseMinutes = this[Keys.FEE_BASE_MIN] ?: d.baseMinutes,
                    baseWon = this[Keys.FEE_BASE_WON] ?: d.baseWon,
                    unitMinutes = this[Keys.FEE_UNIT_MIN] ?: d.unitMinutes,
                    unitWon = this[Keys.FEE_UNIT_WON] ?: d.unitWon,
                    dailyMaxWon = this[Keys.FEE_DAY_MAX] ?: d.dailyMaxWon,
                ),
            ),
        )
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

    suspend fun setFee(rule: FeeRule) {
        store.edit {
            it[Keys.FEE_BASE_MIN] = rule.baseMinutes
            it[Keys.FEE_BASE_WON] = rule.baseWon
            it[Keys.FEE_UNIT_MIN] = rule.unitMinutes
            it[Keys.FEE_UNIT_WON] = rule.unitWon
            it[Keys.FEE_DAY_MAX] = rule.dailyMaxWon
        }
    }

    private fun deletePhoto(path: String?) {
        if (path != null) runCatching { File(path).delete() }
    }
}
