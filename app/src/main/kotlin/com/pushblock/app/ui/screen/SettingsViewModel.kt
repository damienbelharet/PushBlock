package com.pushblock.app.ui.screen

import androidx.lifecycle.ViewModel
import com.pushblock.app.settings.AppSettings
import com.pushblock.app.settings.SettingsDraft
import com.pushblock.app.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Garde le brouillon des réglages (survit aux rotations). Rien n'est appliqué tant que l'écran n'a pas confirmé. */
class SettingsViewModel : ViewModel() {
    private val draft = SettingsDraft { SettingsRepository.state.value.requested }
    private val _edited = MutableStateFlow<AppSettings?>(null)

    /** Le brouillon modifié, null s'il n'y a aucune modification. */
    val edited: StateFlow<AppSettings?> = _edited.asStateFlow()

    fun edit(f: (AppSettings) -> AppSettings) {
        draft.edit(f)
        _edited.value = draft.edited
    }

    /** Annule les modifications (ou les abandonne) : le brouillon redevient l'état actuel. */
    fun reset() {
        draft.reset()
        _edited.value = null
    }
}
