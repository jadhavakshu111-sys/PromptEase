package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.media.CamcorderProfile
import android.os.Build
import android.util.Range
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.AudioStats
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PromptEaseRepository
import com.example.data.local.RecordingEntity
import com.example.data.local.ScriptEntity
import com.example.data.model.PromptEaseSettings
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution
import com.example.data.model.formatDurationMs
import com.example.ui.components.TeleprompterTextStage
import com.example.ui.components.rememberTeleprompterController
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioGreen
import com.example.ui.theme.StudioRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecordScreen(
    initialScriptId: String?,
    settings: PromptEaseSettings,
    onRecordingFinished: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val repository = remember { PromptEaseRepository(context) }
    val scope = rememberCoroutineScope()
    val teleprompterController = rememberTeleprompterController()

    val scripts by repository.scriptsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var selectedScriptId by remember(initialScriptId) { mutableStateOf(initialScriptId) }
    val activeScript: ScriptEntity? = remember(scripts, selectedScriptId) {
        scripts.firstOrNull { it.id == selectedScriptId } ?: scripts.firstOrNull()
    }

    // Keep screen awake during camera & prompter session
    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    // Permissions
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        permissionRequestedOnce = true
        hasCameraPerm = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        hasAudioPerm = result[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm || !hasAudioPerm) {
            permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    // Recording & camera options (remembered in SettingsDataStore)
    var useFrontCamera by remember { mutableStateOf(true) }
    var aspectRatio by remember(settings.defaultAspectRatio) { mutableStateOf(settings.defaultAspectRatio) }
    var resolution by remember(settings.defaultResolution) { mutableStateOf(settings.defaultResolution) }
    var fps by remember(settings.defaultFps) { mutableIntStateOf(settings.defaultFps) }
    var mirrorFrontPreview by remember(settings.mirrorFrontCameraPreview) { mutableStateOf(settings.mirrorFrontCameraPreview) }
    var saveVideoMirrored by remember(settings.saveVideoMirrored) { mutableStateOf(settings.saveVideoMirrored) }
    var noiseReduction by remember(settings.noiseReductionEnabled) { mutableStateOf(settings.noiseReductionEnabled) }
    var overlayOpacity by remember(settings.overlayOpacity) { mutableFloatStateOf(settings.overlayOpacity) }

    // Hardware capability states
    var supportedResolutions by remember { mutableStateOf(VideoResolution.entries.toList()) }
    var supportedFpsOptions by remember { mutableStateOf(listOf(24, 30)) }
    var cameraBindError by remember { mutableStateOf<String?>(null) }

    // Recording state
    var isRecording by remember { mutableStateOf(false) }
    var hasRecordedFrame by remember { mutableStateOf(false) }
    var pendingStop by remember { mutableStateOf(false) }
    var micUnavailable by remember { mutableStateOf(false) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    val retakeMarkers = remember { mutableStateListOf<Long>() }
    var showMarkedToast by remember { mutableStateOf(false) }
    var currentOutputFile by remember { mutableStateOf<File?>(null) }

    // Ensure active recording is cleanly stopped on dispose
    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecording?.stop() }
        }
    }

    // Teleprompter overlay state (independent of recording!)
    var isPrompterPlaying by remember { mutableStateOf(false) }
    var pausedByDrag by remember { mutableStateOf(false) }
    var speed by remember(settings.defaultScrollSpeed) { mutableIntStateOf(settings.defaultScrollSpeed) }
    var fontSize by remember(settings.defaultFontSize) { mutableIntStateOf(settings.defaultFontSize) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showScriptMenu by remember { mutableStateOf(false) }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // Recording elapsed timer
    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        val startedAt = System.currentTimeMillis()
        while (isRecording) {
            elapsedMs = System.currentTimeMillis() - startedAt
            delay(200L)
        }
    }

    // Flash "Marked!" message for 1.2s
    LaunchedEffect(showMarkedToast) {
        if (showMarkedToast) {
            delay(1200L)
            showMarkedToast = false
        }
    }

    // Re-bind CameraX ONLY when camera lens or recording configuration changes (never during scrolling)
    LaunchedEffect(hasCameraPerm, useFrontCamera, resolution, fps, saveVideoMirrored) {
        if (!hasCameraPerm) return@LaunchedEffect
        cameraBindError = null
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()
                val selector = if (useFrontCamera && cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                val camInfo = runCatching { cameraProvider.getCameraInfo(selector) }.getOrNull()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                if (camInfo == null) {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                    videoCapture = null
                    cameraBindError = "Preview active. Camera info unavailable."
                    return@addListener
                }

                // Prefer Camcorder/EncoderProfiles when valid; otherwise use Codec Capabilities
                // so CameraX never fails or spams No supported EncoderProfiles on emulators.
                val capabilitiesSource = if (hasValidEncoderProfiles(camInfo)) {
                    Recorder.VIDEO_CAPABILITIES_SOURCE_CAMCORDER_PROFILE
                } else {
                    Recorder.VIDEO_CAPABILITIES_SOURCE_CODEC_CAPABILITIES
                }

                val capabilities = Recorder.getVideoCapabilities(camInfo, capabilitiesSource)
                val qualities = capabilities.getSupportedQualities(DynamicRange.SDR)
                if (qualities.isEmpty()) {
                    supportedResolutions = emptyList()
                    supportedFpsOptions = listOf(30)
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                    videoCapture = null
                    cameraBindError = "Preview active. Video recording is unsupported on this camera."
                    return@addListener
                }

                val availRes = buildList {
                    if (Quality.HD in qualities) add(VideoResolution.RES_720P)
                    if (Quality.FHD in qualities) add(VideoResolution.RES_1080P)
                    if (Quality.UHD in qualities) add(VideoResolution.RES_4K)
                }
                supportedResolutions = availRes

                val effectiveResolution = if (resolution in availRes) resolution else availRes.lastOrNull()
                val desiredQuality = when (effectiveResolution) {
                    VideoResolution.RES_720P -> Quality.HD
                    VideoResolution.RES_1080P -> Quality.FHD
                    VideoResolution.RES_4K -> Quality.UHD
                    null -> qualities.first()
                }
                val resolvedQuality = if (desiredQuality in qualities) desiredQuality else qualities.first()

                val fpsRanges = camInfo.supportedFrameRateRanges
                val availFps = buildList {
                    if (fpsRanges.any { 24 in it }) add(24)
                    if (fpsRanges.any { 30 in it }) add(30)
                    if (fpsRanges.any { 60 in it }) add(60)
                }.ifEmpty { listOf(30) }
                supportedFpsOptions = availFps
                val effectiveFps = if (fps in availFps) fps else availFps.first()
                val matchedFpsRange = if (effectiveFps != 30) {
                    fpsRanges.firstOrNull { it.lower == effectiveFps && it.upper == effectiveFps }
                } else {
                    null
                }

                val qualitySelector = QualitySelector.from(
                    resolvedQuality,
                    FallbackStrategy.lowerQualityOrHigherThan(resolvedQuality),
                )

                val recorder = Recorder.Builder()
                    .setVideoCapabilitiesSource(capabilitiesSource)
                    .setQualitySelector(qualitySelector)
                    .build()

                val videoBuilder = VideoCapture.Builder(recorder)
                    .setMirrorMode(
                        if (saveVideoMirrored) MirrorMode.MIRROR_MODE_ON_FRONT_ONLY
                        else MirrorMode.MIRROR_MODE_OFF
                    )
                if (matchedFpsRange != null) {
                    videoBuilder.setTargetFrameRate(matchedFpsRange)
                }

                val newVideoCapture = videoBuilder.build()

                cameraProvider.unbindAll()
                try {
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, newVideoCapture)
                    videoCapture = newVideoCapture
                } catch (bindEx: Exception) {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview)
                    videoCapture = null
                    cameraBindError = "Preview active. Video capture unavailable: ${bindEx.localizedMessage ?: "unsupported config"}"
                }
            } catch (e: Exception) {
                cameraBindError = "Camera unavailable: ${e.localizedMessage ?: "hardware error"}"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Apply preview-only horizontal mirror for front camera
    LaunchedEffect(useFrontCamera, mirrorFrontPreview) {
        // Android PreviewView naturally mirrors front camera; scaleX = -1 unmirrors or flips as toggled
        previewView.scaleX = if (useFrontCamera && !mirrorFrontPreview) -1f else 1f
    }

    @SuppressLint("MissingPermission")
    fun startRecording() {
        val vc = videoCapture ?: run {
            cameraBindError = "Video recording is unavailable on this camera."
            return
        }
        if (isRecording) return
        cameraBindError = null

        val outFile = repository.createRecordingOutputFile("mp4")
        currentOutputFile = outFile
        retakeMarkers.clear()
        elapsedMs = 0L
        hasRecordedFrame = false
        pendingStop = false

        val useAudio = hasAudioPerm && !micUnavailable
        val outputOptions = FileOutputOptions.Builder(outFile).build()
        var pending = vc.output.prepareRecording(context, outputOptions)
        if (useAudio) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    isRecording = true
                    if (!isPrompterPlaying && activeScript != null && activeScript.content.isNotBlank()) {
                        isPrompterPlaying = true
                    }
                    if (pendingStop) {
                        pendingStop = false
                        activeRecording?.stop()
                    }
                }
                is VideoRecordEvent.Status -> {
                    if (event.recordingStats.numBytesRecorded > 0L) {
                        hasRecordedFrame = true
                    }
                    val audioState = event.recordingStats.audioStats.audioState
                    if (audioState == AudioStats.AUDIO_STATE_SOURCE_ERROR ||
                        audioState == AudioStats.AUDIO_STATE_ENCODER_ERROR
                    ) {
                        micUnavailable = true
                    }
                }
                is VideoRecordEvent.Finalize -> {
                    isRecording = false
                    isPrompterPlaying = false
                    pendingStop = false
                    activeRecording = null
                    if (!event.hasError() && outFile.exists() && outFile.length() > 0L) {
                        val savedMarkers = JSONArray(retakeMarkers.toList()).toString()
                        val recId = UUID.randomUUID().toString()
                        val duration = event.recordingStats.recordedDurationNanos / 1_000_000L
                        val entity = RecordingEntity(
                            id = recId,
                            scriptId = activeScript?.id,
                            title = activeScript?.title?.ifBlank { "Studio Take" } ?: "Studio Take",
                            filePath = outFile.absolutePath,
                            durationMs = duration.coerceAtLeast(elapsedMs),
                            retakeMarkersJson = savedMarkers,
                            aspectRatio = aspectRatio.id,
                            resolution = resolution.id,
                            fps = fps,
                        )
                        scope.launch {
                            val saved = repository.saveRecording(entity)
                            onRecordingFinished(saved.id)
                        }
                    } else {
                        outFile.delete()
                        if (useAudio && (event.error == VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA ||
                                event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE ||
                                event.error == VideoRecordEvent.Finalize.ERROR_RECORDER_ERROR)
                        ) {
                            micUnavailable = true
                            cameraBindError = "Audio track failed to start on this device. Tap Record again for video-only capture."
                        } else if (event.error != VideoRecordEvent.Finalize.ERROR_NONE) {
                            cameraBindError = "Recording did not capture enough frames. Hold for at least 1 second and retry."
                        }
                    }
                }
            }
        }
    }

    fun stopRecording() {
        val rec = activeRecording ?: return
        if (!isRecording) {
            pendingStop = true
        } else {
            rec.stop()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (!hasCameraPerm) {
            // Friendly permission denial / request UI
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.VideocamOff,
                    contentDescription = null,
                    tint = ElectricBlue,
                    modifier = Modifier.size(64.dp),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Camera & Microphone Access",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (permissionRequestedOnce) {
                        "Camera or microphone permission was denied. Enable Camera and Microphone permissions in Android Settings or grant access below to record with PromptEase."
                    } else {
                        "PromptEase needs your camera and microphone to record video while scrolling your script."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = {
                        permLauncher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        )
                    },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                    Text("Grant Camera & Mic")
                }
            }
        } else {
            // Cropped Camera Preview matching selected Aspect Ratio
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                val containerRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 9f / 16f
                val previewModifier = if (aspectRatio.ratioFloat >= containerRatio) {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspectRatio.ratioFloat)
                } else {
                    Modifier
                        .fillMaxSize()
                        .aspectRatio(aspectRatio.ratioFloat, matchHeightConstraintsFirst = true)
                }

                Box(
                    modifier = previewModifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black),
                ) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Floating Teleprompter Script Overlay
                if (activeScript != null && activeScript.content.isNotBlank()) {
                    TeleprompterTextStage(
                        scriptText = activeScript.content,
                        controller = teleprompterController,
                        isPlaying = isPrompterPlaying,
                        isVoiceWaiting = false,
                        countdownValue = null,
                        speed = speed,
                        fontSizeSp = fontSize,
                        lineSpacing = 1.45f,
                        textColor = Color.White,
                        backgroundColor = Color.Black.copy(alpha = overlayOpacity),
                        mirrored = false,
                        showReadingMarker = true,
                        onUserDragPause = {
                            isPrompterPlaying = false
                            pausedByDrag = true
                        },
                        onSingleTap = {
                            isPrompterPlaying = !isPrompterPlaying
                            if (isPrompterPlaying) pausedByDrag = false
                        },
                        onDoubleTap = {
                            pausedByDrag = false
                            isPrompterPlaying = true
                        },
                        onReachedEnd = { isPrompterPlaying = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Top Studio Bar: Script picker, REC timer, Options gear (locked while recording)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.clickable(enabled = !isRecording) { showScriptMenu = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Default.Description,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = activeScript?.title ?: "No script",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showScriptMenu,
                        onDismissRequest = { showScriptMenu = false },
                    ) {
                        scripts.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(s.title) },
                                onClick = {
                                    selectedScriptId = s.id
                                    showScriptMenu = false
                                },
                            )
                        }
                    }
                }

                // Recording Timer Pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isRecording) StudioRed.copy(alpha = 0.88f) else Color.Black.copy(alpha = 0.6f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isRecording) Color.White else StudioRed),
                        )
                        Text(
                            text = formatDurationMs(elapsedMs),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }

                // Options Gear (locked while recording)
                IconButton(
                    onClick = { showOptionsSheet = true },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("record_options_button"),
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Lock else Icons.Default.Settings,
                        contentDescription = if (isRecording) "Options locked while recording" else "Recording options",
                        tint = if (isRecording) StudioAmber else Color.White,
                    )
                }
            }

            // Resume pill after manual drag
            AnimatedVisibility(
                visible = pausedByDrag && !isPrompterPlaying,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(top = 60.dp),
            ) {
                Button(
                    onClick = {
                        pausedByDrag = false
                        isPrompterPlaying = true
                    },
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Resume")
                }
            }

            // Flashed "Marked!" pill when retake marker tapped
            AnimatedVisibility(
                visible = showMarkedToast,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp),
            ) {
                Surface(
                    color = StudioAmber,
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Text(
                        text = "Marked at ${formatDurationMs(retakeMarkers.lastOrNull() ?: elapsedMs)}",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            if (cameraBindError != null) {
                Surface(
                    color = StudioRed.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 70.dp, start = 16.dp, end = 16.dp),
                ) {
                    Text(
                        text = cameraBindError!!,
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            // Bottom Studio Controls: Prompter navigation + Record + Switch Camera + Retake Marker
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Teleprompter transport bar (never interrupts recording!)
                if (activeScript != null && activeScript.content.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { scope.launch { teleprompterController.backOneLine() } },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Back one line", tint = Color.White)
                        }
                        IconButton(
                            onClick = {
                                pausedByDrag = false
                                isPrompterPlaying = !isPrompterPlaying
                            },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                imageVector = if (isPrompterPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Toggle prompter scroll",
                                tint = ElectricBlue,
                            )
                        }
                        IconButton(
                            onClick = { scope.launch { teleprompterController.backOneParagraph() } },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        ) {
                            Icon(
                                Icons.Default.KeyboardDoubleArrowUp,
                                contentDescription = "Back one paragraph",
                                tint = Color.White,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    // Retake Marker Button
                    Button(
                        onClick = {
                            if (isRecording) {
                                retakeMarkers.add(elapsedMs)
                                showMarkedToast = true
                            }
                        },
                        enabled = isRecording,
                        shape = RoundedCornerShape(14.dp),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = StudioAmber,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.White.copy(alpha = 0.12f),
                            disabledContentColor = Color.White.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("retake_marker_button"),
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retake (${retakeMarkers.size})")
                    }

                    // Main Record / Stop Shutter Button
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(if (isRecording) RoundedCornerShape(10.dp) else CircleShape)
                            .background(StudioRed)
                            .clickable {
                                if (isRecording) stopRecording() else startRecording()
                            }
                            .testTag("record_shutter_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isRecording) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop recording", tint = Color.White)
                        }
                    }

                    // Switch Camera Button (locked while recording)
                    IconButton(
                        onClick = { if (!isRecording) useFrontCamera = !useFrontCamera },
                        enabled = !isRecording,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .testTag("switch_camera_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cameraswitch,
                            contentDescription = "Switch camera",
                            tint = if (isRecording) Color.White.copy(alpha = 0.35f) else Color.White,
                        )
                    }
                }
            }
        }
    }

    if (showOptionsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showOptionsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Studio Options", style = MaterialTheme.typography.headlineSmall)
                    if (isRecording) {
                        Surface(
                            color = StudioAmber.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "Locked while recording",
                                style = MaterialTheme.typography.labelMedium,
                                color = StudioAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                // Overlay Opacity (allowed even while recording)
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Script overlay opacity", style = MaterialTheme.typography.labelLarge)
                        Text("${(overlayOpacity * 100).roundToInt()}%", color = ElectricBlue)
                    }
                    Slider(
                        value = overlayOpacity,
                        onValueChange = {
                            overlayOpacity = it
                            scope.launch { repository.updateSettings { s -> s.copy(overlayOpacity = it) } }
                        },
                        valueRange = 0.2f..0.95f,
                    )
                }

                // Speed
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Prompter speed", style = MaterialTheme.typography.labelLarge)
                        Text("$speed / 10", color = ElectricBlue)
                    }
                    Slider(
                        value = speed.toFloat(),
                        onValueChange = { speed = it.roundToInt().coerceIn(1, 10) },
                        valueRange = 1f..10f,
                        steps = 8,
                    )
                }

                Text("Aspect ratio", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoAspectRatio.entries.forEach { ratio ->
                        FilterChip(
                            selected = aspectRatio == ratio,
                            enabled = !isRecording,
                            onClick = {
                                aspectRatio = ratio
                                scope.launch { repository.updateSettings { s -> s.copy(defaultAspectRatio = ratio) } }
                            },
                            label = { Text(ratio.id) },
                        )
                    }
                }

                if (supportedResolutions.isNotEmpty()) {
                    Text("Resolution (supported on device)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        supportedResolutions.forEach { res ->
                            FilterChip(
                                selected = resolution == res,
                                enabled = !isRecording,
                                onClick = {
                                    resolution = res
                                    scope.launch { repository.updateSettings { s -> s.copy(defaultResolution = res) } }
                                },
                                label = { Text(res.label) },
                            )
                        }
                    }
                }

                if (supportedFpsOptions.size > 1 || supportedFpsOptions.isNotEmpty()) {
                    Text("Frame rate (supported on device)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        supportedFpsOptions.forEach { optionFps ->
                            FilterChip(
                                selected = fps == optionFps,
                                enabled = !isRecording,
                                onClick = {
                                    fps = optionFps
                                    scope.launch { repository.updateSettings { s -> s.copy(defaultFps = optionFps) } }
                                },
                                label = { Text("$optionFps fps") },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Mirror front camera (preview only)", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = mirrorFrontPreview,
                        enabled = !isRecording,
                        onCheckedChange = {
                            mirrorFrontPreview = it
                            scope.launch { repository.updateSettings { s -> s.copy(mirrorFrontCameraPreview = it) } }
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
                        checked = saveVideoMirrored,
                        enabled = !isRecording,
                        onCheckedChange = {
                            saveVideoMirrored = it
                            scope.launch { repository.updateSettings { s -> s.copy(saveVideoMirrored = it) } }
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
                        checked = noiseReduction,
                        enabled = !isRecording,
                        onCheckedChange = {
                            noiseReduction = it
                            scope.launch { repository.updateSettings { s -> s.copy(noiseReductionEnabled = it) } }
                        },
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun hasValidEncoderProfiles(camInfo: CameraInfo): Boolean {
    return try {
        val idStr = Camera2CameraInfo.from(camInfo).cameraId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val qualities = intArrayOf(
                CamcorderProfile.QUALITY_HIGH,
                CamcorderProfile.QUALITY_1080P,
                CamcorderProfile.QUALITY_720P,
                CamcorderProfile.QUALITY_480P,
                CamcorderProfile.QUALITY_LOW,
            )
            qualities.any { q ->
                val profiles = CamcorderProfile.getAll(idStr, q)
                profiles != null && profiles.videoProfiles.isNotEmpty()
            }
        } else {
            val camId = idStr.toIntOrNull() ?: return false
            val qualities = intArrayOf(
                CamcorderProfile.QUALITY_HIGH,
                CamcorderProfile.QUALITY_1080P,
                CamcorderProfile.QUALITY_720P,
                CamcorderProfile.QUALITY_480P,
                CamcorderProfile.QUALITY_LOW,
            )
            qualities.any { q -> CamcorderProfile.hasProfile(camId, q) }
        }
    } catch (_: Exception) {
        false
    }
}


