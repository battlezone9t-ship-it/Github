package com.blackbox.bcore.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VirtualProfileDao {
  @Query("SELECT * FROM virtual_profiles ORDER BY userId ASC")
  fun observeProfiles(): Flow<List<VirtualProfileEntity>>

  @Query("SELECT * FROM virtual_profiles ORDER BY userId ASC")
  suspend fun getProfilesOnce(): List<VirtualProfileEntity>

  @Query("SELECT * FROM virtual_profiles WHERE id = :profileId LIMIT 1")
  suspend fun getProfileById(profileId: Long): VirtualProfileEntity?

  @Query("SELECT MAX(userId) FROM virtual_profiles")
  suspend fun getMaxUserId(): Int?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertProfile(profile: VirtualProfileEntity): Long

  @Update suspend fun updateProfile(profile: VirtualProfileEntity)

  @Query("DELETE FROM virtual_profiles WHERE id = :profileId")
  suspend fun deleteProfileById(profileId: Long)
}

@Dao
interface VirtualAppDao {
  @Query("SELECT * FROM virtual_apps WHERE profileId = :profileId ORDER BY lastLaunchedAt DESC, installedAt DESC")
  fun observeAppsForProfile(profileId: Long): Flow<List<VirtualAppEntity>>

  @Query("SELECT * FROM virtual_apps ORDER BY lastLaunchedAt DESC, installedAt DESC")
  fun observeAllApps(): Flow<List<VirtualAppEntity>>

  @Query("SELECT * FROM virtual_apps WHERE profileId = :profileId ORDER BY installedAt DESC")
  suspend fun getAppsForProfileOnce(profileId: Long): List<VirtualAppEntity>

  @Query("SELECT * FROM virtual_apps")
  suspend fun getAllAppsOnce(): List<VirtualAppEntity>

  @Query("SELECT * FROM virtual_apps WHERE profileId = :profileId AND packageName = :packageName LIMIT 1")
  suspend fun getApp(profileId: Long, packageName: String): VirtualAppEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertApp(app: VirtualAppEntity): Long

  @Query("DELETE FROM virtual_apps WHERE profileId = :profileId AND packageName = :packageName")
  suspend fun deleteApp(profileId: Long, packageName: String)

  @Query(
    "UPDATE virtual_apps SET dataSizeBytes = :dataBytes, cacheSizeBytes = :cacheBytes WHERE profileId = :profileId AND packageName = :packageName"
  )
  suspend fun updateStorageMetrics(
    profileId: Long,
    packageName: String,
    dataBytes: Long,
    cacheBytes: Long,
  )

  @Query(
    "UPDATE virtual_apps SET lastLaunchedAt = :timestamp, launchCount = launchCount + 1 WHERE profileId = :profileId AND packageName = :packageName"
  )
  suspend fun recordLaunch(profileId: Long, packageName: String, timestamp: Long)
}

@Dao
interface VirtualSessionDao {
  @Query("SELECT * FROM virtual_sessions ORDER BY startedAt DESC")
  fun observeAllSessions(): Flow<List<VirtualSessionEntity>>

  @Query("SELECT * FROM virtual_sessions WHERE state = 'RUNNING' ORDER BY startedAt DESC")
  fun observeRunningSessions(): Flow<List<VirtualSessionEntity>>

  @Query("SELECT * FROM virtual_sessions WHERE profileId = :profileId AND packageName = :packageName LIMIT 1")
  suspend fun getSession(profileId: Long, packageName: String): VirtualSessionEntity?

  @Query("SELECT * FROM virtual_sessions WHERE state = 'RUNNING'")
  suspend fun getRunningSessionsOnce(): List<VirtualSessionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSession(session: VirtualSessionEntity): Long

  @Query("DELETE FROM virtual_sessions WHERE profileId = :profileId")
  suspend fun deleteSessionsForProfile(profileId: Long)

  @Query("DELETE FROM virtual_sessions WHERE profileId = :profileId AND packageName = :packageName")
  suspend fun deleteSession(profileId: Long, packageName: String)
}

@Dao
interface EngineLogDao {
  @Query("SELECT * FROM engine_logs ORDER BY id DESC LIMIT 200")
  fun observeRecentLogs(): Flow<List<EngineLogEntity>>

  @Query("SELECT * FROM engine_logs ORDER BY id DESC LIMIT 500")
  suspend fun getRecentLogsOnce(): List<EngineLogEntity>

  @Insert suspend fun insertLog(log: EngineLogEntity): Long

  @Query("DELETE FROM engine_logs")
  suspend fun clearLogs()
}
