package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PromptEaseDao {
    // Folders
    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY name ASC")
    suspend fun getAllFolders(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: String)

    @Query("UPDATE scripts SET folderId = NULL WHERE folderId = :folderId")
    suspend fun unfileScriptsInFolder(folderId: String)

    // Scripts
    @Query("SELECT * FROM scripts ORDER BY updatedAt DESC")
    fun observeScripts(): Flow<List<ScriptEntity>>

    @Query("SELECT * FROM scripts ORDER BY updatedAt DESC")
    suspend fun getAllScripts(): List<ScriptEntity>

    @Query("SELECT * FROM scripts WHERE id = :scriptId")
    suspend fun getScriptById(scriptId: String): ScriptEntity?

    @Query("SELECT * FROM scripts WHERE id = :scriptId")
    fun observeScriptById(scriptId: String): Flow<ScriptEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScript(script: ScriptEntity)

    @Update
    suspend fun updateScript(script: ScriptEntity)

    @Query("DELETE FROM scripts WHERE id = :scriptId")
    suspend fun deleteScriptById(scriptId: String)

    // Recordings
    @Query("SELECT * FROM recordings ORDER BY createdAt DESC")
    fun observeRecordings(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :recordingId")
    suspend fun getRecordingById(recordingId: String): RecordingEntity?

    @Query("SELECT * FROM recordings WHERE id = :recordingId")
    fun observeRecordingById(recordingId: String): Flow<RecordingEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecording(recording: RecordingEntity)

    @Query("DELETE FROM recordings WHERE id = :recordingId")
    suspend fun deleteRecordingById(recordingId: String)
}
