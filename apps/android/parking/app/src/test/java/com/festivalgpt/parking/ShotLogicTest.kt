package com.festivalgpt.parking

import org.junit.Assert.assertEquals
import org.junit.Test

class ShotLogicTest {
    @Test fun codecRoundTripKeepsTextAsReadAndNewestFirst() {
        val a = Shot(1_000L, "/a.jpg", Shot.Status.Read, "B2 C-17\n지하 2층")
        val b = Shot(3_000L, "/b.jpg", Shot.Status.NoText)
        val c = Shot(2_000L, "/c.jpg", Shot.Status.Failed)
        val back = ShotCodec.decode(ShotCodec.encode(listOf(a, b, c)))
        assertEquals(listOf(b, c, a), back)
        assertEquals("B2 C-17\n지하 2층", back.last().text)
    }

    @Test fun shotLeftReadingWhenAppDiedShowsAsFailedNotGuessed() {
        val r = Shot(5L, "/r.jpg", Shot.Status.Reading)
        val back = ShotCodec.decode(ShotCodec.encode(listOf(r))).single()
        assertEquals(Shot.Status.Failed, back.status)
        assertEquals("", back.text)
        assertEquals("글자 인식 실패", ShotFormat.notRead(back.status))
    }

    @Test fun brokenIndexGivesEmptyList() {
        assertEquals(emptyList<Shot>(), ShotCodec.decode("{not json"))
    }

    @Test fun layoutKeepsTextVerbatimInPhotoOrder() {
        // 같은 높이의 "C-17"(오른쪽)과 "B2"(왼쪽), 그 아래 작은 줄
        val lines = listOf(
            ReadLine("C-17", 400, 100, 200),
            ReadLine("B2", 100, 110, 210),
            ReadLine("지하2층 ", 120, 260, 300),
        )
        assertEquals("B2 C-17\n지하2층", SignReader.layout(lines))
    }

    @Test fun layoutDoesNotInventDigits() {
        // ML Kit가 0을 O로 읽어도 고치지 않는다.
        assertEquals("BO2 C-1O", SignReader.layout(listOf(ReadLine("BO2", 0, 0, 50), ReadLine("C-1O", 80, 5, 55))))
        assertEquals("", SignReader.layout(emptyList()))
    }
}
