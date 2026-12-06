package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LocalCacheDatabase
import com.example.data.NotificationPreferences
import com.example.model.AppNotification
import com.example.model.BlockItem
import com.example.model.MessagePermission
import com.example.model.ThemeMode
import com.example.model.UserProfile
import com.example.ui.components.BlockConfirmDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.UserAvatar
import com.example.ui.theme.BrandPink
import com.example.utils.DateFormatter
import com.example.utils.LocaleHelper
import com.example.utils.NumberFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentProfile: UserProfile?,
    themeMode: ThemeMode,
    notificationPrefs: NotificationPreferences,
    onChangeTheme: (ThemeMode) -> Unit,
    onUpdateNotifPrefs: ((NotificationPreferences) -> NotificationPreferences) -> Unit,
    onUpdatePrivacy: (privateProfile: Boolean, dmPermission: MessagePermission) -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onOpenGuidelines: () -> Unit,
    onOpenAbout: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showDmPermissionDialog by remember { mutableStateOf(false) }

    val currentLangTag = remember { mutableStateOf(LocaleHelper.getCurrentLanguageTag()) }
    val currentDmPerm = MessagePermission.fromRaw(currentProfile?.messagePermission)
    val isPrivate = currentProfile?.privateProfile ?: false

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.settings_title)) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle(stringResource(R.string.settings_section_preferences))

            SettingsRow(
                icon = Icons.Outlined.Language,
                title = stringResource(R.string.settings_language),
                subtitle = stringResource(
                    if (currentLangTag.value == LocaleHelper.LANG_INDONESIAN)
                        R.string.settings_language_indonesian
                    else R.string.settings_language_english
                ),
                tag = "settings_language_row",
                onClick = { showLanguageDialog = true }
            )

            SettingsRow(
                icon = Icons.Outlined.Palette,
                title = stringResource(R.string.settings_theme),
                subtitle = when (themeMode) {
                    ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
                    ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
                    ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
                },
                tag = "settings_theme_row",
                onClick = { showThemeDialog = true }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SectionTitle(stringResource(R.string.settings_section_notifications))

            SettingsSwitchRow(
                title = stringResource(R.string.settings_notif_likes),
                checked = notificationPrefs.likesEnabled,
                onCheckedChange = { v -> onUpdateNotifPrefs { it.copy(likesEnabled = v) } }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_notif_comments),
                checked = notificationPrefs.commentsEnabled,
                onCheckedChange = { v -> onUpdateNotifPrefs { it.copy(commentsEnabled = v) } }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_notif_follows),
                checked = notificationPrefs.followsEnabled,
                onCheckedChange = { v -> onUpdateNotifPrefs { it.copy(followsEnabled = v) } }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_notif_messages),
                checked = notificationPrefs.messagesEnabled,
                onCheckedChange = { v -> onUpdateNotifPrefs { it.copy(messagesEnabled = v) } }
            )
            SettingsSwitchRow(
                title = stringResource(R.string.settings_notif_moderation),
                checked = notificationPrefs.moderationEnabled,
                onCheckedChange = { v -> onUpdateNotifPrefs { it.copy(moderationEnabled = v) } }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SectionTitle(stringResource(R.string.settings_section_privacy))

            SettingsSwitchRow(
                title = stringResource(R.string.settings_private_profile),
                subtitle = stringResource(R.string.settings_private_profile_desc),
                checked = isPrivate,
                onCheckedChange = { checked -> onUpdatePrivacy(checked, currentDmPerm) }
            )

            SettingsRow(
                icon = Icons.Outlined.Shield,
                title = stringResource(R.string.settings_message_requests),
                subtitle = when (currentDmPerm) {
                    MessagePermission.EVERYONE -> stringResource(R.string.settings_dm_everyone)
                    MessagePermission.FOLLOWING -> stringResource(R.string.settings_dm_following)
                    MessagePermission.NOBODY -> stringResource(R.string.settings_dm_nobody)
                },
                tag = "settings_dm_permission_row",
                onClick = { showDmPermissionDialog = true }
            )

            SettingsRow(
                icon = Icons.Outlined.Block,
                title = stringResource(R.string.settings_blocked_users),
                subtitle = null,
                tag = "settings_blocked_users_row",
                onClick = onOpenBlockedUsers
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            SectionTitle(stringResource(R.string.settings_section_storage))

            SettingsRow(
                icon = Icons.Outlined.CleaningServices,
                title = stringResource(R.string.settings_clear_cache),
                subtitle = null,
                tag = "settings_clear_cache_row",
                onClick = {
                    scope.launch {
                        val freed = withContext(Dispatchers.IO) {
                            val size = context.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                            LocalCacheDatabase.getInstance(context).cachedVideoDao().clearAll()
                            size
                        }
                        onShowMessage(
                            context.getString(
                                R.string.settings_cache_cleared,
                                NumberFormatter.formatBytes(freed)
                            )
                        )
                    }
                }
            )

            SettingsRow(
                icon = Icons.Outlined.Gavel,
                title = stringResource(R.string.settings_community_guidelines),
                subtitle = null,
                tag = "settings_guidelines_row",
                onClick = onOpenGuidelines
            )

            SettingsRow(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.settings_about),
                subtitle = stringResource(R.string.app_version),
                tag = "settings_about_row",
                onClick = onOpenAbout
            )
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column {
                    listOf(
                        LocaleHelper.LANG_ENGLISH to stringResource(R.string.settings_language_english),
                        LocaleHelper.LANG_INDONESIAN to stringResource(R.string.settings_language_indonesian)
                    ).forEach { (tag, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    currentLangTag.value = tag
                                    showLanguageDialog = false
                                    LocaleHelper.setAppLanguage(tag)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentLangTag.value == tag,
                                onClick = {
                                    currentLangTag.value = tag
                                    showLanguageDialog = false
                                    LocaleHelper.setAppLanguage(tag)
                                }
                            )
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text(stringResource(R.string.settings_theme)) },
            text = {
                Column {
                    listOf(
                        ThemeMode.LIGHT to stringResource(R.string.settings_theme_light),
                        ThemeMode.DARK to stringResource(R.string.settings_theme_dark),
                        ThemeMode.SYSTEM to stringResource(R.string.settings_theme_system)
                    ).forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onChangeTheme(mode)
                                    showThemeDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    onChangeTheme(mode)
                                    showThemeDialog = false
                                }
                            )
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showDmPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showDmPermissionDialog = false },
            title = { Text(stringResource(R.string.settings_message_requests)) },
            text = {
                Column {
                    listOf(
                        MessagePermission.EVERYONE to stringResource(R.string.settings_dm_everyone),
                        MessagePermission.FOLLOWING to stringResource(R.string.settings_dm_following),
                        MessagePermission.NOBODY to stringResource(R.string.settings_dm_nobody)
                    ).forEach { (perm, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdatePrivacy(isPrivate, perm)
                                    showDmPermissionDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = currentDmPerm == perm,
                                onClick = {
                                    onUpdatePrivacy(isPrivate, perm)
                                    showDmPermissionDialog = false
                                }
                            )
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDmPermissionDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = BrandPink,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    tag: String,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersScreen(
    blockedUsers: List<BlockItem>,
    onUnblockUser: (BlockItem) -> Unit,
    onBack: () -> Unit
) {
    var pendingUnblock by remember { mutableStateOf<BlockItem?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.blocked_users_title)) }
            )
        }
    ) { innerPadding ->
        if (blockedUsers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.blocked_users_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(blockedUsers, key = { it.blockedId }) { block ->
                    val name = block.blockedUsername ?: block.blockedId.take(8)
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(avatarUrl = block.blockedAvatarUrl, username = name, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("@$name", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = DateFormatter.formatDate(block.blockedAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { pendingUnblock = block },
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Text(stringResource(R.string.unblock_user))
                            }
                        }
                    }
                }
            }
        }
    }

    pendingUnblock?.let { target ->
        BlockConfirmDialog(
            username = target.blockedUsername ?: target.blockedId.take(8),
            isUnblock = true,
            onDismiss = { pendingUnblock = null },
            onConfirm = {
                pendingUnblock = null
                onUnblockUser(target)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    onMarkAllRead: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.notifications_title)) },
                actions = {
                    if (notifications.any { !it.read }) {
                        IconButton(onClick = onMarkAllRead) {
                            Icon(Icons.Outlined.DoneAll, contentDescription = stringResource(R.string.notifications_mark_read))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (notifications.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    imageRes = R.drawable.img_empty_messages,
                    title = stringResource(R.string.notifications_empty),
                    subtitle = stringResource(R.string.app_tagline)
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                items(notifications, key = { it.id }) { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (item.read) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = BrandPink
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.message, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = DateFormatter.formatDateTime(item.createdAt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityGuidelinesScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.settings_community_guidelines)) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.guidelines_intro),
                style = MaterialTheme.typography.bodyLarge
            )
            GuidelineCard(
                title = stringResource(R.string.guidelines_rule_1_title),
                desc = stringResource(R.string.guidelines_rule_1_desc)
            )
            GuidelineCard(
                title = stringResource(R.string.guidelines_rule_2_title),
                desc = stringResource(R.string.guidelines_rule_2_desc)
            )
            GuidelineCard(
                title = stringResource(R.string.guidelines_rule_3_title),
                desc = stringResource(R.string.guidelines_rule_3_desc)
            )
            GuidelineCard(
                title = stringResource(R.string.guidelines_rule_4_title),
                desc = stringResource(R.string.guidelines_rule_4_desc)
            )
        }
    }
}

@Composable
private fun GuidelineCard(title: String, desc: String) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repoUrl = stringResource(R.string.about_repo_url)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.settings_about)) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = stringResource(R.string.app_tagline),
                style = MaterialTheme.typography.titleMedium,
                color = BrandPink
            )
            Text(
                text = stringResource(R.string.app_version),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.about_description),
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)))
                    }
                },
                shape = RoundedCornerShape(20.dp)
            ) {
                Text("${stringResource(R.string.about_source_code)}: github.com/zaiverid/myshorts")
            }
            Text(
                text = stringResource(R.string.about_license),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
