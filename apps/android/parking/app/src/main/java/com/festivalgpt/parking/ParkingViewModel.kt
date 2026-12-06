package com.festivalgpt.parking

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class Screen { Home, Entry, Settings }

enum class LocState { Off, Locating, Found, Failed }

/** 사진 글자 읽기 단계. Reading → (Done | Failed) → Confirmed(접힘) */
enum class ScanPhase { Idle, Reading, Done, Failed, Confirmed }

data class ScanState(
    val phase: ScanPhase = ScanPhase.Idle,
    val result: SignParser.Result? = null,
    /** 자동으로 채운 층·구역(칩 강조·안내 문구용) */
    val autoFloor: String? = null,
    val autoZone: String? = null,
)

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
    val scan: ScanState = ScanState(),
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
    private var scanJob: Job? = null

    fun open(s: Screen) {
        screen = s
    }

    fun startEntry() {
        draft = Draft()
        screen = Screen.Entry
    }

    fun editCurrent() {
        val cur = state.value?.current ?: return
        val (letter, number) = ParkingLogic.splitZone(cur.zone)
        draft = Draft(
            floor = cur.floor, letter = letter, number = number, memo = cur.memo, photoPath = cur.photoPath,
            locState = if (cur.hasLocation) LocState.Found else LocState.Off,
            lat = cur.lat, lng = cur.lng, accuracyM = cur.accuracyM, editingParkedAt = cur.parkedAt,
        )
        screen = Screen.Entry
    }

    fun cancelEntry() {
        locJob?.cancel()
        scanJob?.cancel()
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
        scanJob?.cancel()
        discardDraftPhotoIfNew(draft.photoPath)
        draft = draft.copy(photoPath = null, scan = ScanState())
    }

    private fun setPhoto(path: String) {
        discardDraftPhotoIfNew(draft.photoPath)
        draft = draft.copy(photoPath = path)
        scanPhoto()
    }

    /**
     * 사진 속 표지 글자를 기기 안에서 읽어 층·구역을 채운다.
     * 인식이 아주 빨라도 "읽는 중" 연출이 한 번은 보이도록 최소 [MIN_SCAN_MS]를 기다린다(실제 시간 기준).
     */
    fun scanPhoto() {
        val path = draft.photoPath ?: return
        scanJob?.cancel()
        draft = draft.copy(scan = ScanState(ScanPhase.Reading))
        scanJob = viewModelScope.launch {
            val started = System.currentTimeMillis()
            val lines = SignScanner.readLines(path)
            val result = lines?.let { SignParser.parse(it) }
            val wait = MIN_SCAN_MS - (System.currentTimeMillis() - started)
            if (wait > 0) delay(wait)
            if (draft.photoPath != path) return@launch
            if (result == null || result.isEmpty) {
                draft = draft.copy(scan = ScanState(ScanPhase.Failed, result))
                return@launch
            }
            var d = draft
            result.floor?.let { d = d.copy(floor = it) }
            result.zone?.let { z -> val (l, n) = ParkingLogic.splitZone(z); d = d.copy(letter = l, number = n) }
            draft = d.copy(scan = ScanState(ScanPhase.Done, result, result.floor, result.zone))
        }
    }

    /** 후보 칩: 이미 고른 층을 다시 누르면 비운다. */
    fun pickFloorChip(f: String) = setFloor(f)

    fun pickZoneChip(z: String) {
        draft = if (draft.zone == z) draft.copy(letter = "", number = "")
        else ParkingLogic.splitZone(z).let { (l, n) -> draft.copy(letter = l, number = n) }
    }

    fun reopenScan() {
        if (draft.scan.result != null) draft = draft.copy(scan = draft.scan.copy(phase = ScanPhase.Done))
    }

    fun confirmScan() {
        draft = draft.copy(scan = draft.scan.copy(phase = ScanPhase.Confirmed))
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
        scanJob?.cancel()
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

    fun setLot(lot: FavoriteLot) = viewModelScope.launch { repo.setLot(lot) }

    /** 지켜볼 건물 저장. 같은 건물(이름 비교)이 있으면 바꾼다. */
    fun saveWatchTarget(t: WatchTarget, replacing: String? = null) {
        val name = t.building.trim().replace(Regex("\\s+"), " ").take(WatchTarget.MAX_NAME)
        if (name.isEmpty()) return
        val target = t.copy(building = name, threshold = t.threshold.coerceIn(0, 99_999))
        viewModelScope.launch {
            val list = repo.snapshot().watchTargets.filterNot {
                OurtParser.buildingKey(it.building) == OurtParser.buildingKey(name) || (replacing != null && it.building == replacing)
            }
            repo.setWatchTargets((list + target).take(WatchTarget.MAX_TARGETS))
        }
    }

    fun removeWatchTarget(building: String) = viewModelScope.launch {
        repo.setWatchTargets(repo.snapshot().watchTargets.filterNot { it.building == building })
    }

    companion object {
        const val MIN_SCAN_MS = 1400L
    }
}
