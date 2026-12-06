package com.blackbox.tests

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.blackbox.bcore.BlackBoxCore
import com.blackbox.bcore.data.BlackBoxDatabase
import com.blackbox.mirror.AbiCompatibilityMirror
import com.blackbox.mirror.AbiCompatibilityStatus
import com.blackbox.nativeengine.NativeEngine
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ApkImportAndValidationTest {

  private lateinit var context: Context
  private lateinit var db: BlackBoxDatabase
  private lateinit var core: BlackBoxCore

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = BlackBoxDatabase.createInMemory(context)
    core = BlackBoxCore.createForTesting(context, db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `rejects corrupted non-zip apk file safely`() = runTest {
    val profile = core.userManager.ensureDefaultProfile()
    val corruptFile = File(context.cacheDir, "corrupt_${System.nanoTime()}.apk")
    corruptFile.writeText("NOT_A_VALID_APK_BINARY")

    val result = core.packageManager.inspectApkFile(corruptFile, profile.id)
    assertTrue(result.isFailure)
    corruptFile.delete()
  }

  @Test
  fun `rejects zip missing AndroidManifest safely`() = runTest {
    val profile = core.userManager.ensureDefaultProfile()
    val noManifestZip = File(context.cacheDir, "nomanifest_${System.nanoTime()}.apk")
    ZipOutputStream(FileOutputStream(noManifestZip)).use { zip ->
      zip.putNextEntry(ZipEntry("classes.dex"))
      zip.write(byteArrayOf(0x64, 0x65, 0x78))
      zip.closeEntry()
    }

    val result = core.packageManager.inspectApkFile(noManifestZip, profile.id)
    assertTrue(result.isFailure)
    noManifestZip.delete()
  }

  @Test
  fun `native engine inspects valid arm64 and arm32 elf headers`() {
    val arm64Header =
      ByteArray(24).apply {
        this[0] = 0x7F
        this[1] = 'E'.code.toByte()
        this[2] = 'L'.code.toByte()
        this[3] = 'F'.code.toByte()
        this[4] = 2 // 64-bit
        this[18] = 183.toByte() // EM_AARCH64
        this[19] = 0
      }
    val arm64Info = NativeEngine.inspectElfHeader(arm64Header)
    assertTrue(arm64Info.isValidElf)
    assertEquals(64, arm64Info.bitness)
    assertEquals("arm64-v8a", arm64Info.abiLabel)

    val arm32Header =
      ByteArray(24).apply {
        this[0] = 0x7F
        this[1] = 'E'.code.toByte()
        this[2] = 'L'.code.toByte()
        this[3] = 'F'.code.toByte()
        this[4] = 1 // 32-bit
        this[18] = 40.toByte() // EM_ARM
        this[19] = 0
      }
    val arm32Info = NativeEngine.inspectElfHeader(arm32Header)
    assertTrue(arm32Info.isValidElf)
    assertEquals(32, arm32Info.bitness)
    assertEquals("armeabi-v7a", arm32Info.abiLabel)

    val invalidInfo = NativeEngine.inspectElfHeader(byteArrayOf(1, 2, 3, 4))
    assertFalse(invalidInfo.isValidElf)
  }

  @Test
  fun `abi evaluation detects pure dex, arm64 match, and incompatible abis`() {
    val pureDex = AbiCompatibilityMirror.evaluateApkAbis(emptyList(), listOf("arm64-v8a"))
    assertEquals(AbiCompatibilityStatus.PURE_DEX_UNIVERSAL, pureDex.status)

    val match =
      AbiCompatibilityMirror.evaluateApkAbis(
        listOf("armeabi-v7a", "arm64-v8a"),
        listOf("arm64-v8a", "armeabi-v7a"),
      )
    assertEquals(AbiCompatibilityStatus.FULL_NATIVE_MATCH, match.status)
    assertEquals("arm64-v8a", match.matchedAbi)

    val incompatible =
      AbiCompatibilityMirror.evaluateApkAbis(listOf("x86"), listOf("arm64-v8a"))
    assertEquals(AbiCompatibilityStatus.ABI_INCOMPATIBLE, incompatible.status)
  }
}
