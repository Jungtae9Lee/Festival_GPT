package com.festivalgpt.parking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 주인이 보낸 아우어티 화성캠퍼스 캡처 두 장(1248×1972)에 실제로 있는 글자와 대략의 위치를 옮겨 적은 줄로 시험한다.
 * 실제 ML Kit 인식 결과는 androidTest의 OurtScreenOcrTest에서 같은 이미지로 확인한다.
 */
class OurtParserTest {
    private fun l(t: String, x0: Int, y0: Int, x1: Int, y1: Int) = OcrLine(t, x0, y0, x1, y1)

    private val chrome = listOf(
        l("11:13", 30, 38, 140, 80), l("OUR T", 45, 165, 255, 215),
        l("전체", 48, 295, 152, 345), l("화성캠퍼스", 348, 300, 615, 358),
        l("홈", 138, 1780, 175, 1820), l("차량정보", 392, 1780, 545, 1820),
        l("고객센터", 705, 1780, 856, 1820), l("마이메뉴", 1016, 1780, 1168, 1820),
    )

    /** image-…-0.jpg: H3(전체) + H1-A(머리줄만, 합계는 새로고침에 가림) */
    private val shot1 = chrome + listOf(
        l("H3 주차빌딩", 172, 495, 520, 560), l("지난주 만차시간 08:08", 172, 590, 660, 640), l("2101", 965, 525, 1198, 605),
        l("옥상", 60, 765, 178, 825), l("준비중", 1010, 765, 1190, 825),
        l("2F", 60, 880, 132, 938), l("438", 1073, 880, 1190, 938),
        l("1F", 60, 992, 132, 1050), l("797", 1075, 992, 1190, 1050),
        l("B1", 60, 1105, 138, 1162), l("529", 1075, 1105, 1190, 1162),
        l("B2", 60, 1217, 138, 1275), l("337", 1075, 1217, 1190, 1275),
        l("H1-A 주차빌딩", 172, 1433, 595, 1497), l("지난주 만차시간 09:24", 172, 1528, 660, 1578),
        l("1", 970, 1462, 1010, 1540), l("새로고침", 1012, 1545, 1195, 1590),
    )

    /** image-…-1.jpg: H1-B(전체) + DSR(합계 가림, B1 줄은 아래 메뉴에 잘림) */
    private val shot2 = chrome + listOf(
        l("H1-B 주차빌딩", 172, 460, 597, 523), l("지난주 만차시간 09:13", 172, 555, 660, 605), l("2243", 965, 490, 1200, 570),
        l("1F", 60, 730, 132, 790), l("145", 1077, 730, 1190, 790),
        l("2F", 60, 843, 132, 903), l("482", 1073, 843, 1190, 903),
        l("3F", 60, 955, 132, 1015), l("533", 1075, 955, 1190, 1015),
        l("4F", 60, 1067, 132, 1127), l("515", 1075, 1067, 1190, 1127),
        l("5F", 60, 1180, 132, 1240), l("568", 1075, 1180, 1190, 1240),
        l("DSR 주차장", 172, 1400, 505, 1460), l("지난주 만차시간 06:22", 172, 1495, 660, 1545),
        l("새로고침", 1012, 1510, 1195, 1555),
        l("B1", 60, 1665, 130, 1680), l("251", 1075, 1665, 1190, 1680),
    )

    @Test fun h3_allFloors_andSumMatches() {
        val r = OurtParser.parse(shot1)
        val h3 = r.buildings.first { it.name == "H3 주차빌딩" }
        assertEquals(2101, h3.total)
        assertEquals(listOf("옥상", "2F", "1F", "B1", "B2"), h3.floors.map { it.floor })
        assertEquals(ValueState.Preparing, h3.floors[0].state)
        assertEquals(listOf(null, 438, 797, 529, 337), h3.floors.map { it.count })
        assertEquals(true, h3.sumMatches)
    }

    @Test fun h1a_totalCoveredByRefresh_isUnreadable_notOne() {
        val h1a = OurtParser.parse(shot1).buildings.first { it.name == "H1-A 주차빌딩" }
        assertEquals(ValueState.Unreadable, h1a.totalState)
        assertNull(h1a.total)
        assertTrue(h1a.floors.isEmpty())
    }

    @Test fun h1b_floorsAndTotal() {
        val r = OurtParser.parse(shot2)
        val h1b = r.buildings.first { it.name == "H1-B 주차빌딩" }
        assertEquals(2243, h1b.total)
        assertEquals(listOf("1F" to 145, "2F" to 482, "3F" to 533, "4F" to 515, "5F" to 568), h1b.floors.map { it.floor to it.count })
        assertEquals(true, h1b.sumMatches)
    }

    @Test fun dsr_cutRow_andCoveredTotal_areUnreadable() {
        val dsr = OurtParser.parse(shot2).buildings.first { it.name == "DSR 주차장" }
        assertEquals(ValueState.Unreadable, dsr.totalState)
        assertTrue(dsr.floors.all { it.state == ValueState.Unreadable })
    }

    @Test fun alerts_onlyForWatchedFloorsAtOrBelowThreshold() {
        val b = OurtParser.parse(shot2).buildings
        // 실제 화면 값은 모두 100 초과 → 알림 없음
        assertTrue(OurtParser.lowSpots(b, listOf(WatchTarget("H1-B 주차빌딩"))).isEmpty())
        // 기준을 올리면 1F(145)만
        assertEquals(listOf(LowSpot("H1-B 주차빌딩", "1F", 145, 150)), OurtParser.lowSpots(b, listOf(WatchTarget("H1-B", threshold = 150))))
        // 층 지정: 1F를 빼면 알림 없음
        assertTrue(OurtParser.lowSpots(b, listOf(WatchTarget("h1b 주차빌딩", floors = listOf("2F", "3F"), threshold = 150))).isEmpty())
        // 다른 건물 이름은 섞이지 않음
        assertTrue(OurtParser.lowSpots(b, listOf(WatchTarget("H1-A 주차빌딩", threshold = 9999))).isEmpty())
    }

    @Test fun total_comparedOnlyWhenOptedIn() {
        val b = OurtParser.parse(shot2).buildings
        assertTrue(OurtParser.lowSpots(b, listOf(WatchTarget("H1-B 주차빌딩", floors = listOf("옥상"), threshold = 3000))).isEmpty())
        assertEquals(
            listOf(LowSpot("H1-B 주차빌딩", "합계", 2243, 3000)),
            OurtParser.lowSpots(b, listOf(WatchTarget("H1-B 주차빌딩", floors = listOf("옥상"), threshold = 3000, includeTotal = true))),
        )
    }

    @Test fun preparing_neverAlerts() {
        val b = OurtParser.parse(shot1).buildings
        val low = OurtParser.lowSpots(b, listOf(WatchTarget("H3 주차빌딩", threshold = 99_999)))
        assertTrue(low.none { it.floor == "옥상" })
        assertEquals(4, low.size)
    }

    @Test fun headerNames_toleratesRealOcrMisreads() {
        // 실제 ML Kit가 주인 캡처에서 읽은 그대로
        assertEquals("H3 주차빌딩", OurtParser.headerName("H3 주차발빌딩"))
        assertEquals("H1-A 주차빌딩", OurtParser.headerName("H1-A주차빌딩"))
        assertEquals("H1-B 주차빌딩", OurtParser.headerName("H1-B 주차빌딩"))
        assertEquals("DSR 주차장", OurtParser.headerName("DSR 주치장"))
        assertNull(OurtParser.headerName("지난주 만차시간 08:08"))
        assertNull(OurtParser.headerName("화성캠퍼스"))
        assertNull(OurtParser.headerName("OUR T"))
        assertNull(OurtParser.headerName("B1"))
    }

    @Test fun floorKeys() {
        assertEquals("1F", OurtParser.floorKey("1F"))
        assertEquals("1F", OurtParser.floorKey("1 층"))
        assertEquals("B2", OurtParser.floorKey("b2"))
        assertEquals("B1", OurtParser.floorKey("지하1층"))
        assertEquals("옥상", OurtParser.floorKey("옥상"))
        assertNull(OurtParser.floorKey("438"))
        assertNull(OurtParser.floorKey("H3 주차빌딩"))
    }

    @Test fun unreadableValueText_isNotACount() {
        val lines = chrome + listOf(
            l("H1-B 주차빌딩", 172, 460, 597, 523), l("2243", 965, 490, 1200, 570),
            l("1F", 60, 730, 132, 790), l("I4S", 1077, 730, 1190, 790),
            l("2F", 60, 843, 132, 903),
        )
        val f = OurtParser.parse(lines).buildings.single().floors
        assertEquals(ValueState.Unreadable, f[0].state)
        assertEquals(ValueState.Unreadable, f[1].state)
        assertTrue(OurtParser.lowSpots(OurtParser.parse(lines).buildings, listOf(WatchTarget("H1-B", threshold = 99_999))).isEmpty())
    }

    @Test fun codecRoundTrip() {
        val b = OurtParser.parse(shot2).buildings
        val c = SpotCheck(1L, SpotCheck.Status.Read, b, OurtParser.lowSpots(b, listOf(WatchTarget("H1-B", threshold = 150))), listOf("H3"), 1, 30)
        assertEquals(c, SpotCodec.decodeCheck(SpotCodec.encodeCheck(c)))
        val t = listOf(WatchTarget("H1-B 주차빌딩", listOf("1F", "B1"), 80, true))
        assertEquals(t, SpotCodec.decodeTargets(SpotCodec.encodeTargets(t)))
    }
}
