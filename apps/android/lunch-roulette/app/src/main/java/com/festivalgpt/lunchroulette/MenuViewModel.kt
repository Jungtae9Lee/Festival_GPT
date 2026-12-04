package com.festivalgpt.lunchroulette

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AddResult {
    data object Ok : AddResult
    data object Blank : AddResult
    data object Duplicate : AddResult
    data object Full : AddResult
}

class MenuViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MenuRepository(app)

    /** null = 아직 DataStore에서 읽는 중. */
    val menus: StateFlow<List<String>?> =
        repo.menus.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun add(name: String): AddResult {
        val current = menus.value ?: return AddResult.Blank
        val trimmed = name.trim().replace("\n", " ").take(MenuRepository.MAX_NAME_LENGTH)
        return when {
            trimmed.isEmpty() -> AddResult.Blank
            trimmed in current -> AddResult.Duplicate
            current.size >= MenuRepository.MAX_MENUS -> AddResult.Full
            else -> {
                viewModelScope.launch {
                    repo.update { list ->
                        if (trimmed in list || list.size >= MenuRepository.MAX_MENUS) list else list + trimmed
                    }
                }
                AddResult.Ok
            }
        }
    }

    fun remove(name: String) {
        viewModelScope.launch { repo.update { it - name } }
    }

    fun resetToDefault() {
        viewModelScope.launch { repo.update { MenuRepository.DEFAULT_MENUS } }
    }
}
