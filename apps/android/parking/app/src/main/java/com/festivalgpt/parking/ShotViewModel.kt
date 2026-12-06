package com.festivalgpt.parking

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Camera : Screen
    data object History : Screen
    data class Detail(val takenAt: Long) : Screen
}

class ShotViewModel(app: Application) : AndroidViewModel(app) {
    val repo = ShotRepository(app)
    val shots = repo.shots

    var screen by mutableStateOf<Screen>(Screen.Camera)
        private set

    /** 이번에 셔터로 찍은 기록(카메라 화면 아래 결과 카드). */
    var latest by mutableStateOf<Long?>(null)
        private set

    /** 셔터를 누른 뒤 사진 파일이 저장될 때까지 true(그동안 셔터를 다시 받지 않음). */
    var capturing by mutableStateOf(false)
        private set

    var message by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch { repo.load() }
    }

    fun go(s: Screen) { screen = s }

    fun back(): Boolean = when (val s = screen) {
        Screen.Camera -> false
        Screen.History -> { screen = Screen.Camera; true }
        is Screen.Detail -> { screen = Screen.History; true }
    }

    fun dismissLatest() { latest = null }

    /**
     * 셔터. 누른 시각을 먼저 기록하고 사진 한 장을 앱 폴더에 저장한 뒤, 그 사진만 기기 안에서 읽는다.
     * 미리보기 프레임은 읽지 않는다.
     */
    fun shoot(capture: ImageCapture) {
        if (capturing) return
        val takenAt = System.currentTimeMillis()
        val file = repo.newPhotoFile(takenAt)
        capturing = true
        val ctx = getApplication<Application>()
        capture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(ctx),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    capturing = false
                    viewModelScope.launch { process(Shot(takenAt, file.absolutePath, Shot.Status.Reading)) }
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    file.delete()
                    message = "사진을 저장하지 못했어요. 다시 눌러 주세요."
                }
            },
        )
    }

    private suspend fun process(shot: Shot) {
        repo.upsert(shot)
        latest = shot.takenAt
        PhotoStore.shrinkInPlace(java.io.File(shot.photo))
        val text = SignReader.read(shot.photo)
        repo.upsert(
            when {
                text == null -> shot.copy(status = Shot.Status.Failed)
                text.isBlank() -> shot.copy(status = Shot.Status.NoText)
                else -> shot.copy(status = Shot.Status.Read, text = text)
            }
        )
    }

    fun delete(shot: Shot) {
        viewModelScope.launch {
            repo.remove(shot)
            if (latest == shot.takenAt) latest = null
            screen = Screen.History
        }
    }
}

/** 아우어티(com.ourt.ourt_app) 앱을 여는 것만 한다. 그 앱의 화면·서버에는 접근하지 않는다. */
object OurtLauncher {
    const val PACKAGE = "com.ourt.ourt_app"

    fun open(context: Context): Boolean {
        val i = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
        return runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }
}

fun appVersion(context: Context): String =
    runCatching { "v" + context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrDefault("")
