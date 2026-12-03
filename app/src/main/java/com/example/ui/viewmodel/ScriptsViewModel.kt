package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PromptEaseRepository
import com.example.data.local.FolderEntity
import com.example.data.local.ScriptEntity
import com.example.data.model.PromptEaseSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface FolderFilter {
    data object All : FolderFilter
    data object Unfiled : FolderFilter
    data class Folder(val folderId: String) : FolderFilter
}

data class ScriptsUiState(
    val searchQuery: String = "",
    val selectedFilter: FolderFilter = FolderFilter.All,
    val folders: List<FolderEntity> = emptyList(),
    val scripts: List<ScriptEntity> = emptyList(),
    val totalScriptCount: Int = 0,
    val defaultLanguageId: String = "en",
)

class ScriptsViewModel(application: Application) : AndroidViewModel(application) {
    val repository = PromptEaseRepository(application)

    private val searchQuery = MutableStateFlow("")
    private val selectedFilter = MutableStateFlow<FolderFilter>(FolderFilter.All)

    val uiState: StateFlow<ScriptsUiState> = combine(
        searchQuery,
        selectedFilter,
        repository.foldersFlow,
        repository.scriptsFlow,
        repository.settingsFlow,
    ) { query, filter, folders, scripts, settings ->
        val filteredByFolder = when (filter) {
            FolderFilter.All -> scripts
            FolderFilter.Unfiled -> scripts.filter { it.folderId == null }
            is FolderFilter.Folder -> scripts.filter { it.folderId == filter.folderId }
        }
        val q = query.trim()
        val finalScripts = if (q.isEmpty()) {
            filteredByFolder
        } else {
            filteredByFolder.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.content.contains(q, ignoreCase = true)
            }
        }
        ScriptsUiState(
            searchQuery = query,
            selectedFilter = filter,
            folders = folders,
            scripts = finalScripts,
            totalScriptCount = scripts.size,
            defaultLanguageId = settings.defaultLanguage.id,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScriptsUiState(),
    )

    val settingsFlow: StateFlow<PromptEaseSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PromptEaseSettings())

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectFilter(filter: FolderFilter) {
        selectedFilter.value = filter
    }

    fun createFolder(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val created = repository.createFolder(name)
            selectedFilter.value = FolderFilter.Folder(created.id)
        }
    }

    fun renameFolder(folder: FolderEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch { repository.renameFolder(folder, newName) }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            if ((selectedFilter.value as? FolderFilter.Folder)?.folderId == folderId) {
                selectedFilter.value = FolderFilter.All
            }
            repository.deleteFolder(folderId)
        }
    }

    fun createNewScript(onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val folderId = (selectedFilter.value as? FolderFilter.Folder)?.folderId
            val script = repository.createScript(
                title = "Untitled Script",
                content = "",
                folderId = folderId,
                language = uiState.value.defaultLanguageId,
            )
            onCreated(script.id)
        }
    }

    fun moveScript(scriptId: String, folderId: String?) {
        viewModelScope.launch { repository.moveScriptToFolder(scriptId, folderId) }
    }

    fun duplicateScript(script: ScriptEntity) {
        viewModelScope.launch { repository.duplicateScript(script) }
    }

    fun deleteScript(scriptId: String) {
        viewModelScope.launch { repository.deleteScript(scriptId) }
    }
}
