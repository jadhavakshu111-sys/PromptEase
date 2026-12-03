package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.VoiceActivityDetector
import com.example.data.PromptEaseRepository
import com.example.data.local.ScriptEntity
import com.example.data.model.PrompterColorPreset
import com.example.data.model.PromptEaseSettings
import com.example.ui.components.TeleprompterTextStage
import com.example.ui.components.rememberTeleprompterController
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeleprompterScreen(
    scriptId: String,
    initialSettings: PromptEaseSettings,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val repository = remember { PromptEaseRepository(context) }
    val scope = rememberCoroutineScope()
    val controller = rememberTeleprompterController()
    val voiceDetector = remember { VoiceActivityDetector() }

    var script by remember { mutableStateOf<ScriptEntity?>(null) }
    LaunchedEffect(scriptId) {
        script = repository.getScript(scriptId)
    }

    // Keep screen awake while Teleprompter is active (Screen Wake Lock equivalent)
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            voiceDetector.stop()
        }
    }

    BackHandler { onBack() }

    var speed by remember(initialSettings) { mutableIntStateOf(initialSettings.defaultScrollSpeed) }
    var fontSize by remember(initialSettings) { mutableIntStateOf(initialSettings.defaultFontSize) }
    var lineSpacing by remember(initialSettings) { mutableFloatStateOf(initialSettings.defaultLineSpacing) }
    var colorPreset by remember(initialSettings) { mutableStateOf(initialSettings.defaultColorPreset) }
    var mirrored by remember(initialSettings) { mutableStateOf(initialSettings.defaultMirrored) }
    var voiceMode by remember { mutableStateOf(false) }
    var voiceSensitivity by remember(initialSettings) { mutableFloatStateOf(initialSettings.voiceSensitivity) }

    var isPlaying by remember { mutableStateOf(false) }
    var pausedByManualDrag by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var micNotice by remember { mutableStateOf<String?>(null) }

    val micLevel by voiceDetector.micLevel.collectAsStateWithLifecycle()
    val isSpeaking by voiceDetector.isSpeaking.collectAsStateWithLifecycle()
    val vadError by voiceDetector.errorMessage.collectAsStateWithLifecycle()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            micNotice = null
            voiceMode = true
            voiceDetector.start(scope, voiceSensitivity)
        } else {
            voiceMode = false
            micNotice = "Microphone permission denied. Using normal auto-scroll."
        }
    }

    LaunchedEffect(vadError) {
        if (vadError != null) {
            micNotice = vadError
            voiceMode = false
        }
    }

    fun startWithCountdown() {
        pausedByManualDrag = false
        scope.launch {
            for (n in 3 downTo 1) {
                countdown = n
                delay(750L)
            }
            countdown = null
            isPlaying = true
        }
    }

    fun toggleVoiceMode(enable: Boolean) {
        if (!enable) {
            voiceMode = false
            voiceDetector.stop()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            micNotice = null
            voiceMode = true
            voiceDetector.start(scope, voiceSensitivity)
            if (!isPlaying && countdown == null) {
                isPlaying = true
            }
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Auto-hide controls after 3 seconds while playing
    LaunchedEffect(isPlaying, controlsVisible, showSettingsSheet) {
        if (isPlaying && controlsVisible && !showSettingsSheet) {
            delay(3000L)
            controlsVisible = false
        }
    }

    val isVoiceWaiting = voiceMode && !isSpeaking

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorPreset.backgroundColor),
    ) {
        TeleprompterTextStage(
            scriptText = script?.content.orEmpty(),
            controller = controller,
            isPlaying = isPlaying,
            isVoiceWaiting = isVoiceWaiting,
            countdownValue = countdown,
            speed = speed,
            fontSizeSp = fontSize,
            lineSpacing = lineSpacing,
            textColor = colorPreset.textColor,
            backgroundColor = colorPreset.backgroundColor,
            mirrored = mirrored,
            showReadingMarker = true,
            onUserDragPause = {
                isPlaying = false
                pausedByManualDrag = true
                controlsVisible = true
            },
            onSingleTap = {
                if (isPlaying) {
                    isPlaying = false
                    controlsVisible = true
                } else {
                    controlsVisible = !controlsVisible
                }
            },
            onDoubleTap = {
                pausedByManualDrag = false
                isPlaying = true
                controlsVisible = true
            },
            onReachedEnd = {
                isPlaying = false
                controlsVisible = true
            },
        )

        // Manual drag Resume floating pill
        AnimatedVisibility(
            visible = pausedByManualDrag && !isPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 80.dp),
        ) {
            Button(
                onClick = {
                    pausedByManualDrag = false
                    isPlaying = true
                },
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("teleprompter_resume_button"),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Resume from here")
            }
        }

        // Top overlay bar + Voice status + Mic denied notice
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("teleprompter_back_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Exit teleprompter",
                            tint = Color.White,
                        )
                    }

                    Text(
                        text = script?.title ?: "Teleprompter",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { toggleVoiceMode(!voiceMode) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("voice_mode_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (voiceMode) Icons.Default.Mic else Icons.Default.MicOff,
                                contentDescription = "Voice mode",
                                tint = if (voiceMode) StudioGreen else Color.White,
                            )
                        }

                        IconButton(
                            onClick = { mirrored = !mirrored },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("mirror_toggle_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flip,
                                contentDescription = "Mirror text",
                                tint = if (mirrored) ElectricBlue else Color.White,
                            )
                        }

                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("teleprompter_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Teleprompter settings",
                                tint = Color.White,
                            )
                        }
                    }
                }

                if (voiceMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = if (isSpeaking) StudioGreen else Color.White.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp),
                        )
                        LinearProgressIndicator(
                            progress = { micLevel },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (isSpeaking) StudioGreen else ElectricBlue,
                            trackColor = Color.White.copy(alpha = 0.2f),
                        )
                        Text(
                            text = if (isSpeaking) "Speaking" else "Waiting…",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSpeaking) StudioGreen else Color.White.copy(alpha = 0.75f),
                        )
                    }
                }

                if (micNotice != null) {
                    Surface(
                        color = StudioAmber.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = micNotice!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Bottom Controls Bar
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                FilledTonalIconButton(
                    onClick = { scope.launch { controller.scrollState.animateScrollTo(0) } },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Default.Replay, contentDescription = "Restart from top")
                }

                FilledTonalIconButton(
                    onClick = { scope.launch { controller.backOneLine() } },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Back one line")
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(ElectricBlue)
                        .clickable {
                            if (isPlaying || countdown != null) {
                                countdown = null
                                isPlaying = false
                            } else if (controller.scrollState.value == 0) {
                                startWithCountdown()
                            } else {
                                pausedByManualDrag = false
                                isPlaying = true
                            }
                        }
                        .testTag("teleprompter_play_pause_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlaying || countdown != null) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp),
                    )
                }

                FilledTonalIconButton(
                    onClick = { scope.launch { controller.backOneParagraph() } },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Default.KeyboardDoubleArrowUp, contentDescription = "Back one paragraph")
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    modifier = Modifier
                        .clickable { showSettingsSheet = true }
                        .padding(horizontal = 2.dp),
                ) {
                    Text(
                        text = "${speed}x",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Teleprompter Controls", style = MaterialTheme.typography.headlineSmall)

                // Speed 1..10
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Scroll speed", style = MaterialTheme.typography.labelLarge)
                        Text("$speed / 10", color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = speed.toFloat(),
                        onValueChange = { speed = it.roundToInt().coerceIn(1, 10) },
                        valueRange = 1f..10f,
                        steps = 8,
                    )
                }

                // Font Size 20..96
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Font size", style = MaterialTheme.typography.labelLarge)
                        Text("${fontSize}px", color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = fontSize.toFloat(),
                        onValueChange = { fontSize = it.roundToInt().coerceIn(20, 96) },
                        valueRange = 20f..96f,
                    )
                }

                // Line Spacing 1.2..2.0
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Line spacing", style = MaterialTheme.typography.labelLarge)
                        Text("%.1fx".format(lineSpacing), color = ElectricBlue, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = lineSpacing,
                        onValueChange = { lineSpacing = ((it * 10f).roundToInt() / 10f).coerceIn(1.2f, 2.0f) },
                        valueRange = 1.2f..2.0f,
                    )
                }

                // Color presets
                Text("Colors", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PrompterColorPreset.entries.forEach { preset ->
                        val selected = preset == colorPreset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(preset.backgroundColor)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) ElectricBlue else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { colorPreset = preset },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Aa",
                                color = preset.textColor,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                // Mirror toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Mirror text horizontally", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = mirrored, onCheckedChange = { mirrored = it })
                }

                // Voice Mode + Sensitivity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Voice mode", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "Scrolls only while speaking (pauses after 1.5s silence)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = voiceMode, onCheckedChange = { toggleVoiceMode(it) })
                }

                if (voiceMode) {
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Mic sensitivity", style = MaterialTheme.typography.labelLarge)
                            Text("${(voiceSensitivity * 100).roundToInt()}%", color = ElectricBlue)
                        }
                        Slider(
                            value = voiceSensitivity,
                            onValueChange = {
                                voiceSensitivity = it
                                voiceDetector.setSensitivity(it)
                            },
                            valueRange = 0.05f..0.85f,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
