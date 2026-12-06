package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.firebase.UserRepository
import com.example.model.UserProfile
import com.example.model.VideoItem
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ListShimmerPlaceholder
import com.example.ui.components.UserAvatar
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.BrandPink
import com.example.ui.theme.DangerRed
import com.example.ui.theme.PlayerBlack
import com.example.utils.NumberFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    isOwnProfile: Boolean,
    profile: UserProfile?,
    isBlockedOrUnavailable: Boolean,
    isLoading: Boolean,
    isFollowing: Boolean,
    userVideos: List<VideoItem>,
    likedVideos: List<VideoItem>,
    savedVideos: List<VideoItem>,
    onBack: (() -> Unit)?,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onToggleFollow: () -> Unit,
    onMessageClick: () -> Unit,
    onBlockUser: () -> Unit,
    onReportUser: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onDeleteVideo: (VideoItem) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmDeleteVideo by remember { mutableStateOf<VideoItem?>(null) }
    var confirmLogout by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                title = {
                    Text(
                        text = profile?.let { "@${it.username}" } ?: stringResource(R.string.profile_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (isOwnProfile) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("profile_settings_button")
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.settings_title))
                        }
                        IconButton(
                            onClick = { confirmLogout = true },
                            modifier = Modifier.testTag("profile_logout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = stringResource(R.string.auth_logout))
                        }
                    } else if (profile != null && !isBlockedOrUnavailable) {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.profile_more_options))
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.profile_share)) },
                                    leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                context.getString(R.string.share_profile_text, profile.username)
                                            )
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.profile_share)))
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.block_user)) },
                                    leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onBlockUser()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_report)) },
                                    leadingIcon = { Icon(Icons.Outlined.Flag, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        onReportUser()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                isLoading -> ListShimmerPlaceholder(count = 4)
                isBlockedOrUnavailable || profile == null -> {
                    EmptyStateView(
                        imageRes = R.drawable.img_empty_feed,
                        title = stringResource(R.string.profile_unavailable),
                        subtitle = stringResource(R.string.profile_unavailable_desc)
                    )
                }
                else -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Profile Header
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            UserAvatar(
                                avatarUrl = profile.avatarUrl,
                                username = profile.username,
                                size = 84.dp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = profile.displayName.ifBlank { "@${profile.username}" },
                                    style = MaterialTheme.typography.titleLarge
                                )
                                if (profile.verified) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    VerifiedBadge()
                                }
                            }
                            Text(
                                text = "@${profile.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!profile.bio.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = profile.bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Stats row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ProfileStatItem(
                                    value = NumberFormatter.formatCompact(profile.videoCount),
                                    label = stringResource(R.string.profile_stat_videos)
                                )
                                ProfileStatItem(
                                    value = NumberFormatter.formatCompact(profile.likeCount),
                                    label = stringResource(R.string.profile_stat_likes)
                                )
                                ProfileStatItem(
                                    value = NumberFormatter.formatCompact(profile.followerCount),
                                    label = stringResource(R.string.profile_stat_followers)
                                )
                                ProfileStatItem(
                                    value = NumberFormatter.formatCompact(profile.followingCount),
                                    label = stringResource(R.string.profile_stat_following)
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Action Buttons
                            if (isOwnProfile) {
                                OutlinedButton(
                                    onClick = onEditProfile,
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier
                                        .fillMaxWidth(0.6f)
                                        .testTag("edit_profile_button")
                                ) {
                                    Text(stringResource(R.string.profile_edit))
                                }
                            } else {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(0.85f)
                                ) {
                                    Button(
                                        onClick = onToggleFollow,
                                        shape = RoundedCornerShape(20.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isFollowing) MaterialTheme.colorScheme.surfaceVariant else BrandPink,
                                            contentColor = if (isFollowing) MaterialTheme.colorScheme.onSurface else Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("follow_button")
                                    ) {
                                        Text(
                                            stringResource(
                                                if (isFollowing) R.string.action_following else R.string.action_follow
                                            )
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onMessageClick,
                                        shape = RoundedCornerShape(20.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("profile_message_button")
                                    ) {
                                        Text(stringResource(R.string.action_message))
                                    }
                                }
                            }
                        }

                        if (!isOwnProfile && profile.privateProfile && !isFollowing) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(36.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.profile_private_notice),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            // Tabs: Videos | Liked | Saved (Saved/Liked visible on own profile, Videos on any)
                            if (isOwnProfile) {
                                TabRow(selectedTabIndex = selectedTab) {
                                    Tab(
                                        selected = selectedTab == 0,
                                        onClick = { selectedTab = 0 },
                                        text = { Text(stringResource(R.string.profile_videos)) }
                                    )
                                    Tab(
                                        selected = selectedTab == 1,
                                        onClick = { selectedTab = 1 },
                                        text = { Text(stringResource(R.string.profile_liked)) }
                                    )
                                    Tab(
                                        selected = selectedTab == 2,
                                        onClick = { selectedTab = 2 },
                                        text = { Text(stringResource(R.string.profile_saved)) }
                                    )
                                }
                            } else {
                                TabRow(selectedTabIndex = 0) {
                                    Tab(
                                        selected = true,
                                        onClick = {},
                                        text = { Text(stringResource(R.string.profile_videos)) }
                                    )
                                }
                            }

                            val displayedVideos = when {
                                !isOwnProfile || selectedTab == 0 -> userVideos
                                selectedTab == 1 -> likedVideos
                                else -> savedVideos
                            }

                            if (displayedVideos.isEmpty()) {
                                val emptyTextRes = when {
                                    !isOwnProfile || selectedTab == 0 -> R.string.profile_empty_videos
                                    selectedTab == 1 -> R.string.profile_empty_liked
                                    else -> R.string.profile_empty_saved
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(emptyTextRes),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    contentPadding = PaddingValues(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(displayedVideos, key = { it.id }) { video ->
                                        Box(
                                            modifier = Modifier
                                                .aspectRatio(9f / 14f)
                                                .background(PlayerBlack)
                                                .clickable { onOpenVideo(video) }
                                        ) {
                                            if (!video.thumbnailUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = video.thumbnailUrl,
                                                    contentDescription = video.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.PlayArrow,
                                                    contentDescription = video.title,
                                                    tint = Color.White,
                                                    modifier = Modifier.align(Alignment.Center)
                                                )
                                            }
                                            Text(
                                                text = NumberFormatter.formatCompact(video.likeCount),
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .background(Color.Black.copy(alpha = 0.45f))
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                            if (isOwnProfile && selectedTab == 0) {
                                                IconButton(
                                                    onClick = { confirmDeleteVideo = video },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Delete,
                                                        contentDescription = stringResource(R.string.profile_delete_video),
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDeleteVideo?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteVideo = null },
            title = { Text(stringResource(R.string.profile_delete_video)) },
            text = { Text(stringResource(R.string.profile_delete_video_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteVideo = null
                        onDeleteVideo(target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(stringResource(R.string.confirm), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteVideo = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text(stringResource(R.string.auth_logout)) },
            text = { Text(stringResource(R.string.auth_logout_confirm)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmLogout = false
                        onLogout()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(stringResource(R.string.auth_logout), color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ProfileStatItem(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    currentProfile: UserProfile,
    onSave: (newUsername: String?, displayName: String, bio: String, avatarUri: Uri?, onDone: (Result<Unit>) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    var username by remember { mutableStateOf(currentProfile.username) }
    var displayName by remember { mutableStateOf(currentProfile.displayName) }
    var bio by remember { mutableStateOf(currentProfile.bio.orEmpty()) }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val savedMsg = stringResource(R.string.edit_profile_saved)
    val takenMsg = stringResource(R.string.onboarding_username_taken)
    val invalidMsg = stringResource(R.string.onboarding_username_invalid)

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) avatarUri = uri }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                title = { Text(stringResource(R.string.edit_profile_title)) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                contentAlignment = Alignment.Center
            ) {
                val model: Any? = avatarUri ?: currentProfile.avatarUrl
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = null)
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { input ->
                    val filtered = input.lowercase(Locale.US).filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
                    if (filtered.length <= 20) username = filtered
                },
                label = { Text(stringResource(R.string.onboarding_username_label)) },
                prefix = { Text("@") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { if (it.length <= 50) displayName = it },
                label = { Text(stringResource(R.string.profile_title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = bio,
                onValueChange = { if (it.length <= 200) bio = it },
                label = { Text(stringResource(R.string.onboarding_bio_label)) },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val cleaned = username.trim().lowercase(Locale.US)
                    if (!UserRepository.USERNAME_REGEX.matches(cleaned)) {
                        onShowMessage(invalidMsg)
                        return@Button
                    }
                    isSaving = true
                    onSave(
                        if (cleaned == currentProfile.username) null else cleaned,
                        displayName,
                        bio,
                        avatarUri
                    ) { res ->
                        isSaving = false
                        res.onSuccess {
                            onShowMessage(savedMsg)
                            onBack()
                        }.onFailure { err ->
                            onShowMessage(
                                if (err.message == "USERNAME_TAKEN") takenMsg
                                else err.localizedMessage ?: takenMsg
                            )
                        }
                    }
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_profile_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(stringResource(R.string.edit_profile_save))
                }
            }
        }
    }
}

@Composable
fun SingleVideoPlayerScreen(
    video: VideoItem,
    isLiked: Boolean,
    isSaved: Boolean,
    onToggleLike: () -> Unit,
    onToggleSave: () -> Unit,
    onOpenComments: () -> Unit,
    onReport: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var isMuted by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerBlack)
    ) {
        VideoFeedItemPage(
            video = video,
            isActive = true,
            isMuted = isMuted,
            isLiked = isLiked,
            isSaved = isSaved,
            onToggleMute = { isMuted = !isMuted },
            onDoubleTapLike = { if (!isLiked) onToggleLike() },
            onToggleLike = onToggleLike,
            onToggleSave = onToggleSave,
            onOpenComments = onOpenComments,
            onShare = {
                val deepLink = "myshorts://video/${video.id}"
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        context.getString(R.string.share_video_text, video.title, video.username, deepLink)
                    )
                }
                runCatching { context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share))) }
            },
            onCopyLink = {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("MyShorts", "myshorts://video/${video.id}"))
                onShowMessage(context.getString(R.string.share_link_copied))
            },
            onReport = onReport,
            onOpenProfile = { onOpenProfile(video.userId) }
        )

        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(12.dp)
                .background(Color.Black.copy(alpha = 0.4f), CircleShape)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = Color.White
            )
        }
    }
}
