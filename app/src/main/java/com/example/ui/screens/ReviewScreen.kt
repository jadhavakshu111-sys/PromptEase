package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.model.formatDurationMs
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioGreen
import com.example.ui.theme.StudioRed
import com.example.ui.viewmodel.ReviewViewModel
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ReviewScreen(
    recordingId: String,
    viewModel: ReviewViewModel,
    onSaved: () -> Unit,
    onDiscarded: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(recordingId) {
        viewModel.loadRecording(recordingId)
    }

    BackHandler {
        viewModel.saveAndFinish(onSaved)
    }

    val activeFilePath = state.recording?.let { rec ->
        if (rec.isUsingCleanedAudio && rec.cleanedFilePath != null) rec.cleanedFilePath else rec.filePath
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    LaunchedEffect(activeFilePath) {
        if (activeFilePath != null && File(activeFilePath).exists()) {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(activeFilePath))))
            exoPlayer.prepare()
        }
    }

    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        val rec = state.recording
        if (state.isLoading || rec == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = ElectricBlue)
            }
        } else {
            val totalMs = rec.durationMs.coerceAtLeast(1000L).toFloat()
            var trimRange by remember(rec.filePath, rec.durationMs) {
                mutableStateOf(0f..totalMs)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Review Take",
                    style = MaterialTheme.typography.headlineSmall,
                )

                // ExoPlayer Video Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = true
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Original / Cleaned Audio Toggle if cleaned version exists
                if (rec.cleanedFilePath != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Audio track:", style = MaterialTheme.typography.labelLarge)
                        FilterChip(
                            selected = !rec.isUsingCleanedAudio,
                            onClick = { viewModel.toggleCleanedAudio(false) },
                            label = { Text("Original") },
                        )
                        FilterChip(
                            selected = rec.isUsingCleanedAudio,
                            onClick = { viewModel.toggleCleanedAudio(true) },
                            label = { Text("Cleaned") },
                        )
                    }
                }

                // Processing Progress Banner
                if (state.isProcessing) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(state.processingLabel, style = MaterialTheme.typography.labelLarge)
                                Text("${(state.processingProgress * 100).roundToInt()}%", color = ElectricBlue)
                            }
                            LinearProgressIndicator(
                                progress = { state.processingProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = ElectricBlue,
                            )
                        }
                    }
                }

                state.statusMessage?.let { msg ->
                    Surface(
                        color = StudioGreen.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = msg,
                            color = StudioGreen,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                state.errorMessage?.let { msg ->
                    Surface(
                        color = StudioRed.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = msg,
                            color = StudioRed,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // Remove Background Noise Action
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = ElectricBlue)
                            Text("Audio Cleanup", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = "Applies an 85Hz high-pass filter, noise gate, and voice compressor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = viewModel::removeBackgroundNoise,
                            enabled = !state.isProcessing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("remove_noise_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Remove background noise")
                        }
                    }
                }

                // Trim Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Trim", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${formatDurationMs(trimRange.start.toLong())} – ${formatDurationMs(trimRange.endInclusive.toLong())}",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricBlue,
                            )
                        }
                        RangeSlider(
                            value = trimRange,
                            onValueChange = { trimRange = it },
                            valueRange = 0f..totalMs,
                            enabled = !state.isProcessing,
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.applyTrim(
                                    startMs = trimRange.start.toLong(),
                                    endMs = trimRange.endInclusive.toLong(),
                                )
                            },
                            enabled = !state.isProcessing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("apply_trim_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Default.ContentCut, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Apply trim")
                        }
                    }
                }

                // Auto-cut Retakes Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Auto-cut retakes (${state.retakeMarkersMs.size} markers)",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (state.retakeMarkersMs.isNotEmpty()) {
                                "Removes mistake segments between retake markers so only your final take remains."
                            } else {
                                "Tap 'Retake' while recording to mark mistakes for one-tap removal here."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = viewModel::autoCutRetakes,
                            enabled = !state.isProcessing && state.retakeMarkersMs.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("autocut_retakes_button"),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Auto-cut retakes")
                        }
                    }
                }

                // Save & Discard Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { viewModel.discardRecording(onDiscarded) },
                        enabled = !state.isProcessing,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioRed),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("discard_recording_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Discard")
                    }

                    Button(
                        onClick = { viewModel.saveAndFinish(onSaved) },
                        enabled = !state.isProcessing,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .testTag("save_recording_button"),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                }
            }
        }
    }
}
