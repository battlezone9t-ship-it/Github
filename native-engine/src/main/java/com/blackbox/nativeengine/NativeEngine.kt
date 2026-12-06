package com.blackbox.nativeengine

import android.os.Build
import java.io.File
import java.nio.file.Files
import java.util.zip.CRC32

/**
 * Public facade for native sandbox telemetry, path validation, ELF header verification, and fast
 * recursive storage calculation.
 */
data class NativeEngineStatus(
  val jniLoaded: Boolean,
  val executionMode: String,
  val activeAbi: String,
  val pointerBits: Int,
  val pageSizeBytes: Long,
  val selfVmBytes: Long,
  val selfRssBytes: Long,
)

data class ElfHeaderInfo(
  val isValidElf: Boolean,
  val bitness: Int,
  val machineCode: Int,
) {
  val abiLabel: String
    get() =
      when (machineCode) {
        183 -> "arm64-v8a"
        40 -> "armeabi-v7a"
        62 -> "x86_64"
        3 -> "x86"
        else -> if (isValidElf) "elf-$machineCode" else "invalid"
      }
}

object NativeEngine {

  fun isJniAvailable(): Boolean = NativeBridge.isLibraryLoaded

  fun getStatus(): NativeEngineStatus {
    val jniLoaded = NativeBridge.isLibraryLoaded
    if (jniLoaded) {
      return try {
        val raw = NativeBridge.nativeGetEngineInfo()
        val parsed =
          raw.split(';').associate { part ->
            val idx = part.indexOf('=')
            if (idx > 0) part.substring(0, idx) to part.substring(idx + 1) else part to ""
          }
        val mem = NativeBridge.nativeReadSelfMemoryPages()
        NativeEngineStatus(
          jniLoaded = true,
          executionMode = "JNI C++17 (libblackbox_native.so)",
          activeAbi = parsed["abi"] ?: primaryAbiFallback(),
          pointerBits = parsed["ptr_bits"]?.toIntOrNull() ?: 64,
          pageSizeBytes = parsed["page_size"]?.toLongOrNull() ?: 4096L,
          selfVmBytes = mem.getOrElse(0) { 0L },
          selfRssBytes = mem.getOrElse(1) { 0L },
        )
      } catch (_: UnsatisfiedLinkError) {
        fallbackStatus()
      }
    }
    return fallbackStatus()
  }

  private fun fallbackStatus(): NativeEngineStatus {
    val arch = System.getProperty("os.arch").orEmpty()
    val bits = if (arch.contains("64")) 64 else 32
    val runtime = Runtime.getRuntime()
    val usedHeap = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
    return NativeEngineStatus(
      jniLoaded = false,
      executionMode = "JVM Managed Fallback (NDK lib not packaged in this build)",
      activeAbi = primaryAbiFallback(),
      pointerBits = bits,
      pageSizeBytes = 4096L,
      selfVmBytes = runtime.totalMemory(),
      selfRssBytes = usedHeap,
    )
  }

  private fun primaryAbiFallback(): String {
    return try {
      Build.SUPPORTED_ABIS.firstOrNull() ?: System.getProperty("os.arch") ?: "arm64-v8a"
    } catch (_: Throwable) {
      System.getProperty("os.arch") ?: "arm64-v8a"
    }
  }

  fun calculateDirectoryBytes(directory: File): Long {
    if (!directory.exists()) return 0L
    if (NativeBridge.isLibraryLoaded) {
      try {
        return NativeBridge.nativeCalculateDirectoryBytes(directory.absolutePath)
      } catch (_: UnsatisfiedLinkError) {
        // Fallback below
      }
    }
    return calculateDirectoryBytesJvm(directory)
  }

  private fun calculateDirectoryBytesJvm(file: File): Long {
    return try {
      if (Files.isSymbolicLink(file.toPath())) return 0L
      if (file.isFile) return file.length()
      val children = file.listFiles() ?: return 0L
      var total = 0L
      for (child in children) {
        total += calculateDirectoryBytesJvm(child)
      }
      total
    } catch (_: Throwable) {
      0L
    }
  }

  fun validateSandboxPath(rootSandbox: File, candidate: File): Boolean {
    if (NativeBridge.isLibraryLoaded) {
      try {
        return NativeBridge.nativeValidateSandboxPath(
          rootSandbox.absolutePath,
          candidate.absolutePath,
        )
      } catch (_: UnsatisfiedLinkError) {
        // Fallback below
      }
    }
    return try {
      val rootNorm = rootSandbox.toPath().normalize().toAbsolutePath()
      val candNorm = candidate.toPath().normalize().toAbsolutePath()
      candNorm == rootNorm || candNorm.startsWith(rootNorm)
    } catch (_: Throwable) {
      false
    }
  }

  fun inspectElfHeader(headerBytes: ByteArray): ElfHeaderInfo {
    if (NativeBridge.isLibraryLoaded) {
      try {
        val arr = NativeBridge.nativeInspectElfHeader(headerBytes)
        return ElfHeaderInfo(
          isValidElf = arr.getOrElse(0) { 0 } == 1,
          bitness = arr.getOrElse(1) { 0 },
          machineCode = arr.getOrElse(2) { 0 },
        )
      } catch (_: UnsatisfiedLinkError) {
        // Fallback below
      }
    }
    if (headerBytes.size < 20) return ElfHeaderInfo(false, 0, 0)
    val isMagic =
      headerBytes[0] == 0x7F.toByte() &&
        headerBytes[1] == 'E'.code.toByte() &&
        headerBytes[2] == 'L'.code.toByte() &&
        headerBytes[3] == 'F'.code.toByte()
    if (!isMagic) return ElfHeaderInfo(false, 0, 0)
    val bitness =
      when (headerBytes[4].toInt() and 0xFF) {
        2 -> 64
        1 -> 32
        else -> 0
      }
    val machine =
      (headerBytes[18].toInt() and 0xFF) or ((headerBytes[19].toInt() and 0xFF) shl 8)
    return ElfHeaderInfo(true, bitness, machine)
  }

  fun computeCrc32(bytes: ByteArray): Long {
    if (NativeBridge.isLibraryLoaded) {
      try {
        return NativeBridge.nativeComputeCrc32(bytes)
      } catch (_: UnsatisfiedLinkError) {
        // Fallback below
      }
    }
    val crc = CRC32()
    crc.update(bytes)
    return crc.value
  }
}
