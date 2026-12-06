package com.blackbox.bcore.backup

import android.content.Context
import android.net.Uri
import com.blackbox.bcore.core.BackupSummary
import com.blackbox.bcore.core.IBackupRestoreManager
import com.blackbox.bcore.core.IEngineLogger
import com.blackbox.bcore.data.VirtualAppDao
import com.blackbox.bcore.data.VirtualAppEntity
import com.blackbox.bcore.data.VirtualProfileDao
import com.blackbox.bcore.data.VirtualProfileEntity
import com.blackbox.bcore.storage.VStorageManager
import com.blackbox.nativeengine.NativeEngine
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports and restores supported virtual profile metadata and isolated per-profile container data
 * (`data/`, `files/`, `shared_prefs/`) via Storage Access Framework (SAF) with Zip-Slip protection.
 */
class BackupRestoreManager(
  private val context: Context,
  private val profileDao: VirtualProfileDao,
  private val appDao: VirtualAppDao,
  private val storageManager: VStorageManager,
  private val logger: IEngineLogger,
) : IBackupRestoreManager {

  override suspend fun exportBackupToUri(destinationUri: Uri): Result<BackupSummary> =
    withContext(Dispatchers.IO) {
      runCatching {
        val profiles = profileDao.getProfilesOnce()
        val apps = appDao.getAllAppsOnce()
        val manifestJson = serializeManifest(profiles, apps)

        var filesArchived = 0
        val outStream =
          context.contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Cannot open backup destination URI.")

        outStream.use { stream ->
          ZipOutputStream(stream).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestJson.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            filesArchived++

            for (profile in profiles) {
              val userRoot = storageManager.getUserRoot(profile.userId)
              if (!userRoot.exists()) continue
              val appDirs = userRoot.listFiles() ?: continue
              for (appDir in appDirs) {
                if (!appDir.isDirectory) continue
                for (folderName in listOf("data", "files", "shared_prefs")) {
                  val subDir = File(appDir, folderName)
                  if (!subDir.exists()) continue
                  filesArchived += writeDirectoryToZip(
                    zip = zip,
                    baseDir = storageManager.getSandboxRoot(),
                    currentDir = subDir,
                  )
                }
              }
            }
          }
        }

        val archiveSize =
          runCatching {
            context.contentResolver.openFileDescriptor(destinationUri, "r")?.use { it.statSize }
              ?: 0L
          }.getOrDefault(0L)

        logger.log(
          "INFO",
          "BackupRestore",
          "Exported ${profiles.size} profile(s), ${apps.size} app(s), $filesArchived entries.",
        )

        BackupSummary(
          profileCount = profiles.size,
          appCount = apps.size,
          filesArchived = filesArchived,
          archiveBytes = archiveSize,
        )
      }.onFailure { err ->
        logger.log("ERROR", "BackupRestore", "Backup export failed: ${err.message}")
      }
    }

  override suspend fun restoreBackupFromUri(sourceUri: Uri): Result<BackupSummary> =
    withContext(Dispatchers.IO) {
      runCatching {
        val inputStream =
          context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Cannot open backup archive URI.")

        var manifestRaw: String? = null
        var restoredFiles = 0
        var archiveBytes = 0L
        val sandboxRoot = storageManager.getSandboxRoot()

        inputStream.use { raw ->
          ZipInputStream(raw).use { zip ->
            while (true) {
              val entry = zip.nextEntry ?: break
              val entryName = entry.name
              if (entryName == "manifest.json") {
                val baos = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                  val n = zip.read(buf)
                  if (n <= 0) break
                  baos.write(buf, 0, n)
                  archiveBytes += n
                }
                manifestRaw = baos.toString(Charsets.UTF_8.name())
              } else if (!entry.isDirectory && entryName.startsWith("users/")) {
                val targetFile = File(sandboxRoot, entryName)
                if (!NativeEngine.validateSandboxPath(sandboxRoot, targetFile)) {
                  throw SecurityException("Blocked unsafe backup path entry: $entryName")
                }
                targetFile.parentFile?.mkdirs()
                FileOutputStream(targetFile).use { fos ->
                  val buf = ByteArray(8192)
                  while (true) {
                    val n = zip.read(buf)
                    if (n <= 0) break
                    fos.write(buf, 0, n)
                    archiveBytes += n
                  }
                }
                restoredFiles++
              }
              zip.closeEntry()
            }
          }
        }

        val manifestText =
          manifestRaw ?: throw IllegalArgumentException("Invalid .bbbackup archive: missing manifest.json")
        val root = JSONObject(manifestText)
        val profilesJson = root.getJSONArray("profiles")
        val appsJson = root.getJSONArray("apps")

        val oldToNewProfileId = mutableMapOf<Long, Long>()
        val existingByUserId = profileDao.getProfilesOnce().associateBy { it.userId }

        for (i in 0 until profilesJson.length()) {
          val obj = profilesJson.getJSONObject(i)
          val oldId = obj.getLong("id")
          val userId = obj.getInt("userId")
          val name = obj.getString("name")
          val badge = obj.optString("badgeColorHex", "#38BDF8")
          val isDefault = obj.optBoolean("isDefault", false)

          val existing = existingByUserId[userId]
          val resolvedId =
            if (existing != null) {
              profileDao.updateProfile(existing.copy(name = name, badgeColorHex = badge))
              existing.id
            } else {
              profileDao.insertProfile(
                VirtualProfileEntity(
                  userId = userId,
                  name = name,
                  badgeColorHex = badge,
                  isDefault = isDefault,
                )
              )
            }
          storageManager.getUserRoot(userId).mkdirs()
          oldToNewProfileId[oldId] = resolvedId
        }

        var restoredApps = 0
        for (i in 0 until appsJson.length()) {
          val obj = appsJson.getJSONObject(i)
          val oldProfileId = obj.getLong("profileId")
          val mappedProfileId = oldToNewProfileId[oldProfileId] ?: continue
          val pkg = obj.getString("packageName")
          val profile = profileDao.getProfileById(mappedProfileId) ?: continue
          val existingApp = appDao.getApp(mappedProfileId, pkg)
          val apkFile = storageManager.getAppApkFile(profile.userId, pkg)
          val iconFile = storageManager.getAppIconFile(profile.userId, pkg)
          val (apkBytes, dataBytes, cacheBytes) =
            storageManager.calculateStorageMetrics(profile.userId, pkg)

          val restoredEntity =
            VirtualAppEntity(
              id = existingApp?.id ?: 0L,
              profileId = mappedProfileId,
              packageName = pkg,
              appName = obj.getString("appName"),
              versionName = obj.getString("versionName"),
              versionCode = obj.optLong("versionCode", 1L),
              minSdk = obj.optInt("minSdk", 24),
              targetSdk = obj.optInt("targetSdk", 36),
              apkPath = apkFile.absolutePath,
              iconPath = iconFile.takeIf { it.exists() }?.absolutePath,
              sha256 = obj.optString("sha256", ""),
              crc32 = obj.optLong("crc32", 0L),
              abiSummary = obj.optString("abiSummary", "Restored container metadata"),
              compatibilityStatus = obj.optString("compatibilityStatus", "PURE_DEX_UNIVERSAL"),
              requestedPermissionsJoined = obj.optString("requestedPermissionsJoined", ""),
              activitiesJoined = obj.optString("activitiesJoined", ""),
              servicesJoined = obj.optString("servicesJoined", ""),
              apkSizeBytes = apkBytes,
              dataSizeBytes = dataBytes,
              cacheSizeBytes = cacheBytes,
              installedAt = obj.optLong("installedAt", System.currentTimeMillis()),
              lastLaunchedAt = obj.optLong("lastLaunchedAt", 0L),
              launchCount = obj.optInt("launchCount", 0),
              isHostInstalled = existingApp?.isHostInstalled ?: false,
            )
          appDao.upsertApp(restoredEntity)
          restoredApps++
        }

        logger.log(
          "INFO",
          "BackupRestore",
          "Restored ${profilesJson.length()} profile(s), $restoredApps app metadata record(s), $restoredFiles file(s).",
        )

        BackupSummary(
          profileCount = profilesJson.length(),
          appCount = restoredApps,
          filesArchived = restoredFiles,
          archiveBytes = archiveBytes,
        )
      }.onFailure { err ->
        logger.log("ERROR", "BackupRestore", "Restore failed: ${err.message}")
      }
    }

  private fun writeDirectoryToZip(
    zip: ZipOutputStream,
    baseDir: File,
    currentDir: File,
  ): Int {
    var count = 0
    val children = currentDir.listFiles() ?: return 0
    val basePath = baseDir.absolutePath.trimEnd('/') + "/"
    for (child in children) {
      if (child.isDirectory) {
        count += writeDirectoryToZip(zip, baseDir, child)
      } else if (child.isFile) {
        val relPath = child.absolutePath.removePrefix(basePath)
        zip.putNextEntry(ZipEntry(relPath))
        FileInputStream(child).use { fis -> fis.copyTo(zip) }
        zip.closeEntry()
        count++
      }
    }
    return count
  }

  private fun serializeManifest(
    profiles: List<VirtualProfileEntity>,
    apps: List<VirtualAppEntity>,
  ): String {
    val profilesArray = JSONArray()
    for (p in profiles) {
      profilesArray.put(
        JSONObject()
          .put("id", p.id)
          .put("userId", p.userId)
          .put("name", p.name)
          .put("badgeColorHex", p.badgeColorHex)
          .put("createdAt", p.createdAt)
          .put("isDefault", p.isDefault)
      )
    }
    val appsArray = JSONArray()
    for (a in apps) {
      appsArray.put(
        JSONObject()
          .put("profileId", a.profileId)
          .put("packageName", a.packageName)
          .put("appName", a.appName)
          .put("versionName", a.versionName)
          .put("versionCode", a.versionCode)
          .put("minSdk", a.minSdk)
          .put("targetSdk", a.targetSdk)
          .put("sha256", a.sha256)
          .put("crc32", a.crc32)
          .put("abiSummary", a.abiSummary)
          .put("compatibilityStatus", a.compatibilityStatus)
          .put("requestedPermissionsJoined", a.requestedPermissionsJoined)
          .put("activitiesJoined", a.activitiesJoined)
          .put("servicesJoined", a.servicesJoined)
          .put("installedAt", a.installedAt)
          .put("lastLaunchedAt", a.lastLaunchedAt)
          .put("launchCount", a.launchCount)
      )
    }
    return JSONObject()
      .put("format", "blackbox_next_backup_v1")
      .put("exportedAt", System.currentTimeMillis())
      .put("profiles", profilesArray)
      .put("apps", appsArray)
      .toString(2)
  }
}
