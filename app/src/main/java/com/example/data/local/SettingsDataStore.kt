package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PrompterColorPreset
import com.example.data.model.PromptEaseSettings
import com.example.data.model.ScriptLanguage
import com.example.data.model.VideoAspectRatio
import com.example.data.model.VideoResolution
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "promptease_settings"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_SCROLL_SPEED = intPreferencesKey("default_scroll_speed")
        val DEFAULT_FONT_SIZE = intPreferencesKey("default_font_size")
        val DEFAULT_LINE_SPACING = floatPreferencesKey("default_line_spacing")
        val DEFAULT_COLOR_PRESET = stringPreferencesKey("default_color_preset")
        val DEFAULT_MIRRORED = booleanPreferencesKey("default_mirrored")
        val DEFAULT_LANGUAGE = stringPreferencesKey("default_language")
        val DEFAULT_ASPECT_RATIO = stringPreferencesKey("default_aspect_ratio")
        val DEFAULT_RESOLUTION = stringPreferencesKey("default_resolution")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val MIRROR_FRONT_PREVIEW = booleanPreferencesKey("mirror_front_preview")
        val SAVE_VIDEO_MIRRORED = booleanPreferencesKey("save_video_mirrored")
        val NOISE_REDUCTION = booleanPreferencesKey("noise_reduction")
        val VOICE_SENSITIVITY = floatPreferencesKey("voice_sensitivity")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
    }

    val settingsFlow: Flow<PromptEaseSettings> = context.settingsDataStore.data.map { prefs ->
        PromptEaseSettings(
            themeMode = ThemeMode.entries.firstOrNull {
                it.name == prefs[Keys.THEME_MODE]
            } ?: ThemeMode.DARK,
            defaultScrollSpeed = (prefs[Keys.DEFAULT_SCROLL_SPEED] ?: 4).coerceIn(1, 10),
            defaultFontSize = (prefs[Keys.DEFAULT_FONT_SIZE] ?: 40).coerceIn(20, 96),
            defaultLineSpacing = (prefs[Keys.DEFAULT_LINE_SPACING] ?: 1.5f).coerceIn(1.2f, 2.0f),
            defaultColorPreset = PrompterColorPreset.fromId(prefs[Keys.DEFAULT_COLOR_PRESET]),
            defaultMirrored = prefs[Keys.DEFAULT_MIRRORED] ?: false,
            defaultLanguage = ScriptLanguage.fromId(prefs[Keys.DEFAULT_LANGUAGE]),
            defaultAspectRatio = VideoAspectRatio.fromId(prefs[Keys.DEFAULT_ASPECT_RATIO]),
            defaultResolution = VideoResolution.fromId(prefs[Keys.DEFAULT_RESOLUTION]),
            defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
            mirrorFrontCameraPreview = prefs[Keys.MIRROR_FRONT_PREVIEW] ?: true,
            saveVideoMirrored = prefs[Keys.SAVE_VIDEO_MIRRORED] ?: false,
            noiseReductionEnabled = prefs[Keys.NOISE_REDUCTION] ?: true,
            voiceSensitivity = (prefs[Keys.VOICE_SENSITIVITY] ?: 0.25f).coerceIn(0.05f, 0.85f),
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.65f).coerceIn(0.2f, 0.95f),
        )
    }

    suspend fun update(transform: (PromptEaseSettings) -> PromptEaseSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = PromptEaseSettings(
                themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.DARK,
                defaultScrollSpeed = (prefs[Keys.DEFAULT_SCROLL_SPEED] ?: 4).coerceIn(1, 10),
                defaultFontSize = (prefs[Keys.DEFAULT_FONT_SIZE] ?: 40).coerceIn(20, 96),
                defaultLineSpacing = (prefs[Keys.DEFAULT_LINE_SPACING] ?: 1.5f).coerceIn(1.2f, 2.0f),
                defaultColorPreset = PrompterColorPreset.fromId(prefs[Keys.DEFAULT_COLOR_PRESET]),
                defaultMirrored = prefs[Keys.DEFAULT_MIRRORED] ?: false,
                defaultLanguage = ScriptLanguage.fromId(prefs[Keys.DEFAULT_LANGUAGE]),
                defaultAspectRatio = VideoAspectRatio.fromId(prefs[Keys.DEFAULT_ASPECT_RATIO]),
                defaultResolution = VideoResolution.fromId(prefs[Keys.DEFAULT_RESOLUTION]),
                defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
                mirrorFrontCameraPreview = prefs[Keys.MIRROR_FRONT_PREVIEW] ?: true,
                saveVideoMirrored = prefs[Keys.SAVE_VIDEO_MIRRORED] ?: false,
                noiseReductionEnabled = prefs[Keys.NOISE_REDUCTION] ?: true,
                voiceSensitivity = (prefs[Keys.VOICE_SENSITIVITY] ?: 0.25f).coerceIn(0.05f, 0.85f),
                overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.65f).coerceIn(0.2f, 0.95f),
            )
            val updated = transform(current)
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.DEFAULT_SCROLL_SPEED] = updated.defaultScrollSpeed.coerceIn(1, 10)
            prefs[Keys.DEFAULT_FONT_SIZE] = updated.defaultFontSize.coerceIn(20, 96)
            prefs[Keys.DEFAULT_LINE_SPACING] = updated.defaultLineSpacing.coerceIn(1.2f, 2.0f)
            prefs[Keys.DEFAULT_COLOR_PRESET] = updated.defaultColorPreset.id
            prefs[Keys.DEFAULT_MIRRORED] = updated.defaultMirrored
            prefs[Keys.DEFAULT_LANGUAGE] = updated.defaultLanguage.id
            prefs[Keys.DEFAULT_ASPECT_RATIO] = updated.defaultAspectRatio.id
            prefs[Keys.DEFAULT_RESOLUTION] = updated.defaultResolution.id
            prefs[Keys.DEFAULT_FPS] = updated.defaultFps
            prefs[Keys.MIRROR_FRONT_PREVIEW] = updated.mirrorFrontCameraPreview
            prefs[Keys.SAVE_VIDEO_MIRRORED] = updated.saveVideoMirrored
            prefs[Keys.NOISE_REDUCTION] = updated.noiseReductionEnabled
            prefs[Keys.VOICE_SENSITIVITY] = updated.voiceSensitivity.coerceIn(0.05f, 0.85f)
            prefs[Keys.OVERLAY_OPACITY] = updated.overlayOpacity.coerceIn(0.2f, 0.95f)
        }
    }
}
