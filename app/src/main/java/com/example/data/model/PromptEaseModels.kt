package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.StudioTerminalGreen
import com.example.ui.theme.StudioYellow

enum class PrompterColorPreset(
    val id: String,
    val label: String,
    val textColor: Color,
    val backgroundColor: Color,
) {
    WHITE_ON_BLACK("white_on_black", "White / Black", Color.White, Color(0xFF000000)),
    YELLOW_ON_BLACK("yellow_on_black", "Yellow / Black", StudioYellow, Color(0xFF000000)),
    BLACK_ON_WHITE("black_on_white", "Black / White", Color(0xFF0F172A), Color(0xFFFFFFFF)),
    GREEN_ON_BLACK("green_on_black", "Green / Black", StudioTerminalGreen, Color(0xFF000000)),
    ;

    companion object {
        fun fromId(id: String?): PrompterColorPreset =
            entries.firstOrNull { it.id == id } ?: WHITE_ON_BLACK
    }
}

enum class ScriptLanguage(val id: String, val label: String) {
    ENGLISH("en", "English"),
    HINDI("hi", "Hindi (हिन्दी)"),
    MARATHI("mr", "Marathi (मराठी)"),
    ;

    companion object {
        fun fromId(id: String?): ScriptLanguage =
            entries.firstOrNull { it.id == id } ?: ENGLISH
    }
}

enum class VideoAspectRatio(val id: String, val label: String, val ratioFloat: Float) {
    RATIO_9_16("9:16", "9:16 Vertical", 9f / 16f),
    RATIO_16_9("16:9", "16:9 Wide", 16f / 9f),
    RATIO_1_1("1:1", "1:1 Square", 1f),
    RATIO_4_5("4:5", "4:5 Portrait", 4f / 5f),
    ;

    companion object {
        fun fromId(id: String?): VideoAspectRatio =
            entries.firstOrNull { it.id == id } ?: RATIO_9_16
    }
}

enum class VideoResolution(val id: String, val label: String) {
    RES_720P("720p", "720p HD"),
    RES_1080P("1080p", "1080p FHD"),
    RES_4K("4K", "4K UHD"),
    ;

    companion object {
        fun fromId(id: String?): VideoResolution =
            entries.firstOrNull { it.id == id } ?: RES_1080P
    }
}

data class PromptEaseSettings(
    val themeMode: com.example.ui.theme.ThemeMode = com.example.ui.theme.ThemeMode.DARK,
    val defaultScrollSpeed: Int = 4,
    val defaultFontSize: Int = 40,
    val defaultLineSpacing: Float = 1.5f,
    val defaultColorPreset: PrompterColorPreset = PrompterColorPreset.WHITE_ON_BLACK,
    val defaultMirrored: Boolean = false,
    val defaultLanguage: ScriptLanguage = ScriptLanguage.ENGLISH,
    val defaultAspectRatio: VideoAspectRatio = VideoAspectRatio.RATIO_9_16,
    val defaultResolution: VideoResolution = VideoResolution.RES_1080P,
    val defaultFps: Int = 30,
    val mirrorFrontCameraPreview: Boolean = true,
    val saveVideoMirrored: Boolean = false,
    val noiseReductionEnabled: Boolean = true,
    val voiceSensitivity: Float = 0.25f,
    val overlayOpacity: Float = 0.65f,
)

fun countWords(text: String): Int {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0
    return trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
}

fun formatReadTime(wordCount: Int): String {
    if (wordCount == 0) return "0s read"
    val totalSeconds = ((wordCount / 150.0) * 60.0).toInt().coerceAtLeast(1)
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return when {
        mins == 0 -> "${secs}s read"
        secs == 0 -> "${mins}m read"
        else -> "${mins}m ${secs}s read"
    }
}

fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> "%.2f GB".format(gb)
        mb >= 1.0 -> "%.1f MB".format(mb)
        else -> "%.0f KB".format(kb.coerceAtLeast(1.0))
    }
}
