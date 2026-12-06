package com.festivalgpt.familymeds

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (v0.9 round2) 데이터가 어디에 있고 무엇이 어디로 가는지 — 화면 문구와 판단을 순수 함수로 모아 단위 테스트한다.
 *  - [StorageNotice]: 앱 정보·가족 공유 시작 화면의 저장 위치 안내 (리뷰 P1-1)
 *  - [LocalBackups]: 초대 코드로 참여하기 전 기록 보관·되살리기 (리뷰 P1-2)
 *  - [SyncView]: 가족 공유 중 '받는 중/보내는 중/못 보냄/연결 끊김' 표시 (리뷰 P1-4)
 */

/** 가족 N명 · 약 N개 · 복약 기록 N건 */
data class DataCounts(val members: Int, val meds: Int, val records: Int, val drinks: Int = 0) {
    val isEmpty: Boolean get() = members == 0 && meds == 0 && records == 0 && drinks == 0
    fun label(): String = "가족 ${members}명 · 약 ${meds}개 · 복약 기록 ${records}건" + if (drinks == 0) "" else " · 물·음료 기록 ${drinks}건"

    companion object {
        fun of(d: AppData) = DataCounts(d.members.size, d.meds.size, d.intakes.size, d.drinks.size)
    }
}

object StorageNotice {
    data class Block(val title: String, val lines: List<String>)

    /** 이 휴대폰에서만 쓸 때 (가족 공유 전, 또는 공유를 끈 뒤) */
    val local = Block(
        "이 휴대폰에서만 쓸 때",
        listOf(
            "가족·약·복약·음료 기록은 이 휴대폰 안에만 저장돼요. 서버로 보내지 않아요.",
            "앱을 지우면 기록도 함께 지워져요.",
        ),
    )

    /** 가족과 함께 볼 때 — [Cloud.createFamily]·[Cloud.join]·[Cloud.leave]의 실제 동작 그대로 */
    val family = Block(
        "가족과 함께 볼 때",
        listOf(
            "가족·약·복약·음료 기록이 Google Firebase(Cloud Firestore) 서버에 저장되고, 이 휴대폰에도 한 벌이 남아요.",
            "가족에 참여한 휴대폰은 모두 같은 기록을 보고 고칠 수 있어요. 초대 코드는 한 시간 동안 누구나 쓸 수 있으니 가족에게만 보내 주세요.",
            "이 휴대폰에서 앱을 지우거나 공유를 꺼도 서버의 기록은 다른 가족 휴대폰에 그대로 남아요. 공유 끄기는 이 휴대폰의 연결만 끊어요.",
            "로그인 정보(이름·전화번호·이메일)는 받지 않아요. 광고에 쓰지 않아요.",
        ),
    )

    /** 공유 시작 버튼 바로 위: 무엇이 올라가고 누가 보는지 */
    fun startDisclosure(d: AppData): String {
        val c = DataCounts.of(d)
        return "시작하면 가족 공유 서버로 올라가는 기록: ${c.label()}"
    }
}

/**
 * 초대 코드로 참여하면 이 휴대폰의 기록이 가족 기록으로 바뀐다. 바뀌기 전 기록을 파일로 보관하고(덮어쓰지 않음),
 * 공유를 끈 뒤 가족 화면에서 되살린다. 파일 입출력은 [Cloud], 이름·순서·합치기 규칙은 여기.
 */
object LocalBackups {
    const val DIR = "backups"
    /** v0.9까지 한 장만 남기던 파일 — 목록에 함께 보여 준다 */
    const val LEGACY = "local_backup_before_family.json"

    enum class Kind(val prefix: String, val label: String) {
        JOIN("join", "가족 참여 전 기록"),
        RESTORE("restore", "되살리기 전 기록"),
    }

    data class Entry(val name: String, val kind: Kind, val at: Long, val counts: DataCounts)

    fun fileName(kind: Kind, at: Long): String = "${kind.prefix}_$at.json"

    /** 파일 이름 → (종류, 시각). 모르는 이름이면 null. [LEGACY]는 시각을 [legacyAt](파일 수정 시각)으로. */
    fun parse(name: String, legacyAt: Long = 0L): Pair<Kind, Long>? {
        if (name == LEGACY) return Kind.JOIN to legacyAt
        val base = name.removeSuffix(".json").takeIf { it != name } ?: return null
        val kind = Kind.entries.firstOrNull { base.startsWith(it.prefix + "_") } ?: return null
        val at = base.removePrefix(kind.prefix + "_").toLongOrNull() ?: return null
        return kind to at
    }

    /** 보관할 만한 기록이 있는지(빈 휴대폰이면 파일을 만들지 않는다) */
    fun worthKeeping(d: AppData): Boolean = !DataCounts.of(d).isEmpty

    /** 참여 화면에서 보여 줄 경고. 보관할 기록이 없으면 null */
    fun joinWarning(d: AppData): String? {
        if (!worthKeeping(d)) return null
        return "참여하면 이 휴대폰의 기록(${DataCounts.of(d).label()})은 가족 기록으로 바뀌어 여기서 더 이상 볼 수 없어요. " +
            "기록은 이 휴대폰 안에 따로 보관해 두고, 나중에 공유를 끄면 가족 화면에서 되살릴 수 있어요."
    }

    fun newestFirst(list: List<Entry>): List<Entry> = list.sortedByDescending { it.at }

    /**
     * 보관한 기록으로 되돌린다. 가족·약·기록·시간대·알림은 보관본으로, 화면 설정(글자 크기·글꼴·스타일)과
     * 약 이름 칩은 지금 휴대폰 것을 둔다. 되살린 기록은 이 휴대폰에서만 쓰는 상태(family=null).
     */
    fun restored(current: AppData, backup: AppData): AppData = backup.copy(
        family = null,
        settings = backup.settings.copy(
            textSize = current.settings.textSize,
            font = current.settings.font,
            style = current.settings.style,
            remindMineOnly = false,
            customNames = (current.settings.customNames + backup.settings.customNames).distinct(),
            hiddenNames = current.settings.hiddenNames,
        ),
    )

    /** 가족 공유 중에는 되살리지 않는다(가족 기록을 덮으면 다른 휴대폰까지 바뀜). */
    fun canRestore(current: AppData): Boolean = current.family == null

    fun whenLabel(at: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        if (at <= 0L) return "날짜 모름"
        val t = Instant.ofEpochMilli(at).atZone(zone)
        val day = t.toLocalDate()
        val d = when {
            day == today -> "오늘"
            day == today.minusDays(1) -> "어제"
            day.year == today.year -> "${day.monthValue}월 ${day.dayOfMonth}일"
            else -> "${day.year}년 ${day.monthValue}월 ${day.dayOfMonth}일"
        }
        return "$d ${formatClock(t.hour * 60 + t.minute)}"
    }
}

/**
 * 가족 공유 중 상태 한 줄. [Cloud]가 모은 사실(연결, 처음 받기 끝남, 보내는 중, 거절된 쓰기)을
 * 사람이 읽을 문장 하나와 다음 행동으로 바꾼다.
 */
object SyncView {
    enum class Tone { OK, QUIET, WARN, DANGER }

    /** 상태 줄 아래 버튼: 비교하고 다시 보내기 / 다시 연결 / 새 초대 코드로 참여 */
    enum class Action { NONE, RETRY, RECONNECT, REJOIN }

    data class Facts(
        val status: Cloud.Status,
        /** 서버에서 가족 기록을 한 번이라도 다 받았는지(받기 전에는 빈 화면 대신 '불러오는 중') */
        val loaded: Boolean,
        /** 이 휴대폰에서 바꾼 것 중 아직 서버가 확인하지 않은 것이 있는지 */
        val pending: Boolean = false,
        /** (round3) 서버가 거절한 변경(이 가족 것만) */
        val failed: List<SyncRepair.Failure> = emptyList(),
        /** 마지막으로 서버와 맞춘 시각(ms). 0이면 모름 */
        val lastServerAt: Long = 0L,
        val error: String? = null,
        /** (round3) 받기 실패 종류: 권한 없음 / 그 밖 */
        val problem: Cloud.Problem? = null,
    )

    data class Line(val text: String, val detail: String?, val tone: Tone, val action: Action = Action.NONE)

    /** (round3) 처음 받기 전 화면(오늘·기록·가족 탭 공통): 기다리는 중 / 연결 필요 / 권한 거절 / 연결 오류 */
    enum class Wait { LOADING, OFFLINE, DENIED, ERROR }

    fun waitOf(f: Facts): Wait = when {
        f.problem == Cloud.Problem.DENIED || f.failed.any { it.reason == SyncRepair.Reason.ACCESS_LOST } -> Wait.DENIED
        f.status == Cloud.Status.ERROR -> Wait.ERROR
        f.status == Cloud.Status.OFFLINE -> Wait.OFFLINE
        else -> Wait.LOADING
    }

    data class WaitText(val title: String, val body: String, val action: Action)

    fun waitText(w: Wait): WaitText = when (w) {
        Wait.LOADING -> WaitText("가족 기록을 불러오는 중이에요", "불러오기 전에는 가족의 약과 기록이 비어 보일 수 있어요.", Action.NONE)
        Wait.OFFLINE -> WaitText("인터넷에 연결되면 가족 기록을 불러와요", "연결되면 저절로 불러와요. 그 전에는 가족의 약과 기록이 비어 보여요.", Action.NONE)
        Wait.ERROR -> WaitText("가족 기록을 불러오지 못했어요", "가족 서버와의 연결이 끊겼어요. 다시 연결해 볼 수 있어요.", Action.RECONNECT)
        Wait.DENIED -> WaitText("가족 기록을 볼 수 없어요", "이 휴대폰이 가족에서 빠졌거나 초대가 끝났을 수 있어요. 가족에게 새 초대 코드를 받아 다시 참여해 주세요.", Action.REJOIN)
    }

    fun lastSeen(at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        if (at <= 0L) return null
        val mins = (now - at) / 60_000
        return when {
            mins < 1 -> "방금 전 가족과 맞췄어요"
            mins < 60 -> "${mins}분 전 가족과 맞췄어요"
            else -> "${LocalBackups.whenLabel(at, Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), zone)}에 가족과 맞췄어요"
        }
    }

    private fun what(list: List<SyncRepair.Failure>): String {
        val names = list.map { it.title }.distinct()
        return names.take(2).joinToString(", ") + if (names.size > 2) " 외 ${names.size - 2}건" else ""
    }

    fun describe(f: Facts, now: Long, zone: ZoneId = ZoneId.systemDefault()): Line? {
        if (f.status == Cloud.Status.LOCAL) return null
        val seen = lastSeen(f.lastServerAt, now, zone)
        // 권한을 잃음: 받기도 보내기도 안 된다. 이 휴대폰의 변경은 여기에만 남아 있다.
        if (waitOf(f) == Wait.DENIED) {
            val lost = f.failed
            // (round4) 아래 보이는 것은 지금 가족 기록이 아니라 마지막으로 받은 것
            val last = if (f.loaded) lastReceived(f.lastServerAt, now, zone) else null
            return Line(
                "이 휴대폰이 가족 기록에 들어갈 수 없어요",
                listOfNotNull(
                    if (lost.isEmpty()) "가족에서 빠졌거나 초대가 끝났을 수 있어요. 가족에게 새 초대 코드를 받아 다시 참여해 주세요."
                    else "변경 ${lost.size}건(${what(lost)})이 가족 기록에 들어가지 않았어요. 이 휴대폰이 따로 기억해 두었다가, 새 초대 코드로 다시 참여하면 가족 기록과 비교해 보낼 수 있어요.",
                    last,
                ).joinToString(" "),
                Tone.DANGER, Action.REJOIN,
            )
        }
        // 서버가 이 변경만 받지 않음: 화면은 리스너가 가족 기록(서버 값)으로 이미 되돌렸다
        if (f.failed.isNotEmpty()) {
            return Line(
                "가족 서버가 변경 ${f.failed.size}건을 받지 않았어요",
                "${what(f.failed)} — 화면은 가족 기록으로 돌아갔어요. 다시 보내면 먼저 지금 가족 기록과 비교해요.",
                Tone.DANGER, Action.RETRY,
            )
        }
        if (!f.loaded) {
            val w = waitOf(f)
            val t = waitText(w)
            return when (w) {
                Wait.ERROR, Wait.DENIED -> Line(t.title, t.body, Tone.DANGER, t.action)
                Wait.OFFLINE -> Line(t.title, "아직 받은 가족 기록이 없어요.", Tone.WARN)
                Wait.LOADING -> Line(t.title, null, Tone.QUIET)
            }
        }
        return when (f.status) {
            Cloud.Status.ERROR -> Line("가족 기록을 받지 못하고 있어요", listOfNotNull(f.error, seen).joinToString(" · "), Tone.DANGER, Action.RECONNECT)
            Cloud.Status.OFFLINE ->
                if (f.pending) Line("이 휴대폰에 저장했어요 · 아직 가족에게 보내지 못했어요", listOfNotNull("연결되면 자동으로 보내요", seen).joinToString(" · "), Tone.WARN)
                else Line("인터넷이 끊겼어요 · 연결되면 맞춰요", seen, Tone.WARN)
            Cloud.Status.CONNECTING -> Line("가족과 연결하는 중이에요", seen, Tone.QUIET)
            Cloud.Status.LIVE ->
                if (f.pending) Line("가족에게 보내는 중이에요", null, Tone.QUIET)
                else Line("가족과 실시간으로 함께 보고 있어요", null, Tone.OK)
            Cloud.Status.LOCAL -> null
        }
    }

    /** (round4) 권한을 잃었을 때 아래 기록이 언제 받은 것인지 */
    fun lastReceived(at: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        if (at <= 0L) "아래는 이 휴대폰이 마지막으로 받은 가족 기록이에요."
        else "아래는 ${LocalBackups.whenLabel(at, Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), zone)}에 마지막으로 받은 가족 기록이에요."

    /** (round4 P2) 가족 공유 카드의 '이 휴대폰 주인'·'초대 코드 만들기'를 상태에 맞게 */
    data class ShareControls(val showOwner: Boolean, val showInvite: Boolean, val inviteEnabled: Boolean, val inviteHint: String?)

    fun shareControls(f: Facts): ShareControls = when {
        // 권한 없음: 할 수 없는 동작은 숨기고 '새 초대 코드로 참여'만(상태 줄·불러오기 화면에 있음)
        waitOf(f) == Wait.DENIED -> ShareControls(false, false, false, null)
        // 처음 받기 전: 고를 가족 목록이 없다
        !f.loaded -> ShareControls(false, true, false, "가족 기록을 다 받은 뒤 초대 코드를 만들 수 있어요.")
        f.status == Cloud.Status.LIVE -> ShareControls(true, true, true, null)
        f.status == Cloud.Status.OFFLINE -> ShareControls(true, true, false, "초대 코드는 인터넷에 연결돼 있을 때 만들 수 있어요.")
        f.status == Cloud.Status.ERROR -> ShareControls(true, true, false, "가족 서버에 다시 연결된 뒤 초대 코드를 만들 수 있어요.")
        else -> ShareControls(true, true, false, "가족과 연결되면 초대 코드를 만들 수 있어요.")
    }

    /** (round3 P3-1) 가족 탭 아래 한 줄: 연결 상태와 맞게 */
    fun familyFooter(status: Cloud.Status): String = when (status) {
        Cloud.Status.LIVE -> "여기서 고친 내용은 가족 모두의 휴대폰에 바로 반영돼요."
        Cloud.Status.LOCAL -> ""
        else -> "여기서 고친 내용은 이 휴대폰에 저장되고, 인터넷에 연결되면 다른 가족 휴대폰에도 보여요."
    }

    /** 받은 스냅샷을 기기 데이터에 합쳐도 되는지: 서버에서 한 번도 못 받았는데 캐시(비어 있을 수 있음)뿐이면 합치지 않는다. */
    fun shouldMerge(anyFromCache: Boolean, everLoaded: Boolean): Boolean = !anyFromCache || everLoaded

    /** 거절된 쓰기가 무엇이었는지 사람 말로 */
    fun opLabel(op: FamilySchema.Op): String = when (op) {
        is FamilySchema.Op.Create -> if (FamilySchema.isDrinkId(op.id)) "물·음료 기록" else "복약 기록"
        is FamilySchema.Op.Update -> if (FamilySchema.isDrinkId(op.id)) "물·음료 시간 수정" else "복약 시간 수정"
        is FamilySchema.Op.UpdateFamily -> "시간대 설정"
        is FamilySchema.Op.Put -> if (op.collection == FamilySchema.PEOPLE) "가족 정보" else "약 정보"
        is FamilySchema.Op.Delete -> when (op.collection) {
            FamilySchema.LOGS -> "기록 취소"
            FamilySchema.PEOPLE -> "가족 삭제"
            else -> "약 삭제"
        }
    }
}
