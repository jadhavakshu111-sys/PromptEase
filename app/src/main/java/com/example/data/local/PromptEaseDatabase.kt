package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [FolderEntity::class, ScriptEntity::class, RecordingEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PromptEaseDatabase : RoomDatabase() {
    abstract fun dao(): PromptEaseDao

    companion object {
        @Volatile
        private var INSTANCE: PromptEaseDatabase? = null

        fun getInstance(context: Context): PromptEaseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PromptEaseDatabase::class.java,
                    "promptease.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
