package com.festivalgpt.parking

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** 셔터 뒤와 같은 경로(앱 폴더의 JPEG → SignReader.read)로 실제 ML Kit 번들 모델을 돌린다. */
@RunWith(AndroidJUnit4::class)
class SignReaderOcrTest {
    private fun copy(name: String): String {
        val inst = InstrumentationRegistry.getInstrumentation()
        val out = File(inst.targetContext.cacheDir, name)
        inst.context.assets.open(name).use { i -> out.outputStream().use { i.copyTo(it) } }
        return out.absolutePath
    }

    @Test fun pillarSign() = runBlocking {
        val text = SignReader.read(copy("pillar_b2_c17.jpg"))
        android.util.Log.i("SignReaderOcrTest", "pillar=[$text]")
        assertNotNull(text)
        assertTrue(text!!, text.contains("B2"))
        assertTrue(text, text.contains("17"))
    }

    @Test fun wallSign() = runBlocking {
        val text = SignReader.read(copy("wall_jiha2_c17.jpg"))
        android.util.Log.i("SignReaderOcrTest", "wall=[$text]")
        assertNotNull(text)
        assertTrue(text!!, text.contains("17"))
    }

    @Test fun noTextGivesEmptyNotGuess() = runBlocking {
        val text = SignReader.read(copy("no_text.jpg"))
        android.util.Log.i("SignReaderOcrTest", "none=[$text]")
        assertEquals("", text)
    }

    @Test fun missingFileIsFailure() = runBlocking {
        assertEquals(null, SignReader.read("/nonexistent.jpg"))
    }
}
