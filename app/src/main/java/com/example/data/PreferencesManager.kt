package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "myshorts_prefs")

data class NotificationPreferences(
    val likesEnabled: Boolean = true,
    val commentsEnabled: Boolean = true,
    val followsEnabled: Boolean = true,
    val messagesEnabled: Boolean = true,
    val moderationEnabled: Boolean = true
)

class PreferencesManager(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIF_LIKES = booleanPreferencesKey("notif_likes")
        val NOTIF_COMMENTS = booleanPreferencesKey("notif_comments")
        val NOTIF_FOLLOWS = booleanPreferencesKey("notif_follows")
        val NOTIF_MESSAGES = booleanPreferencesKey("notif_messages")
        val NOTIF_MODERATION = booleanPreferencesKey("notif_moderation")
    }

    val themeMode: Flow<ThemeMode> = appContext.dataStore.data.map { prefs ->
        ThemeMode.fromRaw(prefs[Keys.THEME_MODE])
    }

    val notificationPreferences: Flow<NotificationPreferences> = appContext.dataStore.data.map { prefs ->
        NotificationPreferences(
            likesEnabled = prefs[Keys.NOTIF_LIKES] ?: true,
            commentsEnabled = prefs[Keys.NOTIF_COMMENTS] ?: true,
            followsEnabled = prefs[Keys.NOTIF_FOLLOWS] ?: true,
            messagesEnabled = prefs[Keys.NOTIF_MESSAGES] ?: true,
            moderationEnabled = prefs[Keys.NOTIF_MODERATION] ?: true
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        appContext.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.value
        }
    }

    suspend fun updateNotificationPreferences(update: (NotificationPreferences) -> NotificationPreferences) {
        appContext.dataStore.edit { prefs ->
            val current = NotificationPreferences(
                likesEnabled = prefs[Keys.NOTIF_LIKES] ?: true,
                commentsEnabled = prefs[Keys.NOTIF_COMMENTS] ?: true,
                followsEnabled = prefs[Keys.NOTIF_FOLLOWS] ?: true,
                messagesEnabled = prefs[Keys.NOTIF_MESSAGES] ?: true,
                moderationEnabled = prefs[Keys.NOTIF_MODERATION] ?: true
            )
            val next = update(current)
            prefs[Keys.NOTIF_LIKES] = next.likesEnabled
            prefs[Keys.NOTIF_COMMENTS] = next.commentsEnabled
            prefs[Keys.NOTIF_FOLLOWS] = next.followsEnabled
            prefs[Keys.NOTIF_MESSAGES] = next.messagesEnabled
            prefs[Keys.NOTIF_MODERATION] = next.moderationEnabled
        }
    }
}
