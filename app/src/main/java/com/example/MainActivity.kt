package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.ApkImportDialog
import com.example.ui.components.SandboxInspectorDialog
import com.example.ui.i18n.AppStrings
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ProfilesScreen
import com.example.ui.screens.RuntimeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.BlackBoxNextTheme
import com.example.viewmodel.BlackBoxViewModel

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_PROFILES = "profiles"
const val ROUTE_RUNTIME = "runtime"
const val ROUTE_SETTINGS = "settings"

private data class NavDestinationItem(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent { BlackBoxNextApp() }
  }
}

@Composable
fun BlackBoxNextApp(viewModel: BlackBoxViewModel = viewModel()) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val strings = remember(uiState.preferences.language) { AppStrings.forLanguage(uiState.preferences.language) }
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current

  val apkPickerLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
      if (uri != null) {
        viewModel.startApkInspection(uri)
      }
    }

  val exportBackupLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
      if (uri != null) {
        viewModel.exportBackup(uri)
      }
    }

  val restoreBackupLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
      if (uri != null) {
        viewModel.restoreBackup(uri)
      }
    }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
      // Handled gracefully: foreground notification is optional if user declines
    }

  val requestLaunchWithNotificationCheck: (Long, String) -> Unit = { profileId, pkg ->
    if (
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
          PackageManager.PERMISSION_GRANTED
    ) {
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    viewModel.launchApp(profileId, pkg)
  }

  val launchApkPicker: () -> Unit = {
    apkPickerLauncher.launch(
      arrayOf("application/vnd.android.package-archive", "application/octet-stream")
    )
  }

  LaunchedEffect(uiState.statusBannerMessage, uiState.errorBannerMessage) {
    val msg = uiState.errorBannerMessage ?: uiState.statusBannerMessage
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.dismissBanners()
    }
  }

  val navItems =
    remember(strings) {
      listOf(
        NavDestinationItem(
          route = ROUTE_DASHBOARD,
          label = strings.navDashboard,
          selectedIcon = Icons.Filled.Apps,
          unselectedIcon = Icons.Outlined.Apps,
          testTag = "nav_dashboard",
        ),
        NavDestinationItem(
          route = ROUTE_PROFILES,
          label = strings.navProfiles,
          selectedIcon = Icons.Filled.Group,
          unselectedIcon = Icons.Outlined.Group,
          testTag = "nav_profiles",
        ),
        NavDestinationItem(
          route = ROUTE_RUNTIME,
          label = strings.navRuntime,
          selectedIcon = Icons.Filled.Memory,
          unselectedIcon = Icons.Outlined.Memory,
          testTag = "nav_runtime",
        ),
        NavDestinationItem(
          route = ROUTE_SETTINGS,
          label = strings.navSettings,
          selectedIcon = Icons.Filled.Settings,
          unselectedIcon = Icons.Outlined.Settings,
          testTag = "nav_settings",
        ),
      )
    }

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination

  BlackBoxNextTheme(themeMode = uiState.preferences.themeMode) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavRail = maxWidth >= 600.dp

      Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
          if (currentDestination?.route == ROUTE_DASHBOARD) {
            FloatingActionButton(
              onClick = launchApkPicker,
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
              modifier = Modifier.testTag("fab_import_apk"),
            ) {
              Icon(Icons.Filled.Add, contentDescription = strings.importApk)
            }
          }
        },
        bottomBar = {
          if (!useNavRail) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
              navItems.forEach { item ->
                val selected =
                  currentDestination?.hierarchy?.any { it.route == item.route } == true
                NavigationBarItem(
                  selected = selected,
                  onClick = {
                    navController.navigate(item.route) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  },
                  label = { Text(item.label) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (useNavRail) {
            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
              navItems.forEach { item ->
                val selected =
                  currentDestination?.hierarchy?.any { it.route == item.route } == true
                NavigationRailItem(
                  selected = selected,
                  onClick = {
                    navController.navigate(item.route) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  icon = {
                    Icon(
                      imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                      contentDescription = item.label,
                    )
                  },
                  label = { Text(item.label) },
                  modifier = Modifier.testTag(item.testTag),
                )
              }
            }
          }

          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
          ) {
            NavHost(
              navController = navController,
              startDestination = ROUTE_DASHBOARD,
              modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            ) {
              composable(ROUTE_DASHBOARD) {
                DashboardScreen(
                  uiState = uiState,
                  strings = strings,
                  onSearchChange = viewModel::setSearchQuery,
                  onSelectProfile = viewModel::selectProfile,
                  onImportApkClick = launchApkPicker,
                  onLaunchApp = requestLaunchWithNotificationCheck,
                  onStopApp = viewModel::stopApp,
                  onRestartApp = viewModel::restartApp,
                  onInspectApp = viewModel::openInspector,
                  onUpdateAppApk = launchApkPicker,
                  onClearAppCache = viewModel::clearAppCache,
                  onUninstallApp = viewModel::uninstallApp,
                )
              }
              composable(ROUTE_PROFILES) {
                ProfilesScreen(
                  uiState = uiState,
                  strings = strings,
                  onSelectProfile = { profileId ->
                    viewModel.selectProfile(profileId)
                    navController.navigate(ROUTE_DASHBOARD) {
                      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                      launchSingleTop = true
                      restoreState = true
                    }
                  },
                  onCreateProfile = viewModel::createProfile,
                  onRenameProfile = viewModel::renameProfile,
                  onDeleteProfile = viewModel::deleteProfile,
                )
              }
              composable(ROUTE_RUNTIME) {
                RuntimeScreen(
                  uiState = uiState,
                  strings = strings,
                  onRestartSession = viewModel::restartApp,
                  onStopSession = viewModel::stopApp,
                  onSimulateCrash = viewModel::simulateContainerCrash,
                  onInspectSession = viewModel::openInspector,
                  onStopAll = viewModel::stopAllSessions,
                )
              }
              composable(ROUTE_SETTINGS) {
                SettingsScreen(
                  uiState = uiState,
                  strings = strings,
                  onSelectTheme = viewModel::setThemeMode,
                  onSelectLanguage = viewModel::setLanguage,
                  onClearAllCaches = viewModel::clearAllVirtualCaches,
                  onExportBackup = {
                    exportBackupLauncher.launch("blackbox_next_${System.currentTimeMillis()}.bbbackup")
                  },
                  onRestoreBackup = {
                    restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                  },
                  onClearLogs = viewModel::clearLogs,
                )
              }
            }
          }
        }
      }

      uiState.importState?.let { importState ->
        ApkImportDialog(
          state = importState,
          profiles = uiState.profiles,
          onSelectProfile = viewModel::setImportTargetProfile,
          onConfirmInstall = viewModel::confirmInstallInspectedApk,
          onDismiss = viewModel::dismissImportDialog,
        )
      }

      uiState.inspectorState?.let { inspectorState ->
        val profile = inspectorState.profile
        val app = inspectorState.app
        if (profile != null && app != null) {
          SandboxInspectorDialog(
            state = inspectorState,
            onWriteKeyValue = { k, v ->
              viewModel.writeSandboxKeyValue(profile.id, app.packageName, k, v)
            },
            onRestart = { viewModel.restartApp(profile.id, app.packageName) },
            onStop = { viewModel.stopApp(profile.id, app.packageName) },
            onSimulateCrash = { viewModel.simulateContainerCrash(profile.id, app.packageName) },
            onClearCache = { viewModel.clearAppCache(profile.id, app.packageName) },
            onLaunchHostApp = { viewModel.launchHostPackageIfAvailable(app.packageName) },
            onDismiss = viewModel::closeInspector,
          )
        }
      }
    }
  }
}
