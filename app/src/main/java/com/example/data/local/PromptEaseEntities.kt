package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "scripts")
data class ScriptEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val folderId: String? = null,
    val language: String = "en",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey val id: String,
    val scriptId: String? = null,
    val title: String,
    val filePath: String,
    val cleanedFilePath: String? = null,
    val thumbnailPath: String? = null,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val retakeMarkersJson: String = "[]",
    val aspectRatio: String = "9:16",
    val resolution: String = "1080p",
    val fps: Int = 30,
    val isUsingCleanedAudio: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)
