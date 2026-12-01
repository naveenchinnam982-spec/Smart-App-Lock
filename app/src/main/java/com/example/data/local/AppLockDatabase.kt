package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LockedAppEntity::class,
        LockScheduleEntity::class,
        SecurityEventEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppLockDatabase : RoomDatabase() {

    abstract fun lockedAppDao(): LockedAppDao

    companion object {
        @Volatile
        private var INSTANCE: AppLockDatabase? = null

        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // Ensure extended columns exist on locked_apps without dropping user data
                val cursor = db.query("PRAGMA table_info(locked_apps)")
                val existingColumns = mutableSetOf<String>()
                cursor.use {
                    val nameIdx = it.getColumnIndex("name")
                    while (it.moveToNext()) {
                        if (nameIdx >= 0) existingColumns.add(it.getString(nameIdx))
                    }
                }
                if (!existingColumns.contains("customTimeout")) {
                    db.execSQL("ALTER TABLE locked_apps ADD COLUMN customTimeout TEXT")
                }
                if (!existingColumns.contains("biometricEnabled")) {
                    db.execSQL("ALTER TABLE locked_apps ADD COLUMN biometricEnabled INTEGER NOT NULL DEFAULT 1")
                }
                if (!existingColumns.contains("isGuestAllowed")) {
                    db.execSQL("ALTER TABLE locked_apps ADD COLUMN isGuestAllowed INTEGER NOT NULL DEFAULT 0")
                }
                if (!existingColumns.contains("isNotificationHidden")) {
                    db.execSQL("ALTER TABLE locked_apps ADD COLUMN isNotificationHidden INTEGER NOT NULL DEFAULT 0")
                }

                // Ensure lock_schedules and security_events tables exist safely
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lock_schedules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        packageName TEXT NOT NULL,
                        appName TEXT NOT NULL,
                        startHour INTEGER NOT NULL,
                        startMinute INTEGER NOT NULL,
                        endHour INTEGER NOT NULL,
                        endMinute INTEGER NOT NULL,
                        daysOfWeek TEXT NOT NULL,
                        isEnabled INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS security_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        timestamp INTEGER NOT NULL,
                        packageName TEXT NOT NULL,
                        appName TEXT NOT NULL,
                        failedAttempts INTEGER NOT NULL,
                        photoPath TEXT,
                        eventType TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppLockDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppLockDatabase::class.java,
                    "app_lock.db"
                ).addMigrations(MIGRATION_1_2).build().also {
                    INSTANCE = it
                }
            }
        }
    }
}
