package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackbox.bcore.data.VirtualProfileEntity
import com.blackbox.mirror.AbiCompatibilityStatus
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusCrimson
import com.example.ui.theme.StatusEmerald
import com.example.ui.util.decodeBytesImageBitmap
import com.example.ui.util.formatByteSize
import com.example.viewmodel.ImportDialogState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApkImportDialog(
  state: ImportDialogState,
  profiles: List<VirtualProfileEntity>,
  onSelectProfile: (Long) -> Unit,
  onConfirmInstall: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = { if (!state.isBusy) onDismiss() },
    title = {
      Text(
        text =
          when {
            state.errorMessage != null -> "APK Validation Failed"
            state.inspectedApk != null ->
              if (state.inspectedApk.existingVersionInProfile != null) "Update Virtual App"
              else "Install into Virtual Profile"
            else -> "Inspecting APK Archive"
          },
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (state.isBusy && state.progress != null) {
          Text(
            text = state.progress.stage,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          LinearProgressIndicator(
            progress = { state.progress.fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
          )
          Text(
            text = state.progress.detail,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else if (state.errorMessage != null) {
          Surface(
            color = StatusCrimson.copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Error,
                contentDescription = "Validation error",
                tint = StatusCrimson,
              )
              Text(
                text = state.errorMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        } else if (state.inspectedApk != null) {
          val apk = state.inspectedApk
          val iconBitmap = remember(apk.sha256) { decodeBytesImageBitmap(apk.iconPngBytes) }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(
              modifier =
                Modifier.size(52.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant),
              contentAlignment = Alignment.Center,
            ) {
              if (iconBitmap != null) {
                Image(
                  bitmap = iconBitmap,
                  contentDescription = apk.appName,
                  modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)),
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.Android,
                  contentDescription = apk.appName,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(30.dp),
                )
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = apk.appName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = apk.packageName,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text =
                  "v${apk.versionName} (${apk.versionCode}) • ${formatByteSize(apk.fileSizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          val compatColor =
            when {
              !apk.isCompatible -> StatusCrimson
              apk.abiEvaluation.status == AbiCompatibilityStatus.ABI_TRANSLATED_OR_FALLBACK ->
                StatusAmber
              else -> StatusEmerald
            }

          Surface(
            color = compatColor.copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().border(1.dp, compatColor.copy(alpha = 0.4f), MaterialTheme.shapes.small),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (apk.isCompatible) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = "Compatibility",
                tint = compatColor,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = apk.abiEvaluation.summary,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = "SDK: min ${apk.minSdk} / target ${apk.targetSdk} • DEX: ${if (apk.hasDex) "Verified" else "Missing"}",
                style = MaterialTheme.typography.labelMedium,
              )
              Text(
                text = "SHA-256: ${apk.sha256.take(20)}…",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Filled.Security,
                  contentDescription = "Permissions",
                  modifier = Modifier.size(14.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "${apk.requestedPermissions.size} permissions • ${apk.activities.size} activities",
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            }
          }

          if (apk.existingVersionInProfile != null) {
            Text(
              text =
                "Installed version v${apk.existingVersionInProfile} will be updated while keeping isolated sandbox data.",
              style = MaterialTheme.typography.bodyMedium,
              color = StatusAmber,
              fontWeight = FontWeight.Medium,
            )
          }

          Text(
            text = "Target Virtual Profile",
            style = MaterialTheme.typography.labelLarge,
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            profiles.forEach { profile ->
              val selected = profile.id == state.targetProfileId
              FilterChip(
                selected = selected,
                onClick = { onSelectProfile(profile.id) },
                label = { Text("${profile.name} (u${profile.userId})") },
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
      }
    },
    confirmButton = {
      if (state.inspectedApk != null && !state.isBusy) {
        Button(
          onClick = onConfirmInstall,
          enabled = state.inspectedApk.isCompatible,
          modifier = Modifier.testTag("confirm_apk_install_button"),
        ) {
          Text(
            if (state.inspectedApk.existingVersionInProfile != null) "Update Container"
            else "Install Container"
          )
        }
      }
    },
    dismissButton = {
      if (!state.isBusy) {
        OutlinedButton(
          onClick = onDismiss,
          modifier = Modifier.testTag("dismiss_apk_import_button"),
        ) {
          Text(if (state.errorMessage != null) "Close" else "Cancel")
        }
      }
    },
  )
}

fun parseHexColorSafe(hex: String): Color {
  return runCatching {
    Color(android.graphics.Color.parseColor(hex))
  }.getOrDefault(Color(0xFF38BDF8))
}
