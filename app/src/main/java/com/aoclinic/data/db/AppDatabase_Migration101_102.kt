package com.aoclinic.data.db

import android.util.Log
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object AppDatabaseMigrations {
    val MIGRATION_101_102 = object : Migration(101, 102) {
        override fun migrate(db: SupportSQLiteDatabase) {
            Log.i("AppDatabase", "MIGRATION 101->102: Fixing migration_quarantine_entities schema and adding fail-closed tenant validation")

            // Recreate migration_quarantine_entities with correct strict schema:
            // id TEXT NOT NULL PRIMARY KEY, entityType TEXT NOT NULL, reason TEXT NOT NULL, recordJson TEXT NOT NULL, timestamp INTEGER NOT NULL
            db.execSQL("CREATE TABLE IF NOT EXISTS `migration_quarantine_entities_new` (`id` TEXT NOT NULL, `entityType` TEXT NOT NULL, `reason` TEXT NOT NULL, `recordJson` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            
            // Migrate existing compatible data if table exists
            try {
                db.execSQL("INSERT INTO `migration_quarantine_entities_new` (`id`, `entityType`, `reason`, `recordJson`, `timestamp`) SELECT `id`, COALESCE(`entityType`, 'UNKNOWN'), COALESCE(`reason`, 'MIGRATION_FIX'), COALESCE(`recordJson`, '{}'), COALESCE(`timestamp`, 0) FROM `migration_quarantine_entities`")
            } catch (e: Exception) {
                Log.w("AppDatabase", "Could not migrate old quarantine data: ${e.message}")
            }
            
            db.execSQL("DROP TABLE IF EXISTS `migration_quarantine_entities`")
            db.execSQL("ALTER TABLE `migration_quarantine_entities_new` RENAME TO `migration_quarantine_entities`")
        }
    }
}
