package com.blackbox.bcore.storage

import android.content.Context
import com.blackbox.bcore.core.IVStorageManager
import com.blackbox.bcore.data.VirtualProfileEntity
import com.blackbox.nativeengine.NativeEngine
import java.io.File
import org.json.JSONObject

/**
 * Implements strict per-profile, per-package filesystem isolation inside the host's app-private
 * sandbox (`files/blackbox_env/users/<userId>/<packageName>/`), verified with native path
 * containment checks.
 */
class VStorageManager(private val context: Context) : IVStorageManager {

  private val sandboxRoot: File = File(context.filesDir, "blackbox_env").apply { mkdirs() }

  private fun sanitizeSegment(raw: String): String {
    val cleaned = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    require(cleaned.isNotBlank() && cleaned != "." && cleaned != "..") {
      "Invalid sandbox path segment: $raw"
    }
    return cleaned
  }

  private fun assertContained(candidate: File): File {
    val ok = NativeEngine.validateSandboxPath(sandboxRoot, candidate)
    if (!ok) {
      throw SecurityException("Sandbox containment violation: ${candidate.path}")
    }
    return candidate
  }

  override fun getSandboxRoot(): File = sandboxRoot

  override fun getUserRoot(userId: Int): File {
    require(userId >= 0) { "userId must be non-negative" }
    return assertContained(File(File(sandboxRoot, "users"), userId.toString()))
  }

  override fun getAppSandboxDir(userId: Int, packageName: String): File {
    val safePkg = sanitizeSegment(packageName)
    return assertContained(File(getUserRoot(userId), safePkg))
  }

  override fun getAppApkFile(userId: Int, packageName: String): File =
    assertContained(File(File(getAppSandboxDir(userId, packageName), "apk"), "base.apk"))

  override fun getAppIconFile(userId: Int, packageName: String): File =
    assertContained(File(getAppDataDir(userId, packageName), "icon.png"))

  override fun getAppDataDir(userId: Int, packageName: String): File =
    assertContained(File(getAppSandboxDir(userId, packageName), "data"))

  override fun getAppCacheDir(userId: Int, packageName: String): File =
    assertContained(File(getAppSandboxDir(userId, packageName), "cache"))

  override fun getAppPrefsFile(userId: Int, packageName: String): File =
    assertContained(
      File(File(getAppSandboxDir(userId, packageName), "shared_prefs"), "container_state.json")
    )

  override fun ensureAppSandbox(userId: Int, packageName: String): File {
    val appDir = getAppSandboxDir(userId, packageName)
    listOf("apk", "data", "files", "shared_prefs", "cache").forEach { sub ->
      assertContained(File(appDir, sub)).mkdirs()
    }
    val prefsFile = getAppPrefsFile(userId, packageName)
    if (!prefsFile.exists()) {
      val initial =
        JSONObject()
          .put("profile_user_id", userId)
          .put("package_name", packageName)
          .put("isolation_mode", "scoped_container")
          .put("created_at", System.currentTimeMillis())
      prefsFile.writeText(initial.toString(2))
    }
    return appDir
  }

  override fun calculateStorageMetrics(userId: Int, packageName: String): Triple<Long, Long, Long> {
    val apkBytes = getAppApkFile(userId, packageName).takeIf { it.exists() }?.length() ?: 0L
    val appDir = getAppSandboxDir(userId, packageName)
    val dataBytes =
      NativeEngine.calculateDirectoryBytes(File(appDir, "data")) +
        NativeEngine.calculateDirectoryBytes(File(appDir, "files")) +
        NativeEngine.calculateDirectoryBytes(File(appDir, "shared_prefs"))
    val cacheBytes = NativeEngine.calculateDirectoryBytes(getAppCacheDir(userId, packageName))
    return Triple(apkBytes, dataBytes, cacheBytes)
  }

  override fun clearAppCache(userId: Int, packageName: String): Long {
    val cacheDir = getAppCacheDir(userId, packageName)
    val freed = NativeEngine.calculateDirectoryBytes(cacheDir)
    if (cacheDir.exists()) {
      cacheDir.deleteRecursively()
    }
    cacheDir.mkdirs()
    return freed
  }

  override fun clearAllVirtualCaches(profiles: List<VirtualProfileEntity>): Long {
    var totalFreed = 0L
    for (profile in profiles) {
      val userRoot = getUserRoot(profile.userId)
      val appDirs = userRoot.listFiles() ?: continue
      for (appDir in appDirs) {
        if (appDir.isDirectory) {
          val cacheDir = assertContained(File(appDir, "cache"))
          totalFreed += NativeEngine.calculateDirectoryBytes(cacheDir)
          cacheDir.deleteRecursively()
          cacheDir.mkdirs()
        }
      }
    }
    return totalFreed
  }

  override fun wipeAppSandbox(userId: Int, packageName: String): Boolean {
    val dir = getAppSandboxDir(userId, packageName)
    return if (dir.exists()) dir.deleteRecursively() else true
  }

  override fun wipeUserSandbox(userId: Int): Boolean {
    val dir = getUserRoot(userId)
    return if (dir.exists()) dir.deleteRecursively() else true
  }

  override fun readSandboxPrefs(userId: Int, packageName: String): Map<String, String> {
    val prefsFile = getAppPrefsFile(userId, packageName)
    if (!prefsFile.exists()) return emptyMap()
    return runCatching {
      val json = JSONObject(prefsFile.readText())
      val result = linkedMapOf<String, String>()
      val keys = json.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        result[k] = json.opt(k)?.toString().orEmpty()
      }
      result
    }.getOrDefault(emptyMap())
  }

  override fun writeSandboxPref(
    userId: Int,
    packageName: String,
    key: String,
    value: String,
  ): Boolean {
    if (key.isBlank()) return false
    return runCatching {
      ensureAppSandbox(userId, packageName)
      val prefsFile = getAppPrefsFile(userId, packageName)
      val json =
        if (prefsFile.exists()) runCatching { JSONObject(prefsFile.readText()) }.getOrNull() ?: JSONObject()
        else JSONObject()
      json.put(key.trim(), value)
      json.put("updated_at", System.currentTimeMillis())
      prefsFile.writeText(json.toString(2))
      true
    }.getOrDefault(false)
  }

  fun getStagingDir(): File = assertContained(File(sandboxRoot, "staging")).apply { mkdirs() }
}
