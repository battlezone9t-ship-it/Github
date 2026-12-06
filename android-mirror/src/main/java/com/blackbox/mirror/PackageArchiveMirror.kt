package com.blackbox.mirror

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build

/**
 * Public-API wrapper around PackageManager archive inspection supporting Android 6 through
 * Android 17 without non-SDK hidden API reflection.
 */
data class ParsedArchiveDetails(
  val packageName: String,
  val appLabel: String,
  val versionName: String,
  val versionCode: Long,
  val minSdkVersion: Int,
  val targetSdkVersion: Int,
  val requestedPermissions: List<String>,
  val declaredActivities: List<String>,
  val declaredServices: List<String>,
  val iconDrawable: Drawable?,
)

object PackageArchiveMirror {

  @Suppress("DEPRECATION")
  fun inspectArchive(context: Context, apkPath: String): ParsedArchiveDetails? {
    val pm = context.packageManager
    val flags =
      PackageManager.GET_ACTIVITIES or
        PackageManager.GET_SERVICES or
        PackageManager.GET_PERMISSIONS

    val info: PackageInfo =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageArchiveInfo(apkPath, PackageManager.PackageInfoFlags.of(flags.toLong()))
      } else {
        pm.getPackageArchiveInfo(apkPath, flags)
      } ?: return null

    val appInfo = info.applicationInfo
    val label: String
    val icon: Drawable?
    if (appInfo != null) {
      appInfo.sourceDir = apkPath
      appInfo.publicSourceDir = apkPath
      label = appInfo.loadLabel(pm).toString().takeIf { it.isNotBlank() } ?: info.packageName
      icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()
    } else {
      label = info.packageName
      icon = null
    }

    val versionCode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.longVersionCode
      } else {
        info.versionCode.toLong()
      }

    val minSdk =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        appInfo?.minSdkVersion ?: 0
      } else {
        0
      }

    return ParsedArchiveDetails(
      packageName = info.packageName,
      appLabel = label,
      versionName = info.versionName ?: "1.0",
      versionCode = versionCode,
      minSdkVersion = minSdk,
      targetSdkVersion = appInfo?.targetSdkVersion ?: 0,
      requestedPermissions = info.requestedPermissions?.toList().orEmpty(),
      declaredActivities = info.activities?.map { it.name }.orEmpty(),
      declaredServices = info.services?.map { it.name }.orEmpty(),
      iconDrawable = icon,
    )
  }

  fun isPackageInstalledOnHost(context: Context, packageName: String): Boolean {
    val pm = context.packageManager
    return runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
      } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(packageName, 0)
      }
      true
    }.getOrDefault(false)
  }
}
