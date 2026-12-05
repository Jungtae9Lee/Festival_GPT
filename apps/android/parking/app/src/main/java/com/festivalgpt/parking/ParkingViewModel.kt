package com.festivalgpt.parking

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class Screen { Home, Entry, Settings }

enum class LocState { Off, Locating, Found, Failed }

/** 입력 중인 주차 정보. ViewModel에 있으므로 화면 회전에도 유지된다. */
data class Draft(
    val floor: String = "",
    val letter: String = "",
    val number: String = "",
    val memo: String = "",
    val photoPath: String? = null,
    val locState: LocState = LocState.Off,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracyM: Float? = null,
    /** 지금 주차 중인 기록을 고치는 중이면 그 시작 시각 */
    val editingParkedAt: Long? = null,
) {
    val zone: String get() = ParkingLogic.zoneOf(letter, number)
}

class ParkingViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = ParkingRepository(app)

    val state: StateFlow<ParkingState?> = repo.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    var screen by mutableStateOf(Screen.Home)
        private set
    var draft by mutableStateOf(Draft())
        private set
    /** 저장 직후 확인 애니메이션에 보여 줄 기록 */
    var confirming by mutableStateOf<ParkingSession?>(null)
        private set
    /** 홈 카드에서 층 강조 연출을 할 기록 */
    var highlightParkedAt by mutableStateOf<Long?>(null)
        private set

    private var locJob: Job? = null

    fun open(s: Screen) {
        screen = s
    }

    fun startEntry() {
        draft = Draft()
        screen = Screen.Entry
    }

    fun editCurrent() {
        val cur = state.value?.current ?: return
        val parts = cur.zone.split("-", limit = 2)
        val (letter, number) = when {
            parts.size == 2 -> parts[0] to parts[1]
            cur.zone.all { it.isDigit() } -> "" to cur.zone
            else -> cur.zone to ""
        }
        draft = Draft(
            floor = cur.floor, letter = letter, number = number, memo = cur.memo, photoPath = cur.photoPath,
            locState = if (cur.hasLocation) LocState.Found else LocState.Off,
            lat = cur.lat, lng = cur.lng, accuracyM = cur.accuracyM, editingParkedAt = cur.parkedAt,
        )
        screen = Screen.Entry
    }

    fun cancelEntry() {
        locJob?.cancel()
        discardDraftPhotoIfNew(draft.photoPath)
        draft = Draft()
        screen = Screen.Home
    }

    fun setFloor(f: String) { draft = draft.copy(floor = if (draft.floor == f) "" else f) }
    fun stepFloor(up: Boolean) { draft = draft.copy(floor = ParkingLogic.stepFloor(draft.floor, up)) }
    fun setLetter(l: String) { draft = draft.copy(letter = if (draft.letter == l) "" else l) }
    fun digit(c: Char) { draft = draft.copy(number = ParkingLogic.appendDigit(draft.number, c)) }
    fun backspace() { draft = draft.copy(number = draft.number.dropLast(1)) }
    fun clearZone() { draft = draft.copy(letter = "", number = "") }
    fun setMemo(m: String) { draft = draft.copy(memo = m.take(60)) }

    fun photoCaptured(file: File, ok: Boolean) {
        viewModelScope.launch {
            if (ok && file.length() > 0 && PhotoStore.shrinkInPlace(file)) setPhoto(file.absolutePath)
            else file.delete()
        }
    }

    fun photoPicked(uri: android.net.Uri) {
        viewModelScope.launch {
            PhotoStore.importFrom(getApplication(), uri)?.let { setPhoto(it) }
        }
    }

    fun removePhoto() {
        discardDraftPhotoIfNew(draft.photoPath)
        draft = draft.copy(photoPath = null)
    }

    private fun setPhoto(path: String) {
        discardDraftPhotoIfNew(draft.photoPath)
        draft = draft.copy(photoPath = path)
    }

    /** 저장된 기록이 쓰지 않는 사진만 지운다. */
    private fun discardDraftPhotoIfNew(path: String?) {
        if (path == null) return
        val s = state.value
        val used = s?.current?.photoPath == path || s?.history?.any { it.photoPath == path } == true
        if (!used) PhotoStore.delete(path)
    }

    fun locate() {
        locJob?.cancel()
        draft = draft.copy(locState = LocState.Locating)
        locJob = viewModelScope.launch {
            val loc = LocationHelper.current(getApplication())
            draft = if (loc != null) {
                draft.copy(locState = LocState.Found, lat = loc.latitude, lng = loc.longitude, accuracyM = if (loc.hasAccuracy()) loc.accuracy else null)
            } else draft.copy(locState = LocState.Failed)
        }
    }

    fun clearLocation() {
        locJob?.cancel()
        draft = draft.copy(locState = LocState.Off, lat = null, lng = null, accuracyM = null)
    }

    fun save() {
        val d = draft
        locJob?.cancel()
        val keepLoc = d.locState == LocState.Found
        val session = ParkingSession(
            parkedAt = d.editingParkedAt ?: System.currentTimeMillis(),
            floor = d.floor, zone = d.zone, memo = d.memo.trim(), photoPath = d.photoPath,
            lat = if (keepLoc) d.lat else null, lng = if (keepLoc) d.lng else null, accuracyM = if (keepLoc) d.accuracyM else null,
        )
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val old = state.value?.current
            if (d.editingParkedAt != null) {
                repo.updateCurrent { session }
                if (old?.photoPath != null && old.photoPath != session.photoPath) PhotoStore.delete(old.photoPath)
            } else {
                repo.park(session)
            }
            val hours = repo.snapshot().settings.reminderHours
            if (hours > 0 && Reminder.canNotify(ctx)) Reminder.schedule(ctx, session, hours) else Reminder.cancel(ctx)
            ParkingWidget.push(ctx, session)
        }
        draft = Draft()
        screen = Screen.Home
        confirming = session
    }

    fun confirmDone() {
        highlightParkedAt = confirming?.parkedAt
        confirming = null
    }

    fun highlightDone() {
        highlightParkedAt = null
    }

    fun leave() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repo.leave(System.currentTimeMillis())
            Reminder.cancel(ctx)
            ParkingWidget.push(ctx, null)
        }
    }

    fun deleteHistory(parkedAt: Long) = viewModelScope.launch { repo.deleteHistory(parkedAt) }
    fun clearHistory() = viewModelScope.launch { repo.clearHistory() }

    fun setReminderHours(hours: Int) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            repo.setReminderHours(hours)
            val cur = repo.snapshot().current
            if (cur != null && hours > 0 && Reminder.canNotify(ctx)) Reminder.schedule(ctx, cur, hours) else Reminder.cancel(ctx)
        }
    }

    fun setFee(rule: FeeRule) = viewModelScope.launch { repo.setFee(rule) }
}
