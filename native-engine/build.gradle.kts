import java.io.File

plugins {
  alias(libs.plugins.android.library)
}

val sdkRoot: String = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME") ?: ""
val hasNdkDir: Boolean =
  !System.getenv("ANDROID_NDK_HOME").isNullOrBlank() ||
    (sdkRoot.isNotEmpty() && File(sdkRoot, "ndk").listFiles()?.isNotEmpty() == true)
val hasCmakeDir: Boolean =
  sdkRoot.isNotEmpty() && File(sdkRoot, "cmake").listFiles()?.isNotEmpty() == true
val enableNativeBuild: Boolean =
  (findProperty("enableNativeBuild")?.toString()?.toBooleanStrictOrNull() ?: (hasNdkDir && hasCmakeDir))

android {
  namespace = "com.blackbox.nativeengine"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")

    if (enableNativeBuild) {
      externalNativeBuild {
        cmake {
          cppFlags += listOf("-std=c++17", "-O2", "-Wall", "-Wextra")
        }
      }
      ndk {
        val targetAbi = findProperty("targetAbi")?.toString()
        if (!targetAbi.isNullOrBlank()) {
          abiFilters += targetAbi
        } else {
          abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
      }
    }
  }

  if (enableNativeBuild) {
    ndkVersion = "27.2.12479018"
    externalNativeBuild {
      cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "3.22.1"
      }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.kotlinx.coroutines.core)
}
