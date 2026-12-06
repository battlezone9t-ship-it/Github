# BlackBox Next — Modular Android Virtual App & Profile Container Engine

BlackBox Next is a multi-module Android Studio project inspired by the architecture of BlackBox 2.1.0, engineered cleanly on documented Android SDK APIs, Room persistence, Jetpack Compose Material 3, and an optional C++17 JNI native sandbox engine.

---

## 1. Modular Architecture

| Module | Purpose |
| :--- | :--- |
| `:app` | Jetpack Compose Material 3 UI (`Dashboard`, `Profiles`, `Runtime`, `Settings`), Navigation Compose, `BlackBoxViewModel`, DataStore preferences, SAF pickers, and adaptive `NavigationBar`/`NavigationRail` layouts. |
| `:Bcore` | Virtualization core: `BlackBoxCore`, `VUserManager`, `VPackageManager`, `VStorageManager`, `VActivityManager`, `VirtualContainerService` (`dataSync` FGS), `BackupRestoreManager`, and Room database (`BlackBoxDatabase`). |
| `:android-mirror` | Public-SDK compatibility layer for Android 6–17 (`AndroidVersionCompat`, `PackageArchiveMirror`, `AbiCompatibilityMirror`, `PendingIntentCompatHelper`, `SafeReflectionMirror`, `FrameworkRestrictionAudit`). |
| `:native-engine` | C++17 JNI engine (`libblackbox_native.so` via `CMakeLists.txt` with 16 KB ELF page alignment) for sandbox path containment, recursive directory sizing, ELF header ABI verification, CRC32, and self-process telemetry—with a verified JVM fallback when NDK is absent. |
| `:tests` | Automated unit and Robolectric test suites covering APK validation, ELF ABI checks, multi-profile sandbox isolation, path traversal defense, and container lifecycle/crash recovery. |

---

## 2. Technical Feasibility & Android 12–17 Platform Restrictions

Legacy BlackBox 2.1.0 relied on hidden non-SDK API reflection (`ActivityThread`, `IPackageManager`, `LoadedApk.mClassLoader`), Binder proxy stub slots, and native `syscall`/`PLT` IO-redirection hooks to run uninstalled APKs inside a host process. On modern Android (12–17 / API 31–37):

1. **Non-SDK Interface Restrictions**: Reflecting into `ActivityThread`, `IActivityManager`, and `PackageParser` is restricted for `targetSdk >= 28`. BlackBox Next avoids hidden-API bypasses and uses `PackageManager.getPackageArchiveInfo(PackageInfoFlags)` + `ZipFile`/ELF inspection.
2. **Dynamic Code Loading (DCL) & W^X Enforcement (Android 14+ / API 34+)**: Executing arbitrary untrusted external `.dex`/`.so` code inside the host process violates system integrity policies and fails without strict read-only permissions. BlackBox Next stores imported `base.apk` files read-only inside isolated per-profile sandboxes (`files/blackbox_env/users/<uid>/<packageName>/apk/base.apk`) and runs a transparent **Isolated Container Runtime & Sandbox Inspector** (plus optional direct `Intent` handoff when a package is also installed on the host).
3. **Scoped Storage & Least-Privilege Permissions**: No `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, or `MANAGE_EXTERNAL_STORAGE` permissions are requested. All APK imports and `.bbbackup` exports/restores use zero-permission **Storage Access Framework (SAF)** streams.
4. **Foreground Services & Notifications (Android 12–17)**: `VirtualContainerService` declares `android:foregroundServiceType="dataSync"`, uses `PendingIntent.FLAG_IMMUTABLE`, and checks/requests `POST_NOTIFICATIONS` at runtime on Android 13+.
5. **16 KB Page-Size Alignment (Android 15/16+)**: `native-engine/src/main/cpp/CMakeLists.txt` links `libblackbox_native.so` with `-Wl,-z,max-page-size=16384`.

---

## 3. Installation & Usage Guide

1. Open **BlackBox Next** (`Primary Space` profile `uid=0` is provisioned automatically on first launch).
2. Tap **Import APK** (Dashboard FAB or Hero CTA) and select any `.apk` file using Android's system file picker (SAF).
3. Review the validated package metadata (name, package ID, version, SHA-256, ELF ABI match, permissions) and choose any target virtual profile.
4. Create additional profiles in the **Profiles** tab (e.g., `Work`, `Staging`) and install the same APK into multiple profiles with completely separate `data/`, `files/`, `shared_prefs/`, and `cache/` sandboxes.
5. Tap **Launch** on any virtual app card to start its container session, inspect/edit isolated profile state, test **Crash & Recovery**, or stop/restart the session from the **Runtime** tab.
6. Use **Settings** to switch Dark/Light/System themes, change UI language, clear virtual caches, export/restore `.bbbackup` archives, and inspect engine logs.

---

## 4. Build Instructions

### Prerequisites
- Android Studio Ladybug / Meerkat+ or JDK 17 + Android SDK Platform 36 (`compileSdk 36.1`, `minSdk 24`, `targetSdk 36`)
- Optional for full C++ JNI `.so` compilation: Android NDK (`27.x`) and CMake (`3.22.1`)

### Build Variants (Gradle CLI)
```bash
# Run Unit & Robolectric Tests
gradle :app:testDebugUnitTest :tests:testDebugUnitTest

# Universal Debug APK
gradle :app:assembleDebug

# ARM32 (armeabi-v7a) Debug & Release
gradle :app:assembleDebug -PtargetAbi=armeabi-v7a -PenableNativeBuild=true
gradle :app:assembleRelease -PtargetAbi=armeabi-v7a -PenableNativeBuild=true

# ARM64 (arm64-v8a) Debug & Release
gradle :app:assembleDebug -PtargetAbi=arm64-v8a -PenableNativeBuild=true
gradle :app:assembleRelease -PtargetAbi=arm64-v8a -PenableNativeBuild=true
```
> Note: Configure `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables before running `assembleRelease` outside debug environments.

---

## 5. Compatibility & Testing Coverage

- **Verified by Robolectric & Unit Tests (`:tests` + `:app`)**:
  - `ApkImportAndValidationTest`: Corrupt/non-ZIP rejection, missing-manifest rejection, ELF 32-bit/64-bit ABI header parsing, and ARM32/ARM64 ABI compatibility evaluation.
  - `ProfileIsolationTest`: Multi-profile isolated `shared_prefs` state for identical package names, cascading sandbox deletion without cross-profile impact, and native path-traversal protection.
  - `ContainerLifecycleTest`: Virtual launch -> `RUNNING`, fault/crash capture -> `CRASHED`, restart increment -> `RUNNING`, and clean stop transitions.
  - `AndroidCompatTest`: API 31–37 compatibility flags, `PendingIntent.FLAG_IMMUTABLE`, and framework audit coverage.
  - `ExampleRobolectricTest`: Compose UI rendering check for Dashboard hero card, navigation items, and SAF import FAB.
