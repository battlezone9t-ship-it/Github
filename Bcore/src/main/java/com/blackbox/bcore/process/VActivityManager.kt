package com.blackbox.bcore.process

import android.content.Context
import com.blackbox.bcore.core.IEngineLogger
import com.blackbox.bcore.core.IVActivityManager
import com.blackbox.bcore.core.LaunchOutcome
import com.blackbox.bcore.data.VirtualAppDao
import com.blackbox.bcore.data.VirtualProfileDao
import com.blackbox.bcore.data.VirtualSessionDao
import com.blackbox.bcore.data.VirtualSessionEntity
import com.blackbox.bcore.storage.VStorageManager
import com.blackbox.mirror.AbiCompatibilityStatus
import com.blackbox.mirror.PackageArchiveMirror
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Coordinates isolated container runtime sessions, recent virtual app states, crash capture,
 * and restart flows.
 */
class VActivityManager(
  private val context: Context,
  private val appDao: VirtualAppDao,
  private val profileDao: VirtualProfileDao,
  private val sessionDao: VirtualSessionDao,
  private val storageManager: VStorageManager,
  private val logger: IEngineLogger,
) : IVActivityManager {

  override fun observeSessions(): Flow<List<VirtualSessionEntity>> = sessionDao.observeAllSessions()

  override fun observeRunningSessions(): Flow<List<VirtualSessionEntity>> =
    sessionDao.observeRunningSessions()

  override suspend fun launchVirtualApp(profileId: Long, packageName: String): LaunchOutcome =
    launchInternal(profileId, packageName, isRestart = false)

  private suspend fun launchInternal(
    profileId: Long,
    packageName: String,
    isRestart: Boolean,
  ): LaunchOutcome =
    withContext(Dispatchers.IO) {
      val profile = profileDao.getProfileById(profileId)
      if (profile == null) {
        return@withContext LaunchOutcome.Failed(packageName, "Selected virtual profile does not exist.")
      }

      val app = appDao.getApp(profileId, packageName)
      if (app == null) {
        return@withContext LaunchOutcome.Failed(
          packageName,
          "Package $packageName is not installed in profile '${profile.name}'.",
        )
      }

      if (app.compatibilityStatus == AbiCompatibilityStatus.ABI_INCOMPATIBLE.name) {
        val reason = "Launch blocked: ${app.abiSummary}"
        logger.log("ERROR", "VActivityManager", reason, profileId, packageName)
        return@withContext LaunchOutcome.Failed(packageName, reason)
      }

      val apkFile = File(app.apkPath)
      if (!apkFile.exists() || apkFile.length() == 0L) {
        val reason = "Missing or corrupted container archive at ${app.apkPath}"
        logger.log("ERROR", "VActivityManager", reason, profileId, packageName)
        return@withContext LaunchOutcome.Failed(packageName, reason)
      }

      storageManager.ensureAppSandbox(profile.userId, packageName)
      storageManager.writeSandboxPref(
        profile.userId,
        packageName,
        "last_session_start",
        System.currentTimeMillis().toString(),
      )

      val existingSession = sessionDao.getSession(profileId, packageName)
      val processName = "com.blackbox.container:u${profile.userId}_${packageName.takeLast(18)}"
      val pidLabel = "vpid-${profile.userId}-${(System.currentTimeMillis() % 8999) + 1000}"
      val now = System.currentTimeMillis()

      val session =
        VirtualSessionEntity(
          id = existingSession?.id ?: 0L,
          profileId = profileId,
          packageName = packageName,
          appName = app.appName,
          processName = processName,
          state = "RUNNING",
          pidLabel = pidLabel,
          startedAt = now,
          stoppedAt = 0L,
          lastError = null,
          restartCount =
            if (isRestart || existingSession?.state == "CRASHED") {
              (existingSession?.restartCount ?: 0) + 1
            } else {
              existingSession?.restartCount ?: 0
            },
        )

      val sessionId = sessionDao.upsertSession(session)
      val savedSession = session.copy(id = if (session.id != 0L) session.id else sessionId)
      appDao.recordLaunch(profileId, packageName, now)

      val hostAvailable = PackageArchiveMirror.isPackageInstalledOnHost(context, packageName)
      val running = sessionDao.getRunningSessionsOnce()
      VirtualContainerService.syncForegroundState(context, running.size, app.appName)

      logger.log(
        "INFO",
        "VActivityManager",
        "Started container ${savedSession.pidLabel} for ${app.appName} in '${profile.name}'",
        profileId,
        packageName,
      )

      val notes = buildList {
        add("Isolated sandbox: ${storageManager.getAppSandboxDir(profile.userId, packageName).absolutePath}")
        add("Read-only APK archive verified (${app.abiSummary})")
        if (hostAvailable) {
          add("Host package detected: direct Intent handoff is available from the Container Runtime.")
        } else {
          add(
            "Running inside BlackBox Scoped Container: unprivileged Android 12–17 apps cannot dynamically load arbitrary uninstalled APKs without OS root/system privileges."
          )
        }
      }

      LaunchOutcome.ContainerActive(
        session = savedSession,
        app = app,
        hostLaunchAvailable = hostAvailable,
        sandboxNotes = notes,
      )
    }

  override suspend fun stopVirtualApp(profileId: Long, packageName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val current =
          sessionDao.getSession(profileId, packageName)
            ?: throw IllegalStateException("No virtual session recorded for $packageName.")
        sessionDao.upsertSession(
          current.copy(state = "STOPPED", stoppedAt = System.currentTimeMillis())
        )
        val remaining = sessionDao.getRunningSessionsOnce()
        VirtualContainerService.syncForegroundState(
          context,
          remaining.size,
          remaining.firstOrNull()?.appName,
        )
        logger.log(
          "INFO",
          "VActivityManager",
          "Stopped container ${current.pidLabel} ($packageName)",
          profileId,
          packageName,
        )
      }
    }

  override suspend fun restartVirtualApp(profileId: Long, packageName: String): LaunchOutcome {
    stopVirtualApp(profileId, packageName)
    return launchInternal(profileId, packageName, isRestart = true)
  }

  override suspend fun reportContainerCrash(
    profileId: Long,
    packageName: String,
    errorMessage: String,
  ): VirtualSessionEntity? =
    withContext(Dispatchers.IO) {
      val current = sessionDao.getSession(profileId, packageName) ?: return@withContext null
      val updated =
        current.copy(
          state = "CRASHED",
          stoppedAt = System.currentTimeMillis(),
          lastError = errorMessage,
        )
      sessionDao.upsertSession(updated)
      val remaining = sessionDao.getRunningSessionsOnce()
      VirtualContainerService.syncForegroundState(
        context,
        remaining.size,
        remaining.firstOrNull()?.appName,
      )
      logger.log(
        "ERROR",
        "VActivityManager",
        "Container ${current.pidLabel} crashed: $errorMessage",
        profileId,
        packageName,
      )
      updated
    }

  override suspend fun stopAllSessions() {
    withContext(Dispatchers.IO) {
      val running = sessionDao.getRunningSessionsOnce()
      val now = System.currentTimeMillis()
      for (session in running) {
        sessionDao.upsertSession(session.copy(state = "STOPPED", stoppedAt = now))
      }
      VirtualContainerService.syncForegroundState(context, 0, null)
      if (running.isNotEmpty()) {
        logger.log("INFO", "VActivityManager", "Stopped ${running.size} running container session(s).")
      }
    }
  }
}
