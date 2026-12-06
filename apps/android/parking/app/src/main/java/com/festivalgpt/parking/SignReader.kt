package com.festivalgpt.parking

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** 인식된 한 줄과 사진 속 위치. */
data class ReadLine(val text: String, val left: Int, val top: Int, val bottom: Int) {
    val centerY: Int get() = (top + bottom) / 2
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

/**
 * 셔터로 찍은 사진 한 장의 글자를 읽는다. Google ML Kit Text Recognition v2 한국어 **번들 모델**
 * (APK 안, Play 서비스·인터넷 없이 기기 안에서만). 한국어 인식기는 영문·숫자도 읽는다.
 *
 * 읽은 글자는 고치거나 층·번호로 바꾸지 않는다. 사진에 보이는 배치대로(위→아래 줄, 같은 높이는 왼→오른)
 * 이어 붙이기만 한다.
 */
object SignReader {
    /** 읽은 글자. 글자가 없으면 "", 사진을 못 열었거나 인식기가 실패하면 null. */
    suspend fun read(path: String): String? {
        val bmp = withContext(Dispatchers.IO) { runCatching { PhotoStore.decode(path, 1600) }.getOrNull() } ?: return null
        val recognizer = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { text ->
                        val lines = text.textBlocks.flatMap { it.lines }.map { l ->
                            val b = l.boundingBox
                            ReadLine(l.text, b?.left ?: 0, b?.top ?: 0, b?.bottom ?: 0)
                        }
                        if (cont.isActive) cont.resume(layout(lines))
                    }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            recognizer.close()
        }
    }

    /**
     * 줄들을 사진 속 배치대로 이어 붙인다. 세로 중심이 낮은 줄 높이의 절반 안에 있으면 같은 줄로 보고
     * 왼쪽부터 공백 하나로, 줄 사이는 줄바꿈으로. 글자 자체는 앞뒤 공백만 다듬는다.
     */
    fun layout(lines: List<ReadLine>): String {
        val rows = mutableListOf<MutableList<ReadLine>>()
        for (l in lines.filter { it.text.isNotBlank() }.sortedBy { it.centerY }) {
            val row = rows.lastOrNull()
            val ref = row?.minByOrNull { it.height }
            if (row != null && ref != null && kotlin.math.abs(l.centerY - row.map { it.centerY }.average()) <= minOf(ref.height, l.height) / 2.0) {
                row += l
            } else {
                rows += mutableListOf(l)
            }
        }
        return rows.joinToString("\n") { r -> r.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
    }
}
