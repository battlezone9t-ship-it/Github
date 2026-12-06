package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.blackbox.bcore.data.VirtualProfileEntity
import com.example.ui.components.parseHexColorSafe
import com.example.ui.i18n.LocalizedStrings
import com.example.ui.theme.StatusCrimson
import com.example.ui.util.formatByteSize
import com.example.viewmodel.BlackBoxUiState

private val profileBadgeColors =
  listOf("#38BDF8", "#3B82F6", "#22C55E", "#F59E0B", "#EC4899", "#A78BFA")

@Composable
fun ProfilesScreen(
  uiState: BlackBoxUiState,
  strings: LocalizedStrings,
  onSelectProfile: (Long) -> Unit,
  onCreateProfile: (String, String) -> Unit,
  onRenameProfile: (Long, String) -> Unit,
  onDeleteProfile: (Long) -> Unit,
) {
  var showCreateDialog by remember { mutableStateOf(false) }
  var renamingProfile by remember { mutableStateOf<VirtualProfileEntity?>(null) }
  var deletingProfile by remember { mutableStateOf<VirtualProfileEntity?>(null) }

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
          Text(strings.profilesTitle, style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Each profile maintains isolated app sandboxes, preferences, and storage.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Spacer(Modifier.width(8.dp))
        Button(
          onClick = { showCreateDialog = true },
          modifier = Modifier.minimumInteractiveComponentSize().testTag("create_profile_button"),
        ) {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(strings.createProfile)
        }
      }
    }

    items(uiState.profiles, key = { it.id }) { profile ->
      val profileApps = uiState.allApps.filter { it.profileId == profile.id }
      val totalBytes =
        profileApps.sumOf { it.apkSizeBytes + it.dataSizeBytes + it.cacheSizeBytes }
      val runningCount =
        uiState.sessions.count { it.profileId == profile.id && it.state == "RUNNING" }
      val isActive = profile.id == uiState.activeProfile?.id
      val badgeColor = parseHexColorSafe(profile.badgeColorHex)

      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
          Modifier.fillMaxWidth()
            .border(
              width = if (isActive) 1.5.dp else 1.dp,
              color =
                if (isActive) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline,
              shape = MaterialTheme.shapes.large,
            )
            .clickable { onSelectProfile(profile.id) }
            .testTag("profile_card_${profile.userId}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            modifier =
              Modifier.size(46.dp)
                .clip(CircleShape)
                .background(badgeColor.copy(alpha = 0.2f))
                .border(1.5.dp, badgeColor, CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Icon(Icons.Filled.Person, contentDescription = profile.name, tint = badgeColor)
          }

          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                text = profile.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              if (isActive) {
                Icon(
                  imageVector = Icons.Filled.CheckCircle,
                  contentDescription = "Active profile",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
            Text(
              text = "UID ${profile.userId} • ${profileApps.size} apps • $runningCount active",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Isolated storage: ${formatByteSize(totalBytes)}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          IconButton(
            onClick = { renamingProfile = profile },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("rename_profile_${profile.userId}"),
          ) {
            Icon(Icons.Filled.Edit, contentDescription = "Rename ${profile.name}")
          }
          if (uiState.profiles.size > 1) {
            IconButton(
              onClick = { deletingProfile = profile },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_profile_${profile.userId}"),
            ) {
              Icon(
                Icons.Filled.Delete,
                contentDescription = "Delete ${profile.name}",
                tint = StatusCrimson,
              )
            }
          }
        }
      }
    }
  }

  if (showCreateDialog) {
    var nameInput by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf(profileBadgeColors.first()) }
    AlertDialog(
      onDismissRequest = { showCreateDialog = false },
      title = { Text("Create Virtual Profile") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          OutlinedTextField(
            value = nameInput,
            onValueChange = { nameInput = it },
            label = { Text("Profile Name (e.g. Work, Testing)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("new_profile_name_input"),
          )
          Text("Badge Color", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            profileBadgeColors.forEach { hex ->
              val color = parseHexColorSafe(hex)
              val selected = hex == selectedHex
              Box(
                modifier =
                  Modifier.size(32.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                      width = if (selected) 3.dp else 0.dp,
                      color = MaterialTheme.colorScheme.onSurface,
                      shape = CircleShape,
                    )
                    .clickable { selectedHex = hex }
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onCreateProfile(nameInput, selectedHex)
            showCreateDialog = false
          },
          enabled = nameInput.isNotBlank(),
          modifier = Modifier.testTag("confirm_create_profile_button"),
        ) {
          Text("Create")
        }
      },
      dismissButton = {
        OutlinedButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
      },
    )
  }

  renamingProfile?.let { target ->
    var renamed by remember(target.id) { mutableStateOf(target.name) }
    AlertDialog(
      onDismissRequest = { renamingProfile = null },
      title = { Text("Rename Profile") },
      text = {
        OutlinedTextField(
          value = renamed,
          onValueChange = { renamed = it },
          label = { Text("Profile Name") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("rename_profile_input"),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameProfile(target.id, renamed)
            renamingProfile = null
          },
          enabled = renamed.isNotBlank(),
          modifier = Modifier.testTag("confirm_rename_profile_button"),
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        OutlinedButton(onClick = { renamingProfile = null }) { Text("Cancel") }
      },
    )
  }

  deletingProfile?.let { target ->
    AlertDialog(
      onDismissRequest = { deletingProfile = null },
      title = { Text("Delete '${target.name}'?") },
      text = {
        Surface(color = StatusCrimson.copy(alpha = 0.12f), shape = MaterialTheme.shapes.small) {
          Text(
            text =
              "This permanently deletes all virtual applications and isolated sandbox data inside UID ${target.userId}. Other profiles remain untouched.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(12.dp),
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteProfile(target.id)
            deletingProfile = null
          },
          modifier = Modifier.testTag("confirm_delete_profile_button"),
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        OutlinedButton(onClick = { deletingProfile = null }) { Text("Cancel") }
      },
    )
  }
}
