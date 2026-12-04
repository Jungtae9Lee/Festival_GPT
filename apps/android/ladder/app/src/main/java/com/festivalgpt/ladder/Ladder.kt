package com.festivalgpt.ladder

import kotlin.random.Random

/**
 * 사다리 데이터. rungs[row][col] == true 이면 row 높이에서 col 과 col+1 세로줄 사이에 가로줄이 있다.
 * 같은 행에서 가로줄은 서로 붙어 있지 않다(한 세로줄에 양쪽 가로줄이 동시에 생기지 않음).
 */
class Ladder(val columns: Int, val rows: Int, val rungs: List<List<Boolean>>) {

    /** 시작 세로줄에서 내려간 경로. 각 원소는 (row 인덱스, col) 이동 기록이 아닌 꼭짓점 목록이다. */
    fun path(start: Int): List<PathPoint> {
        val points = mutableListOf(PathPoint(start.toFloat(), -1f))
        var c = start
        for (r in 0 until rows) {
            val next = when {
                c < columns - 1 && rungs[r][c] -> c + 1
                c > 0 && rungs[r][c - 1] -> c - 1
                else -> c
            }
            if (next != c) {
                points += PathPoint(c.toFloat(), r.toFloat())
                points += PathPoint(next.toFloat(), r.toFloat())
                c = next
            }
        }
        points += PathPoint(c.toFloat(), rows.toFloat())
        return points
    }

    fun destination(start: Int): Int = path(start).last().col.toInt()

    /** 경로에서 가로줄을 건너는 횟수 */
    fun turns(start: Int): Int = (path(start).size - 2) / 2

    /** 그려지는 연출 순서(위→아래, 왼쪽→오른쪽)대로 나열한 가로줄 (row, col) */
    val rungOrder: List<Pair<Int, Int>> by lazy {
        buildList {
            for (r in 0 until rows) for (c in 0 until columns - 1) if (rungs[r][c]) add(r to c)
        }
    }

    /** 사다리 그려지는 연출 전체 길이(ms, SPEED 반영) */
    val buildDurationMs: Long by lazy {
        AnimConfig.ms(AnimConfig.BUILD_DELAY_MS + AnimConfig.BUILD_VERTICAL_MS) +
            rungStaggerMs * rungOrder.size + AnimConfig.ms(AnimConfig.BUILD_RUNG_GROW_MS)
    }

    val rungStaggerMs: Long by lazy {
        val n = rungOrder.size.coerceAtLeast(1)
        minOf(AnimConfig.ms(AnimConfig.BUILD_RUNG_STAGGER_MS), AnimConfig.ms(AnimConfig.BUILD_RUNGS_MAX_MS) / n)
    }

    companion object {
        fun random(columns: Int, random: Random = Random.Default): Ladder {
            val rows = 9 + columns // 사람이 많을수록 조금 더 촘촘하게
            while (true) {
                val rungs = List(rows) { BooleanArray(columns - 1) }
                for (r in 0 until rows) {
                    for (c in 0 until columns - 1) {
                        val leftTaken = c > 0 && rungs[r][c - 1]
                        if (!leftTaken && random.nextFloat() < 0.42f) rungs[r][c] = true
                    }
                }
                // 모든 인접 세로줄 쌍에 가로줄이 최소 2개씩 있도록 보정
                for (c in 0 until columns - 1) {
                    var count = (0 until rows).count { rungs[it][c] }
                    var guard = 0
                    while (count < 2 && guard++ < 100) {
                        val r = random.nextInt(rows)
                        val free = !rungs[r][c] &&
                            !(c > 0 && rungs[r][c - 1]) &&
                            !(c < columns - 2 && rungs[r][c + 1])
                        if (free) {
                            rungs[r][c] = true
                            count++
                        }
                    }
                }
                val ladder = Ladder(columns, rows, rungs.map { it.toList() })
                // 아무도 자리를 바꾸지 않는 재미없는 결과는 다시 뽑는다
                if ((0 until columns).any { ladder.destination(it) != it }) return ladder
            }
        }
    }
}

/** col: 세로줄 인덱스(소수 가능), row: -1 = 맨 위, rows = 맨 아래. */
data class PathPoint(val col: Float, val row: Float)
