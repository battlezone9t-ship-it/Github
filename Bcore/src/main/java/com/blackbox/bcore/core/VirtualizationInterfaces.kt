package com.blackbox.bcore.core

import android.net.Uri
import com.blackbox.bcore.data.EngineLogEntity
import com.blackbox.bcore.data.VirtualAppEntity
import com.blackbox.bcore.data.VirtualProfileEntity
import com.blackbox.bcore.data.VirtualSessionEntity
import com.blackbox.mirror.AbiEvaluation
import java.io.File
import kotlinx.coroutines.flow.Flow

data class ImportProgress(
  val stage: String,
  val fraction: Float,
  val detail: String,
)

data class InspectedApk(
  val stagingFile: File,
  val packageName: String,
  val appName: String,
  val versionName: String,
  val versionCode: Long,
  val minSdk: Int,
  val targetSdk: Int,
  val sha256: String,
  val crc32: Long,
  val fileSizeBytes: Long,
  val hasDex: Boolean,
  val abiEvaluation: AbiEvaluation,
  val requestedPermissions: List<String>,
  val activities: List<String>,
  val services: List<String>,
  val iconPngBytes: ByteArray?,
  val isHostInstalled: Boolean,
  val existingVersionInProfile: String? = null,
) {
  val isCompatible: Boolean
    get() =
      hasDex &&
        abiEvaluation.status != com.blackbox.mirror.AbiCompatibilityStatus.ABI_INCOMPATIBLE
}

data class StorageSummary(
  val totalApkBytes: Long,
  val totalDataBytes: Long,
  val totalCacheBytes: Long,
  val totalSandboxBytes: Long,
)

sealed class LaunchOutcome {
  data class ContainerActive(
    val session: VirtualSessionEntity,
    val app: VirtualAppEntity,
    val hostLaunchAvailable: Boolean,
    val sandboxNotes: List<String>,
  ) : LaunchOutcome()

  data class Failed(
    val packageName: String,
    val reason: String,
  ) : LaunchOutcome()
}

data class BackupSummary(
  val profileCount: Int,
  val appCount: Int,
  val filesArchived: Int,
  val archiveBytes: Long,
)

interface IVUserManager {
  fun observeProfiles(): Flow<List<VirtualProfileEntity>>

  suspend fun ensureDefaultProfile(): VirtualProfileEntity

  suspend fun createProfile(name: String, badgeColorHex: String): Result<VirtualProfileEntity>

  suspend fun renameProfile(profileId: Long, newName: String): Result<Unit>

  suspend fun deleteProfile(profileId: Long): Result<Unit>
}

interface IVStorageManager {
  fun getSandboxRoot(): File

  fun getUserRoot(userId: Int): File

  fun getAppSandboxDir(userId: Int, packageName: String): File

  fun getAppApkFile(userId: Int, packageName: String): File

  fun getAppIconFile(userId: Int, packageName: String): File

  fun getAppDataDir(userId: Int, packageName: String): File

  fun getAppCacheDir(userId: Int, packageName: String): File

  fun getAppPrefsFile(userId: Int, packageName: String): File

  fun ensureAppSandbox(userId: Int, packageName: String): File

  fun calculateStorageMetrics(userId: Int, packageName: String): Triple<Long, Long, Long>

  fun clearAppCache(userId: Int, packageName: String): Long

  fun clearAllVirtualCaches(profiles: List<VirtualProfileEntity>): Long

  fun wipeAppSandbox(userId: Int, packageName: String): Boolean

  fun wipeUserSandbox(userId: Int): Boolean

  fun readSandboxPrefs(userId: Int, packageName: String): Map<String, String>

  fun writeSandboxPref(userId: Int, packageName: String, key: String, value: String): Boolean
}

interface IVPackageManager {
  fun observeAppsForProfile(profileId: Long): Flow<List<VirtualAppEntity>>

  fun observeAllApps(): Flow<List<VirtualAppEntity>>

  suspend fun inspectApkFromUri(
    uri: Uri,
    targetProfileId: Long,
    onProgress: (ImportProgress) -> Unit = {},
  ): Result<InspectedApk>

  suspend fun installOrUpdateInspectedApk(
    profileId: Long,
    inspected: InspectedApk,
    onProgress: (ImportProgress) -> Unit = {},
  ): Result<VirtualAppEntity>

  suspend fun uninstallApp(profileId: Long, packageName: String): Result<Unit>

  suspend fun refreshStorageMetrics(profileId: Long)
}

interface IVActivityManager {
  fun observeSessions(): Flow<List<VirtualSessionEntity>>

  fun observeRunningSessions(): Flow<List<VirtualSessionEntity>>

  suspend fun launchVirtualApp(profileId: Long, packageName: String): LaunchOutcome

  suspend fun stopVirtualApp(profileId: Long, packageName: String): Result<Unit>

  suspend fun restartVirtualApp(profileId: Long, packageName: String): LaunchOutcome

  suspend fun reportContainerCrash(
    profileId: Long,
    packageName: String,
    errorMessage: String,
  ): VirtualSessionEntity?

  suspend fun stopAllSessions()
}

interface IBackupRestoreManager {
  suspend fun exportBackupToUri(destinationUri: Uri): Result<BackupSummary>

  suspend fun restoreBackupFromUri(sourceUri: Uri): Result<BackupSummary>
}

interface IEngineLogger {
  fun observeLogs(): Flow<List<EngineLogEntity>>

  suspend fun log(
    level: String,
    tag: String,
    message: String,
    profileId: Long? = null,
    packageName: String? = null,
  )

  suspend fun clearLogs()
}
