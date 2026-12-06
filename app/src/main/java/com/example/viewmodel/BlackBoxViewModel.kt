package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blackbox.bcore.BlackBoxCore
import com.blackbox.bcore.core.ImportProgress
import com.blackbox.bcore.core.InspectedApk
import com.blackbox.bcore.core.LaunchOutcome
import com.blackbox.bcore.core.StorageSummary
import com.blackbox.bcore.data.EngineLogEntity
import com.blackbox.bcore.data.VirtualAppEntity
import com.blackbox.bcore.data.VirtualProfileEntity
import com.blackbox.bcore.data.VirtualSessionEntity
import com.blackbox.mirror.AndroidVersionCompat
import com.blackbox.mirror.FrameworkCapabilityEntry
import com.blackbox.mirror.FrameworkRestrictionAudit
import com.blackbox.mirror.PlatformCompatibilityProfile
import com.blackbox.nativeengine.NativeEngine
import com.blackbox.nativeengine.NativeEngineStatus
import com.example.data.AppLanguage
import com.example.data.AppPreferences
import com.example.data.PreferencesRepository
import com.example.ui.theme.ThemeMode
import com.example.ui.util.formatByteSize
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ImportDialogState(
  val isBusy: Boolean = false,
  val progress: ImportProgress? = null,
  val inspectedApk: InspectedApk? = null,
  val targetProfileId: Long = -1L,
  val errorMessage: String? = null,
)

data class SandboxInspectorState(
  val profile: VirtualProfileEntity? = null,
  val app: VirtualAppEntity? = null,
  val session: VirtualSessionEntity? = null,
  val sandboxRootPath: String = "",
  val prefs: Map<String, String> = emptyMap(),
  val hostLaunchAvailable: Boolean = false,
  val sandboxNotes: List<String> = emptyList(),
)

data class BlackBoxUiState(
  val preferences: AppPreferences = AppPreferences(),
  val profiles: List<VirtualProfileEntity> = emptyList(),
  val activeProfile: VirtualProfileEntity? = null,
  val allApps: List<VirtualAppEntity> = emptyList(),
  val activeProfileApps: List<VirtualAppEntity> = emptyList(),
  val filteredApps: List<VirtualAppEntity> = emptyList(),
  val recentApps: List<VirtualAppEntity> = emptyList(),
  val sessions: List<VirtualSessionEntity> = emptyList(),
  val runningSessionCount: Int = 0,
  val storageSummary: StorageSummary = StorageSummary(0L, 0L, 0L, 0L),
  val searchQuery: String = "",
  val logs: List<EngineLogEntity> = emptyList(),
  val importState: ImportDialogState? = null,
  val inspectorState: SandboxInspectorState? = null,
  val nativeStatus: NativeEngineStatus = NativeEngine.getStatus(),
  val platformProfile: PlatformCompatibilityProfile = AndroidVersionCompat.currentProfile(),
  val frameworkAudit: List<FrameworkCapabilityEntry> = FrameworkRestrictionAudit.entries,
  val statusBannerMessage: String? = null,
  val errorBannerMessage: String? = null,
)

class BlackBoxViewModel(application: Application) : AndroidViewModel(application) {

  private val core = BlackBoxCore.get(application)
  private val prefsRepo = PreferencesRepository(application)

  private val searchQueryFlow = MutableStateFlow("")
  private val importStateFlow = MutableStateFlow<ImportDialogState?>(null)
  private val inspectorTargetFlow = MutableStateFlow<Pair<Long, String>?>(null)
  private val inspectorRefreshTick = MutableStateFlow(0)
  private val statusBannerFlow = MutableStateFlow<String?>(null)
  private val errorBannerFlow = MutableStateFlow<String?>(null)

  init {
    viewModelScope.launch {
      val defaultProfile = core.userManager.ensureDefaultProfile()
      prefsRepo.preferences.collect { prefs ->
        if (prefs.selectedProfileId <= 0L) {
          prefsRepo.setSelectedProfileId(defaultProfile.id)
        }
      }
    }
  }

  private val coreDataFlow =
    combine(
      prefsRepo.preferences,
      core.userManager.observeProfiles(),
      core.packageManager.observeAllApps(),
      core.activityManager.observeSessions(),
      core.logger.observeLogs(),
    ) { prefs, profiles, allApps, sessions, logs ->
      CoreSnapshot(prefs, profiles, allApps, sessions, logs)
    }

  private val transientUiFlow =
    combine(
      searchQueryFlow,
      importStateFlow,
      inspectorTargetFlow,
      inspectorRefreshTick,
      combine(statusBannerFlow, errorBannerFlow) { ok, err -> ok to err },
    ) { query, importState, inspectorTarget, _, banners ->
      TransientSnapshot(query, importState, inspectorTarget, banners.first, banners.second)
    }

  val uiState: StateFlow<BlackBoxUiState> =
    combine(coreDataFlow, transientUiFlow) { coreSnap, uiSnap ->
        val profiles = coreSnap.profiles
        val activeProfile =
          profiles.firstOrNull { it.id == coreSnap.prefs.selectedProfileId }
            ?: profiles.firstOrNull()
        val activeProfileApps =
          if (activeProfile == null) emptyList()
          else coreSnap.allApps.filter { it.profileId == activeProfile.id }
        val query = uiSnap.query.trim()
        val filteredApps =
          if (query.isBlank()) activeProfileApps
          else {
            activeProfileApps.filter {
              it.appName.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
            }
          }
        val recentApps =
          activeProfileApps
            .filter { it.lastLaunchedAt > 0L }
            .sortedByDescending { it.lastLaunchedAt }
            .take(6)

        val storageSummary = core.computeStorageSummary(coreSnap.allApps)
        val runningCount = coreSnap.sessions.count { it.state == "RUNNING" }

        val inspectorState =
          uiSnap.inspectorTarget?.let { (pid, pkg) ->
            val p = profiles.firstOrNull { it.id == pid }
            val a = coreSnap.allApps.firstOrNull { it.profileId == pid && it.packageName == pkg }
            val s = coreSnap.sessions.firstOrNull { it.profileId == pid && it.packageName == pkg }
            if (p != null && a != null) {
              val sandboxDir = core.storageManager.getAppSandboxDir(p.userId, a.packageName)
              val prefsMap = core.storageManager.readSandboxPrefs(p.userId, a.packageName)
              SandboxInspectorState(
                profile = p,
                app = a,
                session = s,
                sandboxRootPath = sandboxDir.absolutePath,
                prefs = prefsMap,
                hostLaunchAvailable = a.isHostInstalled,
                sandboxNotes =
                  listOf(
                    "Profile UID: ${p.userId} (${p.name})",
                    "Read-only archive: ${a.apkPath}",
                    "ABI status: ${a.abiSummary}",
                  ),
              )
            } else {
              null
            }
          }

        BlackBoxUiState(
          preferences = coreSnap.prefs,
          profiles = profiles,
          activeProfile = activeProfile,
          allApps = coreSnap.allApps,
          activeProfileApps = activeProfileApps,
          filteredApps = filteredApps,
          recentApps = recentApps,
          sessions = coreSnap.sessions,
          runningSessionCount = runningCount,
          storageSummary = storageSummary,
          searchQuery = uiSnap.query,
          logs = coreSnap.logs,
          importState = uiSnap.importState,
          inspectorState = inspectorState,
          nativeStatus = NativeEngine.getStatus(),
          platformProfile = AndroidVersionCompat.currentProfile(),
          frameworkAudit = FrameworkRestrictionAudit.entries,
          statusBannerMessage = uiSnap.statusBanner,
          errorBannerMessage = uiSnap.errorBanner,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = BlackBoxUiState(),
      )

  fun setSearchQuery(query: String) {
    searchQueryFlow.value = query
  }

  fun dismissBanners() {
    statusBannerFlow.value = null
    errorBannerFlow.value = null
  }

  fun selectProfile(profileId: Long) {
    viewModelScope.launch {
      prefsRepo.setSelectedProfileId(profileId)
      core.packageManager.refreshStorageMetrics(profileId)
    }
  }

  fun createProfile(name: String, badgeHex: String) {
    viewModelScope.launch {
      core.userManager
        .createProfile(name, badgeHex)
        .onSuccess { created ->
          prefsRepo.setSelectedProfileId(created.id)
          statusBannerFlow.value = "Created profile '${created.name}' (uid=${created.userId})."
        }
        .onFailure { err -> errorBannerFlow.value = err.message ?: "Unable to create profile." }
    }
  }

  fun renameProfile(profileId: Long, newName: String) {
    viewModelScope.launch {
      core.userManager
        .renameProfile(profileId, newName)
        .onSuccess { statusBannerFlow.value = "Renamed profile to '$newName'." }
        .onFailure { err -> errorBannerFlow.value = err.message ?: "Unable to rename profile." }
    }
  }

  fun deleteProfile(profileId: Long) {
    viewModelScope.launch {
      val currentActive = uiState.value.activeProfile?.id
      core.userManager
        .deleteProfile(profileId)
        .onSuccess {
          if (currentActive == profileId) {
            val fallback = uiState.value.profiles.firstOrNull { it.id != profileId }
            if (fallback != null) {
              prefsRepo.setSelectedProfileId(fallback.id)
            }
          }
          statusBannerFlow.value = "Deleted virtual profile and wiped its sandbox."
        }
        .onFailure { err -> errorBannerFlow.value = err.message ?: "Unable to delete profile." }
    }
  }

  fun startApkInspection(uri: Uri) {
    val activeProfileId = uiState.value.activeProfile?.id ?: return
    viewModelScope.launch {
      importStateFlow.value =
        ImportDialogState(
          isBusy = true,
          progress = ImportProgress("Starting", 0.05f, "Opening SAF document..."),
          targetProfileId = activeProfileId,
        )
      val result =
        core.packageManager.inspectApkFromUri(uri, activeProfileId) { progress ->
          importStateFlow.update { current -> current?.copy(progress = progress) }
        }
      result
        .onSuccess { inspected ->
          importStateFlow.value =
            ImportDialogState(
              isBusy = false,
              progress = null,
              inspectedApk = inspected,
              targetProfileId = activeProfileId,
            )
        }
        .onFailure { err ->
          importStateFlow.value =
            ImportDialogState(
              isBusy = false,
              errorMessage = err.message ?: "Corrupted or incompatible APK archive.",
              targetProfileId = activeProfileId,
            )
        }
    }
  }

  fun setImportTargetProfile(profileId: Long) {
    importStateFlow.update { it?.copy(targetProfileId = profileId) }
  }

  fun confirmInstallInspectedApk() {
    val state = importStateFlow.value ?: return
    val inspected = state.inspectedApk ?: return
    val targetProfileId = state.targetProfileId
    viewModelScope.launch {
      importStateFlow.update {
        it?.copy(
          isBusy = true,
          progress = ImportProgress("Installing", 0.2f, "Provisioning virtual container..."),
        )
      }
      core.packageManager
        .installOrUpdateInspectedApk(targetProfileId, inspected) { progress ->
          importStateFlow.update { it?.copy(progress = progress) }
        }
        .onSuccess { installed ->
          prefsRepo.setSelectedProfileId(targetProfileId)
          importStateFlow.value = null
          statusBannerFlow.value =
            "Installed ${installed.appName} v${installed.versionName} into profile."
        }
        .onFailure { err ->
          importStateFlow.update {
            it?.copy(
              isBusy = false,
              errorMessage = err.message ?: "Failed to install APK into container.",
            )
          }
        }
    }
  }

  fun dismissImportDialog() {
    importStateFlow.value?.inspectedApk?.stagingFile?.delete()
    importStateFlow.value = null
  }

  fun uninstallApp(profileId: Long, packageName: String) {
    viewModelScope.launch {
      core.packageManager
        .uninstallApp(profileId, packageName)
        .onSuccess {
          if (inspectorTargetFlow.value == profileId to packageName) {
            inspectorTargetFlow.value = null
          }
          statusBannerFlow.value = "Removed $packageName and wiped its sandbox."
        }
        .onFailure { err -> errorBannerFlow.value = err.message ?: "Failed to remove app." }
    }
  }

  fun launchApp(profileId: Long, packageName: String) {
    viewModelScope.launch {
      when (val outcome = core.activityManager.launchVirtualApp(profileId, packageName)) {
        is LaunchOutcome.ContainerActive -> {
          inspectorTargetFlow.value = profileId to packageName
          statusBannerFlow.value =
            "Container ${outcome.session.pidLabel} running for ${outcome.app.appName}."
        }
        is LaunchOutcome.Failed -> {
          errorBannerFlow.value = outcome.reason
        }
      }
    }
  }

  fun stopApp(profileId: Long, packageName: String) {
    viewModelScope.launch {
      core.activityManager
        .stopVirtualApp(profileId, packageName)
        .onSuccess { statusBannerFlow.value = "Stopped container for $packageName." }
        .onFailure { err -> errorBannerFlow.value = err.message }
    }
  }

  fun restartApp(profileId: Long, packageName: String) {
    viewModelScope.launch {
      when (val outcome = core.activityManager.restartVirtualApp(profileId, packageName)) {
        is LaunchOutcome.ContainerActive -> {
          inspectorTargetFlow.value = profileId to packageName
          statusBannerFlow.value =
            "Restarted ${outcome.app.appName} (${outcome.session.pidLabel})."
        }
        is LaunchOutcome.Failed -> errorBannerFlow.value = outcome.reason
      }
    }
  }

  fun simulateContainerCrash(profileId: Long, packageName: String) {
    viewModelScope.launch {
      core.activityManager.reportContainerCrash(
        profileId,
        packageName,
        "Simulated sandbox fault (SIGSEGV / container isolation test)",
      )
      errorBannerFlow.value =
        "Captured container crash for $packageName. Use Restart to recover cleanly."
    }
  }

  fun stopAllSessions() {
    viewModelScope.launch {
      core.activityManager.stopAllSessions()
      statusBannerFlow.value = "All running virtual containers stopped."
    }
  }

  fun openInspector(profileId: Long, packageName: String) {
    inspectorTargetFlow.value = profileId to packageName
  }

  fun closeInspector() {
    inspectorTargetFlow.value = null
  }

  fun writeSandboxKeyValue(profileId: Long, packageName: String, key: String, value: String) {
    viewModelScope.launch {
      val profile = uiState.value.profiles.firstOrNull { it.id == profileId } ?: return@launch
      val ok = core.storageManager.writeSandboxPref(profile.userId, packageName, key, value)
      if (ok) {
        core.packageManager.refreshStorageMetrics(profileId)
        inspectorRefreshTick.update { it + 1 }
        statusBannerFlow.value = "Saved isolated key '$key' in '${profile.name}'."
      } else {
        errorBannerFlow.value = "Key cannot be empty."
      }
    }
  }

  fun launchHostPackageIfAvailable(packageName: String) {
    val ctx = getApplication<Application>()
    val intent = ctx.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      runCatching { ctx.startActivity(intent) }
        .onFailure { errorBannerFlow.value = "Host launch failed: ${it.message}" }
    } else {
      errorBannerFlow.value = "Package $packageName is not installed on the host device."
    }
  }

  fun clearAppCache(profileId: Long, packageName: String) {
    viewModelScope.launch {
      val profile = uiState.value.profiles.firstOrNull { it.id == profileId } ?: return@launch
      val freed = core.storageManager.clearAppCache(profile.userId, packageName)
      core.packageManager.refreshStorageMetrics(profileId)
      statusBannerFlow.value = "Cleared ${formatByteSize(freed)} cache for $packageName."
    }
  }

  fun clearAllVirtualCaches() {
    viewModelScope.launch {
      val profiles = uiState.value.profiles
      val freed = core.storageManager.clearAllVirtualCaches(profiles)
      profiles.forEach { core.packageManager.refreshStorageMetrics(it.id) }
      core.logger.log("INFO", "Storage", "Cleared ${formatByteSize(freed)} across all virtual caches.")
      statusBannerFlow.value = "Cleared ${formatByteSize(freed)} of virtual cache."
    }
  }

  fun exportBackup(uri: Uri) {
    viewModelScope.launch {
      core.backupRestoreManager
        .exportBackupToUri(uri)
        .onSuccess { summary ->
          statusBannerFlow.value =
            "Exported ${summary.profileCount} profile(s), ${summary.appCount} app(s) (${summary.filesArchived} files)."
        }
        .onFailure { err -> errorBannerFlow.value = err.message ?: "Backup export failed." }
    }
  }

  fun restoreBackup(uri: Uri) {
    viewModelScope.launch {
      core.backupRestoreManager
        .restoreBackupFromUri(uri)
        .onSuccess { summary ->
          statusBannerFlow.value =
            "Restored ${summary.profileCount} profile(s) and ${summary.appCount} app record(s)."
        }
        .onFailure { err -> errorBannerFlow.value = err.message ?: "Backup restore failed." }
    }
  }

  fun clearLogs() {
    viewModelScope.launch {
      core.logger.clearLogs()
      statusBannerFlow.value = "Engine debug logs cleared."
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { prefsRepo.setThemeMode(mode) }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { prefsRepo.setLanguage(language) }
  }

  private data class CoreSnapshot(
    val prefs: AppPreferences,
    val profiles: List<VirtualProfileEntity>,
    val allApps: List<VirtualAppEntity>,
    val sessions: List<VirtualSessionEntity>,
    val logs: List<EngineLogEntity>,
  )

  private data class TransientSnapshot(
    val query: String,
    val importState: ImportDialogState?,
    val inspectorTarget: Pair<Long, String>?,
    val statusBanner: String?,
    val errorBanner: String?,
  )
}
