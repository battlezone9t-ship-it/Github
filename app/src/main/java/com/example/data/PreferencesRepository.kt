package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.blackBoxDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "blackbox_preferences")

enum class AppLanguage(val displayName: String, val code: String) {
  ENGLISH("English", "en"),
  SPANISH("Español", "es"),
  GERMAN("Deutsch", "de"),
  JAPANESE("日本語", "ja"),
}

data class AppPreferences(
  val themeMode: ThemeMode = ThemeMode.DARK,
  val language: AppLanguage = AppLanguage.ENGLISH,
  val selectedProfileId: Long = -1L,
)

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val LANGUAGE = stringPreferencesKey("language")
    val SELECTED_PROFILE_ID = longPreferencesKey("selected_profile_id")
  }

  val preferences: Flow<AppPreferences> =
    context.blackBoxDataStore.data.map { prefs ->
      val theme =
        runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }
          .getOrDefault(ThemeMode.DARK)
      val language =
        runCatching { AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.ENGLISH.name) }
          .getOrDefault(AppLanguage.ENGLISH)
      val profileId = prefs[Keys.SELECTED_PROFILE_ID] ?: -1L
      AppPreferences(themeMode = theme, language = language, selectedProfileId = profileId)
    }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.blackBoxDataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setLanguage(language: AppLanguage) {
    context.blackBoxDataStore.edit { it[Keys.LANGUAGE] = language.name }
  }

  suspend fun setSelectedProfileId(profileId: Long) {
    context.blackBoxDataStore.edit { it[Keys.SELECTED_PROFILE_ID] = profileId }
  }
}
