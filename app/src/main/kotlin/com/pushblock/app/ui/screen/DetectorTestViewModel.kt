package com.pushblock.app.ui.screen

import androidx.lifecycle.ViewModel
import com.pushblock.app.pushup.DetectorSnapshot
import com.pushblock.app.pushup.FrontConfig
import com.pushblock.app.pushup.PushUpConfig
import com.pushblock.app.pushup.PushUpDetector
import com.pushblock.app.pushup.ViewMode
import com.pushblock.app.recording.SessionRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** Fichier de la session en cours d'enregistrement (null si aucune) ; masqué dans l'Historique. */
object ActiveRecording {
    @Volatile
    var file: File? = null
}

/** Survit aux rotations d'écran : le compteur et les réglages ne sont pas perdus. */
class DetectorTestViewModel : ViewModel() {
    val detector = PushUpDetector(PushUpConfig(), FrontConfig())

    private val _config = MutableStateFlow(PushUpConfig())
    val config: StateFlow<PushUpConfig> = _config.asStateFlow()

    private val _frontConfig = MutableStateFlow(FrontConfig())
    val frontConfig: StateFlow<FrontConfig> = _frontConfig.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.PROFILE)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    private val _snapshot = MutableStateFlow<DetectorSnapshot?>(null)
    val snapshot: StateFlow<DetectorSnapshot?> = _snapshot.asStateFlow()

    private val _useFront = MutableStateFlow(true)
    val useFront: StateFlow<Boolean> = _useFront.asStateFlow()

    @Volatile
    private var recorder: SessionRecorder? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    /** Fichier terminé, en attente de la saisie du nombre réel de pompes (dialogue). */
    private val _pendingNote = MutableStateFlow<File?>(null)
    val pendingNote: StateFlow<File?> = _pendingNote.asStateFlow()

    /** Dernier fichier enregistré (partageable), null si aucun. */
    private val _lastRecording = MutableStateFlow<File?>(null)
    val lastRecording: StateFlow<File?> = _lastRecording.asStateFlow()

    fun onSnapshot(snapshot: DetectorSnapshot) {
        recorder?.record(snapshot)
        _snapshot.value = snapshot
    }

    fun startRecording(sessionsDir: File) {
        if (recorder != null) return
        val tag = if (_viewMode.value == ViewMode.FRONT) "FACE" else "PROFIL"
        val file = SessionRecorder.newSessionFile(sessionsDir, tag)
        recorder = SessionRecorder(file.bufferedWriter())
        _lastRecording.value = file
        ActiveRecording.file = file
        _isRecording.value = true
    }

    /** Ferme le CSV puis demande le nombre réel de pompes (voir [finishRecording]). */
    fun stopRecording() {
        recorder?.close()
        recorder = null
        ActiveRecording.file = null
        _isRecording.value = false
        _lastRecording.value?.let { _pendingNote.value = it }
    }

    /** [note] : nombre réel de pompes (texte libre, peut être vide) ajouté au nom du fichier. */
    fun finishRecording(note: String) {
        val file = _pendingNote.value ?: return
        _lastRecording.value = SessionRecorder.withRealCount(file, note)
        _pendingNote.value = null
    }

    override fun onCleared() {
        recorder?.close()
        recorder = null
        ActiveRecording.file = null
    }

    fun updateConfig(config: PushUpConfig) {
        _config.value = config
        detector.updateConfig(config)
    }

    fun updateFrontConfig(config: FrontConfig) {
        _frontConfig.value = config
        detector.updateFrontConfig(config)
    }

    fun setViewMode(mode: ViewMode) {
        if (mode == _viewMode.value) return
        _viewMode.value = mode
        detector.setViewMode(mode)
        _snapshot.value = null
    }

    fun recalibrate() = detector.recalibrate()

    fun resetCounter() {
        detector.reset()
        _snapshot.value = null
    }

    fun toggleCamera() {
        _useFront.value = !_useFront.value
        resetCounter()
    }
}
