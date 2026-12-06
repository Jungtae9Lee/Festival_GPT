package com.festivalgpt.parking

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * 사진 속 글자 읽기. Google ML Kit Text Recognition v2 한국어 인식기의 **번들 모델**을 쓴다.
 * 모델이 APK 안에 있으므로 Google Play 서비스·인터넷 없이 기기 안에서만 동작한다
 * (한국어 인식기는 영문·숫자도 함께 읽는다).
 */
object SignScanner {
    /** 읽은 줄들을 글자 높이가 큰 순서로. 실패하면 null. */
    suspend fun readLines(path: String): List<String>? {
        val bmp = withContext(Dispatchers.IO) { runCatching { PhotoStore.decode(path, 1600) }.getOrNull() } ?: return null
        val recognizer = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { text ->
                        val lines = text.textBlocks.flatMap { it.lines }
                            .sortedByDescending { it.boundingBox?.height() ?: 0 }
                            .map { it.text }
                        if (cont.isActive) cont.resume(lines)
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

    /** 화면 캡처 한 장의 글자 줄(위→아래, 왼→오른 순서). 실패하면 null. */
    suspend fun readScreen(bmp: android.graphics.Bitmap): List<OcrLine>? {
        val recognizer = TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bmp, 0))
                    .addOnSuccessListener { text ->
                        val lines = text.textBlocks.flatMap { it.lines }.map { l ->
                            val b = l.boundingBox
                            OcrLine(l.text, b?.left ?: 0, b?.top ?: 0, b?.right ?: 0, b?.bottom ?: 0)
                        }.sortedWith(compareBy({ it.top / 24 }, { it.left }))
                        if (cont.isActive) cont.resume(lines)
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
}
