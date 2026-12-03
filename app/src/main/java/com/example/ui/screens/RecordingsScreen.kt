package com.example.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PromptEaseRepository
import com.example.data.local.RecordingEntity
import com.example.data.model.formatBytes
import com.example.data.model.formatDurationMs
import com.example.ui.theme.ElectricBlue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordingsScreen(
    onPlayRecording: (String) -> Unit,
    onGoToRecord: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val repository = remember { PromptEaseRepository(context) }
    val recordings by repository.recordingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingExportRecording by remember { mutableStateOf<RecordingEntity?>(null) }
    var pendingDeleteRecording by remember { mutableStateOf<RecordingEntity?>(null) }

    val exportVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4"),
    ) { destUri: Uri? ->
        val rec = pendingExportRecording
        pendingExportRecording = null
        if (destUri != null && rec != null) {
            val activePath = if (rec.isUsingCleanedAudio && rec.cleanedFilePath != null) {
                rec.cleanedFilePath
            } else {
                rec.filePath
            }
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(destUri)?.use { out ->
                            File(activePath).inputStream().use { input -> input.copyTo(out) }
                        } ?: error("Cannot write destination file")
                    }
                }
                res.onSuccess {
                    snackbarHostState.showSnackbar("Video saved to selected location.")
                }.onFailure {
                    snackbarHostState.showSnackbar("Failed to save video copy.")
                }
            }
        }
    }

    val totalBytes = remember(recordings) { recordings.sumOf { it.sizeBytes } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        modifier = modifier,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            // Header + Storage Used Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Recordings",
                    style = MaterialTheme.typography.headlineMedium,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Default.Storage, contentDescription = null, tint = ElectricBlue)
                            Column {
                                Text("Local storage used", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "${recordings.size} video${if (recordings.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Text(
                            text = formatBytes(totalBytes),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ElectricBlue,
                        )
                    }
                }
            }

            if (recordings.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = ElectricBlue,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("No recordings yet", style = MaterialTheme.typography.headlineSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Record your first take in the Record studio tab and it will appear here for playback and export.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Button(
                        onClick = onGoToRecord,
                        modifier = Modifier.minimumInteractiveComponentSize(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Open Record Studio")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(recordings, key = { it.id }) { rec ->
                        RecordingCard(
                            recording = rec,
                            onPlay = { onPlayRecording(rec.id) },
                            onDownload = {
                                pendingExportRecording = rec
                                val safeName = rec.title.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                exportVideoLauncher.launch("${safeName.ifBlank { "promptease" }}.mp4")
                            },
                            onShare = {
                                val activePath = if (rec.isUsingCleanedAudio && rec.cleanedFilePath != null) {
                                    rec.cleanedFilePath
                                } else {
                                    rec.filePath
                                }
                                val file = File(activePath)
                                if (file.exists()) {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file,
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share video"))
                                }
                            },
                            onDelete = { pendingDeleteRecording = rec },
                        )
                    }
                }
            }
        }
    }

    pendingDeleteRecording?.let { rec ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRecording = null },
            title = { Text("Delete recording?") },
            text = { Text("Delete \"${rec.title}\" (${formatBytes(rec.sizeBytes)}) from this device?") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch { repository.deleteRecording(rec) }
                        pendingDeleteRecording = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRecording = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun RecordingCard(
    recording: RecordingEntity,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val thumbBitmap = remember(recording.thumbnailPath) {
        recording.thumbnailPath?.let { path ->
            File(path).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
    }
    val dateText = remember(recording.createdAt) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(recording.createdAt))
    }

    Card(
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recording_card_${recording.id}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Thumbnail
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap.asImageBitmap(),
                        contentDescription = "${recording.title} thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = recording.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${formatDurationMs(recording.durationMs)} · ${formatBytes(recording.sizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricBlue,
                )
                Text(
                    text = "${recording.aspectRatio} · ${recording.resolution} · ${recording.fps}fps · $dateText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            FilledTonalIconButton(
                onClick = onPlay,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Play & edit")
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(
                onClick = onDownload,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.Default.Download, contentDescription = "Save video copy")
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(Icons.Default.Share, contentDescription = "Share video")
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "Delete video",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
