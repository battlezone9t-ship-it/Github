package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.util.formatByteSize
import com.example.viewmodel.SandboxInspectorState

@Composable
fun SandboxInspectorDialog(
  state: SandboxInspectorState,
  onWriteKeyValue: (String, String) -> Unit,
  onRestart: () -> Unit,
  onStop: () -> Unit,
  onSimulateCrash: () -> Unit,
  onClearCache: () -> Unit,
  onLaunchHostApp: () -> Unit,
  onDismiss: () -> Unit,
) {
  val app = state.app ?: return
  val profile = state.profile ?: return
  var keyInput by remember { mutableStateOf("env_token") }
  var valueInput by remember { mutableStateOf("profile_${profile.userId}_isolated") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "${app.appName} Container",
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            text = "${profile.name} (uid=${profile.userId}) • ${state.session?.state ?: "IDLE"}",
            style = MaterialTheme.typography.labelMedium,
            color =
              when (state.session?.state) {
                "RUNNING" -> StatusEmerald
                "CRASHED" -> StatusCrimson
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
        IconButton(onClick = onDismiss) {
          Icon(Icons.Filled.Close, contentDescription = "Close inspector")
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          color = MaterialTheme.colorScheme.surfaceVariant,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = "Process: ${state.session?.processName ?: "Not spawned"}",
              style = MaterialTheme.typography.labelMedium,
            )
            Text(
              text = "PID Slot: ${state.session?.pidLabel ?: "—"} • Restarts: ${state.session?.restartCount ?: 0}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = "Sandbox: ${state.sandboxRootPath}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text =
                "APK ${formatByteSize(app.apkSizeBytes)} • Data ${formatByteSize(app.dataSizeBytes)} • Cache ${formatByteSize(app.cacheSizeBytes)}",
              style = MaterialTheme.typography.bodyMedium,
            )
            if (!state.session?.lastError.isNullOrBlank()) {
              Text(
                text = "Last fault: ${state.session?.lastError}",
                style = MaterialTheme.typography.bodyMedium,
                color = StatusCrimson,
              )
            }
          }
        }

        state.sandboxNotes.forEach { note ->
          Text(
            text = "• $note",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        HorizontalDivider()

        Text(
          text = "Isolated Profile Key-Value Sandbox",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        state.prefs.entries.take(6).forEach { (k, v) ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(v, style = MaterialTheme.typography.labelSmall)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = keyInput,
            onValueChange = { keyInput = it },
            label = { Text("Key") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("sandbox_pref_key_input"),
          )
          OutlinedTextField(
            value = valueInput,
            onValueChange = { valueInput = it },
            label = { Text("Value") },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("sandbox_pref_value_input"),
          )
        }
        Button(
          onClick = { onWriteKeyValue(keyInput, valueInput) },
          modifier = Modifier.fillMaxWidth().testTag("sandbox_save_pref_button"),
        ) {
          Text("Write Isolated State to Profile")
        }

        HorizontalDivider()

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onRestart,
            modifier = Modifier.weight(1f).testTag("inspector_restart_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = null)
            Text(" Restart")
          }
          OutlinedButton(
            onClick = onStop,
            modifier = Modifier.weight(1f).testTag("inspector_stop_button"),
          ) {
            Icon(Icons.Filled.Stop, contentDescription = null)
            Text(" Stop")
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onSimulateCrash,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusAmber),
            modifier = Modifier.weight(1f).testTag("inspector_crash_test_button"),
          ) {
            Icon(Icons.Filled.BugReport, contentDescription = null)
            Text(" Crash Test")
          }
          OutlinedButton(
            onClick = onClearCache,
            modifier = Modifier.weight(1f).testTag("inspector_clear_cache_button"),
          ) {
            Icon(Icons.Filled.DeleteSweep, contentDescription = null)
            Text(" Cache")
          }
        }
        if (state.hostLaunchAvailable) {
          Button(
            onClick = onLaunchHostApp,
            modifier = Modifier.fillMaxWidth().testTag("inspector_launch_host_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
            Text(" Open Installed Host Package")
          }
        }
      }
    },
    confirmButton = {
      OutlinedButton(onClick = onDismiss) { Text("Done") }
    },
  )
}
