package com.example.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.scriptFontFamilyForText
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class TeleprompterController(
    val scrollState: ScrollState,
) {
    internal var textLayoutResult: TextLayoutResult? = null
    internal var scriptText: String = ""
    internal var fontSizeSp: Int = 40
    internal var lineSpacingMultiplier: Float = 1.5f

    suspend fun backOneLine() {
        val layout = textLayoutResult
        val lineHeightPx = layout?.let {
            if (it.lineCount > 0) it.getLineBottom(0) - it.getLineTop(0) else null
        } ?: (fontSizeSp * lineSpacingMultiplier * 2.2f)
        val target = (scrollState.value - lineHeightPx.roundToInt()).coerceAtLeast(0)
        scrollState.animateScrollTo(target)
    }

    suspend fun backOneParagraph() {
        val layout = textLayoutResult
        if (layout == null || scriptText.isEmpty()) {
            val fallbackJump = (fontSizeSp * lineSpacingMultiplier * 6f).roundToInt()
            scrollState.animateScrollTo((scrollState.value - fallbackJump).coerceAtLeast(0))
            return
        }
        val currentY = scrollState.value.toFloat()
        var currentLine = 0
        for (line in 0 until layout.lineCount) {
            if (layout.getLineTop(line) >= currentY - 8f) {
                currentLine = line
                break
            }
        }
        val charOffset = layout.getLineStart(currentLine).coerceIn(0, scriptText.length)
        val searchBefore = (charOffset - 2).coerceAtLeast(0)
        val prevParaEnd = scriptText.lastIndexOf("\n\n", startIndex = searchBefore)
        val prevSingleBreak = scriptText.lastIndexOf('\n', startIndex = searchBefore)
        val targetChar = when {
            prevParaEnd >= 0 -> {
                val earlier = scriptText.lastIndexOf("\n\n", startIndex = (prevParaEnd - 1).coerceAtLeast(0))
                if (earlier >= 0) earlier + 2 else 0
            }
            prevSingleBreak >= 0 -> 0
            else -> 0
        }.coerceIn(0, scriptText.length)
        val targetLine = layout.getLineForOffset(targetChar)
        val targetY = layout.getLineTop(targetLine).roundToInt().coerceAtLeast(0)
        scrollState.animateScrollTo(targetY)
    }
}

@Composable
fun rememberTeleprompterController(): TeleprompterController {
    val scrollState = rememberScrollState()
    return remember(scrollState) { TeleprompterController(scrollState) }
}

/**
 * Shared teleprompter text stage used in both Fullscreen Teleprompter and Record Video Studio.
 * Uses `withFrameNanos` for smooth 60/120fps scrolling, supports manual drag-to-pause,
 * tap-to-toggle controls/pause, double-tap to resume, 30% reading marker, and horizontal mirroring.
 */
@Composable
fun TeleprompterTextStage(
    scriptText: String,
    controller: TeleprompterController,
    isPlaying: Boolean,
    isVoiceWaiting: Boolean,
    countdownValue: Int?,
    speed: Int,
    fontSizeSp: Int,
    lineSpacing: Float,
    textColor: Color,
    backgroundColor: Color,
    mirrored: Boolean,
    showReadingMarker: Boolean,
    onUserDragPause: () -> Unit,
    onSingleTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onReachedEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val fontFamily = remember(scriptText) { scriptFontFamilyForText(scriptText) }
    val scrollState = controller.scrollState
    controller.scriptText = scriptText
    controller.fontSizeSp = fontSizeSp
    controller.lineSpacingMultiplier = lineSpacing

    var wasScrollingByUser by remember { mutableStateOf(false) }

    // Pause auto-scroll immediately if the user starts dragging manually
    LaunchedEffect(scrollState.isScrollInProgress, isPlaying) {
        if (scrollState.isScrollInProgress && isPlaying) {
            wasScrollingByUser = true
            onUserDragPause()
        } else if (!scrollState.isScrollInProgress) {
            wasScrollingByUser = false
        }
    }

    // Smooth frame-based scrolling loop (equivalent to requestAnimationFrame)
    LaunchedEffect(isPlaying, isVoiceWaiting, countdownValue, speed) {
        if (!isPlaying || isVoiceWaiting || countdownValue != null) return@LaunchedEffect
        var lastNanos = 0L
        var fractionalPx = 0f
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L && !scrollState.isScrollInProgress) {
                    val dtSec = ((frameNanos - lastNanos) / 1_000_000_000.0).toFloat().coerceAtMost(0.1f)
                    // Speed 1..10 maps smoothly to ~18 px/sec .. ~250 px/sec
                    val pxPerSec = 18f + (speed - 1) * 26f
                    fractionalPx += pxPerSec * dtSec
                    val intDelta = fractionalPx.toInt()
                    if (intDelta >= 1) {
                        fractionalPx -= intDelta
                        val next = (scrollState.value + intDelta).coerceAtMost(scrollState.maxValue)
                        if (next != scrollState.value) {
                            scope.launch { scrollState.scrollTo(next) }
                        } else if (scrollState.maxValue > 0 && scrollState.value >= scrollState.maxValue) {
                            onReachedEnd()
                        }
                    }
                }
                lastNanos = frameNanos
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { onDoubleTap() },
                )
            },
    ) {
        val density = LocalDensity.current
        val topMarkerOffset = maxHeight * 0.30f
        val bottomTrailHeight = maxHeight * 0.65f

        val progress = if (scrollState.maxValue > 0) {
            (scrollState.value.toFloat() / scrollState.maxValue.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        // Scrollable mirrored or normal text
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    scaleX = if (mirrored) -1f else 1f
                },
        ) {
            Spacer(modifier = Modifier.height(topMarkerOffset))

            Text(
                text = scriptText.ifBlank { "This script is empty. Open the editor to add lines." },
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * lineSpacing).sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                ),
                onTextLayout = { controller.textLayoutResult = it },
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(bottomTrailHeight))
        }

        // Top progress bar
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .align(Alignment.TopCenter),
            color = ElectricBlue,
            trackColor = Color.White.copy(alpha = 0.14f),
        )

        // Reading-line marker at ~30% from the top
        if (showReadingMarker) {
            Box(
                modifier = Modifier
                    .padding(top = topMarkerOffset)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(ElectricBlue.copy(alpha = 0.72f))
                    .align(Alignment.TopCenter),
            )
            Box(
                modifier = Modifier
                    .padding(top = topMarkerOffset - 8.dp, start = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ElectricBlue)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .align(Alignment.TopStart),
            ) {
                Text(
                    text = "READ",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = Color.White,
                )
            }
        }

        // 3-2-1 Countdown Overlay
        if (countdownValue != null && countdownValue > 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = countdownValue.toString(),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 96.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = Color.White,
                )
            }
        }

        // Unused density warning suppression if needed
        @Suppress("UNUSED_EXPRESSION")
        density
    }
}
