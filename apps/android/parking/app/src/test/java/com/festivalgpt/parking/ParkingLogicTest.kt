package com.festivalgpt.parking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParkingLogicTest {
    private val min = 60_000L
    private val hour = 60 * min

    @Test fun stepFloorCrossesGround() {
        assertEquals("1F", ParkingLogic.stepFloor("B1", up = true))
        assertEquals("B1", ParkingLogic.stepFloor("1F", up = false))
        assertEquals("B5", ParkingLogic.stepFloor("B4", up = false))
        assertEquals("B9", ParkingLogic.stepFloor("B9", up = false))
        assertEquals("1F", ParkingLogic.stepFloor("", up = true))
        assertEquals("B1", ParkingLogic.stepFloor("야외", up = false))
    }

    @Test fun zoneFormatting() {
        assertEquals("C-17", ParkingLogic.zoneOf("C", "17"))
        assertEquals("C", ParkingLogic.zoneOf("C", ""))
        assertEquals("17", ParkingLogic.zoneOf("", "17"))
        assertEquals("", ParkingLogic.zoneOf("", ""))
    }

    @Test fun digitInput() {
        assertEquals("1", ParkingLogic.appendDigit("", '1'))
        assertEquals("5", ParkingLogic.appendDigit("0", '5'))
        assertEquals("1234", ParkingLogic.appendDigit("1234", '5'))
        assertEquals("12", ParkingLogic.appendDigit("12", 'x'))
    }

    @Test fun clockAndDuration() {
        assertEquals("0:00:00", ParkingLogic.clock(-5))
        assertEquals("1:05:09", ParkingLogic.clock(hour + 5 * min + 9_000))
        assertEquals("1분 미만", ParkingLogic.duration(30_000))
        assertEquals("12분", ParkingLogic.duration(12 * min))
        assertEquals("2시간", ParkingLogic.duration(2 * hour))
        assertEquals("2시간 5분", ParkingLogic.duration(2 * hour + 5 * min))
        assertEquals("1일 3시간", ParkingLogic.duration(27 * hour))
    }

    @Test fun feeNotSetIsNull() {
        assertNull(ParkingLogic.estimateFee(FeeRule(), 3 * hour))
    }

    @Test fun feeBaseAndUnits() {
        val rule = FeeRule(baseMinutes = 30, baseWon = 2000, unitMinutes = 10, unitWon = 500)
        assertEquals(0, ParkingLogic.estimateFee(rule, 0))
        assertEquals(2000, ParkingLogic.estimateFee(rule, 1 * min))
        assertEquals(2000, ParkingLogic.estimateFee(rule, 30 * min))
        assertEquals(2500, ParkingLogic.estimateFee(rule, 31 * min))
        assertEquals(2500, ParkingLogic.estimateFee(rule, 40 * min))
        assertEquals(2000 + 9 * 500, ParkingLogic.estimateFee(rule, 2 * hour))
    }

    @Test fun feeDailyMax() {
        val rule = FeeRule(baseMinutes = 30, baseWon = 2000, unitMinutes = 10, unitWon = 500, dailyMaxWon = 20000)
        assertEquals(20000, ParkingLogic.estimateFee(rule, 10 * hour))
        assertEquals(20000 + 2000, ParkingLogic.estimateFee(rule, 24 * hour + 10 * min))
    }

    @Test fun frequentFloorsOrder() {
        val h = listOf(
            ParkingSession(parkedAt = 1, floor = "B2"),
            ParkingSession(parkedAt = 2, floor = "B3"),
            ParkingSession(parkedAt = 3, floor = "B2"),
            ParkingSession(parkedAt = 4, floor = "1F"),
            ParkingSession(parkedAt = 5, floor = ""),
        )
        assertEquals(listOf("B2", "1F", "B3"), ParkingLogic.frequentFloors(h))
    }

    @Test fun placeLabel() {
        assertEquals("B2 · C-17", ParkingSession(1, floor = "B2", zone = "C-17").placeLabel)
        assertEquals("층·구역 없음", ParkingSession(1).placeLabel)
    }

    @Test fun codecRoundTrip() {
        val s = ParkingSession(
            parkedAt = 1_733_380_000_000, floor = "B2", zone = "C-17", memo = "엘리베이터 옆",
            photoPath = "/data/p.jpg", lat = 37.5665, lng = 126.978, accuracyM = 8f, endedAt = 1_733_390_000_000,
        )
        assertEquals(s, ParkingCodec.decode(ParkingCodec.encode(s)))
        val plain = ParkingSession(parkedAt = 5)
        assertEquals(listOf(s, plain), ParkingCodec.decodeList(ParkingCodec.encodeList(listOf(s, plain))))
        assertNull(ParkingCodec.decode("not json"))
        assertEquals(emptyList<ParkingSession>(), ParkingCodec.decodeList(""))
    }
}
