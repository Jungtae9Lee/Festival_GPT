package com.festivalgpt.parking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignParserTest {
    private fun parse(vararg lines: String) = SignParser.parse(lines.toList())

    @Test fun floorAndZoneOnOneLine() {
        val r = parse("B2 C-17")
        assertEquals("B2", r.floor)
        assertEquals("C-17", r.zone)
    }

    @Test fun floorAndZoneOnSeparateLines() {
        val r = parse("B2", "C-17")
        assertEquals(listOf("B2"), r.floors)
        assertEquals(listOf("C-17"), r.zones)
    }

    @Test fun koreanUndergroundWithArea() {
        val r = parse("지하2층 C구역 17")
        assertEquals("B2", r.floor)
        assertEquals("C-17", r.zone)
        val spaced = parse("지하 3층", "D 구역 105번")
        assertEquals("B3", spaced.floor)
        assertEquals("D-105", spaced.zone)
    }

    @Test fun floorVariants() {
        assertEquals("B1", parse("B1F").floor)
        assertEquals("B4", parse("B4층").floor)
        assertEquals("B5", parse("b5").floor)
        assertEquals("B9", parse("지하9").floor)
        assertEquals("3F", parse("3F").floor)
        assertEquals("2F", parse("2층").floor)
        assertEquals("4F", parse("지상 4층").floor)
        assertEquals("12F", parse("12F").floor)
        assertNull(parse("25F").floor) // 범위 밖
    }

    @Test fun zoneVariants() {
        assertEquals("C-17", parse("C17").zone)
        assertEquals("C-17", parse("C 17").zone)
        assertEquals("A-3", parse("A-03").zone)
        assertEquals("E-1024", parse("E-1024").zone)
        assertEquals("K-8", parse("Ｋ－８").zone) // 전각 문자
    }

    @Test fun ocrLookalikesInsideZoneNumber() {
        assertEquals("C-10", parse("C-1O").zone)
        assertEquals("D-11", parse("D-I1").zone)
        // 숫자가 하나도 없으면 구역으로 보지 않는다
        assertTrue(parse("LOL").zones.isEmpty())
    }

    @Test fun bigLetterAndNumberOnPillar() {
        // 기둥에 큰 글자 C, 그 아래 17
        val r = parse("C", "17")
        assertEquals("C-17", r.zone)
        assertEquals(listOf("C-17", "C", "17").take(1), r.zones.take(1))
        assertEquals("C", parse("C").zone)
        assertEquals("17", parse("17번").zone)
    }

    @Test fun bWithHyphenIsZoneNotFloor() {
        val r = parse("B-12")
        assertNull(r.floor)
        assertEquals("B-12", r.zone)
        val r2 = parse("B12")
        assertNull(r2.floor)
        assertEquals("B-12", r2.zone)
    }

    @Test fun firstLineWins() {
        // 큰 글자 줄이 먼저 들어온다
        val r = parse("B3", "A-7", "B1 출구 방향", "C-2")
        assertEquals(listOf("B3", "B1"), r.floors)
        assertEquals("B3", r.floor)
        assertEquals(listOf("A-7", "C-2"), r.zones)
    }

    @Test fun ignoresNoise() {
        val r = parse("EXIT", "엘리베이터", "3번출구", "EV", "주차장 안전운행 10km")
        assertNull(r.floor)
        assertTrue(r.zones.isEmpty())
        assertTrue(r.isEmpty)
    }

    @Test fun emptyInput() {
        val r = parse()
        assertTrue(r.isEmpty)
        assertTrue(r.lines.isEmpty())
    }

    @Test fun linesKeptForDisplay() {
        val r = parse("  B2 C-17 ", "B2 C-17", "아주 긴 안내 문구는 화면에 보여 주지 않아요 정말로요")
        assertEquals(listOf("B2 C-17"), r.lines)
    }
}
