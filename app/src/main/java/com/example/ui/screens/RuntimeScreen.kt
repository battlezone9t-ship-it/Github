package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.i18n.LocalizedStrings
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.util.formatByteSize
import com.example.ui.util.formatTimestamp
import com.example.viewmodel.BlackBoxUiState

@Composable
fun RuntimeScreen(
  uiState: BlackBoxUiState,
  strings: LocalizedStrings,
  onRestartSession: (Long, String) -> Unit,
  onStopSession: (Long, String) -> Unit,
  onSimulateCrash: (Long, String) -> Unit,
  onInspectSession: (Long, String) -> Unit,
  onStopAll: () -> Unit,
) {
  val profilesById = uiState.profiles.associateBy { it.id }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(strings.runtimeTitle, style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Process coordination, crash recovery, and Android 12–17 compatibility audit.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (uiState.runningSessionCount > 0) {
          OutlinedButton(
            onClick = onStopAll,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("stop_all_sessions_button"),
          ) {
            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Stop All")
          }
        }
      }
    }

    item {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Native & Platform Telemetry", style = MaterialTheme.typography.titleMedium)
          }
          Text(
            text = "Execution: ${uiState.nativeStatus.executionMode}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text =
              "ABI: ${uiState.nativeStatus.activeAbi} (${uiState.nativeStatus.pointerBits}-bit) • Page: ${uiState.nativeStatus.pageSizeBytes} B",
            style = MaterialTheme.typography.bodyMedium,
          )
          Text(
            text =
              "Host RSS: ${formatByteSize(uiState.nativeStatus.selfRssBytes)} • OS: ${uiState.platformProfile.releaseName}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    item {
      Text(
        text = "Container Sessions (${uiState.sessions.size})",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
    }

    if (uiState.sessions.isEmpty()) {
      item {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          shape = MaterialTheme.shapes.large,
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.Filled.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(
              text = "No virtual container sessions started yet. Launch any imported app from the Dashboard.",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
      }
    } else {
      items(uiState.sessions, key = { it.id }) { session ->
        val profile = profilesById[session.profileId]
        val stateColor =
          when (session.state) {
            "RUNNING" -> StatusEmerald
            "CRASHED" -> StatusCrimson
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }

        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          modifier =
            Modifier.fillMaxWidth()
              .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(session.appName, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "${profile?.name ?: "Profile"} (uid=${profile?.userId ?: 0}) • ${session.pidLabel}",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Surface(color = stateColor.copy(alpha = 0.16f), shape = MaterialTheme.shapes.small) {
                Text(
                  text = session.state,
                  style = MaterialTheme.typography.labelSmall,
                  color = stateColor,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }

            Text(
              text = "Proc: ${session.processName}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Started: ${formatTimestamp(session.startedAt)} • Restarts: ${session.restartCount}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!session.lastError.isNullOrBlank()) {
              Text(
                text = "Fault: ${session.lastError}",
                style = MaterialTheme.typography.bodyMedium,
                color = StatusCrimson,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { onInspectSession(session.profileId, session.packageName) },
                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
              ) {
                Text("Inspect")
              }
              if (session.state == "RUNNING") {
                OutlinedButton(
                  onClick = { onSimulateCrash(session.profileId, session.packageName) },
                  modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Filled.BugReport, contentDescription = null, modifier = Modifier.size(16.dp))
                  Text(" Fault")
                }
                Button(
                  onClick = { onStopSession(session.profileId, session.packageName) },
                  modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                ) {
                  Text(strings.stopLabel)
                }
              } else {
                Button(
                  onClick = { onRestartSession(session.profileId, session.packageName) },
                  modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                ) {
                  Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                  Text(" ${strings.restartLabel}")
                }
              }
            }
          }
        }
      }
    }

    item {
      Text(
        text = "Android 12–17 Framework Compatibility Audit",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
    }

    items(uiState.frameworkAudit, key = { it.subsystem }) { entry ->
      val badgeColor = if (entry.fullySupportedViaPublicApis) StatusEmerald else StatusAmber
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
          Modifier.fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = entry.subsystem,
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.weight(1f),
            )
            Icon(
              imageVector =
                if (entry.fullySupportedViaPublicApis) Icons.Filled.CheckCircle
                else Icons.Filled.Shield,
              contentDescription = null,
              tint = badgeColor,
              modifier = Modifier.size(18.dp),
            )
          }
          Text(
            text = "Restriction: ${entry.android12To17Restriction}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "BlackBox Next: ${entry.supportedContainerImplementation}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}
