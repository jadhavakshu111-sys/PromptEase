package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.PromptEaseRepository
import com.example.data.model.PrompterColorPreset
import com.example.data.model.PromptEaseSettings
import com.example.data.model.ScriptLanguage
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution
import com.example.ui.components.PromptEaseBadge
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val repository = remember { PromptEaseRepository(context) }
    val settings by repository.settingsFlow.collectAsStateWithLifecycle(initialValue = PromptEaseSettings())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = repository.exportBackupJson()
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                            it.write(json)
                        } ?: error("Cannot write backup file")
                    }
                }
                res.onSuccess {
                    snackbarHostState.showSnackbar("Scripts backup exported successfully.")
                }.onFailure {
                    snackbarHostState.showSnackbar("Export failed.")
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val readRes = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: error("Empty file")
                    }
                }
                readRes.onSuccess { text ->
                    repository.importBackupJson(text).onSuccess { (foldersCount, scriptsCount) ->
                        snackbarHostState.showSnackbar("Imported $scriptsCount scripts and $foldersCount folders.")
                    }.onFailure {
                        snackbarHostState.showSnackbar("Invalid PromptEase JSON backup file.")
                    }
                }.onFailure {
                    snackbarHostState.showSnackbar("Could not open selected file.")
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
            )

            // Appearance & Language
            SettingsSectionCard(title = "Appearance & Language") {
                Text("Theme", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = {
                                scope.launch { repository.updateSettings { it.copy(themeMode = mode) } }
                            },
                            label = { Text(mode.label) },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Default script language", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScriptLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = settings.defaultLanguage == lang,
                            onClick = {
                                scope.launch { repository.updateSettings { it.copy(defaultLanguage = lang) } }
                            },
                            label = { Text(lang.label) },
                        )
                    }
                }
            }

            // Teleprompter Defaults
            SettingsSectionCard(title = "Teleprompter Defaults") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Default scroll speed", style = MaterialTheme.typography.labelLarge)
                    Text("${settings.defaultScrollSpeed} / 10", color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = settings.defaultScrollSpeed.toFloat(),
                    onValueChange = { v ->
                        scope.launch {
                            repository.updateSettings { it.copy(defaultScrollSpeed = v.roundToInt().coerceIn(1, 10)) }
                        }
                    },
                    valueRange = 1f..10f,
                    steps = 8,
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Default font size", style = MaterialTheme.typography.labelLarge)
                    Text("${settings.defaultFontSize}px", color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = settings.defaultFontSize.toFloat(),
                    onValueChange = { v ->
                        scope.launch {
                            repository.updateSettings { it.copy(defaultFontSize = v.roundToInt().coerceIn(20, 96)) }
                        }
                    },
                    valueRange = 20f..96f,
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Default line spacing", style = MaterialTheme.typography.labelLarge)
                    Text("%.1fx".format(settings.defaultLineSpacing), color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                }
                Slider(
                    value = settings.defaultLineSpacing,
                    onValueChange = { v ->
                        scope.launch {
                            repository.updateSettings {
                                it.copy(defaultLineSpacing = ((v * 10f).roundToInt() / 10f).coerceIn(1.2f, 2.0f))
                            }
                        }
                    },
                    valueRange = 1.2f..2.0f,
                )

                Text("Default colors", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrompterColorPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.defaultColorPreset == preset,
                            onClick = {
                                scope.launch { repository.updateSettings { it.copy(defaultColorPreset = preset) } }
                            },
                            label = { Text(preset.label) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Mirror teleprompter by default", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.defaultMirrored,
                        onCheckedChange = { checked ->
                            scope.launch { repository.updateSettings { it.copy(defaultMirrored = checked) } }
                        },
                    )
                }
            }

            // Recording Defaults
            SettingsSectionCard(title = "Default Recording Options") {
                Text("Aspect ratio", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoAspectRatio.entries.forEach { ratio ->
                        FilterChip(
                            selected = settings.defaultAspectRatio == ratio,
                            onClick = {
                                scope.launch { repository.updateSettings { it.copy(defaultAspectRatio = ratio) } }
                            },
                            label = { Text(ratio.id) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Preferred resolution", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoResolution.entries.forEach { res ->
                        FilterChip(
                            selected = settings.defaultResolution == res,
                            onClick = {
                                scope.launch { repository.updateSettings { it.copy(defaultResolution = res) } }
                            },
                            label = { Text(res.id) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Preferred frame rate", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(24, 30, 60).forEach { fps ->
                        FilterChip(
                            selected = settings.defaultFps == fps,
                            onClick = {
                                scope.launch { repository.updateSettings { it.copy(defaultFps = fps) } }
                            },
                            label = { Text("$fps fps") },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Mirror front camera preview", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.mirrorFrontCameraPreview,
                        onCheckedChange = { checked ->
                            scope.launch { repository.updateSettings { it.copy(mirrorFrontCameraPreview = checked) } }
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Save video mirrored", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.saveVideoMirrored,
                        onCheckedChange = { checked ->
                            scope.launch { repository.updateSettings { it.copy(saveVideoMirrored = checked) } }
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Noise reduction", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = settings.noiseReductionEnabled,
                        onCheckedChange = { checked ->
                            scope.launch { repository.updateSettings { it.copy(noiseReductionEnabled = checked) } }
                        },
                    )
                }
            }

            // Backup & Restore JSON
            SettingsSectionCard(title = "Backup & Restore Scripts") {
                Surface(
                    color = StudioAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = StudioAmber)
                        Text(
                            text = stringResource(R.string.local_storage_notice),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = { exportJsonLauncher.launch("promptease-scripts-backup.json") },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("export_scripts_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export all")
                    }

                    OutlinedButton(
                        onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/*")) },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("import_scripts_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.Upload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                }
            }

            // About Section
            SettingsSectionCard(title = "About PromptEase") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PromptEaseBadge(size = 44.dp)
                    Column {
                        Text("PromptEase", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Version 1.0.0 · Offline-first local creator studio",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ElectricBlue,
            )
            content()
        }
    }
}
