package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CommentItem
import com.example.model.UiState
import com.example.model.VideoItem
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ShimmerBox
import com.example.ui.components.UserAvatar
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.BrandPink
import com.example.ui.theme.PlayerBlack
import com.example.utils.DateFormatter
import com.example.utils.NumberFormatter
import com.example.video.ShortVideoPlayer
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeFeedScreen(
    forYouState: UiState<List<VideoItem>>,
    followingState: UiState<List<VideoItem>>,
    cachedVideos: List<VideoItem>,
    isOnline: Boolean,
    likedVideoIds: Set<String>,
    savedVideoIds: Set<String>,
    unreadNotificationCount: Int,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleLike: (VideoItem, Boolean) -> Unit,
    onToggleSave: (String, Boolean) -> Unit,
    onOpenComments: (VideoItem) -> Unit,
    onReportVideo: (VideoItem) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenNotifications: () -> Unit,
    onGoToUpload: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = For You, 1 = Following
    var isMuted by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }

    val activeState = if (selectedTab == 0) forYouState else followingState
    val videosToShow: List<VideoItem>? = when {
        !isOnline && cachedVideos.isNotEmpty() && selectedTab == 0 -> cachedVideos
        activeState is UiState.Success -> activeState.data
        else -> null
    }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            delay(500L)
            isRefreshing = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerBlack)
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                isRefreshing = true
                onRefresh()
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                videosToShow == null && activeState is UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(PlayerBlack),
                        contentAlignment = Alignment.Center
                    ) {
                        ShimmerBox(modifier = Modifier.fillMaxSize())
                    }
                }

                videosToShow != null && videosToShow.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            imageRes = R.drawable.img_empty_feed,
                            title = stringResource(
                                if (selectedTab == 0) R.string.feed_empty_title
                                else R.string.feed_following_empty_title
                            ),
                            subtitle = stringResource(
                                if (selectedTab == 0) R.string.feed_empty_subtitle
                                else R.string.feed_following_empty_subtitle
                            ),
                            ctaLabel = if (selectedTab == 0) stringResource(R.string.feed_empty_cta) else null,
                            onCtaClick = if (selectedTab == 0) onGoToUpload else null
                        )
                    }
                }

                videosToShow != null -> {
                    val pagerState = rememberPagerState(pageCount = { videosToShow.size })
                    LaunchedEffect(pagerState.currentPage, videosToShow.size) {
                        if (videosToShow.isNotEmpty() && pagerState.currentPage >= videosToShow.size - 3) {
                            onLoadMore()
                        }
                    }

                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("home_vertical_pager")
                    ) { pageIndex ->
                        val video = videosToShow[pageIndex]
                        val isLiked = video.id in likedVideoIds
                        val isSaved = video.id in savedVideoIds

                        VideoFeedItemPage(
                            video = video,
                            isActive = pagerState.currentPage == pageIndex,
                            isMuted = isMuted,
                            isLiked = isLiked,
                            isSaved = isSaved,
                            onToggleMute = { isMuted = !isMuted },
                            onDoubleTapLike = {
                                if (!isLiked) onToggleLike(video, false)
                            },
                            onToggleLike = { onToggleLike(video, isLiked) },
                            onToggleSave = { onToggleSave(video.id, isSaved) },
                            onOpenComments = { onOpenComments(video) },
                            onShare = { shareVideo(context, video, onShowMessage) },
                            onCopyLink = { copyVideoLink(context, video, onShowMessage) },
                            onReport = { onReportVideo(video) },
                            onOpenProfile = { onOpenProfile(video.userId) }
                        )
                    }
                }

                activeState is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            imageRes = R.drawable.img_empty_feed,
                            title = stringResource(R.string.error_generic),
                            subtitle = activeState.message,
                            ctaLabel = stringResource(R.string.retry),
                            onCtaClick = onRefresh
                        )
                    }
                }
            }
        }

        // Top Bar overlay: Following | For You + Notifications bell
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.width(48.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeedTabLabel(
                    text = stringResource(R.string.feed_tab_following),
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    tag = "tab_following"
                )
                FeedTabLabel(
                    text = stringResource(R.string.feed_tab_for_you),
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    tag = "tab_for_you"
                )
            }

            Box {
                IconButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier.testTag("notifications_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = stringResource(R.string.notifications_title),
                        tint = Color.White
                    )
                }
                if (unreadNotificationCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(BrandPink)
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedTabLabel(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(tag)
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(2.5.dp)
                .background(if (selected) BrandPink else Color.Transparent, RoundedCornerShape(2.dp))
        )
    }
}

@Composable
fun VideoFeedItemPage(
    video: VideoItem,
    isActive: Boolean,
    isMuted: Boolean,
    isLiked: Boolean,
    isSaved: Boolean,
    onToggleMute: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleSave: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onReport: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        ShortVideoPlayer(
            videoUrl = video.videoUrl,
            thumbnailUrl = video.thumbnailUrl,
            isActive = isActive,
            isMuted = isMuted,
            onDoubleTapLike = onDoubleTapLike,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle readability scrim at bottom only
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                    )
                )
        )

        // Right-side action column
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .clickable(onClick = onOpenProfile)
                    .testTag("feed_creator_avatar")
            ) {
                UserAvatar(
                    avatarUrl = video.userAvatarUrl,
                    username = video.username,
                    size = 44.dp
                )
            }

            VideoActionIcon(
                icon = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                label = NumberFormatter.formatCompact(video.likeCount),
                tint = if (isLiked) BrandPink else Color.White,
                contentDesc = stringResource(R.string.action_like),
                tag = "feed_like_button",
                onClick = onToggleLike
            )

            VideoActionIcon(
                icon = Icons.AutoMirrored.Outlined.Comment,
                label = NumberFormatter.formatCompact(video.commentCount),
                tint = Color.White,
                contentDesc = stringResource(R.string.action_comment),
                tag = "feed_comment_button",
                onClick = onOpenComments
            )

            VideoActionIcon(
                icon = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                label = stringResource(if (isSaved) R.string.action_saved else R.string.action_save),
                tint = if (isSaved) BrandPink else Color.White,
                contentDesc = stringResource(R.string.action_save),
                tag = "feed_save_button",
                onClick = onToggleSave
            )

            VideoActionIcon(
                icon = Icons.Outlined.Share,
                label = stringResource(R.string.action_share),
                tint = Color.White,
                contentDesc = stringResource(R.string.action_share),
                tag = "feed_share_button",
                onClick = onShare
            )

            VideoActionIcon(
                icon = Icons.Outlined.ContentCopy,
                label = "",
                tint = Color.White,
                contentDesc = stringResource(R.string.share_link_copied),
                tag = "feed_copy_link_button",
                onClick = onCopyLink
            )

            VideoActionIcon(
                icon = Icons.Outlined.Flag,
                label = stringResource(R.string.action_report),
                tint = Color.White,
                contentDesc = stringResource(R.string.action_report),
                tag = "feed_report_button",
                onClick = onReport
            )

            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(48.dp)
                    .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                    .testTag("feed_mute_button")
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = stringResource(if (isMuted) R.string.player_unmute else R.string.player_mute),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Bottom-left metadata overlay
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.76f)
                .padding(start = 16.dp, bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenProfile)
                    .padding(vertical = 2.dp)
            ) {
                Text(
                    text = "@${video.username}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (video.userVerified) {
                    Spacer(modifier = Modifier.width(6.dp))
                    VerifiedBadge()
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = video.title,
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (video.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = video.description,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = video.soundName.ifBlank { stringResource(R.string.feed_sound_default) },
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun VideoActionIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    contentDesc: String,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
        if (label.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CommentsBottomSheet(
    video: VideoItem,
    currentUserId: String,
    commentsState: UiState<List<CommentItem>>,
    onDismiss: () -> Unit,
    onSendComment: (text: String, parentId: String?) -> Unit,
    onDeleteComment: (commentId: String) -> Unit,
    onReportComment: (CommentItem) -> Unit,
    onBlockUser: (CommentItem) -> Unit,
    onOpenProfile: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var commentText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<CommentItem?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        R.string.comments_title,
                        NumberFormatter.formatInteger(video.commentCount)
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            }
            HorizontalDivider()

            Box(modifier = Modifier.weight(1f)) {
                when (commentsState) {
                    UiState.Loading -> com.example.ui.components.ListShimmerPlaceholder(count = 4)
                    is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(commentsState.message, color = MaterialTheme.colorScheme.error)
                    }
                    is UiState.Success -> {
                        val all = commentsState.data
                        val topLevel = all.filter { it.parentId == null }
                        val repliesByParent = all.filter { it.parentId != null }.groupBy { it.parentId!! }

                        if (all.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.comments_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(topLevel, key = { it.id }) { comment ->
                                    CommentRow(
                                        comment = comment,
                                        isOwn = comment.userId == currentUserId,
                                        isReply = false,
                                        onReply = { replyingTo = comment },
                                        onDelete = { onDeleteComment(comment.id) },
                                        onReport = { onReportComment(comment) },
                                        onBlock = { onBlockUser(comment) },
                                        onOpenProfile = { onOpenProfile(comment.userId) }
                                    )
                                    val replies = repliesByParent[comment.id].orEmpty()
                                    replies.forEach { reply ->
                                        Spacer(modifier = Modifier.height(8.dp))
                                        CommentRow(
                                            comment = reply,
                                            isOwn = reply.userId == currentUserId,
                                            isReply = true,
                                            onReply = { replyingTo = comment },
                                            onDelete = { onDeleteComment(reply.id) },
                                            onReport = { onReportComment(reply) },
                                            onBlock = { onBlockUser(reply) },
                                            onOpenProfile = { onOpenProfile(reply.userId) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            replyingTo?.let { parent ->
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.comments_reply_hint, parent.username),
                            style = MaterialTheme.typography.bodySmall,
                            color = BrandPink
                        )
                        TextButton(onClick = { replyingTo = null }) {
                            Text(stringResource(R.string.comments_cancel_reply))
                        }
                    }
                }
            }

            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { if (it.length <= 500) commentText = it },
                    placeholder = { Text(stringResource(R.string.comments_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_input_field")
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (commentText.isNotBlank()) {
                            onSendComment(commentText, replyingTo?.id)
                            commentText = ""
                            replyingTo = null
                        }
                    },
                    enabled = commentText.isNotBlank(),
                    modifier = Modifier.testTag("comment_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.comments_send),
                        tint = if (commentText.isNotBlank()) BrandPink else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CommentRow(
    comment: CommentItem,
    isOwn: Boolean,
    isReply: Boolean,
    onReply: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 36.dp else 0.dp)
            .combinedClickable(
                onClick = {},
                onLongClick = { if (!isOwn) onBlock() }
            ),
        verticalAlignment = Alignment.Top
    ) {
        UserAvatar(
            avatarUrl = comment.userAvatarUrl,
            username = comment.username,
            size = if (isReply) 28.dp else 36.dp,
            modifier = Modifier.clickable(onClick = onOpenProfile)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "@${comment.username}",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = onOpenProfile)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = DateFormatter.formatDate(comment.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onReply,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(stringResource(R.string.comments_reply), style = MaterialTheme.typography.labelSmall)
                }
                if (isOwn) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.comments_delete),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    IconButton(onClick = onReport, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = stringResource(R.string.action_report),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun shareVideo(context: Context, video: VideoItem, onShowMessage: (String) -> Unit) {
    val deepLink = "myshorts://video/${video.id}"
    val shareText = context.getString(R.string.share_video_text, video.title, video.username, deepLink)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.action_share)))
    }.onFailure {
        onShowMessage(context.getString(R.string.error_generic))
    }
}

private fun copyVideoLink(context: Context, video: VideoItem, onShowMessage: (String) -> Unit) {
    val deepLink = "myshorts://video/${video.id}"
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("MyShorts Video", deepLink))
    onShowMessage(context.getString(R.string.share_link_copied))
}
