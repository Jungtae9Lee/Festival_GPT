plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 가족 공유(Firebase): app/google-services.json이 있을 때만 google-services 플러그인을 켠다.
// 파일이 없으면 그대로 빌드되고 앱은 로컬 전용 모드로 동작한다(Cloud.init이 런타임에 감지).
val hasGoogleServices = file("google-services.json").exists()
if (hasGoogleServices) apply(plugin = "com.google.gms.google-services")

// 디버그 빌드를 Firebase 에뮬레이터에 붙이기: ./gradlew assembleDebug -PfirebaseEmulatorHost=10.0.2.2
val emulatorHost = (findProperty("firebaseEmulatorHost") as String?).orEmpty()

android {
    namespace = "com.festivalgpt.familymeds"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.festivalgpt.familymeds"
        minSdk = 26
        targetSdk = 36
        versionCode = 20
        versionName = "0.9.11"
        buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"$emulatorHost\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.datastore:datastore:1.3.0")
    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")

    // (round2) 화면 동작 테스트: 약 이름을 눌러도 기록되지 않고 '먹었음' 버튼만 기록하는지 (./gradlew connectedDebugAndroidTest)
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
