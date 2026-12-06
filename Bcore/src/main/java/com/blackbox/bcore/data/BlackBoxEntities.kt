package com.blackbox.bcore.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "virtual_profiles",
  indices = [Index(value = ["userId"], unique = true)],
)
data class VirtualProfileEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val userId: Int,
  val name: String,
  val badgeColorHex: String = "#38BDF8",
  val createdAt: Long = System.currentTimeMillis(),
  val isDefault: Boolean = false,
)

@Entity(
  tableName = "virtual_apps",
  foreignKeys =
    [
      ForeignKey(
        entity = VirtualProfileEntity::class,
        parentColumns = ["id"],
        childColumns = ["profileId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
  indices = [Index(value = ["profileId", "packageName"], unique = true)],
)
data class VirtualAppEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val profileId: Long,
  val packageName: String,
  val appName: String,
  val versionName: String,
  val versionCode: Long,
  val minSdk: Int,
  val targetSdk: Int,
  val apkPath: String,
  val iconPath: String?,
  val sha256: String,
  val crc32: Long,
  val abiSummary: String,
  val compatibilityStatus: String,
  val requestedPermissionsJoined: String,
  val activitiesJoined: String,
  val servicesJoined: String,
  val apkSizeBytes: Long,
  val dataSizeBytes: Long,
  val cacheSizeBytes: Long,
  val installedAt: Long = System.currentTimeMillis(),
  val lastLaunchedAt: Long = 0L,
  val launchCount: Int = 0,
  val isHostInstalled: Boolean = false,
)

@Entity(
  tableName = "virtual_sessions",
  indices = [Index(value = ["profileId", "packageName"], unique = true)],
)
data class VirtualSessionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val profileId: Long,
  val packageName: String,
  val appName: String,
  val processName: String,
  val state: String, // RUNNING, STOPPED, CRASHED
  val pidLabel: String,
  val startedAt: Long,
  val stoppedAt: Long = 0L,
  val lastError: String? = null,
  val restartCount: Int = 0,
)

@Entity(tableName = "engine_logs")
data class EngineLogEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestamp: Long = System.currentTimeMillis(),
  val level: String, // INFO, WARN, ERROR
  val tag: String,
  val message: String,
  val profileId: Long? = null,
  val packageName: String? = null,
)
