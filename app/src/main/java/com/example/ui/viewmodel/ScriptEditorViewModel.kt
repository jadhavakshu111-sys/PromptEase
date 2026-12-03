package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PromptEaseRepository
import com.example.data.ai.AiScriptRequest
import com.example.data.ai.AiScriptResult
import com.example.data.ai.AiTone
import com.example.data.ai.PlaceholderScriptGeneratorRepository
import com.example.data.ai.ScriptGeneratorRepository
import com.example.data.local.ScriptEntity
import com.example.data.model.ScriptLanguage
import com.example.data.model.countWords
import com.example.data.model.formatReadTime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class SaveStatus(val label: String) {
    SAVED("Saved"),
    SAVING("Saving…"),
}

data class ScriptEditorUiState(
    val isLoading: Boolean = true,
    val scriptId: String = "",
    val title: String = "",
    val content: String = "",
    val folderId: String? = null,
    val language: String = "en",
    val wordCount: Int = 0,
    val readTimeLabel: String = "0s read",
    val saveStatus: SaveStatus = SaveStatus.SAVED,
)

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Result(val result: AiScriptResult) : AiUiState
    data class Error(val message: String) : AiUiState
}

class ScriptEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PromptEaseRepository(application)
    private val aiRepository: ScriptGeneratorRepository = PlaceholderScriptGeneratorRepository()

    private val _uiState = MutableStateFlow(ScriptEditorUiState())
    val uiState: StateFlow<ScriptEditorUiState> = _uiState.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private var currentEntity: ScriptEntity? = null
    private var autoSaveJob: Job? = null

    fun loadScript(scriptId: String) {
        if (currentEntity?.id == scriptId && !_uiState.value.isLoading) return
        viewModelScope.launch {
            val existing = repository.getScript(scriptId)
            if (existing != null) {
                currentEntity = existing
                val words = countWords(existing.content)
                _uiState.value = ScriptEditorUiState(
                    isLoading = false,
                    scriptId = existing.id,
                    title = existing.title,
                    content = existing.content,
                    folderId = existing.folderId,
                    language = existing.language,
                    wordCount = words,
                    readTimeLabel = formatReadTime(words),
                    saveStatus = SaveStatus.SAVED,
                )
            } else {
                val settings = repository.settingsFlow.first()
                val created = repository.createScript(
                    title = "Untitled Script",
                    content = "",
                    language = settings.defaultLanguage.id,
                )
                currentEntity = created
                _uiState.value = ScriptEditorUiState(
                    isLoading = false,
                    scriptId = created.id,
                    title = created.title,
                    content = created.content,
                    folderId = created.folderId,
                    language = created.language,
                    wordCount = 0,
                    readTimeLabel = "0s read",
                    saveStatus = SaveStatus.SAVED,
                )
            }
        }
    }

    fun onTitleChange(newTitle: String) {
        _uiState.value = _uiState.value.copy(title = newTitle, saveStatus = SaveStatus.SAVING)
        scheduleAutoSave()
    }

    fun onContentChange(newContent: String) {
        val words = countWords(newContent)
        _uiState.value = _uiState.value.copy(
            content = newContent,
            wordCount = words,
            readTimeLabel = formatReadTime(words),
            saveStatus = SaveStatus.SAVING,
        )
        scheduleAutoSave()
    }

    fun appendOrReplaceContent(importedText: String, replace: Boolean) {
        val current = _uiState.value.content
        val next = if (replace || current.isBlank()) importedText else "$current\n\n$importedText"
        onContentChange(next)
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(450L)
            persistNow()
        }
    }

    suspend fun persistNow() {
        val base = currentEntity ?: return
        val state = _uiState.value
        val updated = base.copy(
            title = state.title.ifBlank { "Untitled Script" },
            content = state.content,
            language = state.language,
            updatedAt = System.currentTimeMillis(),
        )
        currentEntity = updated
        repository.saveScript(updated)
        _uiState.value = _uiState.value.copy(saveStatus = SaveStatus.SAVED)
    }

    fun flushSave() {
        autoSaveJob?.cancel()
        viewModelScope.launch { persistNow() }
    }

    fun generateAiScript(
        topic: String,
        audience: String,
        tone: AiTone,
        durationMinutes: Float,
        language: ScriptLanguage,
    ) {
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                val res = aiRepository.generateScript(
                    AiScriptRequest(
                        topic = topic,
                        audience = audience,
                        tone = tone,
                        durationMinutes = durationMinutes,
                        language = language,
                    )
                )
                _aiState.value = AiUiState.Result(res)
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "Unable to generate script.")
            }
        }
    }

    fun applyAiResultToCurrentScript(result: AiScriptResult, language: ScriptLanguage) {
        val words = countWords(result.content)
        _uiState.value = _uiState.value.copy(
            title = if (_uiState.value.title == "Untitled Script" || _uiState.value.title.isBlank()) {
                result.title
            } else {
                _uiState.value.title
            },
            content = result.content,
            language = language.id,
            wordCount = words,
            readTimeLabel = formatReadTime(words),
            saveStatus = SaveStatus.SAVING,
        )
        flushSave()
    }

    fun createNewScriptFromAi(
        result: AiScriptResult,
        language: ScriptLanguage,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val created = repository.createScript(
                title = result.title,
                content = result.content,
                language = language.id,
            )
            onCreated(created.id)
        }
    }

    fun resetAiState() {
        _aiState.value = AiUiState.Idle
    }
}
