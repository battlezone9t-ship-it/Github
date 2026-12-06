package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackbox.bcore.data.VirtualAppEntity
import com.blackbox.bcore.data.VirtualSessionEntity
import com.example.R
import com.example.ui.components.parseHexColorSafe
import com.example.ui.i18n.LocalizedStrings
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.util.decodeFileImageBitmap
import com.example.ui.util.formatByteSize
import com.example.viewmodel.BlackBoxUiState

@Composable
fun DashboardScreen(
  uiState: BlackBoxUiState,
  strings: LocalizedStrings,
  onSearchChange: (String) -> Unit,
  onSelectProfile: (Long) -> Unit,
  onImportApkClick: () -> Unit,
  onLaunchApp: (Long, String) -> Unit,
  onStopApp: (Long, String) -> Unit,
  onRestartApp: (Long, String) -> Unit,
  onInspectApp: (Long, String) -> Unit,
  onUpdateAppApk: () -> Unit,
  onClearAppCache: (Long, String) -> Unit,
  onUninstallApp: (Long, String) -> Unit,
) {
  val sessionMap =
    remember(uiState.sessions) {
      uiState.sessions.associateBy { it.profileId to it.packageName }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    item {
      HeroDashboardCard(
        uiState = uiState,
        strings = strings,
        onImportApkClick = onImportApkClick,
      )
    }

    item {
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        items(uiState.profiles, key = { it.id }) { profile ->
          val isSelected = profile.id == uiState.activeProfile?.id
          FilterChip(
            selected = isSelected,
            onClick = { onSelectProfile(profile.id) },
            modifier = Modifier.testTag("profile_chip_${profile.userId}"),
            label = { Text("${profile.name} • u${profile.userId}") },
            leadingIcon = {
              Box(
                modifier =
                  Modifier.size(10.dp)
                    .clip(CircleShape)
                    .background(parseHexColorSafe(profile.badgeColorHex))
              )
            },
          )
        }
      }
    }

    item {
      OutlinedTextField(
        value = uiState.searchQuery,
        onValueChange = onSearchChange,
        placeholder = { Text(strings.searchHint) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
        trailingIcon = {
          if (uiState.searchQuery.isNotEmpty()) {
            IconButton(onClick = { onSearchChange("") }) {
              Icon(Icons.Filled.Clear, contentDescription = "Clear search")
            }
          }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().testTag("dashboard_search_input"),
      )
    }

    if (uiState.recentApps.isNotEmpty()) {
      item {
        Text(
          text = strings.recentContainers,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
      item {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(uiState.recentApps, key = { "recent_${it.id}" }) { app ->
            val session = sessionMap[app.profileId to app.packageName]
            RecentAppTile(
              app = app,
              session = session,
              onLaunch = { onLaunchApp(app.profileId, app.packageName) },
              onInspect = { onInspectApp(app.profileId, app.packageName) },
            )
          }
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = strings.installedContainers,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "${uiState.filteredApps.size} app(s)",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (uiState.filteredApps.isEmpty()) {
      item {
        EmptyContainerCard(
          title = strings.emptyTitle,
          body = strings.emptyBody,
          ctaLabel = strings.importApk,
          onImportClick = onImportApkClick,
        )
      }
    } else {
      items(uiState.filteredApps, key = { it.id }) { app ->
        val session = sessionMap[app.profileId to app.packageName]
        VirtualAppCard(
          app = app,
          session = session,
          strings = strings,
          onLaunch = { onLaunchApp(app.profileId, app.packageName) },
          onStop = { onStopApp(app.profileId, app.packageName) },
          onRestart = { onRestartApp(app.profileId, app.packageName) },
          onInspect = { onInspectApp(app.profileId, app.packageName) },
          onUpdateApk = onUpdateAppApk,
          onClearCache = { onClearAppCache(app.profileId, app.packageName) },
          onUninstall = { onUninstallApp(app.profileId, app.packageName) },
        )
      }
    }
  }
}

@Composable
private fun HeroDashboardCard(
  uiState: BlackBoxUiState,
  strings: LocalizedStrings,
  onImportApkClick: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraLarge),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Image(
        painter = painterResource(id = R.drawable.img_blackbox_hero_1796590969758),
        contentDescription = "BlackBox Next engine backdrop",
        contentScale = ContentScale.Crop,
        alpha = 0.42f,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                listOf(
                  MaterialTheme.colorScheme.background.copy(alpha = 0.45f),
                  MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                )
              )
            )
      )
      Column(
        modifier = Modifier.padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "BlackBox Next",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = strings.heroSubtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            shape = RoundedCornerShape(50),
            modifier =
              Modifier.border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                RoundedCornerShape(50),
              ),
          ) {
            Text(
              text =
                if (uiState.nativeStatus.jniLoaded) "JNI ${uiState.nativeStatus.activeAbi}"
                else "CORE ${uiState.nativeStatus.activeAbi}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            icon = Icons.Filled.VerifiedUser,
            label = "Profiles",
            value = "${uiState.profiles.size}",
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            icon = Icons.Filled.Memory,
            label = "Active",
            value = "${uiState.runningSessionCount}",
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            icon = Icons.Filled.Storage,
            label = "Sandbox",
            value = formatByteSize(uiState.storageSummary.totalSandboxBytes),
            modifier = Modifier.weight(1f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${uiState.platformProfile.releaseName} • ${uiState.activeProfile?.name ?: "Primary Space"}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.width(8.dp))
          Button(
            onClick = onImportApkClick,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("hero_import_apk_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings.importApk)
          }
        }
      }
    }
  }
}

@Composable
private fun MetricTile(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  value: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
    shape = MaterialTheme.shapes.medium,
    modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun RecentAppTile(
  app: VirtualAppEntity,
  session: VirtualSessionEntity?,
  onLaunch: () -> Unit,
  onInspect: () -> Unit,
) {
  val iconBitmap = remember(app.iconPath) { decodeFileImageBitmap(app.iconPath) }
  val statusColor =
    when (session?.state) {
      "RUNNING" -> StatusEmerald
      "CRASHED" -> StatusCrimson
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surface,
    modifier =
      Modifier.width(156.dp)
        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
        .clickable { onInspect() },
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(38.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center,
        ) {
          if (iconBitmap != null) {
            Image(
              bitmap = iconBitmap,
              contentDescription = app.appName,
              modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
            )
          } else {
            Icon(
              Icons.Filled.Android,
              contentDescription = app.appName,
              tint = MaterialTheme.colorScheme.primary,
            )
          }
        }
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(statusColor))
      }
      Text(
        text = app.appName,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      OutlinedButton(
        onClick = onLaunch,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
      ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
        Text(" Open", style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun VirtualAppCard(
  app: VirtualAppEntity,
  session: VirtualSessionEntity?,
  strings: LocalizedStrings,
  onLaunch: () -> Unit,
  onStop: () -> Unit,
  onRestart: () -> Unit,
  onInspect: () -> Unit,
  onUpdateApk: () -> Unit,
  onClearCache: () -> Unit,
  onUninstall: () -> Unit,
) {
  var menuExpanded by remember { mutableStateOf(false) }
  val iconBitmap = remember(app.iconPath) { decodeFileImageBitmap(app.iconPath) }
  val isRunning = session?.state == "RUNNING"
  val isCrashed = session?.state == "CRASHED"

  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
        .clickable { onInspect() }
        .testTag("virtual_app_card_${app.packageName}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center,
        ) {
          if (iconBitmap != null) {
            Image(
              bitmap = iconBitmap,
              contentDescription = app.appName,
              modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
            )
          } else {
            Icon(
              imageVector = Icons.Filled.Android,
              contentDescription = app.appName,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(28.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = app.appName,
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            if (isRunning || isCrashed) {
              val pillColor = if (isRunning) StatusEmerald else StatusCrimson
              Surface(
                color = pillColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(50),
              ) {
                Text(
                  text = if (isRunning) "RUNNING" else "CRASHED",
                  style = MaterialTheme.typography.labelSmall,
                  color = pillColor,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
            }
          }
          Text(
            text = app.packageName,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              "v${app.versionName} • ${formatByteSize(app.apkSizeBytes + app.dataSizeBytes + app.cacheSizeBytes)}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Box {
          IconButton(
            onClick = { menuExpanded = true },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("app_menu_${app.packageName}"),
          ) {
            Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
          }
          DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
            DropdownMenuItem(
              text = { Text("Inspect Container & Data") },
              onClick = {
                menuExpanded = false
                onInspect()
              },
            )
            DropdownMenuItem(
              text = { Text("Update APK via SAF") },
              onClick = {
                menuExpanded = false
                onUpdateApk()
              },
            )
            DropdownMenuItem(
              text = { Text("Clear App Cache") },
              onClick = {
                menuExpanded = false
                onClearCache()
              },
            )
            DropdownMenuItem(
              text = { Text("Uninstall from Profile", color = StatusCrimson) },
              leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = StatusCrimson) },
              onClick = {
                menuExpanded = false
                onUninstall()
              },
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (isRunning) {
          OutlinedButton(
            onClick = onRestart,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.restartLabel)
          }
          Button(
            onClick = onStop,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.stopLabel)
          }
        } else {
          OutlinedButton(
            onClick = onInspect,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
          ) {
            Text("Sandbox")
          }
          Button(
            onClick = onLaunch,
            modifier =
              Modifier.weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("launch_app_${app.packageName}"),
          ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(strings.launchLabel)
          }
        }
      }
    }
  }
}

@Composable
private fun EmptyContainerCard(
  title: String,
  body: String,
  ctaLabel: String,
  onImportClick: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.extraLarge,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraLarge),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier.size(64.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Filled.FolderZip,
          contentDescription = "No virtual apps",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(32.dp),
        )
      }
      Text(title, style = MaterialTheme.typography.titleLarge)
      Text(
        text = body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(
        onClick = onImportClick,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("empty_import_apk_button"),
      ) {
        Icon(Icons.Filled.Add, contentDescription = null)
        Spacer(Modifier.width(6.dp))
        Text(ctaLabel)
      }
    }
  }
}
