plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    // google-services.json이 있을 때만 app 모듈에서 적용한다(app/build.gradle.kts)
    id("com.google.gms.google-services") version "4.6.0" apply false
}
