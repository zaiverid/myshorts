package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.UserProfile
import com.example.model.VideoItem
import com.example.ui.UploadUiState
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ListShimmerPlaceholder
import com.example.ui.components.UserAvatar
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.BrandPink
import com.example.ui.theme.DangerRed
import com.example.utils.NumberFormatter
import com.example.utils.VideoUtils
import com.example.video.ShortVideoPlayer
import com.example.video.VideoValidator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UploadScreen(
    uploadState: UploadUiState,
    currentUserProfile: UserProfile?,
    onVideoPicked: (android.content.Context, android.net.Uri) -> Unit,
    onPublish: (UserProfile, title: String, description: String, sound: String, visibility: String) -> Unit,
    onReset: () -> Unit,
    onPublishedSuccess: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var soundName by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf("public") }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onVideoPicked(context, uri)
        }
    }

    val successText = stringResource(R.string.upload_success)
    val emptyTitleText = stringResource(R.string.upload_error_empty_title)
    val noVideoText = stringResource(R.string.upload_error_no_video)

    LaunchedEffect(uploadState) {
        if (uploadState is UploadUiState.Published) {
            onShowMessage(successText)
            val publishedId = uploadState.videoId
            title = ""
            description = ""
            soundName = ""
            onReset()
            onPublishedSuccess(publishedId)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.upload_title_screen)) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.upload_rules_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp)
                )
            }

            when (uploadState) {
                UploadUiState.Idle,
                is UploadUiState.ValidationError -> {
                    if (uploadState is UploadUiState.ValidationError) {
                        val errText = when (val res = uploadState.result) {
                            is VideoValidator.VideoValidationResult.TooLong ->
                                stringResource(R.string.upload_error_duration, res.durationSeconds)
                            is VideoValidator.VideoValidationResult.TooLarge ->
                                stringResource(R.string.upload_error_size, NumberFormatter.formatBytes(res.sizeBytes))
                            is VideoValidator.VideoValidationResult.Invalid -> res.reason
                            else -> stringResource(R.string.error_generic)
                        }
                        Surface(
                            color = DangerRed.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errText,
                                color = DangerRed,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clickable { videoPicker.launch(arrayOf("video/*")) }
                            .testTag("upload_pick_video_card")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VideoLibrary,
                                contentDescription = stringResource(R.string.upload_pick_video),
                                tint = BrandPink,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.upload_pick_video),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }

                UploadUiState.Validating -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = BrandPink)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(stringResource(R.string.upload_validating))
                    }
                }

                is UploadUiState.Ready -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(110.dp)
                                .aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            ShortVideoPlayer(
                                videoUrl = uploadState.uri.toString(),
                                thumbnailUrl = uploadState.thumbnailUri?.toString(),
                                isActive = true,
                                isMuted = true,
                                onDoubleTapLike = {}
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(
                                    R.string.upload_duration_info,
                                    VideoUtils.formatDuration(uploadState.durationMs),
                                    NumberFormatter.formatBytes(uploadState.sizeBytes)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            uploadState.thumbnailUri?.let { thumb ->
                                AsyncImage(
                                    model = thumb,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { videoPicker.launch(arrayOf("video/*")) },
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Text(stringResource(R.string.upload_change_video))
                            }
                        }
                    }
                }

                is UploadUiState.Uploading -> {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = stringResource(R.string.upload_progress, uploadState.progressPercent),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { uploadState.progressPercent / 100f },
                                color = BrandPink,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                is UploadUiState.UploadError -> {
                    Surface(
                        color = DangerRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = stringResource(R.string.upload_error_storage),
                                color = DangerRed,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = uploadState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = onReset) {
                                Text(stringResource(R.string.retry))
                            }
                        }
                    }
                }

                is UploadUiState.Published -> Unit
            }

            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 100) title = it },
                label = { Text(stringResource(R.string.upload_field_title)) },
                placeholder = { Text(stringResource(R.string.upload_field_title_hint)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 300) description = it },
                label = { Text(stringResource(R.string.upload_field_description)) },
                placeholder = { Text(stringResource(R.string.upload_field_description_hint)) },
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_description_input")
            )

            OutlinedTextField(
                value = soundName,
                onValueChange = { if (it.length <= 100) soundName = it },
                label = { Text(stringResource(R.string.upload_field_sound)) },
                placeholder = { Text(stringResource(R.string.upload_field_sound_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.upload_visibility_label),
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = visibility == "public",
                        onClick = { visibility = "public" },
                        label = { Text(stringResource(R.string.upload_visibility_public)) }
                    )
                    FilterChip(
                        selected = visibility == "private",
                        onClick = { visibility = "private" },
                        label = { Text(stringResource(R.string.upload_visibility_private)) }
                    )
                }
            }

            Button(
                onClick = {
                    val profile = currentUserProfile ?: return@Button
                    if (uploadState !is UploadUiState.Ready) {
                        onShowMessage(noVideoText)
                        return@Button
                    }
                    if (title.isBlank()) {
                        onShowMessage(emptyTitleText)
                        return@Button
                    }
                    onPublish(profile, title, description, soundName, visibility)
                },
                enabled = uploadState is UploadUiState.Ready && currentUserProfile != null,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("upload_publish_button")
            ) {
                Icon(Icons.Outlined.CloudUpload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.upload_submit))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    recentSearches: List<String>,
    videoResults: List<VideoItem>,
    userResults: List<UserProfile>,
    isSearching: Boolean,
    onSearch: (String) -> Unit,
    onClearRecent: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onOpenUser: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var hasSearched by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onSearch("")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(stringResource(R.string.search_hint)) },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.nav_search))
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = {
                                    query = ""
                                    hasSearched = false
                                    onSearch("")
                                }) {
                                    Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.close))
                                }
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 12.dp)
                            .testTag("search_input_field")
                    )
                },
                actions = {
                    TextButton(
                        onClick = {
                            hasSearched = true
                            onSearch(query)
                        },
                        modifier = Modifier.testTag("search_submit_button")
                    ) {
                        Text(stringResource(R.string.nav_search))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (recentSearches.isNotEmpty() && !hasSearched) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.search_recent),
                            style = MaterialTheme.typography.labelLarge
                        )
                        TextButton(onClick = onClearRecent) {
                            Text(stringResource(R.string.search_clear_recent))
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        recentSearches.forEach { term ->
                            AssistChip(
                                onClick = {
                                    query = term
                                    hasSearched = true
                                    onSearch(term)
                                },
                                label = { Text(term) }
                            )
                        }
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.search_tab_videos)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.search_tab_users)) }
                )
            }

            if (isSearching) {
                ListShimmerPlaceholder(count = 5)
            } else if (selectedTab == 0) {
                if (videoResults.isEmpty()) {
                    EmptyStateView(
                        imageRes = R.drawable.img_empty_feed,
                        title = stringResource(
                            if (hasSearched) R.string.search_no_results else R.string.search_empty_title
                        ),
                        subtitle = stringResource(R.string.search_empty_subtitle)
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(videoResults, key = { it.id }) { video ->
                            SearchVideoCard(video = video, onClick = { onOpenVideo(video) })
                        }
                    }
                }
            } else {
                if (userResults.isEmpty()) {
                    EmptyStateView(
                        imageRes = R.drawable.img_empty_feed,
                        title = stringResource(
                            if (hasSearched) R.string.search_no_results else R.string.search_empty_title
                        ),
                        subtitle = stringResource(R.string.search_empty_subtitle)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(userResults, key = { it.userId }) { user ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUser(user.userId) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        avatarUrl = user.avatarUrl,
                                        username = user.username,
                                        size = 44.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "@${user.username}",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            if (user.verified) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                VerifiedBadge()
                                            }
                                        }
                                        if (!user.bio.isNullOrBlank()) {
                                            Text(
                                                text = user.bio,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = NumberFormatter.formatCompact(user.followerCount),
                                        style = MaterialTheme.typography.labelLarge,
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
}

@Composable
private fun SearchVideoCard(video: VideoItem, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 14f)
                .background(Color.Black)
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
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.Center)
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(8.dp)
            ) {
                Text(
                    text = video.title,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "@${video.username} • ${NumberFormatter.formatCompact(video.likeCount)}",
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1
                )
            }
        }
    }
}
