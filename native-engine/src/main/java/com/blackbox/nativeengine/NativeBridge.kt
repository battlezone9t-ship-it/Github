package com.blackbox.nativeengine

/**
 * Low-level JNI interface backed by `libblackbox_native.so` when compiled with NDK/CMake.
 * Callers should interact through [NativeEngine] which automatically falls back to a verified
 * pure-JVM implementation in environments where native libraries are absent (e.g. JVM unit tests).
 */
internal object NativeBridge {

  @Volatile
  var isLibraryLoaded: Boolean = false
    private set

  init {
    try {
      System.loadLibrary("blackbox_native")
      isLibraryLoaded = true
    } catch (_: UnsatisfiedLinkError) {
      isLibraryLoaded = false
    } catch (_: SecurityException) {
      isLibraryLoaded = false
    }
  }

  @JvmStatic external fun nativeGetEngineInfo(): String

  @JvmStatic external fun nativeCalculateDirectoryBytes(path: String): Long

  @JvmStatic external fun nativeValidateSandboxPath(rootPath: String, candidatePath: String): Boolean

  @JvmStatic external fun nativeInspectElfHeader(headerBytes: ByteArray): IntArray

  @JvmStatic external fun nativeComputeCrc32(bytes: ByteArray): Long

  @JvmStatic external fun nativeReadSelfMemoryPages(): LongArray
}
