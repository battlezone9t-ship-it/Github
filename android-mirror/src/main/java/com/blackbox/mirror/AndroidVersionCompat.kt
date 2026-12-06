package com.blackbox.mirror

import android.os.Build

/**
 * Centralized Android 6 through Android 17 (API 23–37) platform compatibility matrix.
 * Evaluates documented public API behaviors without relying on hidden-API exemptions.
 */
data class PlatformCompatibilityProfile(
  val sdkInt: Int,
  val releaseName: String,
  val supportsScopedStorage: Boolean,
  val requiresPackageVisibilityQueries: Boolean,
  val requiresPendingIntentMutability: Boolean,
  val requiresPostNotificationsPermission: Boolean,
  val enforcesReadOnlyCodeLoading: Boolean,
  val requiresTypedForegroundServices: Boolean,
  val enforcesEdgeToEdgeByDefault: Boolean,
  val enforces16KbElfAlignment: Boolean,
  val supportsPredictiveBack: Boolean,
)

object AndroidVersionCompat {

  fun currentProfile(sdkInt: Int = Build.VERSION.SDK_INT): PlatformCompatibilityProfile {
    return PlatformCompatibilityProfile(
      sdkInt = sdkInt,
      releaseName = mapReleaseLabel(sdkInt),
      supportsScopedStorage = sdkInt >= Build.VERSION_CODES.Q, // API 29+
      requiresPackageVisibilityQueries = sdkInt >= Build.VERSION_CODES.R, // API 30+
      requiresPendingIntentMutability = sdkInt >= Build.VERSION_CODES.M, // API 23+ (mandatory S/31+)
      requiresPostNotificationsPermission = sdkInt >= Build.VERSION_CODES.TIRAMISU, // API 33+
      enforcesReadOnlyCodeLoading = sdkInt >= 34, // Android 14+ (API 34+)
      requiresTypedForegroundServices = sdkInt >= 34, // Android 14+ (API 34+)
      enforcesEdgeToEdgeByDefault = sdkInt >= 35, // Android 15+ (API 35+)
      enforces16KbElfAlignment = sdkInt >= 35, // Android 15/16+ (API 35/36+)
      supportsPredictiveBack = sdkInt >= 33,
    )
  }

  fun mapReleaseLabel(sdkInt: Int): String =
    when {
      sdkInt >= 37 -> "Android 17 (API $sdkInt)"
      sdkInt == 36 -> "Android 16 (API 36)"
      sdkInt == 35 -> "Android 15 (API 35)"
      sdkInt == 34 -> "Android 14 (API 34)"
      sdkInt == 33 -> "Android 13 (API 33)"
      sdkInt == 32 -> "Android 12L (API 32)"
      sdkInt == 31 -> "Android 12 (API 31)"
      sdkInt == 30 -> "Android 11 (API 30)"
      sdkInt == 29 -> "Android 10 (API 29)"
      else -> "Android API $sdkInt"
    }
}
