package com.blackbox.bcore

import android.content.Context
import com.blackbox.bcore.backup.BackupRestoreManager
import com.blackbox.bcore.core.EngineLogger
import com.blackbox.bcore.core.StorageSummary
import com.blackbox.bcore.data.BlackBoxDatabase
import com.blackbox.bcore.data.VirtualAppEntity
import com.blackbox.bcore.pm.VPackageManager
import com.blackbox.bcore.process.VActivityManager
import com.blackbox.bcore.storage.VStorageManager
import com.blackbox.bcore.user.VUserManager

/**
 * Modular BlackBox Next Virtualization Engine entry point wiring Room persistence, virtual user
 * profiles, APK container management, storage sandboxing, lifecycle coordination, and backup.
 */
class BlackBoxCore private constructor(
  context: Context,
  val database: BlackBoxDatabase,
) {
  val appContext: Context = context.applicationContext
  val logger: EngineLogger = EngineLogger(database.logDao())
  val storageManager: VStorageManager = VStorageManager(appContext)
  val userManager: VUserManager =
    VUserManager(database.profileDao(), database.sessionDao(), storageManager, logger)
  val packageManager: VPackageManager =
    VPackageManager(
      appContext,
      database.appDao(),
      database.profileDao(),
      database.sessionDao(),
      storageManager,
      logger,
    )
  val activityManager: VActivityManager =
    VActivityManager(
      appContext,
      database.appDao(),
      database.profileDao(),
      database.sessionDao(),
      storageManager,
      logger,
    )
  val backupRestoreManager: BackupRestoreManager =
    BackupRestoreManager(
      appContext,
      database.profileDao(),
      database.appDao(),
      storageManager,
      logger,
    )

  fun computeStorageSummary(apps: List<VirtualAppEntity>): StorageSummary {
    val apk = apps.sumOf { it.apkSizeBytes }
    val data = apps.sumOf { it.dataSizeBytes }
    val cache = apps.sumOf { it.cacheSizeBytes }
    return StorageSummary(
      totalApkBytes = apk,
      totalDataBytes = data,
      totalCacheBytes = cache,
      totalSandboxBytes = apk + data + cache,
    )
  }

  companion object {
    @Volatile private var instance: BlackBoxCore? = null

    fun get(context: Context): BlackBoxCore {
      return instance
        ?: synchronized(this) {
          instance
            ?: BlackBoxCore(context.applicationContext, BlackBoxDatabase.getInstance(context))
              .also { instance = it }
        }
    }

    fun createForTesting(context: Context, database: BlackBoxDatabase): BlackBoxCore {
      return BlackBoxCore(context.applicationContext, database)
    }
  }
}
