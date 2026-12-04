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
    data class RoundResult(val ms: Long) : Phase      // 한 회 결과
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

    private var goTime = 0L
    private var waitJob: Job? = null

    fun startSet() {
        results = emptyList()
        startRound()
    }

    private fun startRound() {
        phase = Phase.Waiting
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(Random.nextLong(1500L, 5001L))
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
                phase = Phase.TooEarly
            }
            Phase.Go -> {
                val ms = (eventUptime - goTime).coerceAtLeast(1L)
                results = results + ms
                if (bestSingle == null || ms < bestSingle!!) {
                    bestSingle = ms
                    prefs.edit().putLong(KEY_BEST_SINGLE, ms).apply()
                }
                phase = Phase.RoundResult(ms)
            }
            Phase.TooEarly -> startRound()
            is Phase.RoundResult -> {
                if (results.size >= TOTAL_ROUNDS) finishSet() else startRound()
            }
            Phase.Home, is Phase.Finished -> Unit
        }
    }

    private fun finishSet() {
        val avg = results.average().toLong()
        val newBest = bestAverage == null || avg < bestAverage!!
        if (newBest) {
            bestAverage = avg
            prefs.edit().putLong(KEY_BEST_AVG, avg).apply()
        }
        phase = Phase.Finished(avg, newBest)
    }

    fun goHome() {
        waitJob?.cancel()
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
