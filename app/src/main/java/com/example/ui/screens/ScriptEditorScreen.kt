package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ScriptLanguage
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioGreen
import com.example.ui.theme.scriptFontFamilyForText
import com.example.ui.viewmodel.SaveStatus
import com.example.ui.viewmodel.ScriptEditorViewModel
import kotlinx.coroutines.launch

@Composable
fun ScriptEditorScreen(
    scriptId: String,
    viewModel: ScriptEditorViewModel,
    onBack: () -> Unit,
    onStartTeleprompter: (String) -> Unit,
    onStartRecord: (String) -> Unit,
    defaultLanguage: ScriptLanguage,
    openAiImmediately: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showImportMenu by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var showAiSheet by remember(openAiImmediately) { mutableStateOf(openAiImmediately) }

    LaunchedEffect(scriptId) {
        viewModel.loadScript(scriptId)
    }

    DisposableEffect(Unit) {
        onDispose { viewModel.flushSave() }
    }

    BackHandler {
        viewModel.flushSave()
        onBack()
    }

    val txtPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: ""
                }
                result.onSuccess { text ->
                    if (text.isBlank()) {
                        snackbarHostState.showSnackbar("Selected file is empty.")
                    } else {
                        viewModel.appendOrReplaceContent(text, replace = state.content.isBlank())
                        snackbarHostState.showSnackbar("Imported script text.")
                    }
                }.onFailure {
                    snackbarHostState.showSnackbar("Could not read selected .txt file.")
                }
            }
        }
    }

    val fontFamily = remember(state.title, state.content) {
        scriptFontFamilyForText("${state.title} ${state.content}")
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = ElectricBlue)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                viewModel.flushSave()
                                onBack()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("editor_back_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (state.saveStatus == SaveStatus.SAVED) {
                                StudioGreen.copy(alpha = 0.16f)
                            } else {
                                ElectricBlue.copy(alpha = 0.16f)
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.saveStatus == SaveStatus.SAVED) {
                                        Icons.Default.CheckCircle
                                    } else {
                                        Icons.Default.Sync
                                    },
                                    contentDescription = null,
                                    tint = if (state.saveStatus == SaveStatus.SAVED) StudioGreen else ElectricBlue,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = state.saveStatus.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (state.saveStatus == SaveStatus.SAVED) StudioGreen else ElectricBlue,
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box {
                            OutlinedButton(
                                onClick = { showImportMenu = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("import_script_button"),
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Import")
                            }

                            DropdownMenu(
                                expanded = showImportMenu,
                                onDismissRequest = { showImportMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Import .txt file") },
                                    leadingIcon = { Icon(Icons.Default.FileOpen, contentDescription = null) },
                                    onClick = {
                                        showImportMenu = false
                                        txtPickerLauncher.launch(arrayOf("text/plain", "text/*"))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Paste text") },
                                    leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                                    onClick = {
                                        showImportMenu = false
                                        showPasteDialog = true
                                    },
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = { showAiSheet = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ai_write_button"),
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = ElectricBlue,
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("AI Write")
                        }
                    }
                }

                // Title Field
                OutlinedTextField(
                    value = state.title,
                    onValueChange = viewModel::onTitleChange,
                    placeholder = { Text("Script title") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("editor_title_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    ),
                )

                // Word count & read time strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${state.wordCount} words",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${state.readTimeLabel} (150 wpm)",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricBlue,
                    )
                }

                // Script Body Text Area
                OutlinedTextField(
                    value = state.content,
                    onValueChange = viewModel::onContentChange,
                    placeholder = {
                        Text("Write or paste your script here. Use short paragraphs for comfortable camera delivery…")
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = fontFamily,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 16.dp)
                        .testTag("editor_content_input"),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = ElectricBlue,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    ),
                )

                // Bottom Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            viewModel.flushSave()
                            onStartTeleprompter(state.scriptId)
                        },
                        enabled = state.content.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("start_teleprompter_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start teleprompter")
                    }

                    Button(
                        onClick = {
                            viewModel.flushSave()
                            onStartRecord(state.scriptId)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("editor_record_button"),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Record video")
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        var pasted by remember {
            mutableStateOf(clipboard.getText()?.text.orEmpty())
        }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste script text") },
            text = {
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    placeholder = { Text("Paste your text here…") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.appendOrReplaceContent(pasted, replace = false)
                        showPasteDialog = false
                    },
                    enabled = pasted.isNotBlank(),
                ) { Text("Insert") }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showAiSheet) {
        AiWriterDialog(
            aiState = aiState,
            defaultLanguage = defaultLanguage,
            onGenerate = { topic, audience, tone, mins, lang ->
                viewModel.generateAiScript(topic, audience, tone, mins, lang)
            },
            onSaveToCurrentScript = { result, lang ->
                viewModel.applyAiResultToCurrentScript(result, lang)
                viewModel.resetAiState()
                showAiSheet = false
            },
            onDismiss = {
                viewModel.resetAiState()
                showAiSheet = false
            },
        )
    }
}
