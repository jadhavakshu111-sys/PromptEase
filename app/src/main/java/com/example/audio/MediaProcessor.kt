package com.example.audio

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

@OptIn(UnstableApi::class)
class MediaProcessor(private val context: Context) {

    suspend fun cleanBackgroundNoise(
        inputFile: File,
        outputFile: File,
        onProgress: (Float) -> Unit,
    ): Result<File> = runTransformerExport(
        outputFile = outputFile,
        onProgress = onProgress,
    ) { transformer ->
        val mediaItem = MediaItem.fromUri(Uri.fromFile(inputFile))
        val effects = Effects(listOf(NoiseCleanAudioProcessor()), emptyList())
        val edited = EditedMediaItem.Builder(mediaItem).setEffects(effects).build()
        transformer.start(edited, outputFile.absolutePath)
    }

    suspend fun trimVideo(
        inputFile: File,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit,
    ): Result<File> {
        if (endMs <= startMs + 250L) {
            return Result.failure(IllegalArgumentException("Trim range must be at least 0.3 seconds."))
        }
        return runTransformerExport(
            outputFile = outputFile,
            onProgress = onProgress,
        ) { transformer ->
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs.coerceAtLeast(0L))
                .setEndPositionMs(endMs)
                .build()
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(inputFile))
                .setClippingConfiguration(clipping)
                .build()
            val edited = EditedMediaItem.Builder(mediaItem).build()
            transformer.start(edited, outputFile.absolutePath)
        }
    }

    suspend fun autoCutRetakes(
        inputFile: File,
        outputFile: File,
        retakeMarkersMs: List<Long>,
        totalDurationMs: Long,
        onProgress: (Float) -> Unit,
    ): Result<File> {
        val sorted = retakeMarkersMs
            .map { it.coerceIn(0L, totalDurationMs) }
            .distinct()
            .sorted()

        if (sorted.isEmpty()) {
            return Result.failure(IllegalArgumentException("Add at least one retake marker while recording to use auto-cut."))
        }
        if (totalDurationMs <= 500L) {
            return Result.failure(IllegalArgumentException("Recording is too short to auto-cut."))
        }

        val segments = mutableListOf<Pair<Long, Long>>()
        if (sorted.size == 1) {
            val start = sorted.first()
            if (totalDurationMs - start > 400L) {
                segments += start to totalDurationMs
            }
        } else {
            val firstMarker = sorted.first()
            val lastMarker = sorted.last()
            if (firstMarker > 500L) {
                segments += 0L to firstMarker
            }
            if (totalDurationMs - lastMarker > 400L) {
                segments += lastMarker to totalDurationMs
            }
        }

        if (segments.isEmpty()) {
            return Result.failure(IllegalArgumentException("No usable take remains after the last retake marker."))
        }

        return runTransformerExport(
            outputFile = outputFile,
            onProgress = onProgress,
        ) { transformer ->
            val editedItems = segments.map { (startMs, endMs) ->
                val clip = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
                val mediaItem = MediaItem.Builder()
                    .setUri(Uri.fromFile(inputFile))
                    .setClippingConfiguration(clip)
                    .build()
                EditedMediaItem.Builder(mediaItem).build()
            }
            val sequence = EditedMediaItemSequence(editedItems)
            val composition = Composition.Builder(listOf(sequence)).build()
            transformer.start(composition, outputFile.absolutePath)
        }
    }

    private suspend fun runTransformerExport(
        outputFile: File,
        onProgress: (Float) -> Unit,
        starter: (Transformer) -> Unit,
    ): Result<File> = withContext(Dispatchers.Main) {
        if (outputFile.exists()) outputFile.delete()
        onProgress(0.02f)

        var activeTransformer: Transformer? = null
        var isFinished = false

        try {
            val result = suspendCancellableCoroutine<Result<File>> { cont ->
                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        isFinished = true
                        onProgress(1f)
                        if (cont.isActive) cont.resume(Result.success(outputFile))
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        isFinished = true
                        outputFile.takeIf { it.exists() }?.delete()
                        val msg = exportException.localizedMessage
                            ?: "Video processing is not supported for this stream on your device."
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException(msg, exportException)))
                    }
                }

                val transformer = Transformer.Builder(context)
                    .addListener(listener)
                    .build()
                activeTransformer = transformer

                cont.invokeOnCancellation {
                    isFinished = true
                    runCatching { transformer.cancel() }
                    outputFile.takeIf { it.exists() }?.delete()
                }

                try {
                    starter(transformer)
                } catch (e: Exception) {
                    isFinished = true
                    if (cont.isActive) {
                        cont.resume(
                            Result.failure(
                                IllegalStateException(
                                    e.localizedMessage ?: "Unable to start media processing on this device.",
                                    e,
                                )
                            )
                        )
                    }
                }

                // Poll progress gently on Main Looper while active
                val handler = android.os.Handler(android.os.Looper.getMainLooper())
                val holder = ProgressHolder()
                val progressRunnable = object : Runnable {
                    override fun run() {
                        if (isFinished || !cont.isActive) return
                        val state = runCatching { transformer.getProgress(holder) }
                            .getOrDefault(Transformer.PROGRESS_STATE_NOT_STARTED)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((holder.progress / 100f).coerceIn(0.02f, 0.99f))
                        }
                        handler.postDelayed(this, 150L)
                    }
                }
                handler.postDelayed(progressRunnable, 150L)
            }
            result
        } finally {
            if (!isFinished) {
                runCatching { activeTransformer?.cancel() }
            }
            delay(50)
        }
    }
}
