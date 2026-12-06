package com.blackbox.tests

import android.app.PendingIntent
import com.blackbox.mirror.AndroidVersionCompat
import com.blackbox.mirror.FrameworkRestrictionAudit
import com.blackbox.mirror.PendingIntentCompatHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidCompatTest {

  @Test
  fun `android 12 to 17 compatibility flags match OS behaviors`() {
    val api31 = AndroidVersionCompat.currentProfile(31)
    assertEquals("Android 12 (API 31)", api31.releaseName)
    assertTrue(api31.requiresPendingIntentMutability)
    assertTrue(api31.requiresPackageVisibilityQueries)

    val api34 = AndroidVersionCompat.currentProfile(34)
    assertTrue(api34.enforcesReadOnlyCodeLoading)
    assertTrue(api34.requiresTypedForegroundServices)

    val api36 = AndroidVersionCompat.currentProfile(36)
    assertTrue(api36.enforcesEdgeToEdgeByDefault)
    assertTrue(api36.enforces16KbElfAlignment)

    val api37 = AndroidVersionCompat.currentProfile(37)
    assertEquals("Android 17 (API 37)", api37.releaseName)
    assertTrue(api37.enforces16KbElfAlignment)
  }

  @Test
  fun `pending intent helper sets FLAG_IMMUTABLE`() {
    val flags = PendingIntentCompatHelper.immutableActivityFlags()
    assertTrue((flags and PendingIntent.FLAG_IMMUTABLE) != 0)
  }

  @Test
  fun `framework audit documents supported alternatives transparently`() {
    assertTrue(FrameworkRestrictionAudit.entries.size >= 5)
    assertTrue(FrameworkRestrictionAudit.entries.any { !it.fullySupportedViaPublicApis })
  }
}
