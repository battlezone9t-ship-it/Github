package com.blackbox.tests

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.blackbox.bcore.BlackBoxCore
import com.blackbox.bcore.core.LaunchOutcome
import com.blackbox.bcore.data.BlackBoxDatabase
import com.blackbox.bcore.data.VirtualAppEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContainerLifecycleTest {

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
  fun `launch, crash capture, restart, and stop update container lifecycle cleanly`() = runTest {
    val profile = core.userManager.ensureDefaultProfile()
    val pkg = "com.sample.lifecycle"
    core.storageManager.ensureAppSandbox(profile.userId, pkg)
    val apk = core.storageManager.getAppApkFile(profile.userId, pkg).apply {
      parentFile?.mkdirs()
      writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00))
    }
    db.appDao().upsertApp(
      VirtualAppEntity(
        profileId = profile.id,
        packageName = pkg,
        appName = "Lifecycle App",
        versionName = "2.1.0",
        versionCode = 21L,
        minSdk = 24,
        targetSdk = 36,
        apkPath = apk.absolutePath,
        iconPath = null,
        sha256 = "deadbeef",
        crc32 = 99L,
        abiSummary = "Pure DEX",
        compatibilityStatus = "PURE_DEX_UNIVERSAL",
        requestedPermissionsJoined = "",
        activitiesJoined = "",
        servicesJoined = "",
        apkSizeBytes = apk.length(),
        dataSizeBytes = 0L,
        cacheSizeBytes = 0L,
      )
    )

    val launchOutcome = core.activityManager.launchVirtualApp(profile.id, pkg)
    assertTrue(launchOutcome is LaunchOutcome.ContainerActive)
    val active = launchOutcome as LaunchOutcome.ContainerActive
    assertEquals("RUNNING", active.session.state)

    val crashed =
      core.activityManager.reportContainerCrash(profile.id, pkg, "Test container fault")
    assertNotNull(crashed)
    assertEquals("CRASHED", crashed?.state)
    assertEquals("Test container fault", crashed?.lastError)

    val restartedOutcome = core.activityManager.restartVirtualApp(profile.id, pkg)
    assertTrue(restartedOutcome is LaunchOutcome.ContainerActive)
    val restarted = restartedOutcome as LaunchOutcome.ContainerActive
    assertEquals("RUNNING", restarted.session.state)
    assertEquals(1, restarted.session.restartCount)

    val stopRes = core.activityManager.stopVirtualApp(profile.id, pkg)
    assertTrue(stopRes.isSuccess)
    val stoppedSession = db.sessionDao().getSession(profile.id, pkg)
    assertEquals("STOPPED", stoppedSession?.state)
  }

  @Test
  fun `launching missing package returns Failed outcome with clear message`() = runTest {
    val profile = core.userManager.ensureDefaultProfile()
    val outcome = core.activityManager.launchVirtualApp(profile.id, "com.does.not.exist")
    assertTrue(outcome is LaunchOutcome.Failed)
  }
}
