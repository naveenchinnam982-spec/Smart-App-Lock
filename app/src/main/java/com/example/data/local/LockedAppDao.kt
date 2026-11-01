package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LockedAppDao {

    // --- Locked Apps ---

    @Query("SELECT * FROM locked_apps ORDER BY appName ASC")
    fun getAllLockedApps(): Flow<List<LockedAppEntity>>

    @Query("SELECT * FROM locked_apps")
    suspend fun getAllLockedAppsSync(): List<LockedAppEntity>

    @Query("SELECT packageName FROM locked_apps")
    suspend fun getAllLockedPackageNames(): List<String>

    @Query("SELECT * FROM locked_apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getLockedApp(packageName: String): LockedAppEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM locked_apps WHERE packageName = :packageName LIMIT 1)")
    suspend fun isAppLocked(packageName: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLockedApp(app: LockedAppEntity)

    @Update
    suspend fun updateLockedApp(app: LockedAppEntity)

    @Query("DELETE FROM locked_apps WHERE packageName = :packageName")
    suspend fun deleteLockedApp(packageName: String)

    @Query("DELETE FROM locked_apps")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM locked_apps")
    fun getLockedAppsCount(): Flow<Int>

    // Guest Mode Allowed Apps
    @Query("SELECT packageName FROM locked_apps WHERE isGuestAllowed = 1")
    suspend fun getGuestAllowedPackageNames(): List<String>

    @Query("SELECT * FROM locked_apps WHERE isGuestAllowed = 1")
    fun getGuestAllowedAppsFlow(): Flow<List<LockedAppEntity>>

    // Notification Privacy Apps
    @Query("SELECT * FROM locked_apps WHERE isNotificationHidden = 1")
    fun getNotificationHiddenAppsFlow(): Flow<List<LockedAppEntity>>

    @Query("UPDATE locked_apps SET isNotificationHidden = :hidden WHERE packageName = :packageName")
    suspend fun setNotificationHidden(packageName: String, hidden: Boolean)

    @Query("UPDATE locked_apps SET isGuestAllowed = :allowed WHERE packageName = :packageName")
    suspend fun setGuestAllowed(packageName: String, allowed: Boolean)

    // --- Schedules ---

    @Query("SELECT * FROM lock_schedules ORDER BY appName ASC")
    fun getAllSchedules(): Flow<List<LockScheduleEntity>>

    @Query("SELECT * FROM lock_schedules WHERE isEnabled = 1")
    suspend fun getActiveSchedules(): List<LockScheduleEntity>

    @Query("SELECT * FROM lock_schedules WHERE packageName = :packageName")
    suspend fun getSchedulesForPackage(packageName: String): List<LockScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: LockScheduleEntity): Long

    @Query("DELETE FROM lock_schedules WHERE id = :id")
    suspend fun deleteSchedule(id: Long)

    @Query("UPDATE lock_schedules SET isEnabled = :enabled WHERE id = :id")
    suspend fun setScheduleEnabled(id: Long, enabled: Boolean)

    // --- Security Events & Intruder History ---

    @Query("SELECT * FROM security_events ORDER BY timestamp DESC")
    fun getAllSecurityEvents(): Flow<List<SecurityEventEntity>>

    @Query("SELECT * FROM security_events ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLastSecurityEvent(): SecurityEventEntity?

    @Query("SELECT COUNT(*) FROM security_events")
    fun getSecurityEventsCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSecurityEvent(event: SecurityEventEntity): Long

    @Query("DELETE FROM security_events")
    suspend fun clearAllSecurityEvents()
}
