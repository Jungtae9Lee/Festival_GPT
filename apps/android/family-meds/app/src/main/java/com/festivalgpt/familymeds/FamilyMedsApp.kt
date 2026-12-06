package com.festivalgpt.familymeds

import android.app.Application

class FamilyMedsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // google-services.json(또는 에뮬레이터 설정)이 있으면 가족 공유를 쓸 수 있고, 없으면 로컬 전용
        Cloud.init(this)
        StoreHealth.init(this)
    }
}
