package com.blackbox.mirror

/**
 * Transparent technical audit comparing legacy BlackBox 2.1.0 virtualization primitives against
 * documented public Android 12–17 (API 31–37) platform security boundaries and BlackBox Next's
 * supported container implementation.
 */
data class FrameworkCapabilityEntry(
  val subsystem: String,
  val legacyBlackBoxMechanism: String,
  val android12To17Restriction: String,
  val supportedContainerImplementation: String,
  val fullySupportedViaPublicApis: Boolean,
)

object FrameworkRestrictionAudit {

  val entries: List<FrameworkCapabilityEntry> =
    listOf(
      FrameworkCapabilityEntry(
        subsystem = "Virtual Storage & Data Isolation",
        legacyBlackBoxMechanism = "Native syscall/PLT open/stat path redirection hooks",
        android12To17Restriction =
          "Scoped Storage & SELinux prevent cross-app FS hooking without root/system privileges",
        supportedContainerImplementation =
          "Per-profile sandbox directories under app-private filesDir with native C++ path containment & Room tracking",
        fullySupportedViaPublicApis = true,
      ),
      FrameworkCapabilityEntry(
        subsystem = "APK Parsing & Verification",
        legacyBlackBoxMechanism = "Hidden PackageParser / PackageManagerService reflection",
        android12To17Restriction =
          "Non-SDK interface greylist/blacklist blocks PackageParser on Android 10–17",
        supportedContainerImplementation =
          "Public PackageManager.getPackageArchiveInfo(PackageInfoFlags), ZipFile/ELF ABI scan & SHA-256 verification",
        fullySupportedViaPublicApis = true,
      ),
      FrameworkCapabilityEntry(
        subsystem = "Virtual Profile Management",
        legacyBlackBoxMechanism = "BUserManagerService Binder proxy simulating multi-user UIDs",
        android12To17Restriction =
          "Only privileged system_server / DevicePolicyManager can allocate OS Linux UIDs",
        supportedContainerImplementation =
          "Profile-keyed Room persistence, isolated sandbox namespaces, and independent per-profile app state & backups",
        fullySupportedViaPublicApis = true,
      ),
      FrameworkCapabilityEntry(
        subsystem = "Arbitrary Uninstalled APK Execution",
        legacyBlackBoxMechanism =
          "LoadedApk mClassLoader replacement + ActivityThread Binder stub Activity hooking",
        android12To17Restriction =
          "Hidden API blocks, Android 14+ W^X DCL restrictions, and Google Play system integrity prohibit unverified dynamic DEX/SO execution",
        supportedContainerImplementation =
          "Isolated BlackBox Runtime Container viewer + verified host-package Intent launch (when installed) + explicit failure diagnostics",
        fullySupportedViaPublicApis = false,
      ),
      FrameworkCapabilityEntry(
        subsystem = "Process & Lifecycle Coordination",
        legacyBlackBoxMechanism = "StubActivity / StubService proxy process slots",
        android12To17Restriction =
          "Android 12–17 FGS launch limits, typed foregroundServiceType (dataSync), and POST_NOTIFICATIONS runtime consent",
        supportedContainerImplementation =
          "Declared dataSync ForegroundService + Room-backed process registry, crash recovery, and clean session stop/restart",
        fullySupportedViaPublicApis = true,
      ),
    )
}
