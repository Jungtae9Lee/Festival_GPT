package com.festivalgpt.ladder

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 한 명이 내려가는 중인 상태. 시작 시각 기준으로 진행률을 계산하므로 화면을 돌려도 이어서 그려진다. */
data class Run(val player: Int, val startMs: Long, val durationMs: Long)

/** 방금 결과칸에 도착한 기록 (강조 연출용) */
data class Arrival(val player: Int, val col: Int, val atMs: Long)

/**
 * 애니메이션 타임라인은 모두 여기(viewModelScope)에서 돌린다. 화면은 시각(now)만 보고 그리기 때문에
 * 회전으로 Activity가 다시 만들어져도 연출이 끊기거나 처음부터 다시 시작되지 않는다.
 */
class LadderViewModel : ViewModel() {
    val names = mutableStateListOf<String>()
    val results = mutableStateListOf<String>()

    var ladder by mutableStateOf<Ladder?>(null)
        private set

    /** 경로 애니메이션이 끝나 결과가 공개된 참가자 인덱스 */
    val revealed = mutableStateListOf<Int>()

    var buildStartMs by mutableLongStateOf(0L)
        private set
    var building by mutableStateOf(false)
        private set

    var run by mutableStateOf<Run?>(null)
        private set
    var arrival by mutableStateOf<Arrival?>(null)
        private set

    /** "전체 결과 보기"로 한 명씩 진행 중 */
    var sequence by mutableStateOf(false)
        private set

    /** 이 시각까지는 화면이 매 프레임 다시 그려져야 한다 */
    var animEndMs by mutableLongStateOf(0L)
        private set

    var showAll by mutableStateOf(false)

    /** "전체 결과 보기"로 모두 공개했는지 */
    var allRevealed by mutableStateOf(false)
        private set

    private var job: Job? = null

    /** 연출 중에는 버튼을 막아 중복 실행을 방지한다 */
    val busy get() = building || run != null || sequence

    init {
        setCount(4)
    }

    val count get() = names.size

    fun setCount(n: Int) {
        val target = n.coerceIn(MIN, MAX)
        while (names.size < target) {
            names += ""
            results += ""
        }
        while (names.size > target) {
            names.removeAt(names.lastIndex)
            results.removeAt(results.lastIndex)
        }
    }

    fun displayName(i: Int) = names[i].trim().ifEmpty { "참가자 ${i + 1}" }

    fun displayResult(i: Int) = results[i].trim().ifEmpty { defaultResult(i, count) }

    fun build() = newLadder()

    fun shuffle() {
        if (busy) return
        newLadder()
    }

    private fun newLadder() {
        resetPlay()
        val l = Ladder.random(count)
        ladder = l
        buildStartMs = now()
        building = true
        extendAnim(l.buildDurationMs)
        job = viewModelScope.launch {
            delay(l.buildDurationMs)
            building = false
        }
    }

    fun backToEdit() {
        resetPlay()
        ladder = null
    }

    private fun resetPlay() {
        job?.cancel()
        job = null
        revealed.clear()
        building = false
        run = null
        arrival = null
        sequence = false
        showAll = false
        allRevealed = false
    }

    fun start(i: Int) {
        if (busy || ladder == null) return
        allRevealed = false
        job = viewModelScope.launch { playOne(i, 1f) }
    }

    private suspend fun playOne(i: Int, factor: Float) {
        val l = ladder ?: return
        val base = (AnimConfig.RUN_BASE_MS + l.turns(i) * AnimConfig.RUN_PER_TURN_MS)
            .coerceIn(AnimConfig.RUN_MIN_MS, AnimConfig.RUN_MAX_MS)
        val dur = AnimConfig.ms(base * factor)
        run = Run(i, now(), dur)
        extendAnim(dur)
        delay(dur)
        run = null
        if (i !in revealed) revealed += i
        arrival = Arrival(i, l.destination(i), now())
        extendAnim(AnimConfig.ms(AnimConfig.ARRIVAL_POP_MS))
    }

    /** 아직 공개되지 않은 사람을 왼쪽부터 한 명씩 빠르게 내려보낸 뒤 결과표를 연다 */
    fun revealAll() {
        if (busy || ladder == null) return
        val todo = (0 until count).filter { it !in revealed }
        if (todo.isEmpty()) {
            allRevealed = true
            showAll = true
            return
        }
        sequence = true
        job = viewModelScope.launch {
            for (i in todo) {
                playOne(i, AnimConfig.REVEAL_ALL_FACTOR)
                delay(AnimConfig.ms(AnimConfig.REVEAL_ALL_GAP_MS))
            }
            finishAll()
        }
    }

    /** 전체 진행 중 "건너뛰기": 남은 사람을 즉시 공개 */
    fun skip() {
        if (!sequence) return
        job?.cancel()
        job = null
        run = null
        for (i in 0 until count) if (i !in revealed) revealed += i
        finishAll()
    }

    private fun finishAll() {
        sequence = false
        allRevealed = true
        showAll = true
    }

    private fun extendAnim(durationMs: Long) {
        animEndMs = maxOf(animEndMs, now() + durationMs)
    }

    companion object {
        const val MIN = 2
        const val MAX = 8

        fun now(): Long = SystemClock.uptimeMillis()

        fun defaultResult(i: Int, n: Int): String = when (i) {
            0 -> "당첨"
            1 -> if (n >= 3) "커피 쏘기" else "꽝"
            else -> "꽝"
        }
    }
}
