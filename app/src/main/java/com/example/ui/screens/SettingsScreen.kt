package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.ui.i18n.LocalizedStrings
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.ThemeMode
import com.example.ui.util.formatByteSize
import com.example.ui.util.formatTimestamp
import com.example.viewmodel.BlackBoxUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
  uiState: BlackBoxUiState,
  strings: LocalizedStrings,
  onSelectTheme: (ThemeMode) -> Unit,
  onSelectLanguage: (AppLanguage) -> Unit,
  onClearAllCaches: () -> Unit,
  onExportBackup: () -> Unit,
  onRestoreBackup: () -> Unit,
  onClearLogs: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Text(strings.settingsTitle, style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Account-free local engine preferences, storage hygiene, backups, and diagnostics.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      SettingsCard(icon = Icons.Filled.Palette, title = "Theme Mode") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ThemeMode.entries.forEach { mode ->
            FilterChip(
              selected = uiState.preferences.themeMode == mode,
              onClick = { onSelectTheme(mode) },
              label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
              modifier = Modifier.testTag("theme_chip_${mode.name}"),
            )
          }
        }
      }
    }

    item {
      SettingsCard(icon = Icons.Filled.Language, title = "Language") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          AppLanguage.entries.forEach { lang ->
            FilterChip(
              selected = uiState.preferences.language == lang,
              onClick = { onSelectLanguage(lang) },
              label = { Text(lang.displayName) },
              modifier = Modifier.testTag("lang_chip_${lang.code}"),
            )
          }
        }
      }
    }

    item {
      SettingsCard(icon = Icons.Filled.Storage, title = "Storage Management") {
        val summary = uiState.storageSummary
        Text(
          text =
            "APK Archives: ${formatByteSize(summary.totalApkBytes)}\nIsolated Profile Data: ${formatByteSize(summary.totalDataBytes)}\nVolatile Cache: ${formatByteSize(summary.totalCacheBytes)}",
          style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(
          onClick = onClearAllCaches,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("clear_all_cache_button"),
        ) {
          Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(strings.clearCache)
        }
      }
    }

    item {
      SettingsCard(icon = Icons.Filled.Backup, title = "Backup & Restore") {
        Text(
          text = "Exports profile definitions, container manifests, and isolated data/files/prefs via Android Storage Access Framework.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onExportBackup,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_backup_button"),
          ) {
            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Export")
          }
          OutlinedButton(
            onClick = onRestoreBackup,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("restore_backup_button"),
          ) {
            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Restore")
          }
        }
      }
    }

    item {
      SettingsCard(icon = Icons.Filled.Info, title = strings.aboutPrivacy) {
        Text(
          text = "BlackBox Next v2.1.0-next • Architecture inspired by BlackBox 2.1.0",
          style = MaterialTheme.typography.labelLarge,
        )
        Row(
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.Filled.PrivacyTip,
            contentDescription = "Privacy",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text =
              "100% local, account-free operation. No telemetry, no credential collection, no background app monitoring, no hidden-API bypasses, and no unauthorized dynamic code execution.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(Icons.Filled.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(strings.debugLogs, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        TextButton(onClick = onClearLogs) { Text("Clear") }
      }
    }

    if (uiState.logs.isEmpty()) {
      item {
        Text(
          text = "No engine logs recorded.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      items(uiState.logs.take(40), key = { it.id }) { entry ->
        val levelColor =
          when (entry.level) {
            "ERROR" -> StatusCrimson
            "WARN" -> StatusAmber
            else -> StatusEmerald
          }
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = MaterialTheme.shapes.small,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "[${entry.level}] ${entry.tag}",
                style = MaterialTheme.typography.labelSmall,
                color = levelColor,
              )
              Text(
                text = formatTimestamp(entry.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(entry.message, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  content: @Composable () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier =
      Modifier.fillMaxWidth()
        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      }
      content()
    }
  }
}
