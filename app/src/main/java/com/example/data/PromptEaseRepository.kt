package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.example.data.local.FolderEntity
import com.example.data.local.PromptEaseDao
import com.example.data.local.PromptEaseDatabase
import com.example.data.local.RecordingEntity
import com.example.data.local.ScriptEntity
import com.example.data.local.SettingsDataStore
import com.example.data.model.PromptEaseSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class PromptEaseRepository(
    private val context: Context,
    private val dao: PromptEaseDao = PromptEaseDatabase.getInstance(context).dao(),
    private val settingsStore: SettingsDataStore = SettingsDataStore(context),
) {
    val foldersFlow: Flow<List<FolderEntity>> = dao.observeFolders()
    val scriptsFlow: Flow<List<ScriptEntity>> = dao.observeScripts()
    val recordingsFlow: Flow<List<RecordingEntity>> = dao.observeRecordings()
    val settingsFlow: Flow<PromptEaseSettings> = settingsStore.settingsFlow

    fun observeScript(scriptId: String): Flow<ScriptEntity?> = dao.observeScriptById(scriptId)
    fun observeRecording(recordingId: String): Flow<RecordingEntity?> = dao.observeRecordingById(recordingId)

    suspend fun getScript(scriptId: String): ScriptEntity? = dao.getScriptById(scriptId)
    suspend fun getRecording(recordingId: String): RecordingEntity? = dao.getRecordingById(recordingId)

    suspend fun createFolder(name: String): FolderEntity {
        val folder = FolderEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            createdAt = System.currentTimeMillis(),
        )
        dao.upsertFolder(folder)
        return folder
    }

    suspend fun renameFolder(folder: FolderEntity, newName: String) {
        dao.upsertFolder(folder.copy(name = newName.trim()))
    }

    suspend fun deleteFolder(folderId: String) {
        dao.unfileScriptsInFolder(folderId)
        dao.deleteFolderById(folderId)
    }

    suspend fun createScript(
        title: String = "Untitled Script",
        content: String = "",
        folderId: String? = null,
        language: String = "en",
    ): ScriptEntity {
        val now = System.currentTimeMillis()
        val script = ScriptEntity(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Untitled Script" },
            content = content,
            folderId = folderId,
            language = language,
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertScript(script)
        return script
    }

    suspend fun saveScript(script: ScriptEntity) {
        dao.upsertScript(script.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun moveScriptToFolder(scriptId: String, folderId: String?) {
        val existing = dao.getScriptById(scriptId) ?: return
        dao.upsertScript(existing.copy(folderId = folderId, updatedAt = System.currentTimeMillis()))
    }

    suspend fun duplicateScript(script: ScriptEntity): ScriptEntity {
        val now = System.currentTimeMillis()
        val copy = script.copy(
            id = UUID.randomUUID().toString(),
            title = "${script.title} (Copy)",
            createdAt = now,
            updatedAt = now,
        )
        dao.upsertScript(copy)
        return copy
    }

    suspend fun deleteScript(scriptId: String) {
        dao.deleteScriptById(scriptId)
    }

    fun getRecordingsDir(): File {
        val dir = File(context.filesDir, "recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createRecordingOutputFile(extension: String = "mp4"): File {
        return File(getRecordingsDir(), "rec_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$extension")
    }

    suspend fun saveRecording(recording: RecordingEntity): RecordingEntity = withContext(Dispatchers.IO) {
        val file = File(recording.filePath)
        val duration = if (recording.durationMs > 0L) recording.durationMs else probeDurationMs(file)
        val thumbPath = recording.thumbnailPath ?: generateThumbnail(file, recording.id)
        val sizeBytes = file.length() + (recording.cleanedFilePath?.let { File(it).length() } ?: 0L)
        val finalized = recording.copy(
            durationMs = duration,
            sizeBytes = sizeBytes,
            thumbnailPath = thumbPath,
        )
        dao.upsertRecording(finalized)
        finalized
    }

    suspend fun updateRecording(recording: RecordingEntity) = withContext(Dispatchers.IO) {
        val mainSize = File(recording.filePath).takeIf { it.exists() }?.length() ?: 0L
        val cleanedSize = recording.cleanedFilePath?.let { File(it).takeIf { f -> f.exists() }?.length() ?: 0L } ?: 0L
        val duration = probeDurationMs(File(recording.filePath)).takeIf { it > 0L } ?: recording.durationMs
        val thumb = generateThumbnail(File(recording.filePath), recording.id) ?: recording.thumbnailPath
        dao.upsertRecording(
            recording.copy(
                durationMs = duration,
                sizeBytes = mainSize + cleanedSize,
                thumbnailPath = thumb,
            )
        )
    }

    suspend fun deleteRecording(recording: RecordingEntity) = withContext(Dispatchers.IO) {
        File(recording.filePath).takeIf { it.exists() }?.delete()
        recording.cleanedFilePath?.let { File(it).takeIf { f -> f.exists() }?.delete() }
        recording.thumbnailPath?.let { File(it).takeIf { f -> f.exists() }?.delete() }
        dao.deleteRecordingById(recording.id)
    }

    suspend fun discardTempRecording(recording: RecordingEntity) = withContext(Dispatchers.IO) {
        File(recording.filePath).takeIf { it.exists() }?.delete()
        recording.cleanedFilePath?.let { File(it).takeIf { f -> f.exists() }?.delete() }
        recording.thumbnailPath?.let { File(it).takeIf { f -> f.exists() }?.delete() }
        dao.deleteRecordingById(recording.id)
    }

    suspend fun updateSettings(transform: (PromptEaseSettings) -> PromptEaseSettings) {
        settingsStore.update(transform)
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val folders = dao.getAllFolders()
        val scripts = dao.getAllScripts()
        val root = JSONObject().apply {
            put("app", "PromptEase")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("folders", JSONArray().apply {
                folders.forEach { f ->
                    put(JSONObject().apply {
                        put("id", f.id)
                        put("name", f.name)
                        put("createdAt", f.createdAt)
                    })
                }
            })
            put("scripts", JSONArray().apply {
                scripts.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("title", s.title)
                        put("content", s.content)
                        put("folderId", s.folderId ?: JSONObject.NULL)
                        put("language", s.language)
                        put("createdAt", s.createdAt)
                        put("updatedAt", s.updatedAt)
                    })
                }
            })
        }
        root.toString(2)
    }

    suspend fun importBackupJson(jsonText: String): Result<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject(jsonText)
            val foldersArr = root.optJSONArray("folders") ?: JSONArray()
            val scriptsArr = root.optJSONArray("scripts") ?: JSONArray()
            var importedFolders = 0
            var importedScripts = 0

            for (i in 0 until foldersArr.length()) {
                val obj = foldersArr.getJSONObject(i)
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                val name = obj.optString("name").trim()
                if (name.isNotEmpty()) {
                    dao.upsertFolder(
                        FolderEntity(
                            id = id,
                            name = name,
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                    importedFolders++
                }
            }

            for (i in 0 until scriptsArr.length()) {
                val obj = scriptsArr.getJSONObject(i)
                val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                val title = obj.optString("title").ifBlank { "Imported Script" }
                val content = obj.optString("content", "")
                val folderId = if (obj.isNull("folderId")) null else obj.optString("folderId").takeIf { it.isNotBlank() }
                val lang = obj.optString("language", "en")
                val now = System.currentTimeMillis()
                dao.upsertScript(
                    ScriptEntity(
                        id = id,
                        title = title,
                        content = content,
                        folderId = folderId,
                        language = lang,
                        createdAt = obj.optLong("createdAt", now),
                        updatedAt = obj.optLong("updatedAt", now),
                    )
                )
                importedScripts++
            }
            importedFolders to importedScripts
        }
    }

    private fun probeDurationMs(file: File): Long {
        if (!file.exists()) return 0L
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun generateThumbnail(videoFile: File, recordingId: String): String? {
        if (!videoFile.exists()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val bitmap = retriever.getFrameAtTime(200_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            val thumbFile = File(getRecordingsDir(), "thumb_${recordingId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(thumbFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            bitmap.recycle()
            thumbFile.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
