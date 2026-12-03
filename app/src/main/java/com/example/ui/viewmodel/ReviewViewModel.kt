package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.MediaProcessor
import com.example.data.PromptEaseRepository
import com.example.data.local.RecordingEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File

data class ReviewUiState(
    val isLoading: Boolean = true,
    val recording: RecordingEntity? = null,
    val retakeMarkersMs: List<Long> = emptyList(),
    val isProcessing: Boolean = false,
    val processingLabel: String = "",
    val processingProgress: Float = 0f,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

class ReviewViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PromptEaseRepository(application)
    private val mediaProcessor = MediaProcessor(application)

    private val _uiState = MutableStateFlow(ReviewUiState())
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    fun loadRecording(recordingId: String) {
        viewModelScope.launch {
            val entity = repository.getRecording(recordingId)
            val markers = parseMarkers(entity?.retakeMarkersJson)
            _uiState.value = ReviewUiState(
                isLoading = false,
                recording = entity,
                retakeMarkersMs = markers,
            )
        }
    }

    private fun parseMarkers(json: String?): List<Long> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { arr.getLong(it) }
        }.getOrDefault(emptyList())
    }

    fun toggleCleanedAudio(useCleaned: Boolean) {
        val rec = _uiState.value.recording ?: return
        if (rec.cleanedFilePath == null) return
        val updated = rec.copy(isUsingCleanedAudio = useCleaned)
        _uiState.value = _uiState.value.copy(recording = updated)
        viewModelScope.launch { repository.updateRecording(updated) }
    }

    fun removeBackgroundNoise() {
        val rec = _uiState.value.recording ?: return
        if (_uiState.value.isProcessing) return
        val inputFile = File(rec.filePath)
        val outFile = repository.createRecordingOutputFile("mp4")

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isProcessing = true,
                processingLabel = "Removing background noise…",
                processingProgress = 0.05f,
                errorMessage = null,
                statusMessage = null,
            )
            val result = mediaProcessor.cleanBackgroundNoise(
                inputFile = inputFile,
                outputFile = outFile,
                onProgress = { p ->
                    _uiState.value = _uiState.value.copy(processingProgress = p)
                },
            )
            result.onSuccess { cleaned ->
                val updated = rec.copy(
                    cleanedFilePath = cleaned.absolutePath,
                    isUsingCleanedAudio = true,
                )
                repository.updateRecording(updated)
                val refreshed = repository.getRecording(rec.id) ?: updated
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    recording = refreshed,
                    statusMessage = "Audio cleaned! Switch between Original and Cleaned to compare.",
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    errorMessage = err.localizedMessage ?: "Audio cleanup could not run on this device.",
                )
            }
        }
    }

    fun applyTrim(startMs: Long, endMs: Long) {
        val rec = _uiState.value.recording ?: return
        if (_uiState.value.isProcessing) return
        val activePath = if (rec.isUsingCleanedAudio && rec.cleanedFilePath != null) {
            rec.cleanedFilePath
        } else {
            rec.filePath
        }
        val inputFile = File(activePath)
        val outFile = repository.createRecordingOutputFile("mp4")

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isProcessing = true,
                processingLabel = "Trimming video…",
                processingProgress = 0.05f,
                errorMessage = null,
                statusMessage = null,
            )
            val result = mediaProcessor.trimVideo(
                inputFile = inputFile,
                outputFile = outFile,
                startMs = startMs,
                endMs = endMs,
                onProgress = { p ->
                    _uiState.value = _uiState.value.copy(processingProgress = p)
                },
            )
            result.onSuccess { trimmed ->
                val updated = rec.copy(
                    filePath = trimmed.absolutePath,
                    cleanedFilePath = null,
                    isUsingCleanedAudio = false,
                    retakeMarkersJson = "[]",
                )
                repository.updateRecording(updated)
                val refreshed = repository.getRecording(rec.id) ?: updated
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    recording = refreshed,
                    retakeMarkersMs = emptyList(),
                    statusMessage = "Trim applied.",
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    errorMessage = err.localizedMessage ?: "Trimming failed on this device.",
                )
            }
        }
    }

    fun autoCutRetakes() {
        val rec = _uiState.value.recording ?: return
        if (_uiState.value.isProcessing) return
        val markers = _uiState.value.retakeMarkersMs
        val activePath = if (rec.isUsingCleanedAudio && rec.cleanedFilePath != null) {
            rec.cleanedFilePath
        } else {
            rec.filePath
        }
        val inputFile = File(activePath)
        val outFile = repository.createRecordingOutputFile("mp4")

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isProcessing = true,
                processingLabel = "Auto-cutting retakes…",
                processingProgress = 0.05f,
                errorMessage = null,
                statusMessage = null,
            )
            val result = mediaProcessor.autoCutRetakes(
                inputFile = inputFile,
                outputFile = outFile,
                retakeMarkersMs = markers,
                totalDurationMs = rec.durationMs,
                onProgress = { p ->
                    _uiState.value = _uiState.value.copy(processingProgress = p)
                },
            )
            result.onSuccess { cutFile ->
                val updated = rec.copy(
                    filePath = cutFile.absolutePath,
                    cleanedFilePath = null,
                    isUsingCleanedAudio = false,
                    retakeMarkersJson = "[]",
                )
                repository.updateRecording(updated)
                val refreshed = repository.getRecording(rec.id) ?: updated
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    recording = refreshed,
                    retakeMarkersMs = emptyList(),
                    statusMessage = "Retake mistakes removed!",
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isProcessing = false,
                    errorMessage = err.localizedMessage
                        ?: "Auto-cut retakes could not run on this device.",
                )
            }
        }
    }

    fun discardRecording(onDiscarded: () -> Unit) {
        val rec = _uiState.value.recording ?: run {
            onDiscarded()
            return
        }
        viewModelScope.launch {
            repository.discardTempRecording(rec)
            onDiscarded()
        }
    }

    fun saveAndFinish(onSaved: () -> Unit) {
        val rec = _uiState.value.recording ?: run {
            onSaved()
            return
        }
        viewModelScope.launch {
            repository.updateRecording(rec)
            onSaved()
        }
    }
}
