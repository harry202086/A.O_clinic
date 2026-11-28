package com.aoclinic.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DrugEntity::class,
        NoteTemplateEntity::class,
        MedicalHistoryMemoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class SystemDatabase : RoomDatabase() {
    abstract fun drugDao(): DrugDao
    abstract fun noteTemplateDao(): NoteTemplateDao
    abstract fun medicalHistoryMemoryDao(): MedicalHistoryMemoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                android.util.Log.i("SystemDatabase", "RUNTIME_VERIFY: Starting Migration 1->2: Adding note_templates version")
                try {
                    db.execSQL("ALTER TABLE note_templates ADD COLUMN version INTEGER NOT NULL DEFAULT 0")
                } catch (_: Exception) {}
            }
        }
    }
}
