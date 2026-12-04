package com.festivalgpt.ladder

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class LadderViewModel : ViewModel() {
    val names = mutableStateListOf<String>()
    val results = mutableStateListOf<String>()

    var ladder by mutableStateOf<Ladder?>(null)
        private set

    /** 경로 애니메이션이 끝나 결과가 공개된 참가자 인덱스 */
    val revealed = mutableStateListOf<Int>()

    /** 현재 애니메이션 중인 참가자 */
    var animating by mutableStateOf<Int?>(null)
        private set

    /** 애니메이션 재시작용 토큰 */
    var animationToken by mutableStateOf(0)
        private set

    var showAll by mutableStateOf(false)

    /** "전체 결과 보기"로 한꺼번에 공개했는지 */
    var allRevealed by mutableStateOf(false)
        private set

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

    fun build() {
        ladder = Ladder.random(count)
        resetPlay()
    }

    fun shuffle() {
        ladder = Ladder.random(count)
        resetPlay()
    }

    fun backToEdit() {
        ladder = null
        resetPlay()
    }

    private fun resetPlay() {
        revealed.clear()
        animating = null
        showAll = false
        allRevealed = false
    }

    fun start(i: Int) {
        if (animating != null) return
        allRevealed = false
        animating = i
        animationToken++
    }

    fun finishAnimation(i: Int) {
        if (i !in revealed) revealed += i
        if (animating == i) animating = null
    }

    fun revealAll() {
        animating = null
        for (i in 0 until count) if (i !in revealed) revealed += i
        showAll = true
        allRevealed = true
    }

    companion object {
        const val MIN = 2
        const val MAX = 8

        fun defaultResult(i: Int, n: Int): String = when (i) {
            0 -> "당첨"
            1 -> if (n >= 3) "커피 쏘기" else "꽝"
            else -> "꽝"
        }
    }
}
