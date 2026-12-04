package com.festivalgpt.lunchroulette

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.menuDataStore: DataStore<Preferences> by preferencesDataStore(name = "menus")

/** 메뉴 목록을 DataStore에 줄바꿈으로 구분해 저장한다(순서 유지). */
class MenuRepository(context: Context) {
    private val store = context.applicationContext.menuDataStore

    /** 저장된 적이 없으면 기본 메뉴를, 사용자가 모두 지웠다면 빈 목록을 돌려준다. */
    val menus: Flow<List<String>> = store.data.map(::decode)

    /** 저장된 최신 목록을 기준으로 원자적으로 변경한다(빠른 연속 입력에도 유실 없음). */
    suspend fun update(transform: (List<String>) -> List<String>) {
        store.edit { prefs -> prefs[KEY_MENUS] = transform(decode(prefs)).joinToString(SEPARATOR) }
    }

    private fun decode(prefs: Preferences): List<String> {
        val raw = prefs[KEY_MENUS] ?: return DEFAULT_MENUS
        return if (raw.isEmpty()) emptyList() else raw.split(SEPARATOR)
    }

    companion object {
        private val KEY_MENUS = stringPreferencesKey("menu_list")
        private const val SEPARATOR = "\n"

        const val MAX_MENUS = 20
        const val MAX_NAME_LENGTH = 12

        val DEFAULT_MENUS = listOf(
            "김치찌개", "짜장면", "돈까스", "비빔밥",
            "초밥", "떡볶이", "제육볶음", "쌀국수",
        )
    }
}
