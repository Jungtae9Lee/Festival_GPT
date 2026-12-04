package com.festivalgpt.reactiontime

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

const val TOTAL_ROUNDS = 5

/** 화면 상태 */
sealed interface Phase {
    data object Home : Phase
    data object Waiting : Phase                       // 빨간 화면
    data object Go : Phase                            // 초록 화면
    data object TooEarly : Phase                      // 초록 전에 탭
    data class RoundResult(val ms: Long, val newBestSingle: Boolean) : Phase  // 한 회 결과
    data class Calculating(val average: Long, val newBest: Boolean) : Phase   // 평균 공개 전 기대감 연출
    data class Finished(val average: Long, val newBest: Boolean) : Phase
}

class GameViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("records", Context.MODE_PRIVATE)

    var phase by mutableStateOf<Phase>(Phase.Home)
        private set

    /** 이번 세트에서 측정한 기록들 */
    var results by mutableStateOf<List<Long>>(emptyList())
        private set

    /** 최고 평균 기록(5회 평균, ms). 없으면 null */
    var bestAverage by mutableStateOf(prefs.getLong(KEY_BEST_AVG, 0L).takeIf { it > 0 })
        private set

    /** 최고 단일 기록(ms). 없으면 null */
    var bestSingle by mutableStateOf(prefs.getLong(KEY_BEST_SINGLE, 0L).takeIf { it > 0 })
        private set

    /**
     * 현재 단계의 연출(카운트업·흔들림·공개)이 끝났는지.
     * 끝나기 전에는 탭/버튼을 받지 않는다. ViewModel에 있으므로 화면 회전에도 유지된다.
     */
    var revealDone by mutableStateOf(true)
        private set

    /** 현재 단계가 시작된 시각(uptimeMillis). 회전 후에도 진행률을 이어서 계산하는 데 쓴다. */
    var phaseStartUptime = 0L
        private set

    private var goTime = 0L
    private var waitJob: Job? = null
    private var revealJob: Job? = null

    private fun enter(next: Phase, lockMs: Int) {
        phaseStartUptime = SystemClock.uptimeMillis()
        phase = next
        revealJob?.cancel()
        if (lockMs <= 0) {
            revealDone = true
        } else {
            revealDone = false
            revealJob = viewModelScope.launch {
                delay(lockMs.toLong())
                revealDone = true
            }
        }
    }

    fun startSet() {
        // 연출 중 버튼 연타로 중복 시작되지 않게
        val canStart = phase == Phase.Home || (phase is Phase.Finished && revealDone)
        if (!canStart) return
        results = emptyList()
        startRound()
    }

    private fun startRound() {
        enter(Phase.Waiting, 0)
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(Random.nextLong(1500L, 5001L))
            // 측정 구간: 연출 없이 즉시 초록으로 전환
            goTime = SystemClock.uptimeMillis()
            phase = Phase.Go
        }
    }

    /** 초록 화면이 실제로 그려진 시점으로 시작 시각을 보정 */
    fun onGoFrameDrawn() {
        if (phase == Phase.Go) goTime = SystemClock.uptimeMillis()
    }

    /** @param eventUptime 터치 이벤트의 uptimeMillis */
    fun onTap(eventUptime: Long) {
        when (phase) {
            Phase.Waiting -> {
                waitJob?.cancel()
                enter(Phase.TooEarly, AnimConfig.TOO_EARLY_LOCK_MS)
            }
            Phase.Go -> {
                // 시간 계산을 가장 먼저 — 이후 연출은 측정값에 영향 없음
                val ms = (eventUptime - goTime).coerceAtLeast(1L)
                results = results + ms
                val newBestSingle = bestSingle == null || ms < bestSingle!!
                if (newBestSingle) {
                    bestSingle = ms
                    prefs.edit().putLong(KEY_BEST_SINGLE, ms).apply()
                }
                enter(Phase.RoundResult(ms, newBestSingle), AnimConfig.ROUND_LOCK_MS)
            }
            Phase.TooEarly -> if (revealDone) startRound()
            is Phase.RoundResult -> if (revealDone) {
                if (results.size >= TOTAL_ROUNDS) finishSet() else startRound()
            }
            Phase.Home, is Phase.Calculating, is Phase.Finished -> Unit
        }
    }

    private fun finishSet() {
        val avg = results.average().toLong()
        val newBest = bestAverage == null || avg < bestAverage!!
        if (newBest) {
            bestAverage = avg
            prefs.edit().putLong(KEY_BEST_AVG, avg).apply()
        }
        enter(Phase.Calculating(avg, newBest), AnimConfig.CALC_MS)
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(AnimConfig.CALC_MS.toLong())
            enter(Phase.Finished(avg, newBest), AnimConfig.FINISH_REVEAL_MS)
        }
    }

    fun goHome() {
        waitJob?.cancel()
        revealJob?.cancel()
        revealDone = true
        results = emptyList()
        phase = Phase.Home
    }

    fun resetRecords() {
        prefs.edit().clear().apply()
        bestAverage = null
        bestSingle = null
    }

    companion object {
        private const val KEY_BEST_AVG = "best_avg"
        private const val KEY_BEST_SINGLE = "best_single"
    }
}

/** 평균 기록에 따른 한 줄 평가 */
fun ratingFor(ms: Long): String = when {
    ms < 180 -> "⚡ 번개도 울고 갈 손가락! 혹시 사람 맞으세요?"
    ms < 220 -> "🎮 프로게이머 스카우터가 연락할지도 몰라요"
    ms < 260 -> "🐱 고양이급 반사신경! 아주 날렵해요"
    ms < 300 -> "☕ 평균 이상! 커피 한 잔이면 더 빨라질 듯"
    ms < 350 -> "🙂 무난해요. 평범한 인간 인증 완료"
    ms < 450 -> "😴 음… 혹시 지금 졸리세요?"
    else -> "🐢 거북이가 응원하고 있어요. 다시 도전!"
}
