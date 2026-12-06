package com.blackbox.tests

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.blackbox.bcore.BlackBoxCore
import com.blackbox.bcore.data.BlackBoxDatabase
import com.blackbox.bcore.data.VirtualAppEntity
import com.blackbox.nativeengine.NativeEngine
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileIsolationTest {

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
  fun `same package installed in two profiles isolates sandbox state completely`() = runTest {
    val primary = core.userManager.ensureDefaultProfile()
    val work = core.userManager.createProfile("Work Profile", "#38BDF8").getOrThrow()
    val pkg = "com.sample.isolated"

    core.storageManager.ensureAppSandbox(primary.userId, pkg)
    core.storageManager.ensureAppSandbox(work.userId, pkg)

    core.storageManager.writeSandboxPref(primary.userId, pkg, "account_slot", "personal_user")
    core.storageManager.writeSandboxPref(work.userId, pkg, "account_slot", "enterprise_user")

    val primaryPrefs = core.storageManager.readSandboxPrefs(primary.userId, pkg)
    val workPrefs = core.storageManager.readSandboxPrefs(work.userId, pkg)

    assertEquals("personal_user", primaryPrefs["account_slot"])
    assertEquals("enterprise_user", workPrefs["account_slot"])
    assertNotEquals(
      core.storageManager.getAppSandboxDir(primary.userId, pkg).absolutePath,
      core.storageManager.getAppSandboxDir(work.userId, pkg).absolutePath,
    )
  }

  @Test
  fun `deleting secondary profile wipes its sandbox without affecting primary profile`() = runTest {
    val primary = core.userManager.ensureDefaultProfile()
    val temp = core.userManager.createProfile("Ephemeral", "#22C55E").getOrThrow()
    val pkg = "com.sample.notes"

    core.storageManager.ensureAppSandbox(primary.userId, pkg)
    core.storageManager.ensureAppSandbox(temp.userId, pkg)
    db.appDao().upsertApp(sampleAppEntity(primary.id, primary.userId, pkg))
    db.appDao().upsertApp(sampleAppEntity(temp.id, temp.userId, pkg))

    val tempSandbox = core.storageManager.getUserRoot(temp.userId)
    assertTrue(tempSandbox.exists())

    val deleteResult = core.userManager.deleteProfile(temp.id)
    assertTrue(deleteResult.isSuccess)
    assertFalse(tempSandbox.exists())
    assertNull(db.profileDao().getProfileById(temp.id))
    assertTrue(core.storageManager.getAppSandboxDir(primary.userId, pkg).exists())
  }

  @Test
  fun `sandbox path validation blocks directory traversal`() {
    val root = core.storageManager.getSandboxRoot()
    val escaped = File(root, "../../etc/passwd")
    assertFalse(NativeEngine.validateSandboxPath(root, escaped))
    val valid = File(root, "users/0/com.example/data")
    assertTrue(NativeEngine.validateSandboxPath(root, valid))
  }

  private fun sampleAppEntity(profileId: Long, userId: Int, pkg: String): VirtualAppEntity {
    val apk = core.storageManager.getAppApkFile(userId, pkg).apply {
      parentFile?.mkdirs()
      writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
    }
    return VirtualAppEntity(
      profileId = profileId,
      packageName = pkg,
      appName = "Sample App",
      versionName = "1.0.0",
      versionCode = 1L,
      minSdk = 24,
      targetSdk = 36,
      apkPath = apk.absolutePath,
      iconPath = null,
      sha256 = "abc123",
      crc32 = 42L,
      abiSummary = "Pure DEX",
      compatibilityStatus = "PURE_DEX_UNIVERSAL",
      requestedPermissionsJoined = "",
      activitiesJoined = "",
      servicesJoined = "",
      apkSizeBytes = apk.length(),
      dataSizeBytes = 0L,
      cacheSizeBytes = 0L,
    )
  }
}
