package com.blackbox.mirror

import android.os.Build

enum class AbiCompatibilityStatus {
  PURE_DEX_UNIVERSAL,
  FULL_NATIVE_MATCH,
  ABI_TRANSLATED_OR_FALLBACK,
  ABI_INCOMPATIBLE,
}

data class AbiEvaluation(
  val status: AbiCompatibilityStatus,
  val apkAbis: List<String>,
  val deviceAbis: List<String>,
  val matchedAbi: String?,
  val summary: String,
)

object AbiCompatibilityMirror {

  fun currentDeviceAbis(): List<String> =
    Build.SUPPORTED_ABIS?.toList().orEmpty().ifEmpty { listOf("arm64-v8a") }

  fun evaluateApkAbis(
    apkAbis: List<String>,
    deviceAbis: List<String> = currentDeviceAbis(),
  ): AbiEvaluation {
    if (apkAbis.isEmpty()) {
      return AbiEvaluation(
        status = AbiCompatibilityStatus.PURE_DEX_UNIVERSAL,
        apkAbis = emptyList(),
        deviceAbis = deviceAbis,
        matchedAbi = null,
        summary = "Pure bytecode APK (no native .so libraries); compatible across ARM64 & ARM32.",
      )
    }

    val matched = deviceAbis.firstOrNull { it in apkAbis }
    if (matched != null) {
      val primary = deviceAbis.firstOrNull()
      val status =
        if (matched == primary) AbiCompatibilityStatus.FULL_NATIVE_MATCH
        else AbiCompatibilityStatus.ABI_TRANSLATED_OR_FALLBACK
      return AbiEvaluation(
        status = status,
        apkAbis = apkAbis,
        deviceAbis = deviceAbis,
        matchedAbi = matched,
        summary = "Native ABI match: $matched (APK bundles: ${apkAbis.joinToString()})",
      )
    }

    return AbiEvaluation(
      status = AbiCompatibilityStatus.ABI_INCOMPATIBLE,
      apkAbis = apkAbis,
      deviceAbis = deviceAbis,
      matchedAbi = null,
      summary =
        "Incompatible native ABIs: APK contains ${apkAbis.joinToString()}, host supports ${deviceAbis.joinToString()}.",
    )
  }
}
