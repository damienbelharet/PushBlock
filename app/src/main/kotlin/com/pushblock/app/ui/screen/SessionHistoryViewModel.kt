package com.pushblock.app.ui.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pushblock.app.recording.SessionHistory
import com.pushblock.app.recording.SessionSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Toute lecture/écriture de fichier passe par Dispatchers.IO. */
class SessionHistoryViewModel : ViewModel() {
    private val _sessions = MutableStateFlow<List<SessionSummary>>(emptyList())
    val sessions: StateFlow<List<SessionSummary>> = _sessions.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Message ponctuel (erreur de renommage…), consommé par l'écran. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun load(dir: File) {
        viewModelScope.launch {
            _loading.value = true
            _sessions.value = withContext(Dispatchers.IO) { SessionHistory.loadAll(dir) }
            _loading.value = false
        }
    }

    fun delete(dir: File, file: File) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { file.delete() }
            load(dir)
        }
    }

    fun rename(dir: File, file: File, input: String) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { SessionHistory.rename(file, input) }
            if (result == null) _message.value = "Renommage impossible (nom invalide ou déjà utilisé)"
            load(dir)
        }
    }

    fun messageShown() { _message.value = null }
}
