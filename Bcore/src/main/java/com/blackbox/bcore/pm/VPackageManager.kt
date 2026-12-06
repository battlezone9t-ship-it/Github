package com.blackbox.bcore.pm

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import com.blackbox.bcore.core.IEngineLogger
import com.blackbox.bcore.core.IVPackageManager
import com.blackbox.bcore.core.ImportProgress
import com.blackbox.bcore.core.InspectedApk
import com.blackbox.bcore.data.VirtualAppDao
import com.blackbox.bcore.data.VirtualAppEntity
import com.blackbox.bcore.data.VirtualProfileDao
import com.blackbox.bcore.data.VirtualSessionDao
import com.blackbox.bcore.storage.VStorageManager
import com.blackbox.mirror.AbiCompatibilityMirror
import com.blackbox.mirror.PackageArchiveMirror
import com.blackbox.nativeengine.NativeEngine
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Validates, parses, installs, updates, and removes APK containers per virtual profile using
 * Storage Access Framework (SAF) streams and documented Android PackageManager APIs.
 */
class VPackageManager(
  private val context: Context,
  private val appDao: VirtualAppDao,
  private val profileDao: VirtualProfileDao,
  private val sessionDao: VirtualSessionDao,
  private val storageManager: VStorageManager,
  private val logger: IEngineLogger,
) : IVPackageManager {

  override fun observeAppsForProfile(profileId: Long): Flow<List<VirtualAppEntity>> =
    appDao.observeAppsForProfile(profileId)

  override fun observeAllApps(): Flow<List<VirtualAppEntity>> = appDao.observeAllApps()

  override suspend fun inspectApkFromUri(
    uri: Uri,
    targetProfileId: Long,
    onProgress: (ImportProgress) -> Unit,
  ): Result<InspectedApk> =
    withContext(Dispatchers.IO) {
      runCatching {
        onProgress(ImportProgress("Reading SAF Stream", 0.12f, "Copying selected APK into staging..."))
        val stagingFile = File(storageManager.getStagingDir(), "import_${System.currentTimeMillis()}.apk")
        val inputStream =
          context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open selected APK stream.")

        val digest = MessageDigest.getInstance("SHA-256")
        var totalBytes = 0L
        inputStream.use { input ->
          FileOutputStream(stagingFile).use { output ->
            val buf = ByteArray(16 * 1024)
            while (true) {
              val read = input.read(buf)
              if (read <= 0) break
              output.write(buf, 0, read)
              digest.update(buf, 0, read)
              totalBytes += read
            }
          }
        }

        if (totalBytes < 128L) {
          stagingFile.delete()
          throw IllegalArgumentException("Selected file is empty or too small to be a valid APK.")
        }

        inspectStagingApkFile(
          stagingFile = stagingFile,
          sha256 = digest.digest().joinToString("") { "%02x".format(it) },
          targetProfileId = targetProfileId,
          onProgress = onProgress,
        )
      }.onFailure { err ->
        logger.log("ERROR", "VPackageManager", "APK inspection failed: ${err.message}", targetProfileId)
      }
    }

  suspend fun inspectApkFile(
    apkFile: File,
    targetProfileId: Long,
    onProgress: (ImportProgress) -> Unit = {},
  ): Result<InspectedApk> =
    withContext(Dispatchers.IO) {
      runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        apkFile.inputStream().use { input ->
          val buf = ByteArray(16 * 1024)
          while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
          }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        val stagingCopy =
          File(storageManager.getStagingDir(), "import_${System.currentTimeMillis()}.apk").apply {
            apkFile.copyTo(this, overwrite = true)
          }
        inspectStagingApkFile(stagingCopy, sha, targetProfileId, onProgress)
      }
    }

  private suspend fun inspectStagingApkFile(
    stagingFile: File,
    sha256: String,
    targetProfileId: Long,
    onProgress: (ImportProgress) -> Unit,
  ): InspectedApk {
    onProgress(ImportProgress("Validating Container", 0.38f, "Verifying ZIP structure, manifest, DEX, and ELF ABIs..."))

    // Verify ZIP signature PK\x03\x04
    val header = ByteArray(4)
    stagingFile.inputStream().use { it.read(header) }
    val isZip =
      header[0] == 0x50.toByte() &&
        header[1] == 0x4B.toByte() &&
        header[2] == 0x03.toByte() &&
        header[3] == 0x04.toByte()
    if (!isZip) {
      stagingFile.delete()
      throw IllegalArgumentException("Corrupted or invalid APK: missing ZIP archive header.")
    }

    var hasManifest = false
    var hasDex = false
    val discoveredAbis = linkedSetOf<String>()
    var sampleSoCrc = 0L

    ZipFile(stagingFile).use { zip ->
      val entries = zip.entries()
      while (entries.hasMoreElements()) {
        val entry = entries.nextElement()
        val name = entry.name
        if (name == "AndroidManifest.xml") hasManifest = true
        if (name.startsWith("classes") && name.endsWith(".dex")) hasDex = true
        if (name.startsWith("lib/") && name.endsWith(".so")) {
          val parts = name.split('/')
          if (parts.size >= 3) {
            val folderAbi = parts[1]
            // Validate ELF header via NativeEngine
            zip.getInputStream(entry).use { soStream ->
              val elfBytes = ByteArray(24)
              val count = soStream.read(elfBytes)
              if (count >= 20) {
                val elf = NativeEngine.inspectElfHeader(elfBytes)
                if (elf.isValidElf) {
                  discoveredAbis.add(folderAbi)
                  if (sampleSoCrc == 0L) {
                    sampleSoCrc = NativeEngine.computeCrc32(elfBytes)
                  }
                }
              }
            }
          }
        }
      }
    }

    if (!hasManifest) {
      stagingFile.delete()
      throw IllegalArgumentException("Invalid archive: AndroidManifest.xml is missing.")
    }

    onProgress(ImportProgress("Parsing Metadata", 0.68f, "Reading package name, version, permissions, and icon..."))
    val archiveDetails =
      PackageArchiveMirror.inspectArchive(context, stagingFile.absolutePath)
        ?: run {
          stagingFile.delete()
          throw IllegalArgumentException("Corrupted APK: Android PackageManager failed to parse manifest.")
        }

    val abiEval = AbiCompatibilityMirror.evaluateApkAbis(discoveredAbis.toList())
    val existing = appDao.getApp(targetProfileId, archiveDetails.packageName)
    val hostInstalled = PackageArchiveMirror.isPackageInstalledOnHost(context, archiveDetails.packageName)
    val crc32 =
      if (sampleSoCrc != 0L) sampleSoCrc
      else NativeEngine.computeCrc32(archiveDetails.packageName.toByteArray())

    onProgress(ImportProgress("Inspection Complete", 1.0f, "Ready to install ${archiveDetails.appLabel}"))

    return InspectedApk(
      stagingFile = stagingFile,
      packageName = archiveDetails.packageName,
      appName = archiveDetails.appLabel,
      versionName = archiveDetails.versionName,
      versionCode = archiveDetails.versionCode,
      minSdk = archiveDetails.minSdkVersion,
      targetSdk = archiveDetails.targetSdkVersion,
      sha256 = sha256,
      crc32 = crc32,
      fileSizeBytes = stagingFile.length(),
      hasDex = hasDex,
      abiEvaluation = abiEval,
      requestedPermissions = archiveDetails.requestedPermissions,
      activities = archiveDetails.declaredActivities,
      services = archiveDetails.declaredServices,
      iconPngBytes = drawableToPngBytes(archiveDetails.iconDrawable),
      isHostInstalled = hostInstalled,
      existingVersionInProfile = existing?.versionName,
    )
  }

  override suspend fun installOrUpdateInspectedApk(
    profileId: Long,
    inspected: InspectedApk,
    onProgress: (ImportProgress) -> Unit,
  ): Result<VirtualAppEntity> =
    withContext(Dispatchers.IO) {
      runCatching {
        val profile =
          profileDao.getProfileById(profileId)
            ?: throw IllegalStateException("Target virtual profile ($profileId) not found.")

        if (!inspected.isCompatible) {
          throw IllegalArgumentException(
            if (!inspected.hasDex) "APK does not contain executable classes.dex bytecode."
            else inspected.abiEvaluation.summary,
          )
        }

        onProgress(
          ImportProgress(
            "Provisioning Sandbox",
            0.35f,
            "Creating isolated container for ${profile.name}...",
          )
        )
        storageManager.ensureAppSandbox(profile.userId, inspected.packageName)

        onProgress(
          ImportProgress(
            "Installing Container Archive",
            0.70f,
            "Storing read-only base.apk inside ${profile.name}...",
          )
        )
        val destApk = storageManager.getAppApkFile(profile.userId, inspected.packageName)
        if (destApk.exists()) {
          destApk.setWritable(true)
        }
        inspected.stagingFile.copyTo(destApk, overwrite = true)
        // Enforce read-only APK archive on disk (Android 14+ W^X hygiene)
        destApk.setReadOnly()
        inspected.stagingFile.delete()

        val iconFile = storageManager.getAppIconFile(profile.userId, inspected.packageName)
        val iconPath =
          if (inspected.iconPngBytes != null) {
            iconFile.writeBytes(inspected.iconPngBytes)
            iconFile.absolutePath
          } else {
            iconFile.takeIf { it.exists() }?.absolutePath
          }

        storageManager.writeSandboxPref(
          profile.userId,
          inspected.packageName,
          "installed_version",
          "${inspected.versionName} (${inspected.versionCode})",
        )

        val existing = appDao.getApp(profileId, inspected.packageName)
        val (apkBytes, dataBytes, cacheBytes) =
          storageManager.calculateStorageMetrics(profile.userId, inspected.packageName)

        val entity =
          VirtualAppEntity(
            id = existing?.id ?: 0L,
            profileId = profileId,
            packageName = inspected.packageName,
            appName = inspected.appName,
            versionName = inspected.versionName,
            versionCode = inspected.versionCode,
            minSdk = inspected.minSdk,
            targetSdk = inspected.targetSdk,
            apkPath = destApk.absolutePath,
            iconPath = iconPath,
            sha256 = inspected.sha256,
            crc32 = inspected.crc32,
            abiSummary = inspected.abiEvaluation.summary,
            compatibilityStatus = inspected.abiEvaluation.status.name,
            requestedPermissionsJoined = inspected.requestedPermissions.joinToString("\n"),
            activitiesJoined = inspected.activities.joinToString("\n"),
            servicesJoined = inspected.services.joinToString("\n"),
            apkSizeBytes = apkBytes,
            dataSizeBytes = dataBytes,
            cacheSizeBytes = cacheBytes,
            installedAt = existing?.installedAt ?: System.currentTimeMillis(),
            lastLaunchedAt = existing?.lastLaunchedAt ?: 0L,
            launchCount = existing?.launchCount ?: 0,
            isHostInstalled = inspected.isHostInstalled,
          )

        val rowId = appDao.upsertApp(entity)
        val saved = entity.copy(id = if (entity.id != 0L) entity.id else rowId)
        val verb = if (existing != null) "Updated" else "Installed"
        logger.log(
          "INFO",
          "VPackageManager",
          "$verb ${saved.appName} (${saved.packageName} v${saved.versionName}) in ${profile.name}",
          profileId,
          saved.packageName,
        )
        onProgress(ImportProgress("Complete", 1.0f, "$verb ${saved.appName} successfully."))
        saved
      }.onFailure { err ->
        inspected.stagingFile.delete()
        logger.log("ERROR", "VPackageManager", "Install failed: ${err.message}", profileId, inspected.packageName)
      }
    }

  override suspend fun uninstallApp(profileId: Long, packageName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val profile =
          profileDao.getProfileById(profileId)
            ?: throw IllegalStateException("Profile not found.")
        sessionDao.deleteSession(profileId, packageName)
        appDao.deleteApp(profileId, packageName)
        storageManager.wipeAppSandbox(profile.userId, packageName)
        logger.log(
          "INFO",
          "VPackageManager",
          "Removed $packageName from ${profile.name} and wiped isolated sandbox.",
          profileId,
          packageName,
        )
      }
    }

  override suspend fun refreshStorageMetrics(profileId: Long) {
    withContext(Dispatchers.IO) {
      val profile = profileDao.getProfileById(profileId) ?: return@withContext
      val apps = appDao.getAppsForProfileOnce(profileId)
      for (app in apps) {
        val (_, dataBytes, cacheBytes) =
          storageManager.calculateStorageMetrics(profile.userId, app.packageName)
        appDao.updateStorageMetrics(profileId, app.packageName, dataBytes, cacheBytes)
      }
    }
  }

  private fun drawableToPngBytes(drawable: Drawable?): ByteArray? {
    if (drawable == null) return null
    return runCatching {
      val bitmap =
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
          drawable.bitmap
        } else {
          val w = drawable.intrinsicWidth.coerceIn(48, 192)
          val h = drawable.intrinsicHeight.coerceIn(48, 192)
          Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bmp ->
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
          }
        }
      ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        out.toByteArray()
      }
    }.getOrNull()
  }
}
