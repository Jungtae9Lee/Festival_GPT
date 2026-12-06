package com.festivalgpt.parking

import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 주인이 보낸 아우어티 화성캠퍼스 캡처 두 장을 기기 안 ML Kit(앱과 같은 인식기)로 읽고 파서에 넣는다.
 * 읽은 줄은 logcat 태그 OurtOcr로 남긴다.
 */
@RunWith(AndroidJUnit4::class)
class OurtScreenOcrTest {
    private fun read(name: String): OurtParser.Result {
        val ctx = InstrumentationRegistry.getInstrumentation().context
        val bmp = ctx.assets.open("ourt/$name").use { BitmapFactory.decodeStream(it) }
        val lines = runBlocking { SignScanner.readScreen(bmp) }
        assertNotNull(lines)
        lines!!.forEach { Log.i("OurtOcr", "$name | ${it.text} | ${it.left},${it.top},${it.right},${it.bottom}") }
        val r = OurtParser.parse(lines)
        r.buildings.forEach { b ->
            Log.i("OurtOcr", "$name => ${b.name} total=${b.totalState}/${b.total} (${b.totalNote}) sum=${b.sumMatches}")
            b.floors.forEach { f -> Log.i("OurtOcr", "$name =>   ${f.floor} ${f.state} ${f.count} raw='${f.raw}' ${f.note}") }
        }
        return r
    }

    @Test fun h3_and_h1a() {
        val r = read("h3_h1a.jpg")
        val h3 = r.buildings.first { OurtParser.sameBuilding(it.name, "H3 주차빌딩") }
        assertEquals(2101, h3.total)
        assertEquals(mapOf("옥상" to null, "2F" to 438, "1F" to 797, "B1" to 529, "B2" to 337), h3.floors.associate { it.floor to it.count })
        assertEquals(ValueState.Preparing, h3.floors.first { it.floor == "옥상" }.state)
        val h1a = r.buildings.first { OurtParser.sameBuilding(it.name, "H1-A 주차빌딩") }
        assertNotEquals(ValueState.Count, h1a.totalState)
    }

    @Test fun h1b_and_dsr() {
        val r = read("h1b_dsr.jpg")
        val h1b = r.buildings.first { OurtParser.sameBuilding(it.name, "H1-B 주차빌딩") }
        assertEquals(2243, h1b.total)
        assertEquals(listOf("1F" to 145, "2F" to 482, "3F" to 533, "4F" to 515, "5F" to 568), h1b.floors.map { it.floor to it.count })
        assertEquals(true, h1b.sumMatches)
        r.buildings.firstOrNull { OurtParser.sameBuilding(it.name, "DSR 주차장") }?.let { dsr ->
            assertNotEquals(ValueState.Count, dsr.totalState)
            assertTrue(dsr.floors.none { it.state == ValueState.Count })
        }
        assertEquals(listOf(LowSpot("H1-B 주차빌딩", "1F", 145, 150)), OurtParser.lowSpots(r.buildings, listOf(WatchTarget("H1-B 주차빌딩", threshold = 150))))
        assertTrue(OurtParser.lowSpots(r.buildings, listOf(WatchTarget("H1-B 주차빌딩"))).isEmpty())
    }
}
